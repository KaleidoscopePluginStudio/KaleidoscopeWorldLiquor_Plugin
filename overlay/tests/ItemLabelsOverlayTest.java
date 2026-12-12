package ict.minesunshineone.tavern.compat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipFile;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

import static ict.minesunshineone.tavern.compat.ItemLabels.*;

/** Standalone integration check. Pass the assembled pack.zip; never use a live installation. */
public final class ItemLabelsOverlayTest {
    private static final String DRINKS = "configuration/world_liquor/drinks.yml";

    public static void main(String[] args) throws Exception {
        Path archive = Path.of(args[0]), root = Files.createTempDirectory("item-labels-overlay-");
        try (var zip = new ZipFile(archive.toFile())) {
            var paths = List.of("configuration/item/items.yml", "configuration/appliance/string_lights.yml",
                    DRINKS, "configuration/world_liquor/cocktails_121.yml", "configuration/world_liquor/freezer.yml");
            for (String path : paths) {
                Files.createDirectories(root.resolve(path).getParent());
                Files.copy(zip.getInputStream(zip.getEntry(path)), root.resolve(path));
            }
            check(migrate(root, Files.newInputStream(archive)) == 0, "fresh install");
            for (String path : paths) {
                check(Arrays.equals(Files.readAllBytes(root.resolve(path)), zip.getInputStream(zip.getEntry(path)).readAllBytes()), path);
            }
            try (var files = Files.walk(root)) {
                check(files.noneMatch(p -> p.toString().endsWith(".bak")), "unexpected fresh backup");
            }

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
            check(migrate(root, Files.newInputStream(archive)) == 1, "legacy drink");
            String output = Files.readString(drinks);
            Node data = at(load(yaml(), output), "items", "kaleidoscope_world_liquor:cola", "data");
            Node components = child(data, "components"), modern = child(components, "$$>=1.21.2");
            check(child(data, "use_remainder") == null && child(components, "minecraft:consumable") == null
                    && child(components, "minecraft:food") == null, "unguarded copy");
            check("custom:sip".equals(((ScalarNode) at(modern, "minecraft:consumable", "sound")).getValue()), "custom sound");
            check("custom:cup".equals(((ScalarNode) at(data, "$$>=1.21.2", "use_remainder", "id")).getValue()), "custom remainder");
            check(child(modern, "minecraft:food") != null, "modern food");
            check(at(components, "$$<1.21.2", "minecraft:food", "effects") instanceof SequenceNode, "legacy effects");
            check(migrate(root, Files.newInputStream(archive)) == 0 && output.equals(Files.readString(drinks)), "second pass");
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static Node at(Node node, String... keys) throws Exception {
        for (String key : keys) node = child(node, key);
        return node;
    }
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
