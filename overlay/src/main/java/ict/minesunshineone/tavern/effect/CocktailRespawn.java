package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.logging.Level;

/** Uses the original raw spawn and search order, not the vanilla death/anchor-consumption path. */
final class CocktailRespawn implements AutoCloseable {
    record Pos(int x,int y,int z) {
        Pos add(int dx,int dy,int dz){return new Pos(x+dx,y+dy,z+dz);}
    }
    private record ChunkPos(int x,int z) {}
    private record Destination(World world,Pos base) {}
    private record Request(Player player,World origin) {}
    private static final List<Pos> OFFSETS=offsets();
    private static final String NO_DIMENSION="message.kaleidoscope_world_liquor.respawn.no_dimension";
    private final AddonPlugin plugin;
    private final Map<UUID,Request> pending=new ConcurrentHashMap<>();
    private volatile boolean closed;

    CocktailRespawn(AddonPlugin plugin){this.plugin=plugin;}

    private static List<Pos> offsets(){
        var candidates=new ArrayList<Pos>();candidates.add(new Pos(0,0,0));
        for(int y:new int[]{0,-1,-2,-3,1,2,3})for(int r=1;r<=3;r++){
            for(int x=-r;x<=r;x++)candidates.add(new Pos(x,y,-r));
            for(int z=-r+1;z<=r;z++)candidates.add(new Pos(r,y,z));
            for(int x=r-1;x>=-r;x--)candidates.add(new Pos(x,y,r));
            for(int z=r-1;z>=-r+1;z--)candidates.add(new Pos(-r,y,z));
        }
        return List.copyOf(candidates);
    }

    static Pos select(Pos base,Predicate<Pos> isSafe){
        for(var offset:OFFSETS){var pos=base.add(offset.x,offset.y,offset.z);if(isSafe.test(pos))return pos;}
        return base; // The original returns its raw center even when no square passed the predicate.
    }

    void apply(LivingEntity actor){
        if(closed||!(actor instanceof Player player)||player.isDead()||!player.isOnline())return;
        var destination=Native.target(player);
        if(destination==null){player.sendActionBar(Component.translatable(NO_DIMENSION));return;}
        var uuid=player.getUniqueId();var request=new Request(player,player.getWorld());
        if(pending.putIfAbsent(uuid,request)!=null)return;
        var world=destination.world;var base=destination.base;
        try {
            var chunks=new LinkedHashMap<ChunkPos,List<Pos>>();
            for(var offset:OFFSETS){var p=base.add(offset.x,offset.y,offset.z);chunks.computeIfAbsent(new ChunkPos(p.x>>4,p.z>>4),ignored->new ArrayList<>()).add(p);}
            var slices=chunks.entrySet().stream().map(e->safeSlice(uuid,request,world,e.getKey(),e.getValue())).toList();
            CompletableFuture.allOf(slices.toArray(CompletableFuture[]::new)).whenComplete((done,error)->{
                if(error!=null){failed(uuid,request,error);return;}
                if(!active(uuid,request))return;
                var safe=new HashSet<Pos>();for(var slice:slices)safe.addAll(slice.join());
                var pos=select(base,safe::contains);
                schedule(uuid,request,()->teleport(uuid,request,world,pos));
            });
        }catch(RuntimeException error){failed(uuid,request,error);}
    }

    private CompletableFuture<Set<Pos>> safeSlice(UUID id,Request request,World world,ChunkPos chunk,List<Pos> positions){
        var result=new CompletableFuture<Set<Pos>>();
        Runnable sample=()->{
            try {
                if(!active(id,request)){result.cancel(false);return;}
                if(!Bukkit.isOwnedByCurrentRegion(world,chunk.x,chunk.z)||!world.isChunkLoaded(chunk.x,chunk.z))
                    throw new IllegalStateException("Spawn search chunk lost its owning region or unload raced block sampling");
                var safe=new HashSet<Pos>();for(var p:positions)if(Native.safe(world,p))safe.add(p);
                result.complete(safe);
            }catch(RuntimeException error){result.completeExceptionally(error);}
        };
        if(Bukkit.isOwnedByCurrentRegion(world,chunk.x,chunk.z)&&world.isChunkLoaded(chunk.x,chunk.z))sample.run();
        else world.getChunkAtAsync(chunk.x,chunk.z,true).whenComplete((loaded,error)->{
            if(error!=null){result.completeExceptionally(error);return;}
            if(!active(id,request)){result.cancel(false);return;}
            try {
                if(Bukkit.isOwnedByCurrentRegion(world,chunk.x,chunk.z))sample.run();
                else Bukkit.getRegionScheduler().execute(plugin,world,chunk.x,chunk.z,sample);
            }catch(RuntimeException failure){result.completeExceptionally(failure);}
        });
        return result;
    }

    private void teleport(UUID id,Request request,World world,Pos safe){
        var player=request.player;
        if(!player.isOnline()||player.isDead()||player.getWorld()!=request.origin){pending.remove(id,request);return;}
        var from=player.getLocation();var to=new Location(world,safe.x+.5,safe.y,safe.z+.5,from.getYaw(),from.getPitch());
        from.getWorld().playSound(from,Sound.ITEM_CHORUS_FRUIT_TELEPORT,SoundCategory.PLAYERS,1f,1f);
        player.teleportAsync(to,PlayerTeleportEvent.TeleportCause.PLUGIN).whenComplete((ok,error)->{
            if(error!=null){failed(id,request,error);return;}
            schedule(id,request,()->{
                if(!pending.remove(id,request)||!Boolean.TRUE.equals(ok)||!player.isOnline()||player.isDead()||player.getWorld()!=world)return;
                var actual=player.getLocation();
                world.playSound(actual,Sound.ITEM_CHORUS_FRUIT_TELEPORT,SoundCategory.PLAYERS,1f,1f);
                player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,300,0));
            });
        });
    }

    private void schedule(UUID id,Request request,Runnable action){
        if(!active(id,request))return;
        try {
            if(request.player.getScheduler().run(plugin,task->{if(active(id,request))try{action.run();}catch(RuntimeException error){failed(id,request,error);}},
                    ()->pending.remove(id,request))==null)pending.remove(id,request);
        }catch(RuntimeException error){failed(id,request,error);}
    }
    private boolean active(UUID id,Request request){return !closed&&pending.get(id)==request;}
    private void failed(UUID id,Request request,Throwable error){
        if(pending.remove(id,request)&&!closed)plugin.getLogger().log(Level.WARNING,"World Liquor could not complete a spawn teleport",error);
    }
    @Override public void close(){closed=true;pending.clear();}

    private static final class Native {
        static Destination target(Player player) {
            MinecraftServer server = MinecraftServer.getServer();
            ServerPlayer nativePlayer = (ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player);
            ServerPlayer.RespawnConfig cfg = nativePlayer.getRespawnConfig();
            LevelData.RespawnData data = cfg == null ? null : cfg.respawnData();
            ServerLevel level = data == null ? server.overworld() : server.getLevel(data.dimension());
            if (level == null) {
                return null;
            }
            BlockPos pos = (data == null ? level.getRespawnData() : data).pos();
            return new Destination(level.getWorld(), new Pos(pos.getX(), pos.getY(), pos.getZ()));
        }

        static boolean safe(World world, Pos p) {
            ServerLevel level = (ServerLevel) CraftWorldProxy.INSTANCE.getWorld(world);
            BlockPos feet = new BlockPos(p.x, p.y, p.z);
            BlockPos head = new BlockPos(p.x, p.y + 1, p.z);
            BlockPos floor = new BlockPos(p.x, p.y - 1, p.z);
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    || !level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
                return false;
            }
            BlockState below = level.getBlockState(floor);
            return below.isSolid() || below.liquid();
        }
    }
}
