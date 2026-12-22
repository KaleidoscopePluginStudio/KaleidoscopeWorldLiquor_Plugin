package ict.minesunshineone.worldliquor.effect;

/** Source formulas operate after armor/resistance and before absorption. */
public final class WorldLiquorRules {
    private WorldLiquorRules() { }
    public static double elbowKnockback(int amplifier) {
        return LiquorBalance.DEFAULTS.elbow(amplifier);
    }
    public static double criticalChance(int amplifier) { return Math.min(1, .2+amplifier*.1); }
    // Round to the source DamageContainer float before comparing with absorption.
    public static float criticalDamage(float damage) { return damage*1.5f; }
    public static boolean shouldContinuouslyHeal(float health,float maxHealth) { return health<maxHealth; }
    // Original fixed 1.21.1 registry order; new target-version potions must not leak into this drink.
    static final java.util.List<String> CRAZY_ORIGINAL_ORDER=java.util.List.of(
            "speed","slowness","haste","mining_fatigue","strength","instant_health","instant_damage","jump_boost","nausea",
            "regeneration","resistance","fire_resistance","water_breathing","invisibility","blindness","night_vision","hunger",
            "weakness","poison","wither","health_boost","absorption","saturation","glowing","levitation","luck","unluck",
            "slow_falling","conduit_power","dolphins_grace","bad_omen","hero_of_the_village","darkness","trial_omen","raid_omen",
            "wind_charged","weaving","oozing","infested");
    public static float explosionPower(int amplifier) { return 3f+amplifier; }
    public static float doubleDamageChance(int amplifier) { return .2f+amplifier*.2f; }
    public static float doubleDamage(float damage) { return damage*2f; }
    public static float continuousHealAmount(int amplifier) { return LiquorBalance.DEFAULTS.heal(amplifier); }
    public static int levelBoostLevels(int amplifier) { return 3+3*amplifier; }
    public static double treasureChance(int amplifier) { return Math.min(1, .15+amplifier*.05); }
    public static boolean matureCropAge(int age, int maxAge) { return maxAge > 0 && age >= maxAge; }
    public static boolean isSelfDropId(String brokenBlockId, String droppedItemId) {
        return brokenBlockId != null && brokenBlockId.equals(droppedItemId);
    }
    public static boolean isBundleMaterialName(String materialName) {
        return materialName != null && (materialName.equals("BUNDLE") || materialName.endsWith("_BUNDLE"));
    }
    public static boolean sourceCrop(String id) {
        return net.kaleidoscope.lib.block.CropRegistry.bonusLoot(id);
    }
    public static double beheadChance(int amplifier) { return Math.min(1,.04+amplifier*.03); }
    public static boolean lethal(double damage,double health) { return Float.isFinite((float)damage) && (float)damage>=(float)health; }
    public static byte glow(byte flags,boolean active) { return active?(byte)(flags|0x40):flags; }
    public static boolean treasure(net.momirealms.craftengine.core.world.BlockPos player,net.momirealms.craftengine.core.world.BlockPos block) {
        long x=(long)player.x()-block.x(),y=(long)player.y()-block.y(),z=(long)player.z()-block.z();return x*x+y*y+z*z<=576;
    }
    public static float damageCap(float maxHealth,int amplifier) {
        return damageCap(maxHealth, amplifier, (float) LiquorBalance.DEFAULTS.tequilaFloor());
    }
    public static float damageCap(float maxHealth, int amplifier, float floor) {
        return maxHealth * Math.max(.4f - amplifier * .05f, floor);
    }
    public record Damage(double modifier,double absorption) { }
    public static Damage adjust(double modifier,double beforeAbsorption,double target,double absorption) {
        if (!Double.isFinite(modifier) || !Double.isFinite(beforeAbsorption) || !Double.isFinite(target) || target<0 || !Double.isFinite(absorption) || absorption<0)
            throw new IllegalArgumentException("Invalid World Liquor damage values");
        return new Damage(modifier+target-beforeAbsorption,-Math.min(target,absorption));
    }
}
