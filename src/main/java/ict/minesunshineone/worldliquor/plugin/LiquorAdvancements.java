package ict.minesunshineone.worldliquor.plugin;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.Map;
import net.kaleidoscope.lib.item.Items;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.*;

/** Only logical item IDs qualify; paper and other carrier materials never grant progress. */
final class LiquorAdvancements implements Listener {
    private record Criterion(NamespacedKey advancement, String name) { }

    private static Criterion criterion(String path, String name) {
        return new Criterion(new NamespacedKey("kaleidoscope_world_liquor", path), name);
    }

    private static final Map<String, Criterion> CRITERIA = Map.ofEntries(
            Map.entry("kaleidoscope_twilight:kita_stuffed_crisp", criterion("lonely_rock", "kita_stuffed_crisp")),
            Map.entry("kaleidoscope_twilight:liangshan_ice_cone", criterion("lonely_rock", "liangshan_ice_cone")),
            Map.entry("kaleidoscope_twilight:magic_crispy_corner", criterion("lonely_rock", "magic_crispy_corner")),
            Map.entry("kaleidoscope_twilight:pochi_pudding", criterion("lonely_rock", "pochi_pudding")),
            Map.entry("kaleidoscope_world_liquor:absolut_vodka", criterion("global_liquor_collection", "absolut_vodka")),
            Map.entry("kaleidoscope_world_liquor:bacardi_carta_blanca", criterion("global_liquor_collection", "bacardi_carta_blanca")),
            Map.entry("kaleidoscope_world_liquor:bamboo_leaf_green_liquor", criterion("global_liquor_collection", "bamboo_leaf_green_liquor")),
            Map.entry("kaleidoscope_world_liquor:bombay_sapphire_gin", criterion("global_liquor_collection", "bombay_sapphire_gin")),
            Map.entry("kaleidoscope_world_liquor:dassai", criterion("global_liquor_collection", "dassai")),
            Map.entry("kaleidoscope_world_liquor:highball", criterion("cheers", "highball")),
            Map.entry("kaleidoscope_world_liquor:jack_daniel", criterion("global_liquor_collection", "jack_daniel")),
            Map.entry("kaleidoscope_world_liquor:johnnie_walker", criterion("global_liquor_collection", "johnnie_walker")),
            Map.entry("kaleidoscope_world_liquor:lafite_1982", criterion("global_liquor_collection", "lafite_1982")),
            Map.entry("kaleidoscope_world_liquor:maotai", criterion("global_liquor_collection", "maotai")),
            Map.entry("kaleidoscope_world_liquor:pina_colada", criterion("global_liquor_collection", "pina_colada")),
            Map.entry("kaleidoscope_world_liquor:shrimp_cocktail", criterion("rusty_lake", "shrimp_cocktail")),
            Map.entry("kaleidoscope_world_liquor:skyy_vodka", criterion("global_liquor_collection", "skyy_vodka")),
            Map.entry("kaleidoscope_world_liquor:smirnoff_red_vodka", criterion("global_liquor_collection", "smirnoff_red_vodka")),
            Map.entry("kaleidoscope_world_liquor:spiryt_vodka", criterion("global_liquor_collection", "spiryt_vodka")),
            Map.entry("kaleidoscope_world_liquor:strongbow", criterion("global_liquor_collection", "strongbow")));

    @EventHandler(priority = EventPriority.MONITOR)
    public void collected(PlayerInventorySlotChangeEvent event) {
        var stack = event.getNewItemStack();
        if (stack.isEmpty() || !stack.hasItemMeta()) return;
        var player = event.getPlayer();
        if (!player.isValid() || !Bukkit.isOwnedByCurrentRegion(player)) return;
        String id = Items.id(stack);
        if ("kaleidoscope_world_liquor:pine_colada".equals(id)) id = "kaleidoscope_world_liquor:pina_colada";
        var rule = CRITERIA.get(id);
        if (rule == null) return;
        var entry = Bukkit.getAdvancement(rule.advancement());
        if (entry == null) return;
        var progress = player.getAdvancementProgress(entry);
        if (!progress.isDone()) progress.awardCriteria(rule.name());
    }
}
