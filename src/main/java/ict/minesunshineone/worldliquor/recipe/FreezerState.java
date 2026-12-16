package ict.minesunshineone.worldliquor.recipe;

import java.util.Set;

/** No world access: capacity, batch progress and virtual output ownership. */
public final class FreezerState {
    public record Batch(String recipe, String result, int count, int ticks, String texture, Set<String> carriers) {
        public Batch {
            carriers = Set.copyOf(carriers);
            if (recipe.isBlank() || result.isBlank() || texture.isBlank() || count < 1 || count > 64 || ticks < 1)
                throw new IllegalArgumentException("Invalid frozen freezer batch");
        }
    }
    private String fluid = "";
    private int amount, remaining, output;
    private Batch batch;
    public String fluid() { return fluid; }
    public int amount() { return amount; }
    public int remaining() { return remaining; }
    public int output() { return output; }
    public Batch batch() { return batch; }
    public boolean working() { return remaining > 0; }
    public boolean hasOutput() { return output > 0; }
    public boolean mutable() { return !working() && !hasOutput(); }
    public int fill(String fluid, int offered, boolean simulate) {
        if (fluid.isBlank() || offered < 0) throw new IllegalArgumentException("Invalid freezer fluid transfer");
        if (!mutable() || amount > 0 && !this.fluid.equals(fluid)) return 0;
        int accepted = Math.min(offered, 1000 - amount);
        if (accepted > 0 && !simulate) { this.fluid = fluid; amount += accepted; }
        return accepted;
    }
    public int drain(int requested, boolean simulate) {
        if (requested < 0) throw new IllegalArgumentException("Negative freezer fluid transfer");
        if (!mutable()) return 0;
        int taken = Math.min(requested, amount);
        if (!simulate) { amount -= taken; if (amount == 0) fluid = ""; }
        return taken;
    }
    public boolean begin(FreezerRecipe recipe) {
        if (!mutable() || !recipe.fluid().equals(fluid) || amount < recipe.amount() || !recipe.allowed()) return false;
        amount -= recipe.amount(); if (amount == 0) fluid = "";
        batch = recipe.batch(); remaining = recipe.ticks(); output = 0; return true;
    }
    public boolean tick() {
        if (remaining == 0) return false;
        if (--remaining == 0) { output = batch.count; return true; }
        return false;
    }
    public int take(int requested) {
        if (requested < 0) throw new IllegalArgumentException("Negative freezer output transfer");
        int taken = Math.min(requested, output); output -= taken; return taken;
    }
    public void output(int value) {
        if (value < 0 || working() || batch == null || value > batch.count) throw new IllegalArgumentException("Invalid freezer output rollback");
        output = value;
    }
    public int signal(int occupiedInputs) { return Math.min(15, (amount > 0 ? 2 : 0) + occupiedInputs + (working() ? batch.count : output)); }
    public void restore(String fluid, int amount, Batch batch, int remaining, int output) {
        if (amount < 0 || amount > 1000 || amount > 0 && fluid.isBlank() || amount == 0 && !fluid.isEmpty()
                || remaining < 0 || output < 0 || batch == null && (remaining > 0 || output > 0)
                || batch != null && (remaining > batch.ticks || output > batch.count) || remaining > 0 && output > 0)
            throw new IllegalArgumentException("Invalid saved freezer state");
        this.fluid = fluid; this.amount = amount; this.batch = batch; this.remaining = remaining; this.output = output;
    }
}
