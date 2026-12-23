package ict.minesunshineone.worldliquor.compat;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

/** Comment-preserving SnakeYAML AST helpers for World Liquor pack migrations. */
public final class YamlNodes {
    private YamlNodes() { }

    public static Yaml yaml() {
        LoaderOptions loader = new LoaderOptions();
        loader.setProcessComments(true);
        DumperOptions dumper = new DumperOptions();
        dumper.setProcessComments(true);
        return new Yaml(new SafeConstructor(loader), new Representer(dumper), dumper, loader);
    }

    public static Node load(Yaml yaml, String value) throws IOException {
        try {
            return yaml.compose(new StringReader(value));
        } catch (MarkedYAMLException error) {
            throw new IOException("Invalid YAML" + location(error.getProblemMark()) + ": " + error.getProblem(), error);
        } catch (YAMLException | IllegalArgumentException error) {
            throw new IOException("Invalid YAML configuration; original retained: " + error.getMessage(), error);
        }
    }

    static String location(Mark mark) {
        return mark == null ? "" : ":" + (mark.getLine() + 1) + ":" + (mark.getColumn() + 1);
    }

    public static Node child(Node parent, String name) throws IOException {
        if (!(parent instanceof MappingNode map)) {
            return null;
        }
        Node found = null;
        for (NodeTuple pair : map.getValue()) {
            if (pair.getKeyNode() instanceof ScalarNode key && key.getValue().equals(name)) {
                if (found != null) {
                    throw new IOException("Duplicate configuration key: " + name + location(key.getStartMark()));
                }
                found = pair.getValueNode();
            }
        }
        return found;
    }

    public static MappingNode copy(MappingNode node) {
        MappingNode copy = new MappingNode(node.getTag(), new ArrayList<>(node.getValue()), node.getFlowStyle());
        copy.setBlockComments(node.getBlockComments());
        copy.setInLineComments(node.getInLineComments());
        copy.setEndComments(node.getEndComments());
        return copy;
    }

    public static void put(MappingNode map, String name, Node value) {
        var entries = map.getValue();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).getKeyNode() instanceof ScalarNode key && key.getValue().equals(name)) {
                entries.set(i, new NodeTuple(key, value));
                return;
            }
        }
        entries.add(new NodeTuple(new ScalarNode(Tag.STR, name, null, null, DumperOptions.ScalarStyle.PLAIN), value));
    }
}
