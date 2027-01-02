package ict.minesunshineone.worldliquor.effect.compat;

import ict.minesunshineone.worldliquor.effect.ReverseGravityHandle;
import ict.minesunshineone.worldliquor.effect.WorldLiquorEffectBridge;
import java.util.List;
import java.util.function.BiFunction;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Multi-version (1.21.1-26.3) compat facade for World Liquor NMS effects. */
public final class WorldLiquorEffectCompat implements WorldLiquorEffectBridge {
    public WorldLiquorEffectCompat() { }

    @Override
    public void explodeTnt(LivingEntity entity, double x, double y, double z, float power) {
        WorldLiquorCombatCompat.explodeTnt(entity, x, y, z, power);
    }

    @Override
    public void playerCrit(Player player, LivingEntity target) {
        WorldLiquorCombatCompat.playerCrit(player, target);
    }

    @Override
    public void sendCritParticles(World world, double x, double y, double z) {
        WorldLiquorCombatCompat.sendCritParticles(world, x, y, z);
    }

    @Override
    public Object adjustWaterWalk(Object nativeActor, Object original, LivingEntity entity) {
        return WorldLiquorCombatCompat.adjustWaterWalk(nativeActor, original, entity);
    }

    @Override
    public Object reverseGravityEye(Object original, double offset) {
        return ReverseGravityCompat.reverseGravityEye(original, offset);
    }

    @Override
    public void addReverseGravityVerticalBoost(Object actor, double deltaY) {
        ReverseGravityCompat.addVerticalBoost(actor, deltaY);
    }

    @Override
    public void setReverseGravityVerticalVelocity(Object actor, double targetY) {
        ReverseGravityCompat.setVerticalVelocity(actor, targetY);
    }

    @Override
    public void setEntityOnGround(Object actor, boolean onGround) {
        ReverseGravityCompat.setEntityOnGround(actor, onGround);
    }

    @Override
    public Boolean checkReverseGravityCeiling(World world, Object actor) {
        return ReverseGravityCompat.checkCeilingCollision(world, actor);
    }

    @Override
    public ReverseGravityHandle installReverseGravity(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler) {
        return ReverseGravityCompat.install(pluginLoader, handler);
    }

    @Override
    public boolean isEnemy(Entity entity) {
        return WorldLiquorSensingCompat.isEnemy(entity);
    }

    @Override
    public Object sharedFlagsAccessor() {
        return WorldLiquorSensingCompat.sharedFlagsAccessor();
    }

    @Override
    public List<BlockPos> scanChunkLootBlocks(World world, int cx, int cz, BlockPos center) {
        return WorldLiquorSensingCompat.scanChunkLootBlocks(world, cx, cz, center);
    }

    @Override
    public boolean isMinecartContainer(Entity entity) {
        return WorldLiquorSensingCompat.isMinecartContainer(entity);
    }

    @Override
    public boolean isUnopenedMinecartContainer(Entity entity) {
        return WorldLiquorSensingCompat.isUnopenedMinecartContainer(entity);
    }
}
