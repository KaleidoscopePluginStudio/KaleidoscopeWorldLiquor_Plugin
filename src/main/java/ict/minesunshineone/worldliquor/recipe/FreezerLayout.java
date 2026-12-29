package ict.minesunshineone.worldliquor.recipe;

import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.BlockPos;

/** The freezer body is stationary; its lid and contents are visual only. */
public final class FreezerLayout {
    private FreezerLayout() { }
    public static final double BODY_HEIGHT = 13 / 16d;
    private static final float TOP = 11 / 16f;
    private static final float STEP = 2.5f / 16;
    private static final float[][][] POSITIONS = {
            {{0, 0}},
            {{-STEP, 0}, {STEP, 0}},
            {{0, STEP}, {STEP, -0.1015625f}, {-STEP, -0.1015625f}},
            {{-STEP, -STEP}, {STEP, -STEP}, {-STEP, STEP}, {STEP, STEP}}
    };

    public record Input(float x, float y, float z, float frameYaw, float itemYaw, float scale) { }

    /** Index counts occupied slots, not the underlying inventory slot. Coordinates are display-relative. */
    public static Input input(BlockPos pos, int index, int count, boolean block, int amount, Direction facing) {
        float[] offset = POSITIONS[count - 1][index];
        float yaw = (float) Math.toRadians(-Direction.getYaw(facing));
        long seed = pos.asLong();
        long salt = index * 37L;
        float x = offset[0] + (unit(seed, salt) - .5f) / 32;
        float z = offset[1] + (unit(seed, salt + 1) - .5f) / 32;
        float y = amount > 0 ? fluidHeight(amount) + ((block ? .62f : .72f) - TOP) : (block ? .24f : .14f);
        return new Input(x, y - .5f, z, yaw, unit(seed, salt + 2) * (float) (2 * Math.PI), block ? .4f : .25f);
    }

    private static float unit(long seed, long salt) {
        long n = seed + salt * 0x9e3779b97f4a7c15L;
        n = (n ^ (n >>> 30)) * 0xbf58476d1ce4e5b9L;
        n = (n ^ (n >>> 27)) * 0x94d049bb133111ebL;
        return ((n ^ (n >>> 31)) & 0xffffff) / 16777215f;
    }

    public static float fluidHeight(int amount) { return .25f + (TOP - .25f) * (amount / 1000f); }
    public static float outputHeight(int count, int maximum) {
        return .3125f + (TOP - .3125f) * (maximum > 0 ? Math.min(1f, (float) count / maximum) : 1);
    }
}
