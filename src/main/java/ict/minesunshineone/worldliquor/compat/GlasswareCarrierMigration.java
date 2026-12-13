package ict.minesunshineone.worldliquor.compat;

import ict.minesunshineone.worldliquor.block.WorldLiquorGlassware;
import net.kaleidoscope.lib.plugin.ContentInstaller;
import net.kaleidoscope.lib.util.AtomicFiles;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.ScalarNode;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;

import static ict.minesunshineone.worldliquor.compat.YamlNodes.child;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.copy;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.load;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.put;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.yaml;

/** Migrate only the six exact legacy dry/wet carrier pairs, or leave the whole file unchanged. */
public final class GlasswareCarrierMigration {
    private GlasswareCarrierMigration() { }

    public static int apply(Path pack) throws IOException {
        var target = pack.resolve("configuration/world_liquor/cocktails_121.yml");
        if (!Files.exists(target)) return 0;
        var file = target.toRealPath();
        var packRoot = pack.toRealPath();
        if (!file.startsWith(packRoot)) throw new IOException("Glassware configuration points outside the pack");
        byte[] before = Files.readAllBytes(file);
        var yaml = yaml();
        var root = load(yaml, new String(before, StandardCharsets.UTF_8));
        if (!(child(root, "blocks") instanceof MappingNode blocks)) return 0;
        var changes = new ArrayList<Change>();
        var cups = new HashSet<String>();
        for (var entry : blocks.getValue()) {
            if (!(entry.getKeyNode() instanceof ScalarNode key) || !WorldLiquorGlassware.isFixedSourceGlass(key.getValue())) continue;
            String id = key.getValue();
            if (!cups.add(id) || !(entry.getValueNode() instanceof MappingNode block)) return 0;
            if (!(child(child(block, "behavior"), "type") instanceof ScalarNode behavior)
                    || !"kaleidoscope_tavern:drink".equals(behavior.getValue())) return 0;
            if (!(child(block, "states") instanceof MappingNode states)
                    || !(child(states, "appearances") instanceof MappingNode map) || map.getValue().size() != 2) return 0;
            var updatedMap = copy(map);
            int changed = 0;
            for (boolean wet : List.of(false, true)) {
                var appearance = child(map, Boolean.toString(wet));
                if (!(appearance instanceof MappingNode options) || options.getValue().size() != 2
                        || !(child(options, "transparent") instanceof ScalarNode transparent) || !"true".equals(transparent.getValue())
                        || !(child(options, "state") instanceof ScalarNode state)) return 0;
                var legacy = wet ? "minecraft:pale_oak_slab[type=double,waterlogged=true]" : "minecraft:barrier";
                String slab = "minecraft:oxidized_cut_copper_slab[type=double,waterlogged=" + wet + "]";
                if (state.getValue().equals(legacy) || state.getValue().equals(slab)) {
                    var next = copy(options);
                    put(next, "state", load(yaml, WorldLiquorGlassware.carrier(wet)));
                    put(updatedMap, Boolean.toString(wet), next);
                    changed++;
                } else if (!state.getValue().equals(WorldLiquorGlassware.carrier(wet))) return 0;
            }
            if (changed == 1) return 0;
            if (changed == 2) {
                var updatedStates = copy(states);
                put(updatedStates, "appearances", updatedMap);
                var updatedBlock = copy(block);
                put(updatedBlock, "states", updatedStates);
                changes.add(new Change(id, updatedBlock));
            }
        }
        if (cups.size() != 6 || changes.isEmpty()) return 0;
        var updatedBlocks = copy(blocks);
        for (var change : changes) put(updatedBlocks, change.id, change.block);
        put((MappingNode) root, "blocks", updatedBlocks);
        var output = new StringWriter();
        yaml.serialize(root, output);
        save(packRoot, file, before, output.toString());
        return changes.size();
    }

    private record Change(String id, MappingNode block) { }

    private static void save(Path packRoot, Path file, byte[] before, String content) throws IOException {
        String hash;
        try { hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0, 16); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
        var backup = file.resolveSibling(file.getFileName() + ".pre-glass-carriers-" + hash + ".bak");
        if (Files.exists(backup)) {
            if (!Arrays.equals(before, Files.readAllBytes(backup))) throw new IOException("Conflicting glassware carrier backup");
        } else Files.write(backup, before, StandardOpenOption.CREATE_NEW);
        byte[] after = content.getBytes(StandardCharsets.UTF_8);
        var temp = Files.createTempFile(file.getParent(), "glass-carriers-", ".tmp");
        try {
            Files.write(temp, after);
            if (!Arrays.equals(before, Files.readAllBytes(file))) throw new IOException("Glassware configuration changed during migration");
            AtomicFiles.moveReplace(temp, file);
        } finally { Files.deleteIfExists(temp); }
        ContentInstaller.recordMigration(packRoot, file, before, after);
    }
}
