package ict.minesunshineone.worldliquor.effect.compat;

import ict.minesunshineone.tavern.effect.WaterWalkRules;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Multi-version combat, explosion, and water-walking NMS operations for World Liquor effects. */
final class WorldLiquorCombatCompat {
    // Level.explode returns Explosion on MC 1.21.1 and void on MC 1.21.2+; adapt return type to void.
    private static final MethodHandle LEVEL_EXPLODE = resolveExplode();

    private WorldLiquorCombatCompat() { }

    static void explodeTnt(LivingEntity entity, double x, double y, double z, float power) {
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(entity.getWorld());
        net.minecraft.world.entity.Entity actor = (net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(entity);
        try {
            LEVEL_EXPLODE.invokeExact(level, actor, x, y, z, power, false, Level.ExplosionInteraction.TNT);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot execute World Liquor TNT-mode explosion", error);
        }
    }

    static void playerCrit(Player player, LivingEntity target) {
        ((net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player))
                .crit((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(target));
    }

    static void sendCritParticles(World world, double x, double y, double z) {
        ServerLevel level = (ServerLevel) CraftWorldProxy.INSTANCE.getWorld(world);
        level.sendParticles(ParticleTypes.CRIT, x, y, z, 0, 0d, -0.1d, 0d, 1d);
    }

    static Object adjustWaterWalk(Object nativeActor, Object original, LivingEntity entity) {
        if (!(nativeActor instanceof net.minecraft.world.entity.LivingEntity actor) || !(original instanceof Vec3 movement)) {
            return original;
        }
        double oldY = movement.y;
        if (!Double.isFinite(oldY) || oldY > 0 || actor.isShiftKeyDown()) {
            return original;
        }
        double actorY = actor.getY();
        int baseX = actor.getBlockX();
        int baseY = actor.getBlockY();
        int baseZ = actor.getBlockZ();
        var box = actor.getBoundingBox();
        var bounds = new WaterWalkRules.Bounds(
                box.minX - .5, box.minY - .5, box.minZ - .5,
                box.maxX + .5, box.maxY + .5, box.maxZ + .5);
        Level level = actor.level();
        World world = entity.getWorld();
        int minHeight = world.getMinHeight();
        int maxHeight = world.getMaxHeight();
        net.minecraft.core.BlockPos.MutableBlockPos cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
        int lastCx = Integer.MIN_VALUE;
        int lastCz = Integer.MIN_VALUE;
        boolean lastChunkReadable = false;
        double nextY = oldY;
        for (var offset : WaterWalkRules.OFFSETS) {
            int x = baseX + offset.x();
            int y = baseY + offset.y();
            int z = baseZ + offset.z();
            if (y < minHeight || y >= maxHeight) {
                continue;
            }
            int cx = x >> 4;
            int cz = z >> 4;
            if (cx != lastCx || cz != lastCz) {
                lastCx = cx;
                lastCz = cz;
                lastChunkReadable = world.isChunkLoaded(cx, cz)
                        && Bukkit.isOwnedByCurrentRegion(world, cx, cz);
            }
            if (!lastChunkReadable) {
                continue;
            }
            var fluid = level.getFluidState(cursor.set(x, y, z));
            if (fluid.isEmpty() || !fluid.is(FluidTags.WATER)) {
                continue;
            }
            double ownHeight = fluid.getOwnHeight();
            if (WaterWalkRules.intersects(bounds, x, y, z, ownHeight)) {
                nextY = WaterWalkRules.raise(nextY, actorY, y, ownHeight);
            }
        }
        if (nextY <= oldY) {
            return original;
        }
        actor.setOnGround(true);
        actor.resetFallDistance();
        return new Vec3(movement.x, nextY, movement.z);
    }

    private static MethodHandle resolveExplode() {
        try {
            Method method = Level.class.getMethod("explode",
                    net.minecraft.world.entity.Entity.class, double.class, double.class, double.class,
                    float.class, boolean.class, Level.ExplosionInteraction.class);
            return MethodHandles.publicLookup().unreflect(method).asType(MethodType.methodType(
                    void.class, Level.class, net.minecraft.world.entity.Entity.class,
                    double.class, double.class, double.class, float.class, boolean.class,
                    Level.ExplosionInteraction.class));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot resolve Level.explode", error);
        }
    }
}
