package ict.minesunshineone.worldliquor.block;

import java.util.List;

/** North-facing solid parts in model pixels. The host rotates them and selects the displayed count. */
public final class WorldLiquorDrinkShapes {
    private static final String NAMESPACE = "kaleidoscope_world_liquor:";
    private static final double[][] GRID = {
            {8, 8}, {4, 8, 12, 8}, {4, 12, 12, 12, 8, 4}, {4, 4, 12, 4, 4, 12, 12, 12}
    };

    private WorldLiquorDrinkShapes() { }

    public static List<double[][]> boxes(String id) {
        if (id.equals("smc:ice_tea")) return wide();
        if (id.equals("smc:friends_drink")) return bottles(4, 11, 2, 16);
        if (!id.startsWith(NAMESPACE)) return null;
        return switch (id.substring(NAMESPACE.length())) {
            case "absolut_vodka" -> bottles(6, 9, 4, 10, 3, 14);
            case "bacardi_carta_blanca", "lafite_1982", "skyy_vodka", "smirnoff_red_vodka", "spiryt_vodka" -> bottles(4, 11, 2, 16);
            case "bamboo_leaf_green_liquor" -> bottles(6, 4, 2.4, 5.2, 2, 13);
            case "bombay_sapphire_gin" -> bottles(6, 12, 3, 16);
            case "cool_tea", "sour_plum" -> wide();
            case "dassai" -> bottles(4, 8, 2, 16);
            case "jack_daniel" -> bottles(7, 9, 3, 13);
            case "johnnie_walker" -> bottles(4, 11, 2, 14);
            case "kwas_chlebowy" -> bottles(6, 13, 3, 16);
            case "maotai" -> bottles(6, 10, 5, 11, 2, 13);
            case "pina_colada" -> bottles(4, 10, 2, 15);
            case "strongbow" -> bottles(4, 10, 2, 16);
            // Glass, rim and stem only: straws, garnish and ice are not supporting surfaces.
            case "around_the_world" -> glass(5, 7, 5.5, 8);
            case "gin_tonic", "highball" -> glass(5, 8.89);
            case "jerk" -> glass(4, 1, 1, 6, 6, 8.2, 7, 8.95);
            case "long_island_iced_tea" -> glass(6, 8);
            case "pine_colada" -> glass(4, 1, 1, 4, 2, 5, 6, 9.55, 7, 10.3);
            case "shrimp_cocktail" -> glass(5, 1, 1, 5, 6, 9.5);
            default -> null;
        };
    }

    private static List<double[][]> glass(double... layers) {
        return List.<double[][]>of(at(GRID[0], layers));
    }

    private static List<double[][]> bottles(double... layers) {
        return List.of(at(GRID[0], layers), at(GRID[1], layers), at(GRID[2], layers), at(GRID[3], layers));
    }

    /** Each pair in layers is the width and absolute top of one square cross-section. */
    private static double[][] at(double[] centers, double[] layers) {
        double[][] boxes = new double[centers.length / 2 * (layers.length / 2)][];
        int index = 0;
        for (int i = 0; i < centers.length; i += 2) {
            double x = centers[i], z = centers[i + 1], bottom = 0;
            for (int j = 0; j < layers.length; j += 2) {
                double half = layers[j] / 2, top = layers[j + 1];
                boxes[index++] = new double[]{x - half, bottom, z - half, x + half, top, z + half};
                bottom = top;
            }
        }
        return boxes;
    }

    // The two-wide tea arrangement turns the left bottle; the fourth layout is a pinwheel.
    private static List<double[][]> wide() {
        return List.of(tea(8, 8, 8), tea(3.5, 8, 6, 11.5, 8, 8),
                tea(3.5, 11.5, 6, 11.5, 11.5, 8, 8, 3.5, 8),
                tea(3.5, 11.5, 6, 11.5, 12.5, 8, 4.5, 3.5, 8, 12.5, 4.5, 6));
    }

    private static double[][] tea(double... layout) {
        // A separate flared cap splits into five boxes per neck after the native union.
        // Enclose cap and neck together so even four bottles stay within the 16-box limit.
        double[][] boxes = new double[layout.length / 3 * 2][];
        int index = 0;
        for (int i = 0; i < layout.length; i += 3) {
            double x = layout[i], z = layout[i + 1], dx = layout[i + 2] / 2, dz = 7 - dx;
            boxes[index++] = new double[]{x - dx, 0, z - dz, x + dx, 10, z + dz};
            boxes[index++] = new double[]{x - 1.7, 10, z - 1.7, x + 1.7, 14.2, z + 1.7};
        }
        return boxes;
    }
}
