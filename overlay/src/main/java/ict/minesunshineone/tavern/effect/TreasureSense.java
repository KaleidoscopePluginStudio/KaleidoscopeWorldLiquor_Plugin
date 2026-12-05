package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.entity.data.DisplayData;
import net.momirealms.craftengine.bukkit.util.EntityUtils;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.network.ConnectionState;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.game.*;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityTypesProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.Vec3Proxy;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Region-owned loot-key scans publish private packet-only wire cubes; no real entities or inventory reads. */
final class TreasureSense implements Listener,AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:treasure_sense";
    private static final Key OUTLINE=Key.of("show:kaleidoscope_tavern/world_liquor/treasure_outline");
    private final class Session {
        final Player player;
        final net.momirealms.craftengine.core.entity.player.Player user;
        final AtomicLong version=new AtomicLong();
        final AtomicBoolean scanning=new AtomicBoolean();
        final Map<BlockPos,Integer> markers=new HashMap<>();
        volatile boolean closed;
        UUID world;
        boolean begun;int last;
        Session(Player player,net.momirealms.craftengine.core.entity.player.Player user) {this.player=player;this.user=user;}
        synchronized void display(Set<BlockPos> blocks) {
            Item model=outline;if(closed || TreasureSense.this.closed || model==null || user.encoderState()!=ConnectionState.PLAY) return;
            List<Object> packets=new ArrayList<>();IntArrayList removed=new IntArrayList();
            markers.entrySet().removeIf(entry->{if(blocks.contains(entry.getKey())) return false;removed.add(entry.getValue());return true;});
            if(!removed.isEmpty()) packets.add(ClientboundRemoveEntitiesPacketProxy.INSTANCE.newInstance(removed));
            for(BlockPos block:blocks) if(!markers.containsKey(block)) {
                int id=EntityUtils.ENTITY_COUNTER.incrementAndGet();markers.put(block,id);
                packets.add(ClientboundAddEntityPacketProxy.INSTANCE.newInstance(id,UUID.randomUUID(),block.x()+.5,block.y()+.5,block.z()+.5,0,0,EntityTypesProxy.ITEM_DISPLAY,0,Vec3Proxy.ZERO,0));
                List<Object> data=new ArrayList<>();data.add(EntityFlagPackets.value((byte)0x40));
                DisplayData.ItemDisplayData.ItemStack.addEntityData(model.minecraftItem(),data);
                DisplayData.ItemDisplayData.ItemTransform.addEntityData((byte)0,data);
                DisplayData.GlowColorOverride.addEntityData(0xFFD700,data);
                DisplayData.BrightnessOverride.addEntityData((15<<4)|(15<<20),data);
                packets.add(ClientboundSetEntityDataPacketProxy.INSTANCE.newInstance(id,data));
            }
            if(!packets.isEmpty()) user.sendPackets(packets,false);
        }
        synchronized void reset() {
            version.incrementAndGet();IntArrayList ids=new IntArrayList(markers.values());markers.clear();
            if(!ids.isEmpty() && user.isOnline() && user.encoderState()==ConnectionState.PLAY) user.sendPacket(ClientboundRemoveEntitiesPacketProxy.INSTANCE.newInstance(ids),false);
        }
        synchronized void align(UUID current) {if(!current.equals(world)) {reset();world=current;begun=false;}}
        void close() {closed=true;reset();}
    }
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final Map<UUID,Session> sessions=new ConcurrentHashMap<>();
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile Item outline;
    private volatile boolean closed;
    TreasureSense(AddonPlugin plugin,TavernEffects effects) {this.plugin=plugin;this.effects=effects;plugin.getServer().getPluginManager().registerEvents(this,plugin);}
    @EventHandler(priority=EventPriority.MONITOR)
    public void reload(CraftEngineReloadEvent event) {
        outline=Item.byId(OUTLINE);if(outline!=null && outline.isEmpty()) outline=null;
        for(Session session:sessions.values()) session.reset();reported.set(false);
    }
    void tick(LivingEntity actor,int tick) {
        if(closed || !(actor instanceof Player player) || !effects.has(player.getUniqueId(),EFFECT) || outline==null || CraftEngine.instance().isReloading()) return;
        Session row=sessions.get(player.getUniqueId());
        if(row==null || row.player!=player) {
            var user=BukkitAdaptor.adapt(player);if(user==null || user.isFakePlayer()) return;
            Session fresh=new Session(player,user),old=sessions.put(player.getUniqueId(),fresh);if(old!=null) old.close();row=fresh;
        }
        if(closed) {clear(player);return;}
        row.align(player.getWorld().getUID());
        if(row.user.encoderState()!=ConnectionState.PLAY) {row.reset();row.begun=false;return;}
        if(row.begun && tick-row.last<20 || !row.scanning.compareAndSet(false,true)) return;
        row.begun=true;row.last=tick;scan(row);
    }
    private void scan(Session row) {
        var location=row.player.getLocation();World world=location.getWorld();BlockPos center=new BlockPos(location.getBlockX(),location.getBlockY(),location.getBlockZ());
        long version=row.version.incrementAndGet();Set<BlockPos> found=ConcurrentHashMap.newKeySet();List<int[]> chunks=new ArrayList<>();
        for(int x=(center.x()-24)>>4;x<=(center.x()+24)>>4;x++) for(int z=(center.z()-24)>>4;z<=(center.z()+24)>>4;z++) if(world.isChunkLoaded(x,z)) chunks.add(new int[]{x,z});
        if(chunks.isEmpty()) {row.display(Set.of());row.scanning.set(false);return;}
        AtomicInteger remaining=new AtomicInteger(chunks.size());AtomicBoolean failed=new AtomicBoolean();
        Runnable finish=()->{
            if(remaining.decrementAndGet()!=0) return;
            try {row.player.getScheduler().run(plugin,task->{
                try {
                    if(closed || row.closed || failed.get() || row.version.get()!=version || !effects.has(row.player.getUniqueId(),EFFECT) || row.player.getWorld()!=world) return;
                    var at=row.player.getLocation();BlockPos current=new BlockPos(at.getBlockX(),at.getBlockY(),at.getBlockZ());found.removeIf(block->!TreasureAccess.within(current,block));row.display(found);
                } finally {row.scanning.set(false);}
            },()->row.scanning.set(false));}catch(org.bukkit.plugin.IllegalPluginAccessException disabled){row.scanning.set(false);}
        };
        for(int[] chunk:chunks) {
            Runnable work=()->{
                try {
                    if(!closed && !row.closed && row.version.get()==version && world.isChunkLoaded(chunk[0],chunk[1]) && Bukkit.isOwnedByCurrentRegion(world,chunk[0],chunk[1])) found.addAll(TreasureAccess.scan(world,chunk[0],chunk[1],center));
                } catch(RuntimeException error) {failed.set(true);if(reported.compareAndSet(false,true)) plugin.getLogger().log(java.util.logging.Level.WARNING,"Treasure scan failed; previous markers retained",error);}
                finally {finish.run();}
            };
            if(Bukkit.isOwnedByCurrentRegion(world,chunk[0],chunk[1])) work.run();
            else try {Bukkit.getRegionScheduler().execute(plugin,world,chunk[0],chunk[1],work);}catch(org.bukkit.plugin.IllegalPluginAccessException disabled){failed.set(true);finish.run();}
        }
    }
    void changed(LivingEntity actor) {if(!effects.has(actor.getUniqueId(),EFFECT)) clear(actor);}
    void clear(LivingEntity actor) {Session row=sessions.get(actor.getUniqueId());if(row!=null && row.player==actor && sessions.remove(actor.getUniqueId(),row)) row.close();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void teleport(PlayerTeleportEvent event) {clear(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void world(PlayerChangedWorldEvent event) {clear(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void respawn(PlayerRespawnEvent event) {clear(event.getPlayer());}
    @Override public void close() {closed=true;for(Session row:sessions.values()) row.close();sessions.clear();}
}
