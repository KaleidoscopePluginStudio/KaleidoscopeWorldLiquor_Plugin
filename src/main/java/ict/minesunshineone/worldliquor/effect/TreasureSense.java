package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.compat.PacketTransport;
import net.kaleidoscope.lib.scheduler.SafeScheduler;
import net.kaleidoscope.lib.hud.ClientEnhancedHandshake;
import net.kaleidoscope.lib.plugin.AddonPlugin;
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
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Region-owned loot-key scans publish private packet-only wire cubes; no real entities or inventory reads. */
final class TreasureSense implements Listener,AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:treasure_sense";
    private static final String ENHANCED_CHANNEL="treasure_sense/v1";
    private static final byte[] EMPTY=new byte[0];
    private static final int MAX_ENHANCED_BLOCKS=256;
    private static final int MAX_ENHANCED_ENTITIES=128;
    private static final Key OUTLINE=Key.of("show:kaleidoscope_tavern/world_liquor/treasure_outline");
    private static final int STATIONARY_RESCAN_TICKS = 40;
    private static final int ENHANCED_RESCAN_TICKS = 20;
    private final class Session {
        final Player player;
        final net.momirealms.craftengine.core.entity.player.Player user;
        final AtomicLong version=new AtomicLong();
        final AtomicBoolean scanning=new AtomicBoolean();
        final Map<BlockPos,Integer> markers=new HashMap<>();
        final long[] chunkKeys=new long[25];
        volatile boolean closed;
        byte[] lastEnhanced=EMPTY;
        UUID world;
        boolean begun;int last,lastChunkX,lastChunkZ;
        Session(Player player,net.momirealms.craftengine.core.entity.player.Player user) {this.player=player;this.user=user;}
        void display(Set<BlockPos> blocks,Set<Integer> cartIds) {
            if (!effects.effectEnabled(EFFECT)) return;
            if(ClientEnhancedHandshake.instance().isEnhanced(player)) {
                IntArrayList removed=null;
                byte[] encoded=encodeEnhanced(blocks,cartIds);
                boolean sendEnhanced=false;
                synchronized(this) {
                    if(closed || TreasureSense.this.closed || user.encoderState()!=ConnectionState.PLAY) return;
                    if(!markers.isEmpty()) {removed=new IntArrayList(markers.values());markers.clear();}
                    if(!Arrays.equals(lastEnhanced,encoded)) {lastEnhanced=encoded;sendEnhanced=true;}
                }
                if(removed!=null && user.isOnline() && user.encoderState()==ConnectionState.PLAY) {
                    PacketTransport.send(user, ClientboundRemoveEntitiesPacketProxy.INSTANCE.newInstance(removed));
                }
                if(sendEnhanced && !closed && !TreasureSense.this.closed && player.isOnline()) {
                    ClientEnhancedHandshake.instance().sendPayload(player,ENHANCED_CHANNEL,encoded);
                }
                return;
            }
            List<Object> packets=null;
            synchronized(this) {
                Item model=outline;if(closed || TreasureSense.this.closed || model==null || user.encoderState()!=ConnectionState.PLAY) return;
                IntArrayList removed=null;
                for(Iterator<Map.Entry<BlockPos,Integer>> it=markers.entrySet().iterator();it.hasNext();) {
                    Map.Entry<BlockPos,Integer> entry=it.next();
                    if(!blocks.contains(entry.getKey())) {
                        if(removed==null) removed=new IntArrayList();
                        removed.add(entry.getValue().intValue());
                        it.remove();
                    }
                }
                if(removed!=null) {
                    packets=new ArrayList<>();
                    packets.add(ClientboundRemoveEntitiesPacketProxy.INSTANCE.newInstance(removed));
                }
                for(BlockPos block:blocks) if(!markers.containsKey(block)) {
                    int id=EntityUtils.ENTITY_COUNTER.incrementAndGet();markers.put(block,id);
                    if(packets==null) packets=new ArrayList<>();
                    packets.add(ClientboundAddEntityPacketProxy.INSTANCE.newInstance(id,UUID.randomUUID(),block.x()+.5,block.y()+.5,block.z()+.5,0,0,EntityTypesProxy.ITEM_DISPLAY,0,Vec3Proxy.ZERO,0));
                    List<Object> data=new ArrayList<>(8);data.add(EntityFlagPackets.value((byte)0x40));
                    DisplayData.ItemDisplayData.ItemStack.addEntityData(model.minecraftItem(),data);
                    DisplayData.ItemDisplayData.ItemTransform.addEntityData((byte)0,data);
                    DisplayData.GlowColorOverride.addEntityData(0xFFD700,data);
                    DisplayData.BrightnessOverride.addEntityData((15<<4)|(15<<20),data);
                    DisplayData.Width.addEntityData(1.2f,data);
                    DisplayData.Height.addEntityData(1.2f,data);
                    DisplayData.ViewRange.addEntityData(0.5f,data);
                    packets.add(ClientboundSetEntityDataPacketProxy.INSTANCE.newInstance(id,data));
                }
            }
            if(packets!=null && !closed && !TreasureSense.this.closed && user.isOnline() && user.encoderState()==ConnectionState.PLAY) PacketTransport.sendAll(user, packets);
        }
        void reset() {
            IntArrayList ids=null;
            boolean clearEnhanced;
            synchronized(this) {
                version.incrementAndGet();
                if(!markers.isEmpty()) {ids=new IntArrayList(markers.values());markers.clear();}
                clearEnhanced=lastEnhanced.length>0;
                lastEnhanced=EMPTY;
                begun=false;
            }
            if(ids!=null && user.isOnline() && user.encoderState()==ConnectionState.PLAY) PacketTransport.send(user, ClientboundRemoveEntitiesPacketProxy.INSTANCE.newInstance(ids));
            if(clearEnhanced && player.isOnline()) ClientEnhancedHandshake.instance().sendIfEnhanced(player,ENHANCED_CHANNEL,EMPTY);
        }
        void align(UUID current) {
            boolean mismatch;
            synchronized(this) { mismatch=!current.equals(world); if(mismatch) world=current; }
            if(mismatch) reset();
        }
        void close() {closed=true;reset();}
    }
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final Map<UUID,Session> sessions=new ConcurrentHashMap<>();
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile Item outline;
    private volatile boolean closed;
    TreasureSense(AddonPlugin plugin,WorldLiquorEffectManager effects) {this.plugin=plugin;this.effects=effects;plugin.getServer().getPluginManager().registerEvents(this,plugin);}
    @EventHandler(priority=EventPriority.MONITOR)
    public void reload(CraftEngineReloadEvent event) {
        outline=Item.byId(OUTLINE);if(outline!=null && outline.isEmpty()) outline=null;
        for(Session session:sessions.values()) session.reset();reported.set(false);
    }
    void onEnhanced(Player player) {
        if(closed || player==null) return;
        Session row=sessions.get(player.getUniqueId());
        if(row!=null && row.player==player) row.reset();
    }
    void tick(LivingEntity actor,int tick) {
        if(closed || !(actor instanceof Player player) || !effects.active(player.getUniqueId(),EFFECT) || CraftEngine.instance().isReloading()) return;
        boolean enhanced=ClientEnhancedHandshake.instance().isEnhanced(player);
        if(!enhanced && outline==null) return;
        Session row=sessions.get(player.getUniqueId());
        if(row==null || row.player!=player) {
            var user=BukkitAdaptor.adapt(player);if(user==null || user.isFakePlayer()) return;
            Session fresh=new Session(player,user),old=sessions.put(player.getUniqueId(),fresh);if(old!=null) old.close();row=fresh;
        }
        if(closed) {clear(player);return;}
        World world=player.getWorld();
        row.align(world.getUID());
        if(row.user.encoderState()!=ConnectionState.PLAY) {row.reset();return;}
        int bx=(int)Math.floor(player.getX()),by=(int)Math.floor(player.getY()),bz=(int)Math.floor(player.getZ());
        int cx=bx>>4,cz=bz>>4;
        boolean chunkChanged=!row.begun || cx!=row.lastChunkX || cz!=row.lastChunkZ;
        int interval=enhanced?ENHANCED_RESCAN_TICKS:STATIONARY_RESCAN_TICKS;
        if(!chunkChanged && tick-row.last<interval) return;
        if(!row.scanning.compareAndSet(false,true)) return;
        row.begun=true;row.last=tick;row.lastChunkX=cx;row.lastChunkZ=cz;scan(row,world,bx,by,bz,enhanced);
    }
    private void scan(Session row,World world,int bx,int by,int bz,boolean enhanced) {
        BlockPos center=new BlockPos(bx,by,bz);
        long version=row.version.incrementAndGet();
        long[] keys=row.chunkKeys;int chunkCount=0;
        for(int x=(bx-24)>>4;x<=(bx+24)>>4;x++) for(int z=(bz-24)>>4;z<=(bz+24)>>4;z++) if(world.isChunkLoaded(x,z)) keys[chunkCount++]=(((long)x)<<32)|(z&0xffffffffL);
        if(chunkCount==0) {row.display(Set.of(),Set.of());row.scanning.set(false);return;}
        Set<BlockPos> found=ConcurrentHashMap.newKeySet();
        Set<Integer> foundCarts=enhanced?ConcurrentHashMap.newKeySet():Set.of();
        AtomicInteger remaining=new AtomicInteger(chunkCount);AtomicBoolean failed=new AtomicBoolean();
        Runnable finish=()->{
            if(remaining.decrementAndGet()!=0) return;
            if (!SafeScheduler.runEntity(plugin, row.player, () -> {
                try {
                    if(closed || row.closed || failed.get() || row.version.get()!=version || !effects.active(row.player.getUniqueId(),EFFECT) || row.player.getWorld()!=world) return;
                    BlockPos current=new BlockPos((int)Math.floor(row.player.getX()),(int)Math.floor(row.player.getY()),(int)Math.floor(row.player.getZ()));
                    found.removeIf(block->!TreasureAccess.within(current,block));row.display(found,foundCarts);
                } finally {row.scanning.set(false);}
            }, () -> row.scanning.set(false))) row.scanning.set(false);
        };
        for(int i=0;i<chunkCount;i++) {
            int cx=(int)(keys[i]>>32),cz=(int)keys[i];
            Runnable work=()->{
                try {
                    if(!closed && !row.closed && row.version.get()==version && effects.effectEnabled(EFFECT) && world.isChunkLoaded(cx,cz) && Bukkit.isOwnedByCurrentRegion(world,cx,cz)) {
                        found.addAll(TreasureAccess.scan(world,cx,cz,center));
                        if(enhanced) {
                            var chunk = world.getChunkAt(cx, cz, false);
                            if (!chunk.isEntitiesLoaded()) return;
                            for(Entity entity:chunk.getEntities()) {
                                if(Bukkit.isOwnedByCurrentRegion(entity) && entity.isValid() && !entity.isDead()
                                        && TreasureAccess.cart(entity) && TreasureAccess.unopened(entity)) {
                                    BlockPos entityPos=new BlockPos((int)Math.floor(entity.getX()),(int)Math.floor(entity.getY()),(int)Math.floor(entity.getZ()));
                                    if(TreasureAccess.within(center,entityPos)) foundCarts.add(entity.getEntityId());
                                }
                            }
                        }
                    }
                } catch(RuntimeException error) {failed.set(true);if(reported.compareAndSet(false,true)) plugin.getLogger().log(java.util.logging.Level.WARNING,"Treasure scan failed; previous markers retained",error);}
                finally {finish.run();}
            };
            if(Bukkit.isOwnedByCurrentRegion(world,cx,cz)) work.run();
            else try {Bukkit.getRegionScheduler().execute(plugin,world,cx,cz,work);}catch(org.bukkit.plugin.IllegalPluginAccessException disabled){failed.set(true);finish.run();}
        }
    }
    private static byte[] encodeEnhanced(Set<BlockPos> blocks,Set<Integer> cartIds) {
        if(blocks.isEmpty() && cartIds.isEmpty()) return EMPTY;
        List<BlockPos> sortedBlocks=new ArrayList<>(blocks);
        sortedBlocks.sort(Comparator.comparingInt(BlockPos::x).thenComparingInt(BlockPos::y).thenComparingInt(BlockPos::z));
        int blockCount=Math.min(sortedBlocks.size(),MAX_ENHANCED_BLOCKS);
        List<Integer> sortedCarts=new ArrayList<>(cartIds);
        Collections.sort(sortedCarts);
        int entityCount=Math.min(sortedCarts.size(),MAX_ENHANCED_ENTITIES);
        ByteArrayOutputStream out=new ByteArrayOutputStream(5+blockCount*12+entityCount*4);
        out.write(1);
        out.write((blockCount>>>8)&0xFF);
        out.write(blockCount&0xFF);
        for(int i=0;i<blockCount;i++) {
            BlockPos pos=sortedBlocks.get(i);
            writeInt(out,pos.x());
            writeInt(out,pos.y());
            writeInt(out,pos.z());
        }
        out.write((entityCount>>>8)&0xFF);
        out.write(entityCount&0xFF);
        for(int i=0;i<entityCount;i++) {
            writeInt(out,sortedCarts.get(i));
        }
        return out.toByteArray();
    }
    private static void writeInt(ByteArrayOutputStream out,int value) {
        out.write((value>>>24)&0xFF);
        out.write((value>>>16)&0xFF);
        out.write((value>>>8)&0xFF);
        out.write(value&0xFF);
    }
    void changed(LivingEntity actor) {if(!effects.active(actor.getUniqueId(),EFFECT)) clear(actor);}
    void clear(LivingEntity actor) {Session row=sessions.get(actor.getUniqueId());if(row!=null && row.player==actor && sessions.remove(actor.getUniqueId(),row)) row.close();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void teleport(PlayerTeleportEvent event) {clear(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void world(PlayerChangedWorldEvent event) {clear(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void respawn(PlayerRespawnEvent event) {clear(event.getPlayer());}
    @Override public void close() {closed=true;org.bukkit.event.HandlerList.unregisterAll(this);for(Session row:sessions.values()) row.close();sessions.clear();}
}
