package ict.minesunshineone.worldliquor.plugin;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.Map;
import net.kaleidoscope.lib.item.Items;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.*;

/** Only logical item IDs qualify; paper and other carrier materials never grant progress. */
final class LiquorAdvancements implements Listener {
    private record Criterion(String path, String name) { }
    private static final Map<String, Criterion> CRITERIA = Map.ofEntries(
            Map.entry("kaleidoscope_twilight:kita_stuffed_crisp", new Criterion("lonely_rock", "kita_stuffed_crisp")),
            Map.entry("kaleidoscope_twilight:liangshan_ice_cone", new Criterion("lonely_rock", "liangshan_ice_cone")),
            Map.entry("kaleidoscope_twilight:magic_crispy_corner", new Criterion("lonely_rock", "magic_crispy_corner")),
            Map.entry("kaleidoscope_twilight:pochi_pudding", new Criterion("lonely_rock", "pochi_pudding")),
            Map.entry("kaleidoscope_world_liquor:absolut_vodka", new Criterion("global_liquor_collection", "absolut_vodka")),
            Map.entry("kaleidoscope_world_liquor:bacardi_carta_blanca", new Criterion("global_liquor_collection", "bacardi_carta_blanca")),
            Map.entry("kaleidoscope_world_liquor:bamboo_leaf_green_liquor", new Criterion("global_liquor_collection", "bamboo_leaf_green_liquor")),
            Map.entry("kaleidoscope_world_liquor:bombay_sapphire_gin", new Criterion("global_liquor_collection", "bombay_sapphire_gin")),
            Map.entry("kaleidoscope_world_liquor:dassai", new Criterion("global_liquor_collection", "dassai")),
            Map.entry("kaleidoscope_world_liquor:highball", new Criterion("cheers", "highball")),
            Map.entry("kaleidoscope_world_liquor:jack_daniel", new Criterion("global_liquor_collection", "jack_daniel")),
            Map.entry("kaleidoscope_world_liquor:johnnie_walker", new Criterion("global_liquor_collection", "johnnie_walker")),
            Map.entry("kaleidoscope_world_liquor:lafite_1982", new Criterion("global_liquor_collection", "lafite_1982")),
            Map.entry("kaleidoscope_world_liquor:maotai", new Criterion("global_liquor_collection", "maotai")),
            Map.entry("kaleidoscope_world_liquor:pina_colada", new Criterion("global_liquor_collection", "pina_colada")),
            Map.entry("kaleidoscope_world_liquor:shrimp_cocktail", new Criterion("rusty_lake", "shrimp_cocktail")),
            Map.entry("kaleidoscope_world_liquor:skyy_vodka", new Criterion("global_liquor_collection", "skyy_vodka")),
            Map.entry("kaleidoscope_world_liquor:smirnoff_red_vodka", new Criterion("global_liquor_collection", "smirnoff_red_vodka")),
            Map.entry("kaleidoscope_world_liquor:spiryt_vodka", new Criterion("global_liquor_collection", "spiryt_vodka")),
            Map.entry("kaleidoscope_world_liquor:strongbow", new Criterion("global_liquor_collection", "strongbow")));

    @EventHandler(priority = EventPriority.MONITOR)
    public void collected(PlayerInventorySlotChangeEvent event) {
        var player = event.getPlayer();
        var stack = event.getNewItemStack();
        if (stack.isEmpty() || !player.isValid() || !Bukkit.isOwnedByCurrentRegion(player)) return;
        String id = Items.id(stack);
        if ("kaleidoscope_world_liquor:pine_colada".equals(id)) id = "kaleidoscope_world_liquor:pina_colada";
        var rule = CRITERIA.get(id);
        if (rule == null) return;
        var entry = Bukkit.getAdvancement(new NamespacedKey("kaleidoscope_world_liquor", rule.path()));
        if (entry == null) return;
        var progress = player.getAdvancementProgress(entry);
        if (!progress.isDone()) progress.awardCriteria(rule.name());
    }
}
