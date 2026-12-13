package ict.minesunshineone.worldliquor.effect.compat;

import ict.minesunshineone.worldliquor.effect.WorldLiquorRules;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.kaleidoscope.lib.compat.EntityClassResolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/** Multi-version hostile detection and unopened loot-container sensing NMS adapter. */
final class WorldLiquorSensingCompat {
    private static final Field SHARED_FLAGS_FIELD = declaredField(net.minecraft.world.entity.Entity.class, "DATA_SHARED_FLAGS_ID");
    private static final MethodHandle BRUSH_LOOT_GETTER = brushLootGetter();
    private static final Class<?> MINECART_CONTAINER = EntityClassResolver.resolve(
            "net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer",
            "net.minecraft.world.entity.vehicle.AbstractMinecartContainer");
    private static final MethodHandle MINECART_LOOT = firstPublicMethod(MINECART_CONTAINER, "getContainerLootTable", "getLootTable")
            .asType(MethodType.methodType(Object.class, Object.class));

    private WorldLiquorSensingCompat() { }

    static boolean isEnemy(Entity entity) {
        return CraftEntityProxy.INSTANCE.getEntity(entity) instanceof Enemy;
    }

    static Object sharedFlagsAccessor() {
        try {
            return SHARED_FLAGS_FIELD.get(null);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Missing native entity flags", error);
        }
    }

    static List<BlockPos> scanChunkLootBlocks(World world, int cx, int cz, BlockPos center) {
        ServerLevel level = (ServerLevel) BukkitAdaptor.adapt(world).minecraftWorld();
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null || chunk.getBlockEntities().isEmpty()) {
            return List.of();
        }
        List<BlockPos> result = null;
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (entity.isRemoved()) {
                continue;
            }
            Object loot;
            if (entity instanceof RandomizableContainerBlockEntity random) {
                loot = random.getLootTable();
            } else if (entity instanceof DecoratedPotBlockEntity pot) {
                loot = pot.getLootTable();
            } else if (entity instanceof BrushableBlockEntity brush) {
                loot = readBrushLoot(brush);
            } else {
                continue;
            }
            if (loot == null) {
                continue;
            }
            BlockPos pos = LocationUtils.fromBlockPos(entity.getBlockPos());
            if (WorldLiquorRules.treasure(center, pos)) {
                if (result == null) {
                    result = new ArrayList<>();
                }
                result.add(pos);
            }
        }
        return result == null ? List.of() : result;
    }

    static boolean isMinecartContainer(Entity entity) {
        return MINECART_CONTAINER.isInstance(CraftEntityProxy.INSTANCE.getEntity(entity));
    }

    static boolean isUnopenedMinecartContainer(Entity entity) {
        Object handle = CraftEntityProxy.INSTANCE.getEntity(entity);
        if (!MINECART_CONTAINER.isInstance(handle)) {
            return false;
        }
        try {
            return MINECART_LOOT.invokeExact(handle) != null;
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect minecart loot table", error);
        }
    }

    private static Field declaredField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static MethodHandle brushLootGetter() {
        try {
            Field field = BrushableBlockEntity.class.getDeclaredField("lootTable");
            field.setAccessible(true);
            return MethodHandles.lookup().unreflectGetter(field)
                    .asType(MethodType.methodType(Object.class, BrushableBlockEntity.class));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Object readBrushLoot(BrushableBlockEntity brush) {
        try {
            return BRUSH_LOOT_GETTER.invokeExact(brush);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect brushable loot table", error);
        }
    }

    private static MethodHandle firstPublicMethod(Class<?> owner, String... names) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        for (String name : names) {
            try {
                return lookup.unreflect(owner.getMethod(name));
            } catch (NoSuchMethodException missing) {
                // Try fallback MC version method name
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        throw new IllegalStateException("None of " + String.join("/", names) + " found on " + owner.getName());
    }
}
