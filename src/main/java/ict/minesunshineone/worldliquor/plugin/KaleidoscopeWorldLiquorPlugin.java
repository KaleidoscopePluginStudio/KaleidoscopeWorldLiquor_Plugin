package ict.minesunshineone.worldliquor.plugin;

import ict.minesunshineone.tavern.api.ItemLabelRule;
import ict.minesunshineone.tavern.api.TapSink;
import ict.minesunshineone.tavern.compat.ItemLabels;
import ict.minesunshineone.tavern.compat.SourceDrinkEffectProfiles;
import ict.minesunshineone.tavern.effect.TavernEffects;
import ict.minesunshineone.tavern.item.DrinkTooltipText;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.worldliquor.block.FixedChairExtension;
import ict.minesunshineone.worldliquor.block.GlasswareClientShapes;
import ict.minesunshineone.worldliquor.block.WorldLiquorGlassware;
import ict.minesunshineone.worldliquor.block.behavior.FreezerBehavior;
import ict.minesunshineone.worldliquor.block.behavior.FreezerEvents;
import ict.minesunshineone.worldliquor.block.behavior.FreezerNative;
import ict.minesunshineone.worldliquor.block.entity.FreezerController;
import ict.minesunshineone.worldliquor.block.entity.WorldLiquorChairSeat;
import ict.minesunshineone.worldliquor.command.BrewCommand;
import ict.minesunshineone.worldliquor.compat.FallbackGeneratedProviders;
import ict.minesunshineone.worldliquor.compat.FallbackProviders;
import ict.minesunshineone.worldliquor.compat.FixedChairMigration;
import ict.minesunshineone.worldliquor.compat.FixedChairWaterProperty;
import ict.minesunshineone.worldliquor.compat.GlasswareCarrierMigration;
import ict.minesunshineone.worldliquor.effect.Beheading;
import ict.minesunshineone.worldliquor.effect.WorldLiquorEffectManager;
import ict.minesunshineone.worldliquor.item.BrewAccelerator;
import ict.minesunshineone.worldliquor.item.WorldLiquorBlockHud;
import ict.minesunshineone.worldliquor.loot.LuckLoot;
import ict.minesunshineone.worldliquor.recipe.FreezerRecipes;
import ict.minesunshineone.worldliquor.recipe.WorldLiquorRecipeHub;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kaleidoscope.lib.consumption.ConsumptionGuards;
import net.kaleidoscope.lib.hud.BlockHudService;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.recipe.RecipeHub;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.behavior.BlockBehaviors;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.WorldEvents;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

/**
 * Standalone CraftEngine addon plugin for Kaleidoscope World Liquor.
 * Depends on {@link KaleidoscopeTavernPlugin} via public extension APIs without shadowing Tavern files.
 */
public final class KaleidoscopeWorldLiquorPlugin extends AddonPlugin {
    public static final int COLOR_BROWN = 0x835432;
    public static final int COLOR_ORANGE = 0xF9801D;
    public static final int COLOR_LIGHT_BLUE = 0x3AB3DA;
    public static final int COLOR_PINK = 0xF38BAA;

    private static final Set<String> TWILIGHT_FOODS = Set.of(
            "kaleidoscope_twilight:liangshan_ice_cone",
            "kaleidoscope_twilight:kita_stuffed_crisp",
            "kaleidoscope_twilight:pochi_pudding",
            "kaleidoscope_twilight:magic_crispy_corner");

    private KaleidoscopeTavernPlugin tavern;
    private WorldLiquorEffectManager effects;
    private BrewAccelerator brewAccelerator;
    private BrewCommand brewCommand;
    private LuckLoot luckLoot;
    private Beheading beheading;
    private FreezerRecipes freezerRecipes;
    private FreezerNative freezerNative;
    private GlasswareClientShapes glasswareClientShapes;
    private SourceDrinkEffectProfiles sourceDrinkEffects;

    @Override
    public String namespace() {
        return "kaleidoscope_world_liquor";
    }

    @Override
    public String commandName() {
        return "kwl";
    }

    @Override
    protected java.util.List<String> requiredBlockPaths() {
        return java.util.List.of("highball", "freezer", "oak_bar_cabinet", "oak_glass_bar_cabinet", "absolut_vodka");
    }

    @Override
    protected int requiredLibApiLevel() {
        return 3;
    }

    @Override
    protected boolean useManagedContentInstaller() {
        return true;
    }

    @Override
    protected boolean registerWorkstationSystem() {
        return false;
    }

    @Override
    public WorldLiquorEffectManager effects() {
        return this.effects;
    }

    public KaleidoscopeTavernPlugin tavern() {
        return this.tavern;
    }

    public FreezerRecipes freezerRecipes() {
        return this.freezerRecipes;
    }

    public BrewAccelerator brewAccelerator() {
        return this.brewAccelerator;
    }

    @Override
    protected boolean skipBundledPackEntry(Path pack, String entry) throws IOException {
        return FallbackProviders.parkedAsset(pack, entry);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        Path packDir = getDataFolder().toPath().getParent().resolve("CraftEngine/resources/" + namespace());
        try {
            FallbackProviders.reconcileParkedAssets(packDir, getResource("pack.zip"));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot reconcile parked optional fallback assets", error);
        }
        FixedChairWaterProperty.register();
        try {
            int chairs = FixedChairMigration.apply(packDir);
            if (chairs > 0) {
                getLogger().info("Migrated " + chairs + " fixed chair schemas; retained legacy water state tokens and backed up the configuration.");
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot migrate fixed chair schemas; original configuration retained", error);
        }
        try {
            this.sourceDrinkEffects = SourceDrinkEffectProfiles.load(
                    packDir,
                    getResource("pack.zip"),
                    Set.of("configuration/world_liquor/drinks.yml"));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read the built-in World Liquor drink effect schema", error);
        }
        ConsumptionGuards.register(namespace(), getName());
        try {
            int count = GlasswareCarrierMigration.apply(packDir);
            if (count > 0) {
                getLogger().info("Reserved distinct client carriers for " + count + " existing glassware definitions; original configuration backed up.");
            }
        } catch (IOException error) {
            getLogger().log(Level.WARNING, "Glassware carrier migration skipped; original configuration retained", error);
        }
    }

    @Override
    protected void registerCommands() {
        this.brewCommand = new BrewCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register("ktbrew", "世界名酒酒桶酿造管理", List.of("brew"), this.brewCommand);
            event.registrar().register(commandName(), "世界名酒管理与状态", List.of("kworldliquor"), new BasicCommand() {
                @Override
                public void execute(CommandSourceStack source, String[] args) {
                    executeCommand(source.getSender(), commandName(), args);
                }

                @Override
                public Collection<String> suggest(CommandSourceStack source, String[] args) {
                    return completeCommand(source.getSender(), args);
                }
            });
            event.registrar().register(commandName() + "recipe", "打开世界名酒配方图鉴", List.of(), new BasicCommand() {
                @Override
                public void execute(CommandSourceStack source, String[] args) {
                    openRecipeCommand(source.getSender(), args);
                }

                @Override
                public Collection<String> suggest(CommandSourceStack source, String[] args) {
                    return completeRecipeCommand(source.getSender(), args);
                }

                @Override
                public String permission() {
                    return namespace() + ".recipe.browse";
                }
            });
        });
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("brew")) {
            this.brewCommand.run(sender, Arrays.copyOfRange(args, 1, args.length));
            return true;
        }
        boolean result = super.executeCommand(sender, label, args);
        if (args.length == 0 && sender.hasPermission("kaleidoscope_world_liquor.admin")) {
            sender.sendMessage("/" + label + " brew <add|max>");
        }
        return result;
    }

    @Override
    protected List<String> completeCommand(CommandSender sender, String[] args) {
        if (args.length == 1 && sender.hasPermission("kaleidoscope_world_liquor.admin")) {
            return Stream.concat(super.completeCommand(sender, args).stream(), Stream.of("brew"))
                    .filter(value -> value.startsWith(args[0]))
                    .distinct()
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("brew")) {
            return List.copyOf(this.brewCommand.suggestions(sender, Arrays.copyOfRange(args, 1, args.length)));
        }
        return super.completeCommand(sender, args);
    }

    private void openRecipeCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission(namespace() + ".recipe.browse")) {
            sender.sendMessage("没有配方浏览权限");
            return;
        }
        if (!(sender instanceof org.bukkit.entity.Player player)) {
            sender.sendMessage("该命令仅限玩家使用");
            return;
        }
        String station = args.length > 0 ? args[0].toLowerCase(java.util.Locale.ROOT) : "";
        Runnable open = () -> {
            if (!isEnabled()) {
                return;
            }
            if (!station.isEmpty() && RecipeHub.hasStation(namespace(), station)) {
                RecipeHub.openStation(player, namespace(), station);
            } else {
                RecipeHub.openAddon(player, namespace());
            }
        };
        if (Bukkit.isOwnedByCurrentRegion(player)) {
            open.run();
        } else {
            net.kaleidoscope.lib.scheduler.SafeScheduler.runEntity(this, player, open);
        }
    }

    private List<String> completeRecipeCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission(namespace() + ".recipe.browse") || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
        List<String> stations = new ArrayList<>(additionalStations());
        if (recipes() != null) {
            recipes().all().forEach(recipe -> stations.add(recipe.station()));
        }
        return stations.stream().distinct().sorted().filter(id -> id.startsWith(prefix)).toList();
    }

    @Override
    protected Set<String> additionalStations() {
        return Set.of("freezer");
    }

    @Override
    protected void additionalStatus(CommandSender sender) {
        if (this.freezerRecipes != null) {
            sender.sendMessage("世界名酒冰柜配方=" + this.freezerRecipes.all().size());
        }
        if (this.luckLoot != null) {
            sender.sendMessage("世界名酒幸运重抽就绪=" + this.luckLoot.ready());
        }
        if (this.brewAccelerator != null) {
            sender.sendMessage("原生酿造加速附魔已注册=" + this.brewAccelerator.ready());
        }
        if (this.effects != null) {
            sender.sendMessage("captain_gift非玩家碰撞桥=" + this.effects.captainGiftReady() + "；原版玩家尚未支持客户端水面碰撞");
            sender.sendMessage("reverse_gravity服务端动作桥=" + this.effects.reverseGravityReady() + "；反重力运动与倒置需要配套 26.3 组件，纯原版只保留效果时钟");
        }
    }

    @Override
    protected List<String> additionalRecipeDescriptions(String station) {
        List<String> descriptions = new ArrayList<>();
        if (this.freezerRecipes != null && (station.equals("all") || station.equals("freezer"))) {
            descriptions.addAll(this.freezerRecipes.all().stream()
                    .map(recipe -> "freezer: " + recipe.fluid() + " " + recipe.amount() + "mB + " + recipe.ingredients()
                            + " -> " + recipe.result() + " x" + recipe.count() + ", " + recipe.ticks() + "tick")
                    .toList());
        }
        return descriptions;
    }

    @Override
    public void onEnable() {
        Plugin found = Bukkit.getPluginManager().getPlugin("KaleidoscopeTavernPlugin");
        if (!(found instanceof KaleidoscopeTavernPlugin tavernPlugin) || !tavernPlugin.isEnabled()) {
            getLogger().severe("KaleidoscopeTavernPlugin is required and must be enabled before KaleidoscopeWorldLiquorPlugin.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        this.tavern = tavernPlugin;
        Path content = getDataFolder().toPath().getParent().resolve("CraftEngine/resources/" + namespace());
        try {
            int changed = FallbackProviders.apply(content);
            if (changed > 0) {
                getLogger().info("Selected optional SMC/Twilight fallback definitions/assets: " + changed
                        + "; parked operator data retained for provider removal.");
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot select World Liquor fallback providers; retained configurations/backups", error);
        }
        ItemLabels.MigrationOptions labelOptions = new ItemLabels.MigrationOptions(
                id -> id.startsWith("kaleidoscope_world_liquor:")
                        || id.startsWith("kaleidoscope_twilight:")
                        || id.startsWith("smc:")
                        || id.startsWith("show:kaleidoscope_tavern/drink/kaleidoscope_world_liquor/"),
                TWILIGHT_FOODS::contains,
                List.of("configuration/world_liquor/cocktail_ingredients.yml"));
        try {
            int labels = ItemLabels.migrate(content, getResource("pack.zip"), labelOptions);
            if (labels > 0) {
                getLogger().info("Filled " + labels + " missing World Liquor item labels/use components; backups retained.");
            }
        } catch (IOException error) {
            getLogger().log(Level.WARNING, "Cannot migrate World Liquor item labels; original configuration retained", error);
        }
        try {
            int count = KaleidoscopeTavernPlugin.applyConsumptionGuards(
                    content, Set.of(namespace(), "kaleidoscope_twilight", "smc"), namespace());
            if (count > 0) {
                getLogger().info("Protected " + count + " World Liquor consumables with CE provider guards; original files backed up.");
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot migrate World Liquor consumption guards; original configuration retained", error);
        }

        super.onEnable();
        if (!isEnabled()) return;
        manage(FallbackGeneratedProviders.install(content));

        registerTavernExtensions(tavernPlugin);

        this.glasswareClientShapes = manage(new GlasswareClientShapes(this));
        getServer().getPluginManager().registerEvents(this.glasswareClientShapes, this);

        this.brewAccelerator = new BrewAccelerator(this);
        this.freezerRecipes = new FreezerRecipes(this);
        registerManagedParser(this.freezerRecipes);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:freezer"), (block, section) -> new FreezerBehavior(block, this));
        getServer().getPluginManager().registerEvents(new FreezerEvents(), this);
        this.freezerNative = manage(new FreezerNative());
        getServer().getPluginManager().registerEvents(this.freezerNative, this);
        registerShapeRestore(this.freezerNative::close);

        this.effects = manage(new WorldLiquorEffectManager(this));
        this.beheading = manage(new Beheading(this, this.effects));
        registerManagedParser(this.beheading);
        this.luckLoot = manage(new LuckLoot(this, this.effects));
        registerManagedParser(this.luckLoot);
        this.luckLoot.install();
        this.effects.start();

        BlockHudService.instance().register(this, new WorldLiquorBlockHud(this));

        RecipeHub.Station freezerStation = WorldLiquorRecipeHub.freezerStation(this, tavernPlugin);
        manage(tavernPlugin.registerExtraRecipeStation(freezerStation));
        tavernPlugin.refreshRecipeHub();
        registerRecipeHub("世界名酒", "kaleidoscope_world_liquor:maotai",
                List.of("世界名酒冷柜冻制与特色酒品扩展"), List.of(freezerStation));
        tavernPlugin.refreshTooltips();
    }

    private void registerTavernExtensions(KaleidoscopeTavernPlugin tavernPlugin) {
        if (this.sourceDrinkEffects != null) {
            manage(tavernPlugin.registerLegacySecondProfile(this.sourceDrinkEffects::matches));
        }
        manage(tavernPlugin.registerBarrelUseHandler((player, controller, at) ->
                this.brewAccelerator != null && this.brewAccelerator.use(player, controller, at)));
        manage(tavernPlugin.registerBottlePopSound(profile ->
                "kaleidoscope_world_liquor".equals(profile.namespace()) ? "minecraft:entity.item.pickup" : null));
        manage(tavernPlugin.registerDrinkWaterPolicy((itemId, waterlogged, manualPickup) ->
                WorldLiquorGlassware.isFixedSourceGlass(itemId)
                        ? WorldLiquorGlassware.retainWater(itemId, waterlogged, manualPickup)
                        : null));
        manage(tavernPlugin.registerDrinkShatterHandler((block, pos, itemId) -> {
            if (!WorldLiquorGlassware.isFixedSourceGlass(itemId)) {
                return false;
            }
            Object glass = BlockStateUtils.blockDataToBlockState(Material.GLASS.createBlockData());
            BukkitAdaptor.adapt(block.getWorld()).levelEvent(WorldEvents.BLOCK_BREAK_EFFECT, pos, BlockStateUtils.blockStateToId(glass));
            return true;
        }));
        manage(tavernPlugin.registerStoolVariant(new FixedChairExtension()));
        manage(tavernPlugin.stoolSeats().registerRemovalHook(WorldLiquorChairSeat::beforeRemove));
        manage(tavernPlugin.storageBlockShapes().registerFixedGlassPredicate(WorldLiquorGlassware::isFixedSourceGlass));
        manage(tavernPlugin.registerTapSink(new TapSink() {
            @Override
            public Session match(World world, BlockPos below, String fluidId) {
                FreezerController freezer = FreezerBehavior.controller(world, below);
                if (freezer == null || !freezer.acceptsTap(fluidId)) {
                    return null;
                }
                return new Session() {
                    @Override
                    public boolean isValid() {
                        return FreezerBehavior.controller(world, below) == freezer && freezer.acceptsTap(fluidId);
                    }

                    @Override
                    public boolean fill() {
                        return freezer.fillTap(fluidId);
                    }
                };
            }
        }));
        manage(tavernPlugin.registerAdditionalStatusProvider(this::additionalStatus));

        manage(TavernEffects.registerTooltipBonusProvider(WorldLiquorEffectManager::addTooltipBonuses));
        manage(DrinkTooltipText.registerColorName(COLOR_BROWN,
                Component.translatable("color.kaleidoscope_world_liquor.brown").fallback("棕色")));
        manage(DrinkTooltipText.registerColorName(COLOR_ORANGE,
                Component.translatable("color.kaleidoscope_world_liquor.orange").fallback("橙色")));
        manage(DrinkTooltipText.registerColorName(COLOR_LIGHT_BLUE,
                Component.translatable("color.kaleidoscope_world_liquor.light_blue").fallback("淡蓝色")));
        manage(DrinkTooltipText.registerColorName(COLOR_PINK,
                Component.translatable("color.kaleidoscope_world_liquor.pink").fallback("粉色")));

        manage(ItemLabels.registerOwnedNamespace("kaleidoscope_world_liquor"));
        manage(ItemLabels.registerOwnedNamespace("kaleidoscope_twilight"));
        manage(ItemLabels.registerOwnedNamespace("smc"));
        manage(ItemLabels.registerExtraRule(new ItemLabelRule() {
            @Override
            public Material extraMaterial() {
                return Material.APPLE;
            }

            @Override
            public boolean repairsLore(String itemId) {
                return TWILIGHT_FOODS.contains(itemId);
            }
        }));
    }

    @Override
    public void reloadConfig() {
        super.reloadConfig();
        if (this.effects != null) {
            this.effects.reloadConfig();
        }
        if (this.tavern != null && this.tavern.isEnabled()) {
            this.tavern.refreshTooltips();
        }
    }

    @Override
    public void onDisable() {
        try {
            super.onDisable();
        } finally {
            if (this.tavern != null && this.tavern.isEnabled()) {
                this.tavern.refreshRecipeHub();
                this.tavern.refreshTooltips();
            }
        }
    }
}
