package ict.minesunshineone.worldliquor.block.behavior;

import ict.minesunshineone.worldliquor.block.entity.FreezerController;
import net.kaleidoscope.lib.block.BlockControllers;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.GameMode;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;

public final class FreezerEvents implements Listener {
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drops(BlockBreakEvent event) {
        var block = event.getBlock();
        if (!BlockControllers.ownedChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4)) return;
        var state = CraftEngineBlocks.getCustomBlockState(block);
        if (state == null || state.behavior().getFirst(FreezerBehavior.class) == null) return;
        var controller = FreezerBehavior.controller(block.getWorld(),new BlockPos(block.getX(),block.getY(),block.getZ()));
        if (controller!=null) controller.suppressDrops(!event.isDropItems() || event.getPlayer().getGameMode()==GameMode.CREATIVE);
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void reload(CraftEngineReloadEvent event) {
        FreezerController.wakeAll();
    }
}
