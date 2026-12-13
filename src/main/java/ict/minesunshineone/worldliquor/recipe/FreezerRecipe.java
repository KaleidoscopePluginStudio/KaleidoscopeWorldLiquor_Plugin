package ict.minesunshineone.worldliquor.recipe;

import java.util.*;

public record FreezerRecipe(String id, String fluid, int amount, List<Set<String>> ingredients, String result,
                            int count, int ticks, String texture, Set<String> carriers) {
    public FreezerRecipe {
        ingredients = ingredients.stream().map(Set::copyOf).toList(); carriers = Set.copyOf(carriers);
        if (amount < 1 || amount > 1000 || ingredients.size() > 4 || ingredients.stream().anyMatch(Set::isEmpty)
                || count < 1 || count > 64 || ticks < 1) throw new IllegalArgumentException("Invalid freezer recipe " + id);
    }
    public boolean matches(String storedFluid, int storedAmount, List<String> inputs) {
        if (!fluid.equals(storedFluid) || storedAmount < amount || inputs.size() != ingredients.size()) return false;
        return match(inputs, 0, 0);
    }
    private boolean match(List<String> inputs, int ingredient, int used) {
        if (ingredient == ingredients.size()) return true;
        for (int i = 0; i < inputs.size(); i++) if ((used & 1 << i) == 0 && ingredients.get(ingredient).contains(inputs.get(i))
                && match(inputs, ingredient + 1, used | 1 << i)) return true;
        return false;
    }
    public FreezerState.Batch batch() { return new FreezerState.Batch(id, result, count, ticks, texture, carriers); }
}
