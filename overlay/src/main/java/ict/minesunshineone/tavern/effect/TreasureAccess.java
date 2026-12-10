package ict.minesunshineone.tavern.effect;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.ChunkPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Inspect loot-table keys only; never ask for inventories or unpack a loot table. */
final class TreasureAccess {
    private static final Field BRUSH_LOOT = field(BrushableBlockEntity.class, "lootTable");
    private TreasureAccess() { }
    static List<BlockPos> scan(World world,int cx,int cz,BlockPos center) {
        return scan(world,cx,cz,center,endArchaeology());
    }
    static List<BlockPos> scan(World world,int cx,int cz,BlockPos center,BiFunction<World,Long,?> archaeology) {
        ServerLevel level = (ServerLevel) BukkitAdaptor.adapt(world).minecraftWorld();
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) {
            return List.of();
        }
        Set<BlockPos> result = new LinkedHashSet<>();
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (entity.isRemoved()) {
                continue;
            }
            BlockPos pos = LocationUtils.fromBlockPos(entity.getBlockPos());
            if (!within(center, pos)) {
                continue;
            }
            Object loot = entity instanceof RandomizableContainerBlockEntity random ? random.getLootTable()
                    : entity instanceof DecoratedPotBlockEntity pot ? pot.getLootTable()
                    : entity instanceof BrushableBlockEntity brush ? read(BRUSH_LOOT, brush) : null;
            if (loot != null) {
                result.add(pos);
            }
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
    static boolean cart(Entity entity) { return CraftEntityProxy.INSTANCE.getEntity(entity) instanceof AbstractMinecartContainer; }
    static boolean unopened(Entity entity) {
        return CraftEntityProxy.INSTANCE.getEntity(entity) instanceof AbstractMinecartContainer cart && cart.getContainerLootTable() != null;
    }
    private static Object read(Field field,Object target) {try{return field.get(target);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static Field field(Class<?> owner,String name) {try{var field=owner.getDeclaredField(name);field.setAccessible(true);return field;}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
}
