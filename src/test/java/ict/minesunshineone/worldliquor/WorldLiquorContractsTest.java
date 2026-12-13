package ict.minesunshineone.worldliquor;

import ict.minesunshineone.worldliquor.block.WorldLiquorGlassware;
import ict.minesunshineone.worldliquor.compat.YamlNodes;
import ict.minesunshineone.worldliquor.effect.WorldLiquorRules;
import ict.minesunshineone.worldliquor.recipe.FreezerRecipe;
import ict.minesunshineone.worldliquor.recipe.FreezerState;
import java.util.List;
import java.util.Set;
import net.momirealms.craftengine.core.world.BlockPos;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.ScalarNode;

/** Pure-JVM unit and contract tests for standalone KaleidoscopeWorldLiquorPlugin logic. */
public final class WorldLiquorContractsTest {
    public static void main(String[] args) throws Exception {
        testRules();
        testGlassware();
        GlasswareCarrierMigrationTest.run();
        testFreezerState();
        testYamlNodes();
        System.out.println("WORLD_LIQUOR_CONTRACTS_TEST_PASS");
    }

    private static void testRules() {
        check(Math.abs(WorldLiquorRules.criticalChance(0) - 0.2) < 1e-9, "crit chance amp 0");
        check(Math.abs(WorldLiquorRules.criticalChance(10) - 1.0) < 1e-9, "crit chance capped");
        check(WorldLiquorRules.criticalDamage(10f) == 15f, "crit damage");
        check(WorldLiquorRules.shouldContinuouslyHeal(19.5f, 20f), "heal below max");
        check(!WorldLiquorRules.shouldContinuouslyHeal(20f, 20f), "no heal at max");
        check(WorldLiquorRules.levelBoostLevels(0) == 3 && WorldLiquorRules.levelBoostLevels(2) == 9, "level boost");
        check(WorldLiquorRules.explosionPower(0) == 3f && WorldLiquorRules.explosionPower(2) == 5f, "explosion power");
        check(WorldLiquorRules.damageCap(20f, 0) == 8f, "tequila cap amp 0");
        check(Math.abs(WorldLiquorRules.damageCap(20f, 10) - 1f) < 1e-6, "tequila cap floor");
        check(WorldLiquorRules.treasure(new BlockPos(0, 64, 0), new BlockPos(24, 64, 0)), "treasure within 24");
        check(!WorldLiquorRules.treasure(new BlockPos(0, 64, 0), new BlockPos(25, 64, 0)), "treasure outside 24");
        check(WorldLiquorRules.glow((byte) 0x01, true) == (byte) 0x41, "glow overlay on");
        check(WorldLiquorRules.glow((byte) 0x01, false) == (byte) 0x01, "glow overlay off");
        WorldLiquorRules.Damage adj = WorldLiquorRules.adjust(10.0, 8.0, 4.0, 2.0);
        check(Math.abs(adj.modifier() - 6.0) < 1e-9 && Math.abs(adj.absorption() - (-2.0)) < 1e-9, "damage adjust");
    }

    private static void testGlassware() {
        check(WorldLiquorGlassware.fixedSourceGlassCount() == 7, "7 fixed glasses");
        check(WorldLiquorGlassware.isFixedSourceGlass("kaleidoscope_world_liquor:highball"), "highball is fixed glass");
        check(!WorldLiquorGlassware.isFixedSourceGlass("kaleidoscope_world_liquor:maotai"), "maotai is bottle");
        check(!WorldLiquorGlassware.retainWater("kaleidoscope_world_liquor:highball", true, true), "manual pickup clears water on fixed glass");
        check(WorldLiquorGlassware.retainWater("kaleidoscope_world_liquor:highball", true, false), "break preserves water on fixed glass");
        check(WorldLiquorGlassware.retainWater("kaleidoscope_world_liquor:maotai", true, true), "bottle preserves water");
        check("minecraft:oxidized_copper_grate[waterlogged=true]".equals(WorldLiquorGlassware.carrier(true)), "wet carrier");
        check("minecraft:oxidized_copper_grate[waterlogged=false]".equals(WorldLiquorGlassware.carrier(false)), "dry carrier");
    }

    private static void testFreezerState() {
        FreezerState state = new FreezerState();
        check(state.mutable() && !state.working() && !state.hasOutput(), "initial freezer mutable");
        check(state.fill("minecraft:water", 1000, true) == 1000, "simulate fill");
        check(state.amount() == 0, "simulate does not mutate");
        check(state.fill("minecraft:water", 1000, false) == 1000, "real fill");
        check(state.amount() == 1000 && "minecraft:water".equals(state.fluid()), "filled fluid state");
        check(state.fill("minecraft:lava", 1000, true) == 0, "reject mismatch fluid");
        FreezerRecipe recipe = new FreezerRecipe(
                "test:ice", "minecraft:water", 1000,
                List.of(Set.of("minecraft:sugar")),
                "minecraft:ice", 2, 3, "minecraft:water", Set.of());
        check(recipe.matches("minecraft:water", 1000, List.of("minecraft:sugar")), "recipe match");
        check(!recipe.matches("minecraft:lava", 1000, List.of("minecraft:sugar")), "recipe mismatch fluid");
        check(state.begin(recipe), "begin freezing");
        check(state.working() && !state.mutable() && state.remaining() == 3, "working state");
        check(!state.tick() && state.remaining() == 2, "tick 1");
        check(!state.tick() && state.remaining() == 1, "tick 2");
        check(state.tick() && !state.working() && state.hasOutput() && state.output() == 2, "tick 3 complete");
        check(state.take(1) == 1 && state.output() == 1 && state.hasOutput(), "take 1");
        check(state.take(5) == 1 && !state.hasOutput() && state.mutable(), "take remaining resets state");
    }

    private static void testYamlNodes() throws Exception {
        var y = YamlNodes.yaml();
        MappingNode root = (MappingNode) YamlNodes.load(y, "a: 1\nb:\n  c: hello\n");
        ScalarNode c = (ScalarNode) YamlNodes.child(YamlNodes.child(root, "b"), "c");
        check("hello".equals(c.getValue()), "yaml child read");
        MappingNode copy = YamlNodes.copy(root);
        YamlNodes.put(copy, "a", YamlNodes.load(y, "2"));
        check("2".equals(((ScalarNode) YamlNodes.child(copy, "a")).getValue()), "yaml put replace");
        check("1".equals(((ScalarNode) YamlNodes.child(root, "a")).getValue()), "yaml copy isolated");
    }

    private static void check(boolean ok, String label) {
        if (!ok) {
            throw new AssertionError("Contract failed: " + label);
        }
    }
}
