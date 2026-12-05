package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.effect.TrackedLivingEffect;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Source post-collision water surface, with a connection-scoped opt-in for predicted player movement. */
final class CaptainGift implements Listener, PluginMessageListener, AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:captain_gift";
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final NativeWaterWalking nativeHook;
    static final String CHANNEL = "ict_kaleidoscope:captain_collision_v1";
    private static final Identifier OFFER = Identifier.fromNamespaceAndPath("ict_kaleidoscope", "captain_collision_v1");
    private final TrackedLivingEffect tracked;
    private final ConcurrentHashMap<UUID, Player> offered = new ConcurrentHashMap<>(), capable = new ConcurrentHashMap<>();
    private final Set<UUID> failed=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean bindingFailed=new AtomicBoolean();
    private volatile boolean closed;
    CaptainGift(AddonPlugin plugin,TavernEffects effects) {
        this.plugin=plugin;this.effects=effects;
        tracked = new TrackedLivingEffect(plugin, "captain_prediction/tracked_v1");
        nativeHook=new NativeWaterWalking(plugin.getClass().getClassLoader(),this::adjust);
    }
    void start() {
        var server = plugin.getServer();
        server.getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);
        server.getPluginManager().registerEvents(this, plugin);
        tracked.start();
        for (var player : Bukkit.getOnlinePlayers()) player.getScheduler().run(plugin, task -> offer(player), null);
    }
    @EventHandler public void join(PlayerJoinEvent event) { offer(event.getPlayer()); }
    private void offer(Player player) {
        if (closed || !(BukkitAdaptor.adapt(player).minecraftEntity() instanceof ServerPlayer nms) || nms.connection == null) return;
        offered.put(player.getUniqueId(), player);
        nms.connection.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(OFFER, new byte[0])));
    }
    @Override public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        if (closed || !CHANNEL.equals(channel) || data.length != 0 || offered.get(player.getUniqueId()) != player) return;
        player.getScheduler().run(plugin, task -> {
            if (!closed && player.isOnline() && offered.get(player.getUniqueId()) == player && capable.put(player.getUniqueId(), player) != player)
                changed(player);
        }, null);
    }
    void changed(LivingEntity entity) {
        UUID id=entity.getUniqueId();
        boolean enabled = !closed && !bindingFailed.get() && effects.worldLiquorLevel(entity,EFFECT)>=0;
        boolean active = enabled && (!(entity instanceof Player player) || capable.get(id) == player);
        if(!active)failed.remove(id);nativeHook.active(id,active&&!failed.contains(id));
        if(bindingFailed.get())nativeHook.active(id,false);
        tracked.update(entity, active && !failed.contains(id));
    }
    void departed(LivingEntity actor){var id=actor.getUniqueId();nativeHook.active(id,false);failed.remove(id);tracked.departed(actor);
        if (actor instanceof Player player) { offered.remove(id, player); capable.remove(id, player); }}
    boolean ready(){return !closed&&!bindingFailed.get()&&nativeHook.ready();}
    @SuppressWarnings("removal") private Object adjust(Object nativeActor,Object original) {
        if(closed||bindingFailed.get()||!plugin.isEnabled())return original;
        LivingEntity entity=null;
        try {
            var raw=EntityProxy.INSTANCE.getBukkitEntity(nativeActor);
            if(!(raw instanceof LivingEntity living)||living instanceof Player player && capable.get(player.getUniqueId()) != player || !Bukkit.isOwnedByCurrentRegion(living)||!living.isValid()
                    ||effects.worldLiquorLevel(living,EFFECT)<0)return original;
            entity=living;
            if (!(nativeActor instanceof net.minecraft.world.entity.LivingEntity actor) || !(original instanceof Vec3 movement)) return original;
            double oldY=movement.y;
            if(!Double.isFinite(oldY)||oldY>0||actor.isShiftKeyDown())return original;
            var location=entity.getLocation();var world=entity.getWorld();var box=entity.getBoundingBox();
            var bounds=new WaterWalkRules.Bounds(box.getMinX()-.5,box.getMinY()-.5,box.getMinZ()-.5,box.getMaxX()+.5,box.getMaxY()+.5,box.getMaxZ()+.5);
            var level=actor.level();double nextY=oldY;
            for(var offset:WaterWalkRules.OFFSETS) {
                int x=location.getBlockX()+offset.x(),y=location.getBlockY()+offset.y(),z=location.getBlockZ()+offset.z();
                if(y<world.getMinHeight()||y>=world.getMaxHeight()||!world.isChunkLoaded(x>>4,z>>4)||!Bukkit.isOwnedByCurrentRegion(world,x>>4,z>>4))continue;
                var fluid=level.getFluidState(new BlockPos(x,y,z));
                if(fluid.isEmpty() || !fluid.is(FluidTags.WATER))continue;
                double ownHeight=fluid.getOwnHeight();
                if(WaterWalkRules.intersects(bounds,x,y,z,ownHeight))nextY=WaterWalkRules.raise(nextY,location.getY(),y,ownHeight);
            }
            if(nextY<=oldY||closed||!plugin.isEnabled()||effects.worldLiquorLevel(entity,EFFECT)<0)return original;
            actor.setOnGround(true);actor.fallDistance=0;return new Vec3(movement.x,nextY,movement.z);
        } catch(VirtualMachineError|ThreadDeath fatal){throw fatal;}
        catch(Throwable error) {
            if(entity==null) {
                boolean report=bindingFailed.compareAndSet(false,true);nativeHook.disableAll();
                if(report)plugin.getLogger().log(java.util.logging.Level.SEVERE,"Water walking bindings failed; original collision movement preserved",error);
            } else {
                UUID id=entity.getUniqueId();nativeHook.active(id,false);
                if(failed.add(id))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Water walking stopped for this entity; original collision movement preserved",error);
            }
            return original;
        }
    }
    @Override public void close(){
        closed=true;
        HandlerList.unregisterAll(this);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin, CHANNEL, this);
        failed.clear();offered.clear();capable.clear();
        try {tracked.close();} finally {nativeHook.close();}
    }
}
