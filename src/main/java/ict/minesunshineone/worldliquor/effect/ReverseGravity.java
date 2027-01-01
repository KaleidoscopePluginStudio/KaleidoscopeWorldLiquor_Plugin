package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.compat.PacketTransport;
import io.netty.buffer.Unpooled;
import net.kaleidoscope.lib.compat.IdentifierCompat;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.plugin.user.BukkitServerPlayer;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.common.ClientboundCustomPayloadPacketProxy;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.common.custom.DiscardedPayloadProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffectType;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** The paired motion protocol never replaces an unmodified client's player prediction. */
final class ReverseGravity implements Listener, PluginMessageListener, AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:reverse_gravity";
    private static final String CAPABILITY = "ict_kaleidoscope:liquor_motion_v1";
    private static final Object OFFER = IdentifierCompat.of("ict_kaleidoscope", "liquor_motion_v1");
    private static final Object MULTI_JUMP = IdentifierCompat.of("ict_kaleidoscope", "multi_jump_prediction/self_v1");
    private final TrackedLivingEffect tracked;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    // Mutable member fields are only touched on their player's region thread (or once closed).
    private static final class Session {
        final BukkitServerPlayer user;
        volatile boolean acknowledged;
        volatile int multiJump = -1;
        Session(BukkitServerPlayer user) {this.user = user;}
    }
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final NativeReverseGravity nativeHook;
    private final Set<UUID> failed=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean bindingFailed=new AtomicBoolean();
    private volatile boolean closed;
    ReverseGravity(AddonPlugin plugin,WorldLiquorEffectManager effects) {
        this.plugin=plugin;this.effects=effects;
        tracked = new TrackedLivingEffect(plugin, "reverse_gravity_prediction/gated_v1");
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
    @EventHandler(priority = EventPriority.LOWEST) public void quit(PlayerQuitEvent event) {departed(event.getPlayer());}
    private static BukkitServerPlayer adapt(Player player) {
        return player.isOnline() ? BukkitAdaptor.adapt(player) : null;
    }
    private static void sendPayload(BukkitServerPlayer user, Object channel, byte[] bytes) {
        Object data = DiscardedPayloadProxy.PAPER_PATCH ? bytes : Unpooled.wrappedBuffer(bytes);
        Object payload = DiscardedPayloadProxy.CONSTRUCTOR.newInstance(channel, data);
        PacketTransport.send(user, ClientboundCustomPayloadPacketProxy.INSTANCE.newInstance(payload));
    }
    private void offer(Player player) {
        var user=adapt(player);
        if(closed||user==null)return;
        var id=player.getUniqueId();
        var previous=sessions.get(id);
        if(previous!=null&&previous.user==user)return;
        sessions.put(id,new Session(user));
        sendPayload(user, OFFER, new byte[0]);
    }
    private Session current(Player player) {
        Session session=sessions.get(player.getUniqueId());
        return session!=null&&session.user.platformPlayer()==player?session:null;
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
        boolean active=paired&&!bindingFailed.get()&&effects.effectLevel(entity,EFFECT)>=0;
        if(!active)failed.remove(id);
        active=active&&!failed.contains(id);
        nativeHook.active(id,active);
        tracked.update(player,active);
        if(paired) {
            int multi=effects.effectLevel(player,WorldLiquorMotion.MULTI);
            if(multi!=session.multiJump){session.multiJump=multi;sendMulti(session,multi);}
        }
    }
    private static void sendMulti(Session session,int amplifier) {
        sendPayload(session.user, MULTI_JUMP, ByteBuffer.allocate(Integer.BYTES).putInt(amplifier).array());
    }
    void departed(LivingEntity entity) {
        if(!(entity instanceof Player player))return;
        var id=player.getUniqueId();
        sessions.computeIfPresent(id, (k, s) -> s.user.platformPlayer() == player ? null : s);
        nativeHook.active(id,false);failed.remove(id);tracked.departed(player);
    }
    boolean ready(){return !closed&&!bindingFailed.get()&&nativeHook.ready();}
    @SuppressWarnings("removal") private Object handle(Object actor,Object phase) {
        Object fallback=phase instanceof String?Boolean.FALSE:phase;Player player=null;
        if(closed||bindingFailed.get()||!plugin.isEnabled())return fallback;
        try {
            var raw=EntityProxy.INSTANCE.getBukkitEntity(actor);
            if(!(raw instanceof Player human)||!Bukkit.isOwnedByCurrentRegion(human)||!human.isValid()||!predicts(human)||effects.effectLevel(human,EFFECT)<0)return fallback;player=human;
            if(!(phase instanceof String stage)) {
                double offset = ReverseGravityRules.eyeOffset((float) player.getHeight(), (float) player.getEyeHeight());
                return WorldLiquorEffectBridge.INSTANCE.reverseGravityEye(phase, offset);
            }
            if(stage.equals("fall")||stage.equals("jump"))return Boolean.TRUE;
            if(stage.equals("floating_motion"))return !player.isFlying()&&!player.isInWater()&&!player.isInLava()
                    &&!player.hasPotionEffect(PotionEffectType.LEVITATION);
            if(stage.equals("ceiling_support"))return Boolean.TRUE.equals(ceilingSupport(player));
            if(stage.equals("tail")){ceiling(player,actor);return Boolean.FALSE;}
            double[] original = WorldLiquorEffectBridge.INSTANCE.entityDeltaMovement(actor);
            double x = original[0], y = original[1], z = original[2];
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
    private void ceiling(Player player,Object actor) {
        Boolean supported = ceilingSupport(player);
        if (supported != null) {
            WorldLiquorEffectBridge.INSTANCE.setEntityOnGround(actor, supported);
        }
    }
    private Boolean ceilingSupport(Player player) {
        var box=player.getBoundingBox();var chunks=ReverseGravityRules.collisionChunks(box.getMinX(),box.getMinZ(),box.getMaxX(),box.getMaxZ());if(chunks==null)return null;
        var world=player.getWorld();
        for(int x=chunks.minX();x<=chunks.maxX();x++)for(int z=chunks.minZ();z<=chunks.maxZ();z++)if(!world.isChunkLoaded(x,z)||!Bukkit.isOwnedByCurrentRegion(world,x,z))return null;
        return WorldLiquorEffectBridge.INSTANCE.worldHasCollision(world, box.getMinX(), box.getMinY() + 0.1, box.getMinZ(), box.getMaxX(), box.getMaxY() + 0.1, box.getMaxZ());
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
