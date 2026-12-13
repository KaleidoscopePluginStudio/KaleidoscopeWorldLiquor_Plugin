package ict.minesunshineone.worldliquor.recipe;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.TavernRecipeHub;
import ict.minesunshineone.worldliquor.plugin.KaleidoscopeWorldLiquorPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.kaleidoscope.lib.recipe.RecipeEntry;
import net.kaleidoscope.lib.recipe.RecipeHub;

/** World Liquor extra RecipeHub station (freezer). */
public final class WorldLiquorRecipeHub {
    private WorldLiquorRecipeHub() { }

    public static RecipeHub.Station freezerStation(KaleidoscopeWorldLiquorPlugin plugin, KaleidoscopeTavernPlugin tavern) {
        return RecipeHub.Station.of(
                "freezer",
                "冷柜冻制",
                "kaleidoscope_world_liquor:freezer",
                List.of("注入液体 + 放入 1~4 份原料", "合盖冷冻后按需用容器取出"),
                RecipeHub.indexed(() -> plugin.freezerRecipes() == null ? null : plugin.freezerRecipes().version(),
                        () -> freezerEntries(plugin, tavern))
        );
    }

    private static List<RecipeEntry> freezerEntries(KaleidoscopeWorldLiquorPlugin plugin, KaleidoscopeTavernPlugin tavern) {
        FreezerRecipes registry = plugin.freezerRecipes();
        if (registry == null) {
            return List.of();
        }
        List<RecipeEntry> entries = new ArrayList<>();
        for (FreezerRecipe recipe : registry.all()) {
            String icon = TavernRecipeHub.fluidIcon(tavern, recipe.fluid());
            String label = TavernRecipeHub.fluidLabel(recipe.fluid());
            RecipeEntry.Builder builder = RecipeEntry.builder(recipe.id(), recipe.result(), recipe.count())
                    .liquid(icon, label, recipe.amount())
                    .carriers(TavernRecipeHub.sortedList(recipe.carriers()))
                    .note("液体需求: " + label + " " + recipe.amount() + " mB")
                    .note("冷冻耗时: " + TavernRecipeHub.formatDuration(recipe.ticks()))
                    .searchTerm(recipe.fluid())
                    .searchTerm(label);
            if (!recipe.carriers().isEmpty()) {
                builder.note("完成后需使用指定容器右键冷柜取出");
            } else {
                builder.note("完成后直接空手右键冷柜取出成品");
            }
            for (Set<String> group : recipe.ingredients()) {
                List<String> choices = TavernRecipeHub.sortedList(group);
                if (!choices.isEmpty()) {
                    builder.input(choices, 1);
                }
            }
            entries.add(builder.build());
        }
        return entries;
    }
}
