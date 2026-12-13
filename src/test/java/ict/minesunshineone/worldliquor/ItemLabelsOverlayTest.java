package ict.minesunshineone.worldliquor;

import ict.minesunshineone.tavern.compat.ItemLabels;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

import static ict.minesunshineone.worldliquor.compat.YamlNodes.child;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.load;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.yaml;

/** Standalone integration check against the bundled World Liquor pack.zip. */
public final class ItemLabelsOverlayTest {
    private static final String DRINKS = "configuration/world_liquor/drinks.yml";
    private static final Set<String> TWILIGHT_FOODS = Set.of(
            "kaleidoscope_twilight:liangshan_ice_cone",
            "kaleidoscope_twilight:kita_stuffed_crisp",
            "kaleidoscope_twilight:pochi_pudding",
            "kaleidoscope_twilight:magic_crispy_corner");

    private static final ItemLabels.MigrationOptions OPTIONS = new ItemLabels.MigrationOptions(
            id -> id.startsWith("kaleidoscope_world_liquor:")
                    || id.startsWith("kaleidoscope_twilight:")
                    || id.startsWith("smc:")
                    || id.startsWith("show:kaleidoscope_tavern/drink/kaleidoscope_world_liquor/"),
            TWILIGHT_FOODS::contains,
            List.of("configuration/world_liquor/cocktail_ingredients.yml"));

    public static void main(String[] args) throws Exception {
        Path archive = Path.of(args[0]);
        Path root = Files.createTempDirectory("worldliquor-item-labels-");
        try (var zip = new ZipFile(archive.toFile())) {
            // Standalone pack invariants: no shadowed tavern configs, no dead mappings, no twilight lang JSON collision, no duplicate milk_flowing.png
            check(zip.getEntry("configuration/furniture/decorations.yml") == null, "no shadowed decorations.yml");
            check(zip.getEntry("configuration/world_liquor/stool_leaf_states.yml") == null, "no dead stool_leaf_states.yml");
            check(zip.getEntry("resourcepack/assets/kaleidoscope_twilight/lang/en_us.json") == null, "no twilight en_us.json collision");
            check(zip.getEntry("resourcepack/assets/kaleidoscope_twilight/lang/zh_cn.json") == null, "no twilight zh_cn.json collision");
            check(zip.getEntry("resourcepack/assets/kaleidoscope_world_liquor/textures/block/milk_flowing.png") == null, "no duplicate milk_flowing.png");
            check(zip.getEntry("configuration/world_liquor/twilight_lang.yml") != null, "has twilight_lang.yml");
            check(zip.getEntry("configuration/world_liquor/cabinet_additions.yml") != null, "has cabinet_additions.yml");
            check(zip.getEntry("configuration/world_liquor/shaker_recipes.yml") != null, "has shaker_recipes.yml");
            check(zip.getEntry("configuration/world_liquor/effect_icons.yml") != null, "has effect_icons.yml");
            check(zip.getEntry("configuration/world_liquor/category.yml") != null, "has category.yml");
            check(zip.getEntry("pack.yml") != null, "has pack.yml");

            var paths = List.of(DRINKS, "configuration/world_liquor/cocktails_121.yml", "configuration/world_liquor/freezer.yml");
            for (String path : paths) {
                Files.createDirectories(root.resolve(path).getParent());
                Files.copy(zip.getInputStream(zip.getEntry(path)), root.resolve(path));
            }
            checkDrinkProperties(root.resolve(DRINKS), 19, false);
            checkDrinkProperties(root.resolve("configuration/world_liquor/cocktails_121.yml"), 7, true);
            check(ItemLabels.migrate(root, Files.newInputStream(archive), OPTIONS) == 0, "fresh install");
            for (String path : paths) {
                check(Arrays.equals(Files.readAllBytes(root.resolve(path)), zip.getInputStream(zip.getEntry(path)).readAllBytes()), path);
            }
            try (var files = Files.walk(root)) {
                check(files.noneMatch(p -> p.toString().endsWith(".bak")), "unexpected fresh backup");
            }

            FriendsDrinkTest.verify(zip, root.resolve("providers"));

            Path drinks = root.resolve(DRINKS);
            Files.writeString(drinks, """
                    items:
                      kaleidoscope_world_liquor:cola:
                        data:
                          item_name: Custom
                          components:
                            minecraft:food: {nutrition: 0, saturation: 0.0, can_always_eat: true}
                            minecraft:consumable: {animation: drink, consume_seconds: 1.6, sound: custom:sip}
                          use_remainder: {id: custom:cup}
                    """);
            check(ItemLabels.migrate(root, Files.newInputStream(archive), OPTIONS) == 1, "legacy drink");
            String output = Files.readString(drinks);
            Node data = at(load(yaml(), output), "items", "kaleidoscope_world_liquor:cola", "data");
            Node components = child(data, "components");
            Node modern = child(components, "$$>=1.21.2");
            check(child(data, "use_remainder") == null && child(components, "minecraft:consumable") == null
                    && child(components, "minecraft:food") == null, "unguarded copy");
            check("custom:sip".equals(((ScalarNode) at(modern, "minecraft:consumable", "sound")).getValue()), "custom sound");
            check("custom:cup".equals(((ScalarNode) at(data, "$$>=1.21.2", "use_remainder", "id")).getValue()), "custom remainder");
            check(child(modern, "minecraft:food") != null, "modern food");
            check(at(components, "$$<1.21.2", "minecraft:food", "effects") instanceof SequenceNode, "legacy effects");
            check(ItemLabels.migrate(root, Files.newInputStream(archive), OPTIONS) == 0 && output.equals(Files.readString(drinks)), "second pass");
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        System.out.println("WORLD_LIQUOR_ITEM_LABELS_TEST_PASS");
    }

    private static void checkDrinkProperties(Path file, int count, boolean directional) throws Exception {
        Map<String, Object> root = yaml().load(Files.readString(file));
        var blocks = (Map<?, ?>) root.get("blocks");
        check(blocks.size() == count, file + " drink count");
        if (!directional) check(blocks.containsKey("smc:ice_tea"), "fallback drink namespace");
        for (var entry : blocks.entrySet()) {
            var states = (Map<?, ?>) ((Map<?, ?>) entry.getValue()).get("states");
            var props = (Map<?, ?>) states.get("properties");
            check(props.size() == (directional ? 2 : 1)
                    && Map.of("type", "boolean", "default", false).equals(props.get("waterlogged"))
                    && (!directional || Map.of("type", "4-direction", "default", "north").equals(props.get("facing"))),
                    "drink state contract: " + entry.getKey());
        }
    }

    private static Node at(Node node, String... keys) throws Exception {
        for (String key : keys) {
            node = child(node, key);
        }
        return node;
    }

    private static void check(boolean ok, String label) {
        if (!ok) {
            throw new AssertionError(label);
        }
    }
}
