package ict.minesunshineone.worldliquor;

import ict.minesunshineone.worldliquor.block.WorldLiquorGlassware;
import ict.minesunshineone.worldliquor.compat.GlasswareCarrierMigration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

import static ict.minesunshineone.worldliquor.compat.YamlNodes.yaml;

/** Run against the shipped drink definitions, not a second list of glass IDs. */
final class GlasswareCarrierMigrationTest {
    private static final String FILE = "configuration/world_liquor/cocktails_121.yml";
    private static final String DRY = WorldLiquorGlassware.carrier(false);
    private static final String WET = WorldLiquorGlassware.carrier(true);
    private static final String BARRIER = "minecraft:barrier";
    private static final String PALE_OAK = "minecraft:pale_oak_slab[type=double,waterlogged=true]";
    private static final String SLAB = "minecraft:oxidized_cut_copper_slab[type=double,waterlogged=";

    static void run() throws IOException {
        String current = bundledConfig();
        String seven = current.replace(DRY, SLAB + "false]").replace(WET, SLAB + "true]");
        String six = withoutGlass(current, "highball");
        verify("current", current, current, 0);
        verify("seven slabs", seven, current, 7);
        verify("six legacy", six.replace(DRY, BARRIER).replace(WET, PALE_OAK), six, 6);
        String mixed = seven.replaceFirst(Pattern.quote(SLAB + "false]"), DRY)
                .replaceFirst(Pattern.quote(SLAB + "true]"), WET);
        verify("one already current", mixed, current, 6);
        unchanged("wrong six", withoutGlass(seven, "jerk"));
        unchanged("duplicate", seven.replace("kaleidoscope_world_liquor:jerk:", "kaleidoscope_world_liquor:highball:"));
        // A later custom pair must prevent writes to the earlier, eligible glasses too.
        int lastWet = seven.lastIndexOf(SLAB + "true]");
        unchanged("custom wet", seven.substring(0, lastWet) + "custom:wet" + seven.substring(lastWet + (SLAB + "true]").length()));
        unchanged("half migrated", seven.replace(SLAB + "false]", DRY));
        unchanged("mixed legacy pair", seven.replace(SLAB + "false]", BARRIER));
    }

    private static String bundledConfig() throws IOException {
        try (var zip = new ZipInputStream(GlasswareCarrierMigrationTest.class.getResourceAsStream("/pack.zip"))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (FILE.equals(entry.getName())) return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        throw new AssertionError("Missing " + FILE);
    }

    private static String withoutGlass(String input, String name) {
        var yaml = yaml();
        Map<String, Object> root = yaml.load(input);
        for (Object section : root.values()) {
            if (section instanceof Map<?, ?> entries) entries.remove("kaleidoscope_world_liquor:" + name);
        }
        return yaml.dump(root);
    }

    private static void unchanged(String label, String input) throws IOException {
        verify(label, input, input, 0);
    }

    private static void verify(String label, String input, String expected, int count) throws IOException {
        Path pack = Files.createTempDirectory("glassware-");
        try {
            Path file = pack.resolve(FILE);
            Files.createDirectories(file.getParent());
            Files.writeString(file, input);
            int changes = GlasswareCarrierMigration.apply(pack);
            if (changes != count) throw new AssertionError(label + ": migrated " + changes + ", expected " + count);
            String output = Files.readString(file);
            if (count == 0 ? !input.equals(output) : !yaml().load(expected).equals(yaml().load(output))) {
                throw new AssertionError(label + ": unexpected configuration changes");
            }
            if (GlasswareCarrierMigration.apply(pack) != 0 || !output.equals(Files.readString(file))) {
                throw new AssertionError(label + ": not idempotent");
            }
            try (var files = Files.list(file.getParent())) {
                var backups = files.filter(p -> p.toString().endsWith(".bak")).toList();
                if (backups.size() != (count == 0 ? 0 : 1)
                        || (count > 0 && !input.equals(Files.readString(backups.getFirst())))) {
                    throw new AssertionError(label + ": unexpected backup");
                }
            }
        } finally {
            try (var files = Files.walk(pack)) {
                for (var path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
