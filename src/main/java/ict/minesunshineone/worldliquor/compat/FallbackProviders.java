package ict.minesunshineone.worldliquor.compat;

import net.kaleidoscope.lib.plugin.ContentInstaller;
import net.kaleidoscope.lib.util.AtomicFiles;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.*;

/** Mirrors the source mod's startup-only optional-provider selection without deleting operator data. */
public final class FallbackProviders {
    private static final String PARKED="kaleidoscope_tavern:inactive_fallbacks";
    // A provider may supply any subset of the bottle, block and count-specific display items.
    private static final String FRIENDS_DISPLAY = "show:kaleidoscope_tavern/drink/smc/friends_drink/";
    private static final String TEA_DISPLAY = "show:kaleidoscope_tavern/drink/smc/ice_tea/";
    static final Set<String> IDS=Set.of("smc:ice_tea","smc:friends_drink",
            TEA_DISPLAY+1, TEA_DISPLAY+2, TEA_DISPLAY+3, TEA_DISPLAY+4,
            FRIENDS_DISPLAY+1, FRIENDS_DISPLAY+2, FRIENDS_DISPLAY+3, FRIENDS_DISPLAY+4,
            "kaleidoscope_twilight:liangshan_ice_cone",
            "kaleidoscope_twilight:kita_stuffed_crisp","kaleidoscope_twilight:pochi_pudding","kaleidoscope_twilight:magic_crispy_corner");
    private static final List<String> ID_NAMES = IDS.stream().map(id -> id.substring(id.indexOf(':') + 1)).toList();
    static final List<String> FILES=List.of("configuration/world_liquor/drinks.yml","configuration/world_liquor/freezer.yml");
    private record Definition(String section,String id) { }
    private record Update(Path file,byte[] before,String after,int count) { }
    private record Move(Path from,Path to) { }
    private FallbackProviders() { }

    public static boolean parkedAsset(Path pack,String entry)throws IOException {
        if(!entry.startsWith("resourcepack/assets/smc/")&&!entry.startsWith("resourcepack/assets/kaleidoscope_twilight/"))return false;
        Path root=pack.toAbsolutePath().normalize(),parked=root.resolve("inactive-fallback-assets").resolve(entry.substring("resourcepack/".length())).normalize();
        if(!parked.startsWith(root.resolve("inactive-fallback-assets")))throw new IOException("Invalid fallback asset path");
        if(!Files.isRegularFile(parked))return false;
        inside(root.toRealPath(),parked);return true;
    }

    /** Remove freshly extracted default assets when a parked copy already exists, preserving operator files. */
    public static void reconcileParkedAssets(Path pack,InputStream bundle)throws IOException {
        if(bundle==null)return;
        try(var zip=new java.util.zip.ZipInputStream(bundle)){
            if(!Files.isDirectory(pack))return;
            Path root=pack.toRealPath();
            Path parkedRoot=root.resolve("inactive-fallback-assets");
            if(!Files.isDirectory(parkedRoot))return;
            java.util.zip.ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                if(entry.isDirectory())continue;
                String name=entry.getName();
                if(!name.startsWith("resourcepack/assets/smc/")&&!name.startsWith("resourcepack/assets/kaleidoscope_twilight/"))continue;
                Path relative=Path.of(name.substring("resourcepack/".length()));
                Path parked=parkedRoot.resolve(relative).normalize();
                Path live=root.resolve(name).normalize();
                if(!parked.startsWith(parkedRoot)||!live.startsWith(root))throw new IOException("Invalid fallback asset path");
                if(!Files.isRegularFile(parked)||!Files.isRegularFile(live))continue;
                inside(root,parked);inside(root,live);
                byte[] bundled=zip.readNBytes(8_388_609);
                if(bundled.length<=8_388_608&&Arrays.equals(Files.readAllBytes(live),bundled)){
                    Files.delete(live);
                }
            }
        }
    }

    public static int apply(Path pack)throws IOException {
        return apply(pack, java.util.logging.Logger.getLogger(FallbackProviders.class.getName())::warning);
    }

    public static int apply(Path pack, Consumer<String> warning) throws IOException {
        Path root = pack.toRealPath();
        Set<Definition> provided = new HashSet<>();
        List<Path> assets = new ArrayList<>();
        try (var folders = Files.list(root.getParent())) {
            for (Path folder : folders.sorted().toList()) {
                if (!Files.isDirectory(folder) || folder.getFileName().toString().startsWith(".")) continue;
                try {
                    if (!folder.toRealPath().equals(root)) scanPack(folder, provided, assets, warning);
                } catch (IOException | UncheckedIOException error) {
                    warning.accept("Skipping external fallback pack " + folder.resolve("pack.yml") + ": " + error.getMessage());
                }
            }
        }
        // Prepare every configuration before writing any of them; malformed/conflicting data stays untouched.
        List<Update> updates=new ArrayList<>();
        for(String relative:FILES) {
            Path logical=root.resolve(relative);
            if(!Files.exists(logical))continue;
            Path file=inside(root,logical);
            try {
                byte[] before = bytes(file);
                Node node = load(yaml(), new String(before, StandardCharsets.UTF_8));
                validate(node, new IdentityHashMap<>());
                if (!(node instanceof MappingNode document)) throw new IOException("Fallback configuration must be a map");
                int count = select(document, provided);
                if (count == 0) continue;
                var writer = new StringWriter();
                yaml().serialize(document, writer);
                updates.add(new Update(file, before, writer.toString(), count));
            } catch (IOException | YAMLException error) {
                throw new IOException(file + ": " + error.getMessage(), error);
            }
        }
        List<Move> moves=assetMoves(root,assets);
        int changed=0;
        for(Update update:updates) {save(root,update);changed+=update.count;}
        for(Move move:moves) {
            Files.createDirectories(move.to.getParent());inside(root,move.to.getParent());
            Files.move(move.from,move.to);changed++;
        }
        return changed;
    }

    // External files are read-only hints. CE merges repeated maps and resolves templates and
    // version selectors itself; only our two rewrite targets require strict tree validation.
    private static void scanPack(Path folder, Set<Definition> provided, List<Path> assets,
                                 Consumer<String> warning) throws IOException {
        Path meta = folder.resolve("pack.yml");
        Node metadata = Files.isRegularFile(meta) ? load(yaml(), new String(bytes(meta), StandardCharsets.UTF_8)) : null;
        if (!enabled(child(metadata, "enable"), true)) return;
        String namespace = child(metadata, "namespace") instanceof ScalarNode value
                ? value.getValue() : folder.getFileName().toString();
        Node selected = child(metadata, "subpacks");
        scanFolder(folder, namespace, provided, assets, warning);
        if (!(selected instanceof MappingNode subpacks)) return;
        Path base = folder.resolve("subpacks");
        for (NodeTuple pair : subpacks.getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode name) || !enabled(pair.getValueNode(), false)) continue;
            Path subpack;
            try {
                subpack = base.resolve(name.getValue()).normalize();
            } catch (InvalidPathException error) {
                warning.accept(meta + location(name.getStartMark()) + ": " + error.getMessage());
                continue;
            }
            if (!subpack.startsWith(base) || subpack.equals(base)) {
                warning.accept(meta + location(name.getStartMark()) + ": ignoring invalid subpack " + name.getValue());
                continue;
            }
            scanFolder(subpack, namespace, provided, assets, warning);
        }
    }

    private static void scanFolder(Path folder, String namespace, Set<Definition> provided, List<Path> assets,
                                   Consumer<String> warning) {
        assets.add(folder.resolve("resourcepack"));
        Path configs = folder.resolve("configuration");
        if (!Files.isDirectory(configs)) return;
        try (var files = Files.walk(configs)) {
            for (Path file : files.filter(Files::isRegularFile).filter(FallbackProviders::yamlFile).sorted().toList()) {
                try {
                    String text = new String(bytes(file), StandardCharsets.UTF_8);
                    // Escaped keys and generated IDs are still handled by the CE parser at load time.
                    if (ID_NAMES.stream().noneMatch(text::contains)) continue;
                    definitions(load(yaml(), text), namespace, provided, file, warning);
                } catch (IOException error) {
                    warning.accept("Skipping external fallback configuration " + file + ": " + error.getMessage());
                }
            }
        } catch (IOException | UncheckedIOException error) {
            warning.accept("Cannot scan external fallback directory " + configs + ": " + error.getMessage());
        }
    }

    private static boolean yamlFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yml") || name.endsWith(".yaml") || name.endsWith(".json");
    }

    private static boolean enabled(Node value, boolean defaultValue) {
        if (value == null) return defaultValue;
        if (!(value instanceof ScalarNode scalar)) return false;
        return switch (scalar.getValue().toLowerCase(Locale.ROOT)) {
            case "1", "true", "yes", "on" -> true;
            default -> false;
        };
    }

    private static String section(String key){return switch(key.split("#",2)[0]){case "item","items"->"items";case "block","blocks"->"blocks";default->"";};}

    private static void definitions(Node node, String namespace, Set<Definition> result, Path file, Consumer<String> warning) {
        if (!(node instanceof MappingNode document)) return;
        Map<Definition, Boolean> candidates = new HashMap<>();
        for (NodeTuple pair : document.getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode key)) continue;
            // A deep key or conditional fragment can override an earlier literal enable flag.
            // Leave such files to the expanded parser rather than parking a fallback prematurely.
            if (key.getValue().startsWith("$$") || key.getValue().contains("::")) return;
            String section = section(key.getValue());
            if (section.isEmpty() || !(pair.getValueNode() instanceof MappingNode entries)) continue;
            for (NodeTuple entry : entries.getValue()) {
                if (!(entry.getKeyNode() instanceof ScalarNode id)) continue;
                if (id.getValue().startsWith("$$") || id.getValue().contains("::")) return;
                String qualified = id.getValue().contains(":") ? id.getValue() : namespace + ":" + id.getValue();
                if (!IDS.contains(qualified)) continue;
                Definition definition = new Definition(section, qualified);
                if (candidates.containsKey(definition)) {
                    // CE may merge multiple fragments of the same definition, including its enable flag.
                    candidates.put(definition, false);
                    warning.accept(file + location(id.getStartMark()) + ": repeated " + section + "." + qualified + "; deferring to CraftEngine");
                } else {
                    candidates.put(definition, staticProvider(entry.getValueNode(), file, qualified, warning));
                }
            }
        }
        candidates.forEach((definition, active) -> { if (active) result.add(definition); });
    }

    private static boolean staticProvider(Node node, Path file, String id, Consumer<String> warning) {
        if (!(node instanceof MappingNode entry)) return false;
        Node flag = null;
        for (NodeTuple pair : entry.getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode key)) continue;
            String name = key.getValue();
            if (name.startsWith("$$") || name.contains("::") || name.equals("template") || name.equals("templates")) return false;
            if (!name.equals("enable")) continue;
            if (flag != null) {
                warning.accept(file + location(key.getStartMark()) + ": repeated " + id + ".enable; deferring to CraftEngine");
                return false;
            }
            flag = pair.getValueNode();
        }
        return enabled(flag, true);
    }

    private static int select(MappingNode document,Set<Definition> provided)throws IOException {
        Node previous=child(document,PARKED);
        if(previous!=null&&!(previous instanceof MappingNode))throw new IOException("Invalid parked fallback definitions");
        MappingNode parked=previous==null?mapping():copy((MappingNode)previous);
        int changed=0;
        Set<String> sections=new LinkedHashSet<>();
        for(MappingNode map:List.of(document,parked))for(NodeTuple pair:map.getValue())if(pair.getKeyNode() instanceof ScalarNode key&&!section(key.getValue()).isEmpty())sections.add(key.getValue());
        for(String section:sections) {
            Node activeNode=child(document,section),inactiveNode=child(parked,section);
            if(activeNode!=null&&!(activeNode instanceof MappingNode)||inactiveNode!=null&&!(inactiveNode instanceof MappingNode))
                throw new IOException("Invalid fallback section: "+section);
            MappingNode active=activeNode==null?mapping():copy((MappingNode)activeNode);
            MappingNode inactive=inactiveNode==null?mapping():copy((MappingNode)inactiveNode);
            int sectionChanges=0;
            for(String id:IDS.stream().sorted().toList()) {
                Node current=child(active,id),saved=child(inactive,id);
                if(current!=null&&saved!=null)throw new IOException("Both active and parked fallback exist: "+section+"."+id);
                if(provided.contains(new Definition(section(section),id))&&current!=null) {move(active,inactive,id);sectionChanges++;}
                else if(!provided.contains(new Definition(section(section),id))&&saved!=null) {move(inactive,active,id);sectionChanges++;}
            }
            if(sectionChanges==0)continue;
            put(document,section,active);
            if(inactive.getValue().isEmpty())remove(parked,section);else put(parked,section,inactive);
            changed+=sectionChanges;
        }
        if(changed>0){if(parked.getValue().isEmpty())remove(document,PARKED);else put(document,PARKED,parked);}
        return changed;
    }

    private static List<Move> assetMoves(Path root,List<Path> external)throws IOException {
        Path live=root.resolve("resourcepack"),parked=root.resolve("inactive-fallback-assets");
        Set<Path> candidates=new TreeSet<>();
        for(Path base:List.of(live,parked))for(String namespace:List.of("smc","kaleidoscope_twilight")) {
            Path directory=base.resolve("assets").resolve(namespace);
            if(!Files.isDirectory(directory))continue;
            try(var files=Files.walk(directory)){for(Path file:files.filter(Files::isRegularFile).toList())candidates.add(base.relativize(file));}
        }
        List<Move> moves=new ArrayList<>();
        for(Path relative:candidates) {
            Path current=live.resolve(relative),saved=parked.resolve(relative);
            if(Files.exists(current)&&Files.exists(saved))throw new IOException("Both active and parked fallback asset exist: "+relative);
            boolean supplied=external.stream().anyMatch(base->Files.isRegularFile(base.resolve(relative)));
            Path from=supplied?current:saved,to=supplied?saved:current;
            if(!Files.exists(from))continue;
            inside(root,from);
            if(Files.isSymbolicLink(from))throw new IOException("Fallback asset is a symbolic link: "+from);
            Path ancestor=to.getParent();while(!Files.exists(ancestor))ancestor=ancestor.getParent();inside(root,ancestor);
            moves.add(new Move(from,to));
        }
        return moves;
    }

    private static MappingNode mapping(){return new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK);}
    private static void move(MappingNode from,MappingNode to,String name) {
        NodeTuple entry=from.getValue().stream().filter(pair->pair.getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name)).findFirst().orElseThrow();
        from.getValue().remove(entry);to.getValue().add(entry);
    }
    private static void remove(MappingNode map,String name){map.getValue().removeIf(pair->pair.getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name));}
    private static Path inside(Path root,Path path)throws IOException {
        Path resolved=path.toRealPath();if(!resolved.startsWith(root))throw new IOException("Fallback path escapes content pack: "+path);return resolved;
    }
    private static byte[] bytes(Path path)throws IOException {
        try(var input=Files.newInputStream(path)) {
            byte[] bytes=input.readNBytes(8_388_609);
            if(bytes.length>8_388_608)throw new IOException("Oversized fallback configuration: "+path);
            return bytes;
        }
    }
    private static void validate(Node node,IdentityHashMap<Node,Boolean> visited)throws IOException {
        if(node==null)return;
        if(visited.containsKey(node)){if(visited.get(node))throw new IOException("Recursive fallback configuration" + location(node.getStartMark()));return;}
        visited.put(node,true);
        if(node instanceof MappingNode map) {
            Set<String> keys=new HashSet<>();
            for(NodeTuple pair:map.getValue()) {
                if (!(pair.getKeyNode() instanceof ScalarNode key))
                    throw new IOException("Non-scalar fallback key" + location(pair.getKeyNode().getStartMark()));
                if (!keys.add(key.getValue()))
                    throw new IOException("Duplicate fallback key '" + key.getValue() + "'" + location(key.getStartMark()));
                validate(pair.getValueNode(),visited);
            }
        }else if(node instanceof SequenceNode list)for(Node value:list.getValue())validate(value,visited);
        visited.put(node,false);
    }
    private static void save(Path root,Update update)throws IOException {
        String hash;
        try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(update.before)).substring(0,16);}
        catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path file=update.file,backup=file.resolveSibling(file.getFileName()+".pre-fallback-provider-"+hash+".bak");
        if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),update.before))throw new IOException("Conflicting fallback-provider backup: " + backup);}
        else Files.write(backup,update.before,StandardOpenOption.CREATE_NEW);
        byte[] after=update.after.getBytes(StandardCharsets.UTF_8);
        Path temporary=Files.createTempFile(file.getParent(),"fallback-provider-",".tmp");
        try {
            Files.write(temporary,after);
            if(!Arrays.equals(Files.readAllBytes(file),update.before))throw new IOException("Fallback configuration changed during selection: " + file);
            AtomicFiles.moveReplace(temporary,file);
        } finally {Files.deleteIfExists(temporary);}
        ContentInstaller.recordMigration(root,file,update.before,after);
    }
}
