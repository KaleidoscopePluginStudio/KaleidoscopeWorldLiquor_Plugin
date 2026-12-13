package ict.minesunshineone.worldliquor.loot.compat;

import ict.minesunshineone.worldliquor.loot.WorldLiquorLootBridge;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.LivingEntityProxy;
import org.bukkit.entity.LivingEntity;

/**
 * Multi-version (1.21.1-26.3) NMS bridge for World Liquor LuckLoot.
 * Reads LootContextParams fields reflectively once so bytecode carries zero static
 * ContextKey (1.21.2+) vs LootContextParam (1.21.1) field-descriptor coupling.
 */
public final class WorldLiquorLootCompat implements WorldLiquorLootBridge {
    private static final Object THIS_ENTITY = param("THIS_ENTITY");
    private static final Object[] PRIORITY = {
            param("LAST_DAMAGE_PLAYER"),
            param("ATTACKING_ENTITY"),
            param("DIRECT_ATTACKING_ENTITY"),
            THIS_ENTITY
    };
    private static final Field VISITED = declaredField(LootContext.class, "visitedElements");
    private static final MethodHandle GET_OPTIONAL = resolveOptionalParamGetter();

    public WorldLiquorLootCompat() { }

    @Override
    public Object lootContextRandom(Object nmsContext) {
        return ((LootContext) nmsContext).getRandom();
    }

    @Override
    public float nextRandomFloat(Object nmsRandom) {
        return ((RandomSource) nmsRandom).nextFloat();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Set<Object> visitedElements(Object nmsContext) {
        try {
            return (Set<Object>) VISITED.get(nmsContext);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public void rollVanillaRaw(Object nmsTable, Object nmsContext, Consumer<Object> consumer) {
        LootContext ctx = (LootContext) nmsContext;
        ServerLevel level = ctx.getLevel();
        Consumer<ItemStack> sink = consumer::accept;
        ((LootTable) nmsTable).getRandomItemsRaw(ctx, LootTable.createStackSplitter(level, sink));
    }

    @Override
    public LivingEntity findVanillaHolder(Object nmsContext, ToIntFunction<LivingEntity> amplifierLookup) {
        for (Object parameter : PRIORITY) {
            Object candidate = optionalParam(nmsContext, parameter);
            if (parameter == THIS_ENTITY && candidate instanceof FishingHook hook) {
                candidate = hook.getPlayerOwner();
            }
            if (candidate instanceof net.minecraft.world.entity.LivingEntity) {
                LivingEntity entity = (LivingEntity) EntityProxy.INSTANCE.getBukkitEntity(candidate);
                if (amplifierLookup.applyAsInt(entity) >= 0) {
                    return entity;
                }
            }
        }
        return null;
    }

    @Override
    public Object unwrapFishingOwner(Object nativeEntity) {
        return nativeEntity instanceof FishingHook hook ? hook.getPlayerOwner() : nativeEntity;
    }

    @Override
    public Object lastHurtByPlayer(Object nativeEntity) {
        if (!(nativeEntity instanceof net.minecraft.world.entity.LivingEntity)) {
            return null;
        }
        return VersionHelper.isOrAbove1_21_5
                ? LivingEntityProxy.INSTANCE.getLastHurtByPlayer(nativeEntity)
                : LivingEntityProxy.INSTANCE.getLastHurtByPlayerField(nativeEntity);
    }

    @Override
    public boolean isLivingEntity(Object nativeEntity) {
        return nativeEntity instanceof net.minecraft.world.entity.LivingEntity;
    }

    private static Object optionalParam(Object context, Object parameter) {
        try {
            return GET_OPTIONAL.invokeExact(context, parameter);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot read LootContext parameter", error);
        }
    }

    private static Object param(String name) {
        try {
            return LootContextParams.class.getField(name).get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Missing LootContextParams." + name, error);
        }
    }

    private static MethodHandle resolveOptionalParamGetter() {
        Class<?> paramClass = THIS_ENTITY.getClass();
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        for (String name : new String[]{"getOptional", "getOptionalParameter", "getParamOrNull"}) {
            try {
                Method method = LootContext.class.getMethod(name, paramClass);
                return lookup.unreflect(method).asType(MethodType.methodType(Object.class, Object.class, Object.class));
            } catch (NoSuchMethodException missing) {
                // Try next MC version name
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        throw new IllegalStateException("Cannot resolve LootContext optional parameter getter for " + paramClass.getName());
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
}
