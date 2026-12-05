package ict.minesunshineone.tavern.block;

import java.util.Set;

/** Fixed GlasswareBlock rules from World Liquor 1.1.8, not the older grouped containers. */
public final class WorldLiquorGlassware {
    private static final Set<String> ORIGINAL_GLASSES=Set.of(
            "kaleidoscope_world_liquor:around_the_world", "kaleidoscope_world_liquor:gin_tonic",
            "kaleidoscope_world_liquor:jerk", "kaleidoscope_world_liquor:long_island_iced_tea",
            "kaleidoscope_world_liquor:pine_colada", "kaleidoscope_world_liquor:shrimp_cocktail");

    private WorldLiquorGlassware() { }
    public static boolean isFixedSourceGlass(String id) { return ORIGINAL_GLASSES.contains(id); }

    public static String carrier(boolean waterlogged) {
        return "minecraft:oxidized_cut_copper_slab[type=double,waterlogged=" + waterlogged + "]";
    }

    /** The original empty-hand use sets AIR; breaking and shattering still preserve native fluid. */
    public static boolean retainWater(String id, boolean waterlogged, boolean manualPickup) {
        return waterlogged && !(manualPickup && isFixedSourceGlass(id));
    }
}
