package ict.minesunshineone.worldliquor.effect.compat;

import ict.minesunshineone.worldliquor.effect.RespawnPoint;
import ict.minesunshineone.worldliquor.effect.ReverseGravityHandle;
import ict.minesunshineone.worldliquor.effect.WorldLiquorEffectBridge;
import java.util.List;
import java.util.function.BiFunction;
import net.kaleidoscope.lib.compat.InputCompat;
import net.kaleidoscope.lib.compat.ItemCompat;
import net.kaleidoscope.lib.compat.RespawnCompat;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Multi-version (1.21.1-26.3) compat facade for World Liquor effects, delegating to focused adapters
 * and shared {@code kaleidoscope-lib} bridges ({@link InputCompat}, {@link RespawnCompat}, {@link ItemCompat}).
 */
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
    public RespawnPoint respawnTarget(Player player) {
        RespawnCompat.RespawnPoint target = RespawnCompat.respawnTarget(player);
        return target == null ? null : new RespawnPoint(target.world(), target.x(), target.y(), target.z());
    }

    @Override
    public boolean isRespawnPositionSafe(World world, int x, int y, int z) {
        return RespawnCompat.isPositionSafe(world, x, y, z);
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
    public double[] entityDeltaMovement(Object actor) {
        return ReverseGravityCompat.entityDeltaMovement(actor);
    }

    @Override
    public void setEntityOnGround(Object actor, boolean onGround) {
        ReverseGravityCompat.setEntityOnGround(actor, onGround);
    }

    @Override
    public boolean worldHasCollision(World world, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return ReverseGravityCompat.worldHasCollision(world, minX, minY, minZ, maxX, maxY, maxZ);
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

    @Override
    public int playerInputFlags(Player player) {
        return InputCompat.jumpForwardFlags(player);
    }

    @Override
    public boolean hasItemCooldown(Player player, ItemStack item) {
        return ItemCompat.hasCooldown(player, item);
    }

    @Override
    public int getItemCooldown(Player player, ItemStack item) {
        return ItemCompat.getCooldown(player, item);
    }

    @Override
    public void setItemCooldown(Player player, ItemStack item, int ticks) {
        ItemCompat.setCooldown(player, item, ticks);
    }
}
