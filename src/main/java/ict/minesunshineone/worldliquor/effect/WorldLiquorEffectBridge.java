package ict.minesunshineone.worldliquor.effect;

import java.util.List;
import java.util.function.BiFunction;
import net.kaleidoscope.lib.compat.CompatLoader;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Main-side bridge isolating World Liquor NMS / ByteBuddy calls into compat sourceSet. */
public interface WorldLiquorEffectBridge {
    WorldLiquorEffectBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.worldliquor.effect.compat.WorldLiquorEffectCompat", WorldLiquorEffectBridge.class);

    void explodeTnt(LivingEntity entity, double x, double y, double z, float power);

    void playerCrit(Player player, LivingEntity target);

    void sendCritParticles(World world, double x, double y, double z);

    Object adjustWaterWalk(Object nativeActor, Object original, LivingEntity entity);

    Object reverseGravityEye(Object original, double offset);

    void addReverseGravityVerticalBoost(Object actor, double deltaY);

    void setReverseGravityVerticalVelocity(Object actor, double targetY);

    void setEntityOnGround(Object actor, boolean onGround);

    Boolean checkReverseGravityCeiling(World world, Object actor);

    ReverseGravityHandle installReverseGravity(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler);

    boolean isEnemy(Entity entity);

    Object sharedFlagsAccessor();

    List<BlockPos> scanChunkLootBlocks(World world, int cx, int cz, BlockPos center);

    boolean isMinecartContainer(Entity entity);

    boolean isUnopenedMinecartContainer(Entity entity);
}
