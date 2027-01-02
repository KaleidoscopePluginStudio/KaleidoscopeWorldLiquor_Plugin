package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.scheduler.SafeScheduler;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import ict.minesunshineone.tavern.effect.GoldTeams;
import net.kaleidoscope.lib.hud.ClientEnhancedHandshake;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import io.netty.channel.*;
import io.papermc.paper.event.player.*;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.network.ConnectionState;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.game.ClientboundSetEntityDataPacketProxy;
import net.momirealms.craftengine.proxy.minecraft.network.syncher.SynchedEntityDataProxy;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-demand enemy/loot-cart tracking; Netty handlers and Folia tasks attach only for active effect holders. */
final class HostileDetection implements Listener,AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:hostile_detection",HANDLER="kaleidoscope_tavern_hostile";
    private static final String SELF_CHANNEL = "hostile_detection/self_v1";
    private static final int SEED_CHUNK_RADIUS = 3;
    private static final int TRACKED_CHECK_INTERVAL = 10;
    private static final double MOVE_EPSILON = 0.05;
    private static final Seen[] EMPTY_SEEN = new Seen[0];
    record Point(UUID world,double x,double y,double z) {
        boolean sees(Point target) { if(target==null || !world.equals(target.world)) return false;double dx=x-target.x,dy=y-target.y,dz=z-target.z;return dx*dx+dy*dy+dz*dz<=1024; }
    }
    record Box(UUID world,double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
        boolean sees(Box other) {return other!=null && world.equals(other.world) && minX-24<other.maxX && maxX+24>other.minX && minY-24<other.maxY && maxY+24>other.minY && minZ-24<other.maxZ && maxZ+24>other.minZ;}
    }
    private record Sample(Point point,byte flags,boolean alive,Box box,boolean loot) { }
    private final class Viewer {
        final org.bukkit.entity.Player player;
        final UUID id;
        final Map<Integer,Seen> seen=new ConcurrentHashMap<>();
        final GoldTeams teams=new GoldTeams();
        final AtomicBoolean hooking=new AtomicBoolean();
        final ChannelOutboundHandlerAdapter handler;
        volatile Point point;
        volatile Box treasure;
        volatile Channel channel;
        volatile Player user;
        volatile ChannelHandlerContext context;
        volatile boolean disposed;
        volatile boolean failed;
        volatile boolean resuming;
        volatile boolean hasUnseededCart;
        Viewer(org.bukkit.entity.Player player) {
            this.player=player;id=player.getUniqueId();
            handler=new ChannelOutboundHandlerAdapter() {
                @Override public void handlerAdded(ChannelHandlerContext ctx) { context=ctx;if(point!=null || treasure!=null) for(Seen value:seen.values()) value.target.kick(); }
                @Override public void handlerRemoved(ChannelHandlerContext ctx) { context=null;hooking.set(false);restore(Viewer.this,ctx,seen.values()); }
                @Override public void write(ChannelHandlerContext ctx,Object message,ChannelPromise promise) throws Exception {
                    Object result=message;
                    try {
                        if(!playing(Viewer.this)) resuming=true;
                        else if(resuming && (GoldTeams.packet(message) || ClientboundSetEntityDataPacketProxy.CLASS.isInstance(message))) {
                            teams.resume(ctx::write);for(Seen value:seen.values()) {value.layer=false;value.gold=false;value.teamSeeded=false;}resuming=false;
                        }
                        if(!failed) result=decorate(Viewer.this,message,ctx);
                    }
                    catch(RuntimeException|LinkageError error) { failed=true;point=null;treasure=null;if(reported.compareAndSet(false,true)) plugin.getLogger().log(java.util.logging.Level.WARNING,"Personal glow failed; original entity packets are preserved",error); }
                    super.write(ctx,result,promise);
                }
            };
        }
    }
    private final class Target {
        final Entity entity;
        final UUID id;
        final int networkId;
        final boolean enemy,cart;
        final Map<UUID,Seen> viewers=new ConcurrentHashMap<>();
        final AtomicBoolean kicking=new AtomicBoolean();
        volatile Seen[] viewerSnapshot=EMPTY_SEEN;
        volatile Sample sample;
        volatile ScheduledTask task;
        volatile boolean disposed;
        int trackCheck;
        Target(Entity entity) { this.entity=entity;id=entity.getUniqueId();networkId=entity.getEntityId();enemy=entity instanceof Mob;cart=!enemy; }
        Seen getOrAddViewer(Viewer viewer) {
            synchronized(this.viewers) {
                Seen existing=this.viewers.get(viewer.id);
                if(existing!=null && existing.viewer==viewer) return existing;
                Seen created=new Seen(viewer,this);
                this.viewers.put(viewer.id,created);
                this.viewerSnapshot=this.viewers.values().toArray(EMPTY_SEEN);
                return created;
            }
        }
        void removeViewer(UUID viewerId,Seen expected) {
            synchronized(this.viewers) {
                if(this.viewers.remove(viewerId,expected)) {
                    this.viewerSnapshot=this.viewers.isEmpty()?EMPTY_SEEN:this.viewers.values().toArray(EMPTY_SEEN);
                }
            }
        }
        Seen[] drainViewers() {
            synchronized(this.viewers) {
                Seen[] previous=this.viewerSnapshot;
                this.viewers.clear();
                this.viewerSnapshot=EMPTY_SEEN;
                return previous;
            }
        }
        void kick() {
            if(closed || disposed || !kicking.compareAndSet(false,true)) return;
            if (!SafeScheduler.runEntity(plugin, entity, () -> {
                kicking.set(false); if(disposed || closed) return;
                update(this);
                if(!disposed && active(this) && task==null) {
                    ScheduledTask next = SafeScheduler.runEntityAtFixedRate(plugin, entity, tick -> update(this), () -> retire(this), 4, 4);
                    task = next;
                    if (next == null) retire(this);
                    else if (disposed) next.cancel();
                }
            }, () -> retire(this))) { kicking.set(false); retire(this); }
        }
    }
    private final class Seen {
        final Viewer viewer;final Target target;
        final AtomicBoolean queued=new AtomicBoolean();
        final Runnable refreshTask=this::runRefresh;
        volatile boolean baseKnown,layer;
        volatile boolean gold,teamSeeded;
        volatile byte base;
        Seen(Viewer viewer,Target target) { this.viewer=viewer;this.target=target; }
        boolean interested() { return target.cart ? viewer.treasure != null : viewer.point != null; }
        byte baseline() { Sample sample=target.sample;return baseKnown?base:sample==null?0:sample.flags; }
        boolean wanted() { Sample sample=target.sample;Point origin=viewer.point;return valid(sample) && (target.enemy && origin!=null && effects.effectEnabled(EFFECT) && origin.sees(sample.point) || target.cart && treasure()); }
        boolean valid(Sample sample) {return !closed && !viewer.disposed && viewer.context!=null && !target.disposed && sample!=null && sample.alive;}
        boolean treasure() {Sample sample=target.sample;Box box=viewer.treasure;return valid(sample) && target.cart && sample.loot && box!=null && effects.effectEnabled(TreasureSense.EFFECT) && box.sees(sample.box);}
        private void runRefresh() {
            try {
                if(viewer.disposed || viewer.resuming || viewer.seen.get(target.networkId)!=this || viewer.context==null || !playing(viewer)) return;
                boolean yellow=target.cart && treasure();
                boolean wanted=wanted();
                boolean wrote=false;
                if(target.cart && yellow!=gold) {syncGold(this,yellow,viewer.context);wrote=true;}
                if(wanted!=layer) {viewer.context.write(EntityFlagPackets.packet(target.networkId,EntityFlagPackets.overlay(baseline(),wanted)));layer=wanted;wrote=true;}
                if(wrote) viewer.context.flush();
                // One layer may end while the other keeps this viewer and its Netty handler alive.
                // Restore the original flags/team before dropping this target from the shared viewer.
                if (!interested() && !viewer.disposed && !layer && !gold) untrack(this);
            } finally { queued.set(false); }
        }
        void refresh() {
            if(viewer.disposed || viewer.resuming || viewer.context==null || !playing(viewer) || !queued.compareAndSet(false,true)) return;
            if(!execute(viewer,refreshTask)) queued.set(false);
        }
    }
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final Map<UUID,Viewer> viewers=new ConcurrentHashMap<>();
    private final Map<UUID,Target> targets=new ConcurrentHashMap<>();
    private final Set<UUID> enhancedSynced=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile boolean closed;
    HostileDetection(AddonPlugin plugin,WorldLiquorEffectManager effects) { this.plugin=plugin;this.effects=effects;plugin.getServer().getPluginManager().registerEvents(this,plugin); }
    void start() {
        // On-demand activation: attach Netty handlers and track entities only when a player activates the effect.
    }
    private Viewer viewer(org.bukkit.entity.Player player) {
        UUID id=player.getUniqueId();
        for(;;) {
            Viewer old=viewers.get(id);if(old!=null && old.player==player && !old.disposed) {if(closed) dispose(old);return old;}
            Viewer next=new Viewer(player);
            if(old==null?viewers.putIfAbsent(id,next)==null:viewers.replace(id,old,next)) { if(old!=null && !old.disposed) dispose(old);if(closed) dispose(next);return next; }
        }
    }
    private boolean attach(Viewer viewer) {
        if(closed || viewer.disposed || viewer.failed) return false;
        if(viewer.channel!=null && viewer.hooking.get()) return true;
        Player user=BukkitAdaptor.adapt(viewer.player); if(user==null || user.isFakePlayer() || user.nettyChannel()==null) return false;
        viewer.user=user;viewer.channel=user.nettyChannel();
        if(viewer.hooking.compareAndSet(false,true) && !execute(viewer,()->{
            if(closed || viewer.disposed) {viewer.hooking.set(false);return;}
            ChannelPipeline pipeline=viewer.channel.pipeline();
            if(pipeline.get(HANDLER)==viewer.handler) return;
            if(pipeline.get(HANDLER)!=null || pipeline.context("encoder")==null) {
                viewer.hooking.set(false);if(reported.compareAndSet(false,true)) plugin.getLogger().warning("Hostile detection could not locate the play encoder; personal glow is inactive for this connection");return;
            }
            pipeline.addAfter("encoder",HANDLER,viewer.handler);
        })) viewer.hooking.set(false);
        return true;
    }
    private boolean eligible(Viewer viewer, Entity entity) {
        return viewer.point != null && entity instanceof Mob && effects.effectEnabled(EFFECT) && EntityFlagPackets.enemy(entity)
                || viewer.treasure != null && entity instanceof org.bukkit.entity.Minecart
                && effects.effectEnabled(TreasureSense.EFFECT) && TreasureAccess.cart(entity);
    }
    private void track(Viewer viewer,Entity entity) {
        if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer) return;
        Target target=targets.computeIfAbsent(entity.getUniqueId(),id->new Target(entity));
        if(target.disposed) {
            targets.remove(target.id,target);
            target=targets.computeIfAbsent(entity.getUniqueId(),id->new Target(entity));
            if(target.disposed) return;
        }
        Target activeTarget=target;
        Seen seen=activeTarget.getOrAddViewer(viewer);
        Seen previous=viewer.seen.put(activeTarget.networkId,seen);
        if(previous!=null && previous!=seen) previous.target.removeViewer(viewer.id,previous);
        if(activeTarget.cart && !seen.teamSeeded) viewer.hasUnseededCart=true;
        if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer || activeTarget.disposed) {untrack(seen);return;}
        activeTarget.kick();
    }
    private void seedNearby(Viewer viewer) {
        if(closed || viewer.disposed || !plugin.isEnabled()) return;
        World world=viewer.player.getWorld();
        int centerX=((int)Math.floor(viewer.player.getX()))>>4,centerZ=((int)Math.floor(viewer.player.getZ()))>>4;
        for(int cx=centerX-SEED_CHUNK_RADIUS;cx<=centerX+SEED_CHUNK_RADIUS;cx++) {
            for(int cz=centerZ-SEED_CHUNK_RADIUS;cz<=centerZ+SEED_CHUNK_RADIUS;cz++) {
                if(!world.isChunkLoaded(cx,cz)) continue;
                int x=cx,z=cz;
                Runnable scan=()->{
                    if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer || !world.isChunkLoaded(x,z)) return;
                    var chunk = world.getChunkAt(x, z, false);
                    if (!chunk.isEntitiesLoaded()) return;
                    for(Entity entity:chunk.getEntities()) {
                        if(Bukkit.isOwnedByCurrentRegion(entity) && eligible(viewer, entity)
                                && withinSeedRange(viewer, entity) && entity.getTrackedBy().contains(viewer.player)) {
                            track(viewer,entity);
                        }
                    }
                };
                if(Bukkit.isOwnedByCurrentRegion(world,x,z)) scan.run();
                else {
                    try { Bukkit.getRegionScheduler().execute(plugin,world,x,z,scan); }
                    catch(org.bukkit.plugin.IllegalPluginAccessException ignored) { }
                }
            }
        }
    }
    private static boolean withinSeedRange(Viewer viewer, Entity entity) {
        Point origin = viewer.point;
        if (entity instanceof Mob && origin != null) {
            double dx = entity.getX() - origin.x, dy = entity.getY() - origin.y, dz = entity.getZ() - origin.z;
            if (dx * dx + dy * dy + dz * dz <= 2304.0) return true; // 48-block margin for moving mobs
        }
        Box box = viewer.treasure;
        if (box != null && !(entity instanceof Mob)) {
            double x = entity.getX(), y = entity.getY(), z = entity.getZ();
            return x >= box.minX - 40.0 && x <= box.maxX + 40.0
                    && y >= box.minY - 40.0 && y <= box.maxY + 40.0
                    && z >= box.minZ - 40.0 && z <= box.maxZ + 40.0;
        }
        return false;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void track(PlayerTrackEntityEvent event) {
        if(closed || viewers.isEmpty()) return;
        Viewer viewer=viewers.get(event.getPlayer().getUniqueId());
        if(viewer==null || viewer.disposed || viewer.player!=event.getPlayer()) return;
        Entity mob = event.getEntity();
        if (!Bukkit.isOwnedByCurrentRegion(mob)) {
            SafeScheduler.runEntity(plugin, mob, () -> {
                if (!closed && !viewer.disposed && mob.isValid() && eligible(viewer, mob)
                        && mob.getTrackedBy().contains(viewer.player)) track(viewer, mob);
            });
            return;
        }
        if (!eligible(viewer, mob)) return;
        Seen previous=viewer.seen.get(mob.getEntityId());if(previous!=null) untrack(previous);
        track(viewer,mob);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void untrack(PlayerUntrackEntityEvent event) {
        if(viewers.isEmpty()) return;
        Viewer viewer=viewers.get(event.getPlayer().getUniqueId());if(viewer==null || viewer.player!=event.getPlayer()) return;
        Seen seen=viewer.seen.get(event.getEntity().getEntityId());if(seen!=null && seen.target.id.equals(event.getEntity().getUniqueId())) untrack(seen);
    }
    @EventHandler(priority=EventPriority.MONITOR) public void removed(EntityRemoveFromWorldEvent event) {
        if(targets.isEmpty()) return;
        Target target=targets.get(event.getEntity().getUniqueId());if(target!=null && target.entity==event.getEntity()) retire(target);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void teleport(PlayerTeleportEvent event) {
        if(viewers.isEmpty()) return;
        Location from=event.getFrom(), to=event.getTo();
        if(to==null || from.getWorld()!=to.getWorld() || from.distanceSquared(to)>256) deactivate(event.getPlayer());
    }
    private void update(Target target) {
        if(closed || target.disposed) {retire(target);return;}
        if(!Bukkit.isOwnedByCurrentRegion(target.entity)) return;
        if(!target.entity.isValid()) {retire(target);return;}
        UUID worldId=target.entity.getWorld().getUID();
        double x=target.entity.getX(),y=target.entity.getY(),z=target.entity.getZ();
        byte flags=EntityFlagPackets.flags(target.entity);
        boolean alive=!target.entity.isDead();
        boolean loot=target.cart && effects.effectEnabled(TreasureSense.EFFECT) && TreasureAccess.unopened(target.entity);
        Sample prev=target.sample;
        if(prev==null || prev.flags!=flags || prev.alive!=alive || prev.loot!=loot || !worldId.equals(prev.point.world)
                || Math.abs(x-prev.point.x)>MOVE_EPSILON || Math.abs(y-prev.point.y)>MOVE_EPSILON || Math.abs(z-prev.point.z)>MOVE_EPSILON) {
            target.sample=new Sample(new Point(worldId,x,y,z),flags,alive,target.cart?box(target.entity,worldId):null,loot);
        }
        boolean checkTracked=++target.trackCheck>=TRACKED_CHECK_INTERVAL;
        if(checkTracked) target.trackCheck=0;
        Set<org.bukkit.entity.Player> tracked=checkTracked?target.entity.getTrackedBy():null;
        Seen[] list=target.viewerSnapshot;
        boolean anyActive=false;
        for(int i=0;i<list.length;i++) {
            Seen seen=list[i];
            if(seen.viewer.disposed || (tracked!=null && !tracked.contains(seen.viewer.player))) {untrack(seen);continue;}
            if(seen.viewer.context!=null && seen.interested()) anyActive=true;
            boolean wanted=seen.wanted();
            boolean yellow=target.cart && seen.treasure();
            if(wanted!=seen.layer || yellow!=seen.gold) seen.refresh();
        }
        if(!anyActive) {
            ScheduledTask previous = target.task;
            target.task = null;
            if (previous != null) previous.cancel();
            if(target.viewerSnapshot.length==0) retire(target);
        }
    }
    private static boolean active(Target target) {
        Seen[] list=target.viewerSnapshot;
        for(int i=0;i<list.length;i++) {
            Seen seen=list[i];
            if(!seen.viewer.disposed && seen.viewer.context!=null && seen.interested()) return true;
        }
        return false;
    }
    void onEnhanced(org.bukkit.entity.Player player) {
        if (closed || player == null) return;
        deactivate(player);
        syncEnhanced(player);
    }
    private void syncEnhanced(org.bukkit.entity.Player player) {
        if (closed || player == null || !player.isOnline()) return;
        UUID id = player.getUniqueId();
        if (!ClientEnhancedHandshake.instance().isEnhanced(player)) {
            enhancedSynced.remove(id);
            return;
        }
        boolean active = effects.active(id, EFFECT);
        if (active) {
            if (enhancedSynced.add(id)) {
                ClientEnhancedHandshake.instance().sendPayload(
                        player, SELF_CHANNEL, TrackedLivingEffect.encode(player.getEntityId(), id, true));
            }
        } else if (enhancedSynced.remove(id)) {
            ClientEnhancedHandshake.instance().sendPayload(
                    player, SELF_CHANNEL, TrackedLivingEffect.encode(player.getEntityId(), id, false));
        }
    }
    void changed(LivingEntity entity) {
        if(!(entity instanceof org.bukkit.entity.Player player) || closed) return;
        if(ClientEnhancedHandshake.instance().isEnhanced(player)) {
            deactivate(player);
            syncEnhanced(player);
            return;
        }
        if(effects.active(player.getUniqueId(),EFFECT) || effects.active(player.getUniqueId(),TreasureSense.EFFECT)) activate(player);else deactivate(player);
    }
    void tick(LivingEntity entity) {
        if(closed || !(entity instanceof org.bukkit.entity.Player player) || ClientEnhancedHandshake.instance().isEnhanced(player)) return;
        UUID id = player.getUniqueId();
        boolean hasHostile = effects.active(id, EFFECT);
        boolean hasTreasure = effects.active(id, TreasureSense.EFFECT);
        if(!hasHostile && !hasTreasure) return;
        Viewer viewer=viewers.get(id);
        if(viewer==null || viewer.disposed || viewer.player!=player || (viewer.point==null && viewer.treasure==null)) activate(player);
        else {
            position(viewer, player, hasHostile, hasTreasure);
            if(viewer.context == null && !viewer.hooking.get()) attach(viewer);
        }
    }
    private void activate(org.bukkit.entity.Player player) {
        Player user=BukkitAdaptor.adapt(player);
        if(user==null || user.isFakePlayer() || user.nettyChannel()==null) return;
        Viewer viewer=viewer(player);
        if(!attach(viewer)) return;
        boolean hadEnemies = viewer.point != null, hadTreasure = viewer.treasure != null;
        UUID id = viewer.id;
        position(viewer, player, effects.active(id, EFFECT), effects.active(id, TreasureSense.EFFECT));
        if ((!hadEnemies && viewer.point != null) || (!hadTreasure && viewer.treasure != null)) seedNearby(viewer);
        for (Seen seen : viewer.seen.values()) {
            if (seen.interested()) seen.target.kick();
            else seen.refresh();
        }
    }
    private static Point point(org.bukkit.entity.Player player,UUID worldId,Point previous) {
        double x=player.getX(),y=player.getY(),z=player.getZ();
        if(previous!=null && worldId.equals(previous.world)
                && Math.abs(x-previous.x)<=MOVE_EPSILON && Math.abs(y-previous.y)<=MOVE_EPSILON && Math.abs(z-previous.z)<=MOVE_EPSILON) {
            return previous;
        }
        return new Point(worldId,x,y,z);
    }
    private static Box box(Entity entity,UUID worldId) {var bounds=entity.getBoundingBox();return new Box(worldId,bounds.getMinX(),bounds.getMinY(),bounds.getMinZ(),bounds.getMaxX(),bounds.getMaxY(),bounds.getMaxZ());}
    private static Box playerBox(org.bukkit.entity.Player player,UUID worldId,Box previous) {
        var bounds=player.getBoundingBox();
        double minX=bounds.getMinX(),minY=bounds.getMinY(),minZ=bounds.getMinZ(),maxX=bounds.getMaxX(),maxY=bounds.getMaxY(),maxZ=bounds.getMaxZ();
        if(previous!=null && worldId.equals(previous.world)
                && Math.abs(minX-previous.minX)<=MOVE_EPSILON && Math.abs(minY-previous.minY)<=MOVE_EPSILON && Math.abs(minZ-previous.minZ)<=MOVE_EPSILON
                && Math.abs(maxX-previous.maxX)<=MOVE_EPSILON && Math.abs(maxY-previous.maxY)<=MOVE_EPSILON && Math.abs(maxZ-previous.maxZ)<=MOVE_EPSILON) {
            return previous;
        }
        return new Box(worldId,minX,minY,minZ,maxX,maxY,maxZ);
    }
    private void position(Viewer viewer,org.bukkit.entity.Player player,boolean hasHostile,boolean hasTreasure) {
        UUID worldId=player.getWorld().getUID();
        viewer.point=hasHostile?point(player,worldId,viewer.point):null;
        viewer.treasure=hasTreasure?playerBox(player,worldId,viewer.treasure):null;
        if(viewer.treasure!=null && viewer.hasUnseededCart) {
            viewer.hasUnseededCart=false;
            for(Seen seen:viewer.seen.values()) if(seen.target.cart && !seen.teamSeeded) {
                seen.teamSeeded=true;String entry=seen.target.id.toString();var team=player.getScoreboard().getEntryTeam(entry);String name=team==null?null:team.getName();execute(viewer,()->viewer.teams.seed(entry,name));
            }
        }
    }
    private void deactivate(org.bukkit.entity.Player player) {
        Viewer viewer=viewers.get(player.getUniqueId());if(viewer==null || viewer.player!=player) return;
        dispose(viewer);
    }
    void departed(LivingEntity entity) {enhancedSynced.remove(entity.getUniqueId());Viewer viewer=viewers.get(entity.getUniqueId());if(viewer!=null && viewer.player==entity) dispose(viewer);}
    private void untrack(Seen seen) {
        seen.viewer.seen.remove(seen.target.networkId,seen);seen.target.removeViewer(seen.viewer.id,seen);
        if(seen.target.cart && !seen.viewer.disposed) execute(seen.viewer,()->{if(seen.viewer.context!=null && playing(seen.viewer)) {syncGold(seen,false,seen.viewer.context);seen.viewer.context.flush();}});
        // Recheck on the entity owner when a tick task is running; otherwise drop empty targets without kicking.
        if(seen.target.viewerSnapshot.length==0) {
            if(seen.target.task!=null) seen.target.kick();
            else targets.remove(seen.target.id,seen.target);
        }
    }
    private void retire(Target target) {
        target.disposed=true;targets.remove(target.id,target);
        ScheduledTask previous = target.task;
        target.task = null;
        if (previous != null) previous.cancel();
        Seen[] list=target.drainViewers();
        for(int i=0;i<list.length;i++) { Seen seen=list[i]; seen.viewer.seen.remove(target.networkId,seen); }
    }
    private Object decorate(Viewer viewer,Object packet,ChannelHandlerContext ctx) {
        packet=viewer.teams.filter(packet);
        if(viewer.disposed || !ClientboundSetEntityDataPacketProxy.CLASS.isInstance(packet)) return packet;
        Seen seen=viewer.seen.get(ClientboundSetEntityDataPacketProxy.INSTANCE.getId(packet));if(seen==null) return packet;
        List<Object> values=ClientboundSetEntityDataPacketProxy.INSTANCE.getPackedItems(packet);
        for(int i=0;i<values.size();i++) {
            Object value=values.get(i); if(SynchedEntityDataProxy.DataValueProxy.INSTANCE.getId(value)!=EntityFlagPackets.FLAGS_ID) continue;
            Object raw=SynchedEntityDataProxy.DataValueProxy.INSTANCE.getValue(value);if(!(raw instanceof Byte flags)) return packet;
            syncGold(seen,seen.treasure(),ctx);boolean wanted=seen.wanted();byte result=EntityFlagPackets.overlay(flags,wanted);
            Object replaced=result==flags?packet:EntityFlagPackets.replace(packet,i,value,result);
            seen.base=flags;seen.baseKnown=true;seen.layer=wanted;return replaced;
        }
        return packet;
    }
    private static boolean execute(Viewer viewer,Runnable task) {
        Channel channel=viewer.channel;if(channel==null || !channel.isActive()) return false;
        try {channel.eventLoop().execute(task);return true;}catch(RejectedExecutionException stopped) {return false;}
    }
    private void dispose(Viewer viewer) {
        viewer.disposed=true;viewer.point=null;viewer.treasure=null;viewers.remove(viewer.id,viewer);
        var saved=new ArrayList<>(viewer.seen.values());for(Seen seen:saved) untrack(seen);
        execute(viewer,()->{
            ChannelHandlerContext ctx=viewer.context;
            restore(viewer,ctx,saved);
            if(ctx!=null && viewer.channel.pipeline().get(HANDLER)==viewer.handler) viewer.channel.pipeline().remove(viewer.handler);
        });
    }
    private static boolean playing(Viewer viewer) {return viewer.user!=null && viewer.user.encoderState()==ConnectionState.PLAY;}
    private static void syncGold(Seen seen,boolean value,ChannelHandlerContext ctx) {if(seen.target.cart && value!=seen.gold) {seen.viewer.teams.apply(seen.target.id.toString(),value,ctx::write);seen.gold=value;}}
    private static void restore(Viewer viewer,ChannelHandlerContext ctx,Collection<Seen> seen) {
        if(ctx==null) return;
        boolean wrote=false;
        if(playing(viewer)) wrote=viewer.teams.clear(ctx::write);
        for(Seen value:seen) {value.gold=false;if(value.layer) {if(playing(viewer)) {ctx.write(EntityFlagPackets.packet(value.target.networkId,value.baseline()));wrote=true;}value.layer=false;}}
        if(wrote) ctx.flush();
    }
    @Override public void close() {
        closed=true;org.bukkit.event.HandlerList.unregisterAll(this);
        if(!enhancedSynced.isEmpty()) {
            byte[] reset=new byte[0];
            for(UUID id:enhancedSynced) {
                org.bukkit.entity.Player player=Bukkit.getPlayer(id);
                if(player!=null) ClientEnhancedHandshake.instance().sendIfEnhanced(player,SELF_CHANNEL,reset);
            }
            enhancedSynced.clear();
        }
        for(Viewer viewer:viewers.values()) dispose(viewer);for(Target target:targets.values()) retire(target);
    }
}
