package ict.minesunshineone.worldliquor.recipe;

import net.kaleidoscope.lib.recipe.CraftingPolicy;
import net.kaleidoscope.lib.recipe.StationRecipe;
import java.util.*;

public record FreezerRecipe(String id, String fluid, int amount, List<Set<String>> ingredients, String result,
                            int count, int ticks, String texture, Set<String> carriers) {
    public FreezerRecipe {
        ingredients = ingredients.stream().map(Set::copyOf).toList(); carriers = Set.copyOf(carriers);
        if (amount < 1 || amount > 1000 || ingredients.size() > 4 || ingredients.stream().anyMatch(Set::isEmpty)
                || count < 1 || count > 64 || ticks < 1) throw new IllegalArgumentException("Invalid freezer recipe " + id);
    }
    public boolean allowed() { return CraftingPolicy.allowed(id, result); }

    public boolean matches(String storedFluid, int storedAmount, List<String> inputs) {
        return fluid.equals(storedFluid) && storedAmount >= amount && StationRecipe.matches(ingredients, inputs);
    }

    public FreezerState.Batch batch() { return new FreezerState.Batch(id, result, count, ticks, texture, carriers); }
}
