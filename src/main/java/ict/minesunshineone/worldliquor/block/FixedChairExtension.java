package ict.minesunshineone.worldliquor.block;

import ict.minesunshineone.tavern.api.StoolVariantExtension;
import ict.minesunshineone.worldliquor.block.entity.WorldLiquorChairSeat;
import ict.minesunshineone.worldliquor.compat.FixedChairWaterProperty;
import ict.minesunshineone.worldliquor.plugin.KaleidoscopeWorldLiquorPlugin;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.bukkit.block.behavior.BukkitBlockBehavior;
import net.momirealms.craftengine.core.block.entity.BlockEntity;
import net.momirealms.craftengine.core.entity.seat.SeatConfig;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.WorldPosition;
import net.momirealms.craftengine.core.world.context.BlockPlaceContext;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelAccessorProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.material.FluidsProxy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * Stool extension for World Liquor fixed-height bar stools ({@code kaleidoscope_world_liquor:bar_stool_*}).
 */
public final class FixedChairExtension implements StoolVariantExtension {
    private static final String PREFIX = "kaleidoscope_world_liquor:bar_stool_";
    private final KaleidoscopeWorldLiquorPlugin plugin;

    public FixedChairExtension(KaleidoscopeWorldLiquorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean matches(BlockDefinition definition) {
        return definition != null && definition.id().asString().startsWith(PREFIX);
    }

    @Override
    public boolean disableWaterlogging() {
        return true;
    }

    @Override
    public void validateDefinition(BlockDefinition definition) {
        if (!FixedChairWaterProperty.matches(definition.defaultState())) {
            throw new IllegalArgumentException("Missing the fixed World Liquor legacy water property on " + definition.id());
        }
    }

    @Override
    public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context, ImmutableBlockState state, Direction facing) {
        return state.with(state.<Boolean>getProperty("waterlogged"), false)
                .with(state.<Direction>getProperty("facing"), facing);
    }

    @Override
    public Object updateShape(Object block, Object[] args) {
        ImmutableBlockState state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (state != null && state.get(state.<Boolean>getProperty("waterlogged"))) {
            LevelAccessorProxy.INSTANCE.scheduleTick$1(args[BukkitBlockBehavior.updateShape$level],
                    args[BukkitBlockBehavior.updateShape$blockPos], FluidsProxy.WATER, 5);
        }
        return args[0];
    }

    @Override
    public Object pickupBlock(Object block, Object[] args) {
        return WorldLiquorBlockBridge.INSTANCE.pickupFixedChairWater(args);
    }

    @Override
    public boolean seatingEnabled(boolean hostEnabled) {
        return this.plugin.isEnabled() && this.plugin.features().enabled("furniture-seating");
    }

    @Override
    public boolean requireEmptyMainHandWhenStatic() {
        return true;
    }

    @Override
    public Entity mountCustomSeat(BlockEntity entity, ImmutableBlockState state, Player actor, SeatConfig config, int defaultYaw) {
        if (!state.owner().value().id().asString().startsWith(PREFIX)) {
            return null;
        }
        boolean nativeChair = config.position().x == 0
                && config.position().z == 0
                && Float.compare(config.position().y, 0.3375f) == 0
                && Float.compare(config.yRot(), 180f) == 0
                && !config.limitPlayerRotation()
                && Float.isNaN(config.forcePlayerRotation());
        if (!nativeChair) {
            return null;
        }
        return WorldLiquorChairSeat.mount(actor, entity.pos.x() + 0.5, entity.pos.y(), entity.pos.z() + 0.5, defaultYaw - 180);
    }

    @Override
    public WorldPosition customSeatPosition(BlockEntity entity, ImmutableBlockState state, SeatConfig config, int defaultYaw) {
        if (!state.owner().value().id().asString().startsWith(PREFIX)) {
            return null;
        }
        double anchor = entity.pos.y() - (Float.compare(config.position().y, 0.3375f) == 0 ? 0.0375 : 0.0);
        return new WorldPosition(entity.world.world(), entity.pos.x() + 0.5, anchor, entity.pos.z() + 0.5, 0, defaultYaw);
    }
}
