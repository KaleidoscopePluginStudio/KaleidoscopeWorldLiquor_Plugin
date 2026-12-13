package ict.minesunshineone.worldliquor.item;

import ict.minesunshineone.worldliquor.block.entity.FreezerController;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.kaleidoscope.lib.effect.EffectHud;
import net.kaleidoscope.lib.hud.BlockHudProvider;
import net.kaleidoscope.lib.hud.BlockHudSnapshot;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.block.entity.BlockEntity;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.CEWorld;
import org.bukkit.Location;
import org.bukkit.World;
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

    private final AddonPlugin plugin;

    public WorldLiquorBlockHud(AddonPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public BlockHudSnapshot provide(Player player, Block block, BlockFace face, Location hitLocation) {
        if (player == null || block == null || !this.plugin.isEnabled()) {
            return null;
        }
        World world = block.getWorld();
        var adapted = BukkitAdaptor.adapt(world);
        if (adapted == null) {
            return null;
        }
        CEWorld storage = adapted.storageWorld();
        if (storage == null) {
            return null;
        }
        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        BlockEntity entity = storage.getBlockEntityAtIfLoaded(pos);
        if (entity == null || !entity.isValid()) {
            return null;
        }
        FreezerController freezer = entity.controller.get(FreezerController.class, 0);
        if (freezer != null) {
            return buildFreezer(player, freezer);
        }
        return null;
    }

    private BlockHudSnapshot buildFreezer(Player player, FreezerController freezer) {
        if (!freezer.owned()) {
            return null;
        }
        boolean zh = isChinese(player);
        BlockHudSnapshot.Builder builder = BlockHudSnapshot.builder(
                        BlockHudSnapshot.tr("block.kaleidoscope_world_liquor.freezer", "冰柜"))
                .accentColor(FREEZER_ACCENT);

        if (freezer.working()) {
            builder.subtitle(zh ? "冷冻中" : "Freezing");
            ItemStack product = freezer.snapshotProduct();
            if (!product.isEmpty()) {
                builder.item(player, product, freezer.batchMaxCount());
            }
            int total = Math.max(1, freezer.totalTicks());
            int remaining = Math.max(0, freezer.remainingTicks());
            float progress = 1.0f - Math.min(1.0f, (float) remaining / (float) total);
            int remainingSec = (remaining + 19) / 20;
            builder.bar(
                    zh ? "冷冻进度" : "Freezing",
                    progress,
                    FREEZER_ACCENT,
                    formatSeconds(remainingSec));
            return builder.build();
        }

        if (freezer.hasOutput()) {
            int outCount = freezer.outputCount();
            int maxCount = Math.max(outCount, freezer.batchMaxCount());
            builder.subtitle(freezer.open()
                    ? (zh ? "冷冻完成 · 右键取出" : "Ready · Right-click to take")
                    : (zh ? "冷冻完成 · 潜行右键开盖" : "Ready · Sneak right-click to open"));
            builder.bottomCounter(outCount + " / " + maxCount);
            ItemStack product = freezer.snapshotProduct();
            if (!product.isEmpty()) {
                builder.item(player, product, outCount);
            }
            Set<String> carriers = freezer.requiredCarriers();
            if (!carriers.isEmpty()) {
                builder.line(zh ? "需要手持指定容器取出" : "Requires container item to extract", WARN_COLOR);
            }
            return builder.build();
        }

        builder.subtitle(freezer.open()
                ? (zh ? "已开盖 · 可投料" : "Open · Ready for input")
                : (zh ? "已关盖" : "Closed"));
        int fluidAmount = freezer.fluidAmount();
        String fluidId = freezer.fluid();
        String fluidLabel = fluidAmount > 0 && !fluidId.isEmpty()
                ? fluidLabel(fluidId)
                : (zh ? "液体" : "Fluid");
        builder.bar(
                fluidLabel,
                fluidAmount / 1000.0f,
                fluidAmount > 0 ? fluidColor(fluidId) : FREEZER_ACCENT,
                fluidAmount + " / 1000 mB");

        List<ItemStack> inputs = freezer.snapshotInputs();
        for (ItemStack input : inputs) {
            builder.item(player, input, input.getAmount());
        }

        ItemStack preview = freezer.previewMatchedOutput();
        if (!preview.isEmpty()) {
            builder.item(player, preview, preview.getAmount());
            builder.line(zh ? "潜行右键关盖开始冷冻" : "Sneak right-click to close & freeze", READY_COLOR);
        } else if (fluidAmount == 0 && inputs.isEmpty()) {
            builder.line(zh ? "空" : "Empty", MUTED_COLOR);
        }
        return builder.build();
    }

    private static String fluidLabel(String fluidId) {
        if (fluidId == null || fluidId.isEmpty()) {
            return "";
        }
        return switch (fluidId) {
            case "minecraft:water" -> BlockHudSnapshot.tr("block.minecraft.water", "水");
            case "minecraft:lava" -> BlockHudSnapshot.tr("block.minecraft.lava", "熔岩");
            case "minecraft:milk", "kaleidoscope_world_liquor:milk" ->
                    BlockHudSnapshot.tr("fluid.kaleidoscope_world_liquor.milk", "牛奶");
            default -> {
                int colon = fluidId.indexOf(':');
                String ns = colon >= 0 ? fluidId.substring(0, colon) : "minecraft";
                String path = colon >= 0 ? fluidId.substring(colon + 1) : fluidId;
                yield BlockHudSnapshot.tr("block." + ns + "." + path, EffectHud.humanize(path));
            }
        };
    }

    private static int fluidColor(String fluidId) {
        if (fluidId == null || fluidId.isEmpty()) {
            return FREEZER_ACCENT;
        }
        return switch (fluidId) {
            case "kaleidoscope_tavern:grape_juice" -> 0xFF9B4FD6;
            case "kaleidoscope_tavern:ice_grape_juice" -> 0xFF5CA8E8;
            case "kaleidoscope_tavern:gold_grape_juice" -> 0xFFE8B838;
            case "kaleidoscope_tavern:green_grape_juice" -> 0xFF6CC452;
            case "kaleidoscope_tavern:sweet_berries_juice" -> 0xFFD43B4A;
            case "kaleidoscope_tavern:glow_berries_juice" -> 0xFFF2B63D;
            case "kaleidoscope_tavern:watermelon_juice" -> 0xFFE85A6A;
            case "minecraft:water" -> 0xFF3F76E4;
            case "minecraft:lava" -> 0xFFE05A2B;
            case "minecraft:milk", "kaleidoscope_world_liquor:milk" -> 0xFFF4F4F0;
            default -> FREEZER_ACCENT;
        };
    }

    private static String formatSeconds(int seconds) {
        if (seconds >= 60) {
            int mins = seconds / 60;
            int secs = seconds % 60;
            return mins + "m " + (secs < 10 ? "0" : "") + secs + "s";
        }
        return seconds + "s";
    }

    private static boolean isChinese(Player player) {
        Locale locale = player == null ? null : player.locale();
        return locale == null || "zh".equalsIgnoreCase(locale.getLanguage());
    }
}
