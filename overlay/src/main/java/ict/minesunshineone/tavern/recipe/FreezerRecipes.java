package ict.minesunshineone.tavern.recipe;

import ict.minesunshineone.kaleidoscope.plugin.RetainingSectionParser;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import ict.minesunshineone.kaleidoscope.recipe.IngredientSelectors;
import org.bukkit.event.*;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import net.momirealms.craftengine.core.plugin.CraftEngine;

public final class FreezerRecipes extends RetainingSectionParser implements Listener {
    private record Anchor(String fluid, int count) { }
    private record Snapshot(long version, Map<Anchor, List<FreezerRecipe>> byInput, List<FreezerRecipe> all) { }
    private final LoadingStage stage = new LoadingStage("tavern world liquor freezer recipes");
    private final AddonPlugin plugin;
    private final Map<String, FreezerRecipe> pending = new LinkedHashMap<>();
    private volatile Snapshot snapshot = new Snapshot(0, Map.of(), List.of());
    private volatile List<FreezerRecipe> sources=List.of();
    private boolean failed;
    public FreezerRecipes(AddonPlugin plugin) { this.plugin = plugin;plugin.getServer().getPluginManager().registerEvents(this,plugin); }
    @Override public Key type() { return Key.of("kaleidoscope_tavern:freezer_recipes"); }
    @Override public String[] sectionId() { return new String[]{type().asString()}; }
    @Override public LoadingStage loadingStage() { return stage; }
    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.ITEM); }
    @Override public int count() { return pending.size(); }
    @Override public void preProcess() { pending.clear(); clearIdToPath(); failed = false; }
    @Override public void setErrorHandler(Consumer<ResourceException> handler) { super.setErrorHandler(error -> { failed = true; handler.accept(error); }); }
    @Override protected void parseSection(Pack pack, Path path, Key id, ConfigSection data) {

        List<Set<String>> groups = data.getStringList("ingredients").stream().map(IngredientSelectors::parse).toList();
        Set<String> carriers = new HashSet<>();for(String value:data.getStringList("carriers"))carriers.addAll(IngredientSelectors.parse(value));
        pending.put(id.asString(), new FreezerRecipe(id.asString(), data.getNonNullIdentifier("fluid").asString(), data.getInt("amount",1000), groups,
                data.getNonNullIdentifier("result").asString(), data.getInt("count",1), data.getInt("ticks",1200), data.getNonNullIdentifier("texture").asString(), carriers));
    }
    @Override public void postProcess() {
        if (failed) { plugin.getLogger().warning("Freezer recipe reload failed; retaining previous recipes."); return; }
        var source=List.copyOf(pending.values());Snapshot resolved=resolve(source);sources=source;snapshot=resolved;
    }
    private Snapshot resolve(List<FreezerRecipe> source) {
        var selectors=IngredientSelectors.ce();var active=new ArrayList<FreezerRecipe>();
        for(var recipe:source){var groups=selectors.resolve(recipe.ingredients());var carriers=selectors.resolve(recipe.carriers());
            if(groups.stream().anyMatch(Set::isEmpty)||!recipe.carriers().isEmpty()&&carriers.isEmpty())continue;
            active.add(new FreezerRecipe(recipe.id(),recipe.fluid(),recipe.amount(),groups,recipe.result(),recipe.count(),recipe.ticks(),recipe.texture(),carriers));}
        Map<Anchor,List<FreezerRecipe>> byInput = new HashMap<>();
        for (FreezerRecipe recipe : active) byInput.computeIfAbsent(new Anchor(recipe.fluid(),recipe.ingredients().size()), unused -> new ArrayList<>()).add(recipe);
        byInput.replaceAll((anchor, recipes) -> List.copyOf(recipes));
        return new Snapshot(snapshot.version + 1, Map.copyOf(byInput), List.copyOf(active));
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void nativeReload(ServerResourcesReloadedEvent event) {
        if(CraftEngine.instance().isReloading())return;
        try{snapshot=resolve(sources);}catch(RuntimeException error){plugin.getLogger().log(java.util.logging.Level.WARNING,"Freezer tags failed to reload; previous recipes retained",error);}
    }
    public long version() { return snapshot.version; }
    public List<FreezerRecipe> all() { return snapshot.all; }
    public FreezerRecipe match(String fluid, int amount, List<String> inputs) {
        for (FreezerRecipe recipe : snapshot.byInput.getOrDefault(new Anchor(fluid, inputs.size()), List.of())) if (recipe.matches(fluid, amount, inputs)) return recipe;
        return null;
    }
}
