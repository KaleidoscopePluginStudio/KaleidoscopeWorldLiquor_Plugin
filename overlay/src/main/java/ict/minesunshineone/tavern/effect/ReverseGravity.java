package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.effect.TrackedLivingEffect;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffectType;
import java.nio.ByteBuffer;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** The paired motion protocol never replaces an unmodified client's player prediction. */
final class ReverseGravity implements Listener, PluginMessageListener, AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:reverse_gravity";
    private static final String CAPABILITY = "ict_kaleidoscope:liquor_motion_v1";
    private static final Identifier OFFER = Identifier.fromNamespaceAndPath("ict_kaleidoscope", "liquor_motion_v1");
    private static final Identifier MULTI_JUMP = Identifier.fromNamespaceAndPath("ict_kaleidoscope", "multi_jump_prediction/self_v1");
    private final TrackedLivingEffect tracked;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    // Mutable member fields are only touched on their player's region thread (or once closed).
    private static final class Session {
        final ServerGamePacketListenerImpl connection;
        volatile boolean acknowledged;
        volatile int multiJump = -1;
        Session(ServerGamePacketListenerImpl connection) {this.connection = connection;}
    }
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final NativeReverseGravity nativeHook;
    private final MethodHandle motion,ground,noCollision;
    private final Set<UUID> failed=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean bindingFailed=new AtomicBoolean();
    private volatile boolean closed;
    ReverseGravity(AddonPlugin plugin,TavernEffects effects) {
        this.plugin=plugin;this.effects=effects;
        tracked = new TrackedLivingEffect(plugin, "reverse_gravity_prediction/gated_v1");
        try {
            var lookup=MethodHandles.publicLookup();var entity=Class.forName("net.minecraft.world.entity.Entity");
            motion=lookup.unreflect(entity.getMethod("getDeltaMovement")).asType(MethodType.methodType(Object.class,Object.class));
            ground=lookup.unreflect(entity.getMethod("setOnGround",boolean.class)).asType(MethodType.methodType(void.class,Object.class,boolean.class));
            noCollision=lookup.unreflect(Class.forName("net.minecraft.world.level.CollisionGetter").getMethod("noCollision",Class.forName("net.minecraft.world.phys.AABB"))).asType(MethodType.methodType(boolean.class,Object.class,Object.class));
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot bind source reverse-gravity motion/collision",error);}
        nativeHook=new NativeReverseGravity(plugin.getClass().getClassLoader(),this::handle);
    }
    void start() {
        var server=plugin.getServer();
        server.getMessenger().registerIncomingPluginChannel(plugin,CAPABILITY,this);
        server.getPluginManager().registerEvents(this,plugin);
        tracked.start();
        for(var player:Bukkit.getOnlinePlayers())player.getScheduler().run(plugin,t->offer(player),null);
    }
    @EventHandler public void join(PlayerJoinEvent event) {offer(event.getPlayer());}
    private static ServerGamePacketListenerImpl connection(Player player) {
        return CraftEntityProxy.INSTANCE.getEntity(player) instanceof ServerPlayer nativePlayer?nativePlayer.connection:null;
    }
    private void offer(Player player) {
        var c=connection(player);
        if(closed||c==null)return;
        var id=player.getUniqueId();
        var previous=sessions.get(id);
        if(previous!=null&&previous.connection==c)return;
        sessions.put(id,new Session(c));
        c.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(OFFER,new byte[0])));
    }
    private Session current(Player player) {
        Session session=sessions.get(player.getUniqueId());
        return session!=null&&session.connection==connection(player)?session:null;
    }
    boolean predicts(Player player) {
        var session=current(player);return !closed&&session!=null&&session.acknowledged;
    }
    @Override public void onPluginMessageReceived(String channel,Player player,byte[] data) {
        if(closed||!CAPABILITY.equals(channel)||data.length!=0)return;
        var invited=sessions.get(player.getUniqueId());
        if(invited==null)return;
        player.getScheduler().run(plugin,t->{
            if(!closed && player.isOnline() && current(player)==invited && !invited.acknowledged) {
                invited.acknowledged=true;
                changed(player);
            }
        },null);
    }
    void changed(LivingEntity entity) {
        if(!(entity instanceof Player player))return;
        var id=player.getUniqueId();var session=current(player);
        boolean paired=!closed&&session!=null&&session.acknowledged;
        boolean active=paired&&!bindingFailed.get()&&effects.worldLiquorLevel(entity,EFFECT)>=0;
        if(!active)failed.remove(id);
        active=active&&!failed.contains(id);
        nativeHook.active(id,active);
        tracked.update(player,active);
        if(paired) {
            int multi=effects.worldLiquorLevel(player,WorldLiquorMotion.MULTI);
            if(multi!=session.multiJump){session.multiJump=multi;sendMulti(session,multi);}
        }
    }
    private static void sendMulti(Session session,int amplifier) {
        session.connection.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(MULTI_JUMP,
                ByteBuffer.allocate(Integer.BYTES).putInt(amplifier).array())));
    }
    void departed(LivingEntity entity) {
        if(!(entity instanceof Player player))return;
        var id=player.getUniqueId();var session=current(player);
        if(session!=null)sessions.remove(id,session);
        nativeHook.active(id,false);failed.remove(id);tracked.departed(player);
    }
    boolean ready(){return !closed&&!bindingFailed.get()&&nativeHook.ready();}
    @SuppressWarnings("removal") private Object handle(Object actor,Object phase) {
        Object fallback=phase instanceof String?Boolean.FALSE:phase;Player player=null;
        if(closed||bindingFailed.get()||!plugin.isEnabled())return fallback;
        try {
            var raw=EntityProxy.INSTANCE.getBukkitEntity(actor);
            if(!(raw instanceof Player human)||!Bukkit.isOwnedByCurrentRegion(human)||!human.isValid()||!predicts(human)||effects.worldLiquorLevel(human,EFFECT)<0)return fallback;player=human;
            if(!(phase instanceof String stage)) {
                double y=Vec3Proxy.INSTANCE.getY(phase),offset=ReverseGravityRules.eyeOffset((float)player.getHeight(),(float)player.getEyeHeight());
                return Double.isFinite(y)&&Double.isFinite(offset)?Vec3Proxy.INSTANCE.newInstance(Vec3Proxy.INSTANCE.getX(phase),y+offset,Vec3Proxy.INSTANCE.getZ(phase)):phase;
            }
            if(stage.equals("fall")||stage.equals("jump"))return Boolean.TRUE;
            if(stage.equals("floating_motion"))return !player.isFlying()&&!player.isInWater()&&!player.isInLava()
                    &&!player.hasPotionEffect(PotionEffectType.LEVITATION);
            if(stage.equals("ceiling_support"))return ceilingSupport(player).orElse(false);
            if(stage.equals("tail")){ceiling(player,actor);return Boolean.FALSE;}
            Object original=(Object)motion.invokeExact(actor);double x=Vec3Proxy.INSTANCE.getX(original),y=Vec3Proxy.INSTANCE.getY(original),z=Vec3Proxy.INSTANCE.getZ(original);
            if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))return Boolean.FALSE;
            var levitation=player.getPotionEffect(PotionEffectType.LEVITATION);
            if(stage.equals("head")) {
                double boost=ReverseGravityRules.boost(player.isFlying(),player.isInWater(),player.isInLava(),levitation!=null,player.hasPotionEffect(PotionEffectType.SLOW_FALLING));
                if(boost!=0)EntityProxy.INSTANCE.setDeltaMovement(actor,x,y+boost,z);
            } else if(stage.equals("travel")&&levitation!=null&&!player.isFlying()&&!player.isInWater()&&!player.isInLava())EntityProxy.INSTANCE.setDeltaMovement(actor,x,ReverseGravityRules.levitation(levitation.getAmplifier()),z);
            return Boolean.FALSE;
        } catch(VirtualMachineError|ThreadDeath fatal){throw fatal;}
        catch(Throwable error) {
            if(player==null){boolean report=bindingFailed.compareAndSet(false,true);nativeHook.disableAll();if(report){
                plugin.getLogger().log(java.util.logging.Level.SEVERE,"Reverse gravity bindings failed; native behavior preserved",error);
                for(var online:Bukkit.getOnlinePlayers())online.getScheduler().run(plugin,t->tracked.update(online,false),null);
            }}
            else {UUID id=player.getUniqueId();nativeHook.active(id,false);tracked.update(player,false);if(failed.add(id))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Reverse gravity server hooks stopped for this player",error);}
            return fallback;
        }
    }
    private void ceiling(Player player,Object actor)throws Throwable {
        var supported=ceilingSupport(player);
        if(supported.isPresent())ground.invokeExact(actor,supported.get().booleanValue());
    }
    private Optional<Boolean> ceilingSupport(Player player)throws Throwable {
        var box=player.getBoundingBox();var chunks=ReverseGravityRules.collisionChunks(box.getMinX(),box.getMinZ(),box.getMaxX(),box.getMaxZ());if(chunks==null)return Optional.empty();
        var world=player.getWorld();
        for(int x=chunks.minX();x<=chunks.maxX();x++)for(int z=chunks.minZ();z<=chunks.maxZ();z++)if(!world.isChunkLoaded(x,z)||!Bukkit.isOwnedByCurrentRegion(world,x,z))return Optional.empty();
        Object shifted=AABBProxy.INSTANCE.newInstance(box.getMinX(),box.getMinY()+.1,box.getMinZ(),box.getMaxX(),box.getMaxY()+.1,box.getMaxZ());Object level=BukkitAdaptor.adapt(world).minecraftWorld();
        return Optional.of(!(boolean)noCollision.invokeExact(level,shifted));
    }
    @Override public void close() {
        closed=true;HandlerList.unregisterAll(this);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin,CAPABILITY,this);
        try {
            for(var session:sessions.values())if(session.acknowledged&&session.multiJump>=0)sendMulti(session,-1);
        }finally {
            sessions.clear();failed.clear();
            try {tracked.close();}finally {nativeHook.close();}
        }
    }
}
