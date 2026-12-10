package ict.minesunshineone.tavern.effect;

import net.kaleidoscope.lib.world.TreasureTargetRegistry;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.ChunkPos;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import java.util.*;

/** Inspect loot-table keys only; never ask for inventories or unpack a loot table. */
final class TreasureAccess {
    private TreasureAccess() { }

    static List<BlockPos> scan(World world, int cx, int cz, BlockPos center) {
        Set<BlockPos> result = new LinkedHashSet<>(WorldLiquorEffectBridge.INSTANCE.scanChunkLootBlocks(world, cx, cz, center));
        for (BlockPos pos : TreasureTargetRegistry.instance().collect(world, ChunkPos.asLong(cx, cz))) {
            if ((pos.x() >> 4) == cx && (pos.z() >> 4) == cz && within(center, pos)) {
                result.add(pos);
            }
        }
        return List.copyOf(result);
    }

    static boolean within(BlockPos player, BlockPos block) {
        return WorldLiquorRules.treasure(player, block);
    }

    static boolean cart(Entity entity) {
        return WorldLiquorEffectBridge.INSTANCE.isMinecartContainer(entity);
    }

    static boolean unopened(Entity entity) {
        return WorldLiquorEffectBridge.INSTANCE.isUnopenedMinecartContainer(entity);
    }
}
