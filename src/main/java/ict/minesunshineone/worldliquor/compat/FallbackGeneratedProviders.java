package ict.minesunshineone.worldliquor.compat;

import net.momirealms.craftengine.core.pack.*;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.plugin.config.template.*;
import net.momirealms.craftengine.core.plugin.config.template.argument.*;
import net.momirealms.craftengine.core.registry.BuiltInRegistries;
import net.momirealms.craftengine.core.util.Key;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/** Optional providers may declare fallback IDs through CE factories and templates. */
public final class FallbackGeneratedProviders {
    private static final Key OPTIONAL_BLOCKS_KEY = Key.of("kaleidoscope_world_liquor:optional_blocks");
    private static final Map<String, Key> ID_KEYS = FallbackProviders.IDS.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(id -> id, Key::of));
    private static final Set<Key> IDS = Set.copyOf(ID_KEYS.values());
    private FallbackGeneratedProviders(){ }

    /** Do not impose the bundled bottle geometry on another pack's replacement block. */
    public static boolean externalBlock(String id) {
        Key key = ID_KEYS.get(id);
        if (key == null) return false;
        var parser = BuiltInRegistries.CONFIG_PARSER.getValue(OPTIONAL_BLOCKS_KEY);
        return !(parser instanceof Parser blocks) || blocks.external(key);
    }

    public static AutoCloseable install(Path root) {
        var manager = CraftEngine.instance().packManager();
        var installed = new ArrayList<Parser>(2);
        var activation = new Object();
        try {
            for (var stage : List.of(LoadingStages.ITEM, LoadingStages.BLOCK)) {
                Key type = Key.of("kaleidoscope_world_liquor:optional_" + (stage == LoadingStages.ITEM ? "items" : "blocks"));
                ConfigParser known = BuiltInRegistries.CONFIG_PARSER.getValue(type);
                Parser wrapper;
                if (known == null) {
                    ConfigParser delegate = null;
                    for (var parser : BuiltInRegistries.CONFIG_PARSER) {
                        if (parser.loadingStage() == stage) delegate = parser;
                    }
                    if (delegate == null) throw new IllegalStateException("CE optional provider parser is missing: " + stage);
                    wrapper = new Parser(delegate, type);
                    manager.unregisterConfigSectionParser(delegate);
                    if (!manager.registerConfigSectionParser(wrapper)) {
                        throw new IllegalStateException("Cannot order optional provider selection: " + stage);
                    }
                } else if (known instanceof Parser existing && known.loadingStage() == stage) {
                    wrapper = existing;
                } else {
                    throw new IllegalStateException("Another parser owns " + type);
                }
                wrapper.activate(root, activation);
                installed.add(wrapper);
            }
        } catch (RuntimeException | Error failure) {
            installed.forEach(parser -> parser.deactivate(activation));
            throw failure;
        }
        // CE 26.11 unregisters aliases only. Both parser types remain in the constant registry,
        // and the last task per stage wins. Keep forwarding instead of registering either twice.
        return () -> installed.forEach(parser -> parser.deactivate(activation));
    }
    static boolean owned(Path root,CachedConfigSection data){
        Path file=data.path.toAbsolutePath().normalize();return FallbackProviders.FILES.stream().anyMatch(name->file.equals(root.resolve(name)));
    }
    static Key resolvedId(CachedConfigSection data,String raw){
        String name=data.hasArguments()&&raw.contains("$")?ArgumentString.preParse(data.config.path(),raw).get(data.config.path(),data.arguments).toString():raw;
        return Key.withDefaultNamespace(name,data.pack.namespace());
    }
    static Set<Key> provided(Path root,List<CachedConfigSection> configurations){
        var result=new HashSet<Key>();
        for(var data:configurations){
            if(owned(root,data))continue;
            for(String raw:data.config.keySet())try{
                Key id=resolvedId(data,raw);if(!IDS.contains(id))continue;
                if(Boolean.TRUE.equals(enabled(data,raw,id)))result.add(id);
            }catch(RuntimeException invalid){/* The original parser reports invalid provider data; do not claim its ID here. */}
        }
        return Set.copyOf(result);
    }
    private static Boolean enabled(CachedConfigSection data,String raw,Key id){
        var arguments=new HashMap<String,TemplateArgument>();if(data.arguments!=null)arguments.putAll(data.arguments);
        arguments.put("__NAMESPACE__",PlainStringTemplateArgument.plain(id.namespace()));arguments.put("__ID__",PlainStringTemplateArgument.plain(id.value()));
        Object expanded=TemplateManager.INSTANCE.applyTemplates(data.config.getValue(raw),arguments);
        return expanded instanceof Map<?,?> map?ConfigSection.of(data.config.assemblePath(raw),map).getBoolean("enable",true):null;
    }
    static CachedConfigSection filter(Path root,CachedConfigSection data,Set<Key> provided){
        boolean own=owned(root,data);var entries=new LinkedHashMap<>(data.config.values());
        entries.keySet().removeIf(raw->{try{
            Key id=resolvedId(data,raw);
            if(own)return provided.contains(id);
            // CE checks duplicates before enable; disabled optional IDs must not reserve a fallback's ID.
            return IDS.contains(id)&&Boolean.FALSE.equals(enabled(data,raw,id));
        }catch(RuntimeException invalid){return false;}});
        return entries.size()==data.config.size()?data:new CachedConfigSection(data.pack,data.path,data.config.withSamePath(entries),data.arguments);
    }
    static final class Parser implements ConfigParser {
        private Path root;
        private Object activation;
        private final ConfigParser delegate;
        private final Key type;
        private final List<CachedConfigSection> configurations=new ArrayList<>();
        private Set<Key> selected;
        Parser(ConfigParser delegate, Key type) { this.delegate = delegate; this.type = type; }
        synchronized boolean external(Key id) { return selected == null || selected.contains(id); }
        synchronized void activate(Path root, Object activation) {
            if (this.activation != null) throw new IllegalStateException("Optional provider filter already active: " + type);
            this.root = root.toAbsolutePath().normalize();
            this.activation = activation;
        }
        synchronized void deactivate(Object activation) {
            if (this.activation != activation) return;
            this.activation = null;
            this.root = null;
            this.selected = null;
        }
        @Override public Key type(){return type;}
        @Override public String[] sectionId(){return delegate.sectionId();}
        @Override public LoadingStage loadingStage(){return delegate.loadingStage();}
        @Override public List<LoadingStage> dependencies(){return delegate.dependencies();}
        @Override public boolean async(){return delegate.async();}
        @Override public boolean silentIfNotExists(){return delegate.silentIfNotExists();}
        @Override public int count(){return delegate.count();}
        @Override public synchronized void addConfig(CachedConfigSection data){configurations.add(data);}
        @Override public synchronized void clearConfigs(){configurations.clear();delegate.clearConfigs();}
        @Override public void setErrorHandler(Consumer<ResourceException> handler){delegate.setErrorHandler(handler);}
        @Override public void preProcess(){if(delegate instanceof IdConfigParser ids)ids.clearIdToPath();delegate.preProcess();}
        @Override public synchronized void loadAll(){
            // Match the source mod's startup-only provider choice; pack changes take effect on restart.
            if (activation == null) {
                configurations.forEach(delegate::addConfig);
            } else {
                if (selected == null) selected = provided(root, configurations);
                for (var data : configurations) delegate.addConfig(filter(root, data, selected));
            }
            delegate.loadAll();
        }
        @Override public void postProcess(){delegate.postProcess();}
    }
}
