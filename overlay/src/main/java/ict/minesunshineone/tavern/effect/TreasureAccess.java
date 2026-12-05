package ict.minesunshineone.tavern.effect;

import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.ChunkPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.server.level.ServerLevelProxy;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Inspect loot-table keys only; never ask for inventories or unpack a loot table. */
final class TreasureAccess {
    private static final Class<?> RANDOM=type("net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity"),
            BRUSH=type("net.minecraft.world.level.block.entity.BrushableBlockEntity"),POT=type("net.minecraft.world.level.block.entity.DecoratedPotBlockEntity"),
            CART=type("net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer");
    private static final Method CHUNK=method(type("net.minecraft.server.level.ServerChunkCache"),"getChunkNow",int.class,int.class),
            BLOCKS=method(type("net.minecraft.world.level.chunk.LevelChunk"),"getBlockEntities"),
            POS=method(type("net.minecraft.world.level.block.entity.BlockEntity"),"getBlockPos"),
            REMOVED=method(type("net.minecraft.world.level.block.entity.BlockEntity"),"isRemoved"),
            RANDOM_LOOT=method(RANDOM,"getLootTable"),POT_LOOT=method(POT,"getLootTable"),
            CART_LOOT=method(CART,"getContainerLootTable");
    private static final Field BRUSH_LOOT=field(BRUSH,"lootTable");
    private TreasureAccess() { }
    static List<BlockPos> scan(World world,int cx,int cz,BlockPos center) {
        return scan(world,cx,cz,center,endArchaeology());
    }
    static List<BlockPos> scan(World world,int cx,int cz,BlockPos center,BiFunction<World,Long,?> archaeology) {
        Object level=BukkitAdaptor.adapt(world).minecraftWorld();
        Object chunk=call(CHUNK,ServerLevelProxy.INSTANCE.getChunkSource(level),cx,cz);if(chunk==null) return List.of();
        Set<BlockPos> result=new LinkedHashSet<>();
        for(Object entity:((Map<?,?>)call(BLOCKS,chunk)).values()) {
            if((boolean)call(REMOVED,entity)) continue;
            BlockPos pos=LocationUtils.fromBlockPos(call(POS,entity));if(!within(center,pos)) continue;
            Object loot=RANDOM.isInstance(entity)?call(RANDOM_LOOT,entity):POT.isInstance(entity)?call(POT_LOOT,entity):BRUSH.isInstance(entity)?read(BRUSH_LOOT,entity):null;
            if(loot!=null) result.add(pos);
        }
        if(archaeology!=null && archaeology.apply(world,ChunkPos.asLong(cx,cz)) instanceof List<?> extra) {
            for(Object entry:extra)if(entry instanceof BlockPos pos && pos.x()>>4==cx && pos.z()>>4==cz && within(center,pos))result.add(pos);
        }
        return List.copyOf(result);
    }
    @SuppressWarnings("unchecked")
    private static BiFunction<World,Long,?> endArchaeology() {
        var plugin=Bukkit.getPluginManager().getPlugin("KaleidoscopeEndPlugin");
        if(!(plugin instanceof Function<?,?> capability) || !plugin.isEnabled())return null;
        Object branch=((Function<String,?>)capability).apply("ictEndArchaeologyTargets");
        return branch instanceof BiFunction<?,?,?> ? (BiFunction<World,Long,?>)branch : null;
    }
    static boolean within(BlockPos player,BlockPos block) {return WorldLiquorRules.treasure(player,block);}
    static boolean cart(Entity entity) {return CART.isInstance(CraftEntityProxy.INSTANCE.getEntity(entity));}
    static boolean unopened(Entity entity) {return cart(entity) && call(CART_LOOT,CraftEntityProxy.INSTANCE.getEntity(entity))!=null;}
    private static Object read(Field field,Object target) {try{return field.get(target);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static Class<?> type(String name) {try{return Class.forName(name);}catch(ClassNotFoundException error){throw new IllegalStateException(error);}}
    private static Method method(Class<?> owner,String name,Class<?>... args) {try{return owner.getMethod(name,args);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static Field field(Class<?> owner,String name) {try{var field=owner.getDeclaredField(name);field.setAccessible(true);return field;}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static Object call(Method method,Object target,Object... args) {try{return method.invoke(target,args);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
}
