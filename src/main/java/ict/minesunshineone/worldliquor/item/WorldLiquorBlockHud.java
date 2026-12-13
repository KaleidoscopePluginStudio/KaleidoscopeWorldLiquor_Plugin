package ict.minesunshineone.worldliquor.item;

import ict.minesunshineone.tavern.item.TavernHudSupport;
import ict.minesunshineone.worldliquor.block.entity.FreezerController;
import java.util.List;
import net.kaleidoscope.lib.hud.BlockHudAccess;
import net.kaleidoscope.lib.hud.BlockHudProvider;
import net.kaleidoscope.lib.hud.BlockHudSnapshot;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.core.block.entity.BlockEntity;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Look-at Block HUD provider for World Liquor's Freezer (制冰机 / 冰柜).
 * Tavern's shared workstations, shakers (including World Liquor's 4 custom ingredient colors),
 * taps, bar cabinets, cellar cabinets, and bottle racks are served by TavernBlockHud.
 */
public final class WorldLiquorBlockHud implements BlockHudProvider {
    private static final int FREEZER_ACCENT = 0xFF56C8E8;
    private static final int MUTED_COLOR = 0xFFA8A8A8;
    private static final int READY_COLOR = 0xFF6BE07B;
    private static final int WARN_COLOR = 0xFFF2C94C;

    private static final TavernHudSupport.Fluid MILK = new TavernHudSupport.Fluid(
            BlockHudSnapshot.tr("fluid.kaleidoscope_world_liquor.milk", "牛奶"), 0xFFF4F4F0);

    private final AddonPlugin plugin;

    public WorldLiquorBlockHud(AddonPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public BlockHudSnapshot provide(Player player, Block block, BlockFace face, Location hitLocation) {
        if (player == null || block == null || !this.plugin.isEnabled()) {
            return null;
        }
        BlockHudAccess access = BlockHudAccess.target(player, block);
        BlockEntity entity = access == null ? null : access.entity();
        if (entity == null) return null;
        FreezerController freezer = entity.controller.get(FreezerController.class, 0);
        return freezer == null ? null : buildFreezer(player, freezer);
    }

    private BlockHudSnapshot buildFreezer(Player player, FreezerController freezer) {
        if (!freezer.owned()) {
            return null;
        }
        boolean zh = TavernHudSupport.isChinese(player);
        BlockHudSnapshot.Builder builder = BlockHudSnapshot.builder(
                        BlockHudSnapshot.tr("block.kaleidoscope_world_liquor.freezer", "冰柜"))
                .accentColor(FREEZER_ACCENT);

        boolean working = freezer.working();
        int outCount = working ? 0 : freezer.outputCount();
        if (working || outCount > 0) {
            int batchSize = freezer.batchMaxCount();
            builder.item(player, freezer.snapshotProduct(), working ? batchSize : outCount);
            if (working) {
                builder.subtitle(zh ? "冷冻中" : "Freezing");
                int total = Math.max(1, freezer.totalTicks());
                int remaining = Math.max(0, freezer.remainingTicks());
                float progress = 1.0f - Math.min(1.0f, (float) remaining / total);
                builder.bar(zh ? "冷冻进度" : "Freezing", progress, FREEZER_ACCENT, formatSeconds((remaining + 19) / 20));
            } else {
                builder.subtitle(freezer.open()
                        ? (zh ? "冷冻完成 · 右键取出" : "Ready · Right-click to take")
                        : (zh ? "冷冻完成 · 潜行右键开盖" : "Ready · Sneak right-click to open"));
                builder.bottomCounter(outCount + " / " + Math.max(outCount, batchSize));
                if (!freezer.requiredCarriers().isEmpty()) {
                    builder.line(zh ? "需要手持指定容器取出" : "Requires container item to extract", WARN_COLOR);
                }
            }
            return builder.build();
        }

        builder.subtitle(freezer.open()
                ? (zh ? "已开盖 · 可投料" : "Open · Ready for input")
                : (zh ? "已关盖" : "Closed"));
        int fluidAmount = freezer.fluidAmount();
        String fluidId = fluidAmount > 0 ? freezer.fluid() : "";
        var fluid = "minecraft:milk".equals(fluidId) || "kaleidoscope_world_liquor:milk".equals(fluidId)
                ? MILK : TavernHudSupport.fluid(fluidId, zh ? "液体" : "Fluid", FREEZER_ACCENT);
        fluid.bar(builder, fluidAmount, 1000);

        List<ItemStack> inputs = freezer.snapshotInputs();
        TavernHudSupport.items(builder, player, inputs);
        // Every freezer recipe requires at least 1 mB, but some require no item inputs.
        if (fluidAmount > 0) {
            ItemStack preview = freezer.previewMatchedOutput();
            if (!preview.isEmpty()) {
                builder.item(player, preview);
                builder.line(zh ? "潜行右键关盖开始冷冻" : "Sneak right-click to close & freeze", READY_COLOR);
            }
        } else if (inputs.isEmpty()) {
            builder.line(zh ? "空" : "Empty", MUTED_COLOR);
        }
        return builder.build();
    }

    private static String formatSeconds(int seconds) {
        if (seconds >= 60) {
            int mins = seconds / 60;
            int secs = seconds % 60;
            return mins + "m " + (secs < 10 ? "0" : "") + secs + "s";
        }
        return seconds + "s";
    }
}
