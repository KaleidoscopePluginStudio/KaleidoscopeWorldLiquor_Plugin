package ict.minesunshineone.tavern.effect;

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
    private static final int SEED_CHUNK_RADIUS = 3;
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
        final AtomicBoolean seeded=new AtomicBoolean();
        final ChannelOutboundHandlerAdapter handler;
        volatile Point point;
        volatile Box treasure;
        volatile Channel channel;
        volatile Player user;
        volatile ChannelHandlerContext context;
        volatile boolean disposed;
        volatile boolean failed;
        volatile boolean resuming;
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
        volatile Sample sample;
        volatile ScheduledTask task;
        volatile boolean disposed;
        Target(Entity entity) { this.entity=entity;id=entity.getUniqueId();networkId=entity.getEntityId();enemy=entity instanceof Mob;cart=!enemy; }
        void kick() {
            if(closed || disposed || !kicking.compareAndSet(false,true)) return;
            try { entity.getScheduler().run(plugin,run->{
                kicking.set(false); if(disposed || closed) return;
                update(this);
                if(!disposed && active(this) && task==null) {
                    task=entity.getScheduler().runAtFixedRate(plugin,tick->update(this),()->retire(this),1,1);
                    if(disposed && task!=null) task.cancel();
                }
            },()->retire(this)); }
            catch(org.bukkit.plugin.IllegalPluginAccessException disabled) { kicking.set(false);retire(this); }
        }
    }
    private final class Seen {
        final Viewer viewer;final Target target;
        final AtomicBoolean queued=new AtomicBoolean();
        volatile boolean baseKnown,layer;
        volatile boolean gold,teamSeeded;
        volatile byte base;
        Seen(Viewer viewer,Target target) { this.viewer=viewer;this.target=target; }
        byte baseline() { Sample sample=target.sample;return baseKnown?base:sample==null?0:sample.flags; }
        boolean wanted() { Sample sample=target.sample;Point origin=viewer.point;return valid(sample) && (target.enemy && origin!=null && origin.sees(sample.point) || treasure()); }
        boolean valid(Sample sample) {return !closed && !viewer.disposed && viewer.context!=null && !target.disposed && sample!=null && sample.alive;}
        boolean treasure() {Sample sample=target.sample;Box box=viewer.treasure;return valid(sample) && target.cart && sample.loot && box!=null && box.sees(sample.box);}
        void refresh() {
            if(viewer.disposed || viewer.resuming || viewer.context==null || !playing(viewer) || !queued.compareAndSet(false,true)) return;
            if(!execute(viewer,()->{
                try {
                    if(viewer.disposed || viewer.resuming || viewer.seen.get(target.networkId)!=this || viewer.context==null || !playing(viewer)) return;
                    boolean yellow=treasure(),wanted=wanted();syncGold(this,yellow,viewer.context);
                    if(wanted!=layer) {viewer.context.write(EntityFlagPackets.packet(target.networkId,EntityFlagPackets.overlay(baseline(),wanted)));layer=wanted;}
                    viewer.context.flush();
                } finally { queued.set(false); }
            })) queued.set(false);
        }
    }
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final Map<UUID,Viewer> viewers=new ConcurrentHashMap<>();
    private final Map<UUID,Target> targets=new ConcurrentHashMap<>();
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile boolean closed;
    HostileDetection(AddonPlugin plugin,TavernEffects effects) { this.plugin=plugin;this.effects=effects;plugin.getServer().getPluginManager().registerEvents(this,plugin); }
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
    private static boolean eligible(Entity entity) {return entity instanceof Mob && EntityFlagPackets.enemy(entity) || entity instanceof org.bukkit.entity.Minecart && TreasureAccess.cart(entity);}
    private void track(Viewer viewer,Entity entity) {
        if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer || !eligible(entity)) return;
        attach(viewer);
        Target target=targets.computeIfAbsent(entity.getUniqueId(),id->new Target(entity));
        if(target.disposed) {
            targets.remove(target.id,target);
            target=targets.computeIfAbsent(entity.getUniqueId(),id->new Target(entity));
            if(target.disposed) return;
        }
        Target activeTarget=target;
        Seen seen=activeTarget.viewers.compute(viewer.id,(id,old)->old!=null && old.viewer==viewer?old:new Seen(viewer,activeTarget));
        Seen previous=viewer.seen.put(activeTarget.networkId,seen);
        if(previous!=null && previous!=seen) previous.target.viewers.remove(viewer.id,previous);
        if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer || activeTarget.disposed) {untrack(seen);return;}
        activeTarget.kick();
    }
    private void seedNearby(Viewer viewer) {
        if(closed || viewer.disposed || !plugin.isEnabled()) return;
        Location at=viewer.player.getLocation();
        World world=at.getWorld();
        int centerX=at.getBlockX()>>4,centerZ=at.getBlockZ()>>4;
        for(int cx=centerX-SEED_CHUNK_RADIUS;cx<=centerX+SEED_CHUNK_RADIUS;cx++) {
            for(int cz=centerZ-SEED_CHUNK_RADIUS;cz<=centerZ+SEED_CHUNK_RADIUS;cz++) {
                if(!world.isChunkLoaded(cx,cz)) continue;
                int x=cx,z=cz;
                Runnable scan=()->{
                    if(closed || viewer.disposed || viewers.get(viewer.id)!=viewer || !world.isChunkLoaded(x,z)) return;
                    for(Entity entity:world.getChunkAt(x,z).getEntities()) {
                        if(Bukkit.isOwnedByCurrentRegion(entity) && eligible(entity) && entity.getTrackedBy().contains(viewer.player)) {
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
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void track(PlayerTrackEntityEvent event) {
        if(closed || viewers.isEmpty()) return;
        Viewer viewer=viewers.get(event.getPlayer().getUniqueId());
        if(viewer==null || viewer.disposed || viewer.player!=event.getPlayer()) return;
        Entity mob=event.getEntity();if(!eligible(mob)) return;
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
        if(!viewers.isEmpty()) deactivate(event.getPlayer());
    }
    private void update(Target target) {
        if(closed || target.disposed) {retire(target);return;}
        if(!Bukkit.isOwnedByCurrentRegion(target.entity)) return;
        if(!target.entity.isValid()) {retire(target);return;}
        var location=target.entity.getLocation();target.sample=new Sample(new Point(location.getWorld().getUID(),location.getX(),location.getY(),location.getZ()),EntityFlagPackets.flags(target.entity),!target.entity.isDead(),target.cart?box(target.entity):null,target.cart && TreasureAccess.unopened(target.entity));
        Set<org.bukkit.entity.Player> tracked=target.entity.getTrackedBy();
        for(Seen seen:target.viewers.values()) {
            if(seen.viewer.disposed || !tracked.contains(seen.viewer.player)) {untrack(seen);continue;}
            if(seen.wanted()!=seen.layer || seen.treasure()!=seen.gold) seen.refresh();
        }
        if(!active(target)) {
            if(target.task!=null) {target.task.cancel();target.task=null;}
            if(target.viewers.isEmpty()) retire(target);
        }
    }
    private static boolean active(Target target) {for(Seen seen:target.viewers.values()) if(!seen.viewer.disposed && seen.viewer.context!=null && (target.enemy && seen.viewer.point!=null || target.cart && seen.viewer.treasure!=null)) return true;return false;}
    void changed(LivingEntity entity) {
        if(!(entity instanceof org.bukkit.entity.Player player) || closed) return;
        if(effects.has(player.getUniqueId(),EFFECT) || effects.has(player.getUniqueId(),TreasureSense.EFFECT)) activate(player);else deactivate(player);
    }
    void tick(LivingEntity entity) {
        if(closed || !(entity instanceof org.bukkit.entity.Player player) || !effects.has(player.getUniqueId(),EFFECT) && !effects.has(player.getUniqueId(),TreasureSense.EFFECT)) return;
        Viewer viewer=viewers.get(player.getUniqueId());
        if(viewer==null || viewer.disposed || viewer.player!=player || (viewer.point==null && viewer.treasure==null)) activate(player);
        else {position(viewer,player);attach(viewer);}
    }
    private void activate(org.bukkit.entity.Player player) {
        Player user=BukkitAdaptor.adapt(player);
        if(user==null || user.isFakePlayer() || user.nettyChannel()==null) return;
        Viewer viewer=viewer(player);
        if(!attach(viewer)) return;
        position(viewer,player);
        if(viewer.seeded.compareAndSet(false,true)) seedNearby(viewer);
        for(Seen seen:viewer.seen.values()) seen.target.kick();
    }
    private static Point point(org.bukkit.entity.Player player) {var location=player.getLocation();return new Point(location.getWorld().getUID(),location.getX(),location.getY(),location.getZ());}
    private static Box box(Entity entity) {var bounds=entity.getBoundingBox();return new Box(entity.getWorld().getUID(),bounds.getMinX(),bounds.getMinY(),bounds.getMinZ(),bounds.getMaxX(),bounds.getMaxY(),bounds.getMaxZ());}
    private void position(Viewer viewer,org.bukkit.entity.Player player) {
        viewer.point=effects.has(viewer.id,EFFECT)?point(player):null;viewer.treasure=effects.has(viewer.id,TreasureSense.EFFECT)?box(player):null;
        if(viewer.treasure!=null) for(Seen seen:viewer.seen.values()) if(seen.target.cart && !seen.teamSeeded) {
            seen.teamSeeded=true;String entry=seen.target.id.toString();var team=player.getScoreboard().getEntryTeam(entry);String name=team==null?null:team.getName();execute(viewer,()->viewer.teams.seed(entry,name));
        }
    }
    private void deactivate(org.bukkit.entity.Player player) {
        Viewer viewer=viewers.get(player.getUniqueId());if(viewer==null || viewer.player!=player) return;
        dispose(viewer);
    }
    void departed(LivingEntity entity) {Viewer viewer=viewers.get(entity.getUniqueId());if(viewer!=null && viewer.player==entity) dispose(viewer);}
    private void untrack(Seen seen) {
        seen.viewer.seen.remove(seen.target.networkId,seen);seen.target.viewers.remove(seen.viewer.id,seen);
        if(seen.target.cart && !seen.viewer.disposed) execute(seen.viewer,()->{if(seen.viewer.context!=null && playing(seen.viewer)) {syncGold(seen,false,seen.viewer.context);seen.viewer.context.flush();}});
        // Recheck on the entity owner when a tick task is running; otherwise drop empty targets without kicking.
        if(seen.target.viewers.isEmpty()) {
            if(seen.target.task!=null) seen.target.kick();
            else targets.remove(seen.target.id,seen.target);
        }
    }
    private void retire(Target target) {
        target.disposed=true;targets.remove(target.id,target);if(target.task!=null) {target.task.cancel();target.task=null;}
        for(Seen seen:target.viewers.values()) seen.viewer.seen.remove(target.networkId,seen);target.viewers.clear();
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
    @Override public void close() {closed=true;for(Viewer viewer:viewers.values()) dispose(viewer);for(Target target:targets.values()) retire(target);}
}
