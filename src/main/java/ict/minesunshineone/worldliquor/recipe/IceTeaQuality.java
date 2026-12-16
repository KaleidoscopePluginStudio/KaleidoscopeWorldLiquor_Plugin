package ict.minesunshineone.worldliquor.recipe;

import ict.minesunshineone.tavern.item.DrinkData;
import net.kaleidoscope.lib.recipe.ProcessingQuality;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Converts the upstream BrewLevel fallback to the same grade and lore as a barrel output. */
public final class IceTeaQuality implements ProcessingQuality.Provider {
    private static final NamespacedKey LEVEL = new NamespacedKey("kaleidoscope_tavern", "brew_level");
    private static final ProcessingQuality ROUTE = new ProcessingQuality(
            LEVEL.toString(), "smc:ice_tea", "kaleidoscope_world_liquor:cool_tea");

    private IceTeaQuality() { }

    public static AutoCloseable register(Plugin owner) {
        return ROUTE.register(owner, new IceTeaQuality());
    }

    @Override public int read(ItemStack input) {
        var data = input.getPersistentDataContainer();
        // Prefer the real bottle component. Do not clamp malformed values into a valid top grade.
        if (data.has(LEVEL)) {
            if (!data.has(LEVEL, PersistentDataType.INTEGER)) return -1;
            return transferGrade(data.get(LEVEL, PersistentDataType.INTEGER));
        }
        Object legacy = ItemStackUtils.wrap(input).getTagAsJava("BrewLevel");
        return transferGrade(legacy == null ? 0 : legacy);
    }

    // ProcessingQuality skips writes for grade 0. Use positive grades 1..7 to carry all
    // seven brew levels, including unfermented tea, over the CE template's level 6.
    private static int transferGrade(Object value) {
        return value instanceof Integer level && level >= 0 && level <= 6 ? level + 1 : -1;
    }

    @Override public boolean write(ItemStack output, int grade) {
        if (grade < 1 || grade > 7) return false;
        int level = grade - 1;
        DrinkData.quality(output, level);
        return DrinkData.quality(output) == level;
    }
}
