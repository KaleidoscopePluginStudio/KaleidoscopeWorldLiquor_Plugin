package ict.minesunshineone.tavern.plugin;

import ict.minesunshineone.tavern.item.DrinkTooltips;

import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.block.WorkstationController;
import ict.minesunshineone.tavern.block.entity.PressingTubController;
import ict.minesunshineone.tavern.block.entity.BarrelController;
import ict.minesunshineone.tavern.block.entity.ShakerController;
import ict.minesunshineone.tavern.block.entity.TapController;
import ict.minesunshineone.tavern.item.TavernListener;
import ict.minesunshineone.tavern.item.ShakerListener;
import ict.minesunshineone.tavern.item.ShakerItemBehavior;
import ict.minesunshineone.tavern.item.VanillaBottleListener;
import ict.minesunshineone.tavern.item.MolotovManager;
import ict.minesunshineone.tavern.item.MolotovListener;
import ict.minesunshineone.tavern.effect.TavernEffects;
import ict.minesunshineone.tavern.recipe.BarrelRecipes;
import ict.minesunshineone.tavern.recipe.BarrelFluids;
import ict.minesunshineone.tavern.recipe.CocktailIngredients;
import ict.minesunshineone.tavern.recipe.PressingRecipes;
import ict.minesunshineone.tavern.block.behavior.PressingTubBehavior;
import ict.minesunshineone.tavern.block.behavior.PressingTubEvents;
import ict.minesunshineone.tavern.block.dispenser.PressingTubDispenser;
import ict.minesunshineone.tavern.block.behavior.TapBehavior;
import ict.minesunshineone.tavern.recipe.TapSources;
import ict.minesunshineone.tavern.block.behavior.BarrelBehavior;
import ict.minesunshineone.tavern.block.behavior.BarrelEvents;
import net.momirealms.craftengine.core.block.behavior.BlockBehaviors;
import net.momirealms.craftengine.core.util.Key;
import ict.minesunshineone.tavern.block.behavior.DrinkBehavior;
import ict.minesunshineone.tavern.block.behavior.DrinkEvents;
import ict.minesunshineone.tavern.item.DrinkItemBehavior;
import net.momirealms.craftengine.core.item.behavior.ItemBehaviors;
import net.momirealms.craftengine.core.block.entity.BlockEntity;

public class KaleidoscopeTavernPlugin extends AddonPlugin {
    private final java.util.Set<ict.minesunshineone.tavern.block.behavior.ConnectionLifecycle> connectionUpdates=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private ict.minesunshineone.tavern.compat.ItemLabels itemLabels;
    private AutoCloseable fallbackGeneratedProviders;
    private TavernEffects effects;
    private ict.minesunshineone.tavern.block.entity.Chalkboards chalkboards;
    private ict.minesunshineone.tavern.block.entity.TextBoards textBoards;
    public ict.minesunshineone.tavern.block.entity.Chalkboards chalkboards(){return chalkboards;}
    private ict.minesunshineone.tavern.item.WornStringLights wornLights;
    private ict.minesunshineone.tavern.item.StringLightMining lightMining;
    private net.kaleidoscope.lib.block.NativeShapeUnload shapeUnload;
    private ict.minesunshineone.tavern.item.BrewAccelerator brewAccelerator;
    private ict.minesunshineone.tavern.command.BrewCommand brewCommand;
    public ict.minesunshineone.tavern.item.BrewAccelerator brewAccelerator() {return brewAccelerator;}
    private ict.minesunshineone.tavern.loot.LuckLoot luckLoot;
    private ict.minesunshineone.tavern.effect.Beheading beheading;
    private BarrelRecipes barrelRecipes;
    private BarrelFluids barrelFluids;
    private CocktailIngredients cocktailIngredients;
    private DrinkTooltips drinkTooltips;
    private ShakerListener shakerListener;
    private ict.minesunshineone.tavern.block.dispenser.BottleDispenser bottleDispenser;
    private PressingTubDispenser pressingTubDispenser;
    private ict.minesunshineone.tavern.item.ShakerOverlay shakerOverlay;
    private net.kaleidoscope.lib.util.DeferredItemReturns drinkReturns;
    public net.kaleidoscope.lib.util.DeferredItemReturns drinkReturns(){return drinkReturns;}
    private net.kaleidoscope.lib.util.DeferredItemReturns foodReturns;
    public net.kaleidoscope.lib.util.DeferredItemReturns foodReturns(){return foodReturns;}
    private ict.minesunshineone.tavern.item.NpcDrinkConsumption npcDrinks;
    private PressingRecipes pressingRecipes;
    private TapSources tapSources;
    private ict.minesunshineone.tavern.recipe.FreezerRecipes freezerRecipes;
    private ict.minesunshineone.tavern.block.behavior.FreezerNative freezerNative;
    private ict.minesunshineone.tavern.block.behavior.StorageBlockShapes cabinetNative;
    private ict.minesunshineone.tavern.block.GlasswareClientShapes glasswareClientShapes;
    private ict.minesunshineone.tavern.block.PaintingClientShapes paintingClientShapes;
    private ict.minesunshineone.tavern.block.behavior.PaintingShapes paintingShapes;
    public boolean lightShapesReady(){return cabinetNative!=null&&cabinetNative.lightStates()>0;}
    private ict.minesunshineone.tavern.block.entity.CircularRackParticles circularRackParticles;
    private ict.minesunshineone.tavern.block.entity.IncenseParticles incenseParticles;
    public ict.minesunshineone.tavern.block.entity.IncenseParticles incenseParticles(){return incenseParticles;}
    public ict.minesunshineone.tavern.block.entity.CircularRackParticles circularRackParticles(){return circularRackParticles;}
    private ict.minesunshineone.tavern.item.StoolSeats stoolSeats;
    private ict.minesunshineone.tavern.block.behavior.StoolNative stoolNative;
    private ict.minesunshineone.tavern.recipe.CabinetItems cabinetItems;
    public ict.minesunshineone.tavern.recipe.CabinetItems cabinetItems(){return cabinetItems;}
    public ict.minesunshineone.tavern.recipe.FreezerRecipes freezerRecipes() { return freezerRecipes; }
    private volatile MolotovManager molotovs;
    private ict.minesunshineone.tavern.crop.GrapeShapes grapeShapes;
    private ict.minesunshineone.tavern.worldgen.WildVineWorldgen grapeWorldgen;
    public MolotovManager molotovs() { return molotovs; }
    public TapSources tapSources() { return tapSources; }
    public PressingRecipes pressingRecipes() { return pressingRecipes; }
    public CocktailIngredients cocktailIngredients() { return cocktailIngredients; }
    public BarrelRecipes barrelRecipes() { return barrelRecipes; }
    public BarrelFluids barrelFluids() { return barrelFluids; }
    public TavernEffects effects() { return effects; }
    public boolean tryBarrelUse(org.bukkit.entity.Player player, BarrelController controller, org.bukkit.Location at) {
        return brewAccelerator != null && brewAccelerator.use(player, controller, at);
    }
    public String bottlePopSound(Key profile) {
        return profile.namespace().equals("kaleidoscope_world_liquor") ? "minecraft:entity.item.pickup" : "kaleidoscope_tavern:block.holder.pop";
    }
    public boolean retainDrinkWater(String itemId, boolean waterlogged, boolean manualPickup) {
        return ict.minesunshineone.tavern.block.WorldLiquorGlassware.retainWater(itemId, waterlogged, manualPickup);
    }
    public String namespace() { return "kaleidoscope_tavern"; }
    public String commandName() { return "kt"; }
    @Override protected boolean useManagedContentInstaller() { return true; }
    protected String recipeHubTitle() { return "森罗酒馆 · 世界名酒"; }
    protected java.util.List<String> recipeHubDescription() {
        return java.util.List.of("酒桶酿造、压榨桶踩踏、调酒器摇制、龙头采集与冷柜冻制");
    }
    protected void registerExtraRecipeStations(java.util.List<net.kaleidoscope.lib.recipe.RecipeHub.Station> stations) {
        ict.minesunshineone.tavern.recipe.WorldLiquorRecipeHub.registerExtraStations(this, stations);
    }
    private void registerTavernRecipeHub() {
        var stations = new java.util.ArrayList<net.kaleidoscope.lib.recipe.RecipeHub.Station>();
        ict.minesunshineone.tavern.recipe.TavernRecipeHub.registerBaseStations(this, stations);
        registerExtraRecipeStations(stations);
        registerRecipeHub(recipeHubTitle(), "kaleidoscope_tavern:barrel", recipeHubDescription(), stations);
    }
    protected final void openRecipeCommand(org.bukkit.command.CommandSender sender, String[] args) {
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
            if (!isEnabled()) return;
            if (!station.isEmpty() && net.kaleidoscope.lib.recipe.RecipeHub.hasStation(namespace(), station)) {
                net.kaleidoscope.lib.recipe.RecipeHub.openStation(player, namespace(), station);
            } else {
                net.kaleidoscope.lib.recipe.RecipeHub.openAddon(player, namespace());
            }
        };
        if (org.bukkit.Bukkit.isOwnedByCurrentRegion(player)) {
            open.run();
        } else {
            net.kaleidoscope.lib.scheduler.SafeScheduler.runEntity(this, player, open);
        }
    }
    protected final java.util.List<String> completeRecipeCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (!sender.hasPermission(namespace() + ".recipe.browse") || args.length != 1) {
            return java.util.List.of();
        }
        String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
        var stations = new java.util.ArrayList<String>(additionalStations());
        if (recipes() != null) recipes().all().forEach(recipe -> stations.add(recipe.station()));
        return stations.stream().distinct().sorted().filter(id -> id.startsWith(prefix)).toList();
    }
    @Override protected boolean skipBundledPackEntry(java.nio.file.Path pack,String entry)throws java.io.IOException {
        return ict.minesunshineone.tavern.compat.FallbackProviders.parkedAsset(pack,entry);
    }
    private ict.minesunshineone.tavern.compat.SourceDrinkEffectProfiles sourceDrinkEffects;
    @Override protected net.kaleidoscope.lib.effect.EffectProfiles.LegacySecondProfile legacySecondProfiles() {
        return sourceDrinkEffects::matches;
    }
    @Override public void onLoad() {
        checkDuplicatePluginJars();
        super.onLoad();
        try {
            ict.minesunshineone.tavern.compat.FallbackProviders.reconcileParkedAssets(
                    getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),
                    getResource("pack.zip"));
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Cannot reconcile parked optional fallback assets", error);
        }
        ict.minesunshineone.tavern.compat.FixedChairWaterProperty.register();
        try {
            int chairs=ict.minesunshineone.tavern.compat.FixedChairMigration.apply(
                    getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()));
            if(chairs>0)getLogger().info("Migrated "+chairs+" fixed chair schemas; retained legacy water state tokens and backed up the configuration.");
        }catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate fixed chair schemas; original configuration retained",error);}
        try {
            sourceDrinkEffects = ict.minesunshineone.tavern.compat.SourceDrinkEffectProfiles.load(
                    getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),
                    getResource("pack.zip"),
                    java.util.Set.of("configuration/effect/food_effects.yml", "configuration/world_liquor/drinks.yml"));
        } catch (java.io.IOException error) { throw new IllegalStateException("Cannot read the built-in drink effect schema", error); }
        net.kaleidoscope.lib.consumption.ConsumptionGuards.register(namespace(),getName());
        try{int count=ict.minesunshineone.tavern.compat.GrapeSoilMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()));if(count>0)getLogger().info("Restored source grape soil selectors; original configuration backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate grape soils; original configuration retained",error);}
        try{int count=ict.minesunshineone.tavern.compat.ShakerMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),getResource("pack.zip"));if(count>0)getLogger().info("Migrated "+count+" legacy shaker bindings/recognized consume events; original configurations backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate shaker definitions; original configuration preserved",error);}
        try {
            int count=ict.minesunshineone.tavern.compat.BarCabinetMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),getResource("pack.zip"));
            if(count>0)getLogger().info("Migrated "+count+" base furniture placements/painting definitions; preserved legacy furniture and storage with byte-exact configuration backups.");
        } catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate base furniture placements; original configuration preserved",error);}
        try{int count=ict.minesunshineone.tavern.compat.LightMiningMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()));if(count>0)getLogger().info("Connected native mining for "+count+" lamp definitions; existing events and configuration backups retained.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate lamp mining; original configuration retained",error);}
        try {
            int count = ict.minesunshineone.tavern.compat.GlasswareCarrierMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/" + namespace()));
            if (count > 0) getLogger().info("Reserved distinct client carriers for " + count + " existing glassware definitions; original configuration backed up.");
        } catch (java.io.IOException error) {
            getLogger().log(java.util.logging.Level.WARNING, "Glassware carrier migration skipped; original configuration retained", error);
        }
    }
    @Override protected void registerCommands() {
        brewCommand=new ict.minesunshineone.tavern.command.BrewCommand(this);
        getLifecycleManager().registerEventHandler(io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents.COMMANDS, event -> {
            event.registrar().register("ktbrew","世界名酒酒桶酿造管理",java.util.List.of("brew"),brewCommand);
            event.registrar().register(commandName(),"酒馆配方与管理",java.util.List.of("ktavern"),new io.papermc.paper.command.brigadier.BasicCommand() {
                @Override public void execute(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {executeCommand(source.getSender(),commandName(),args);}
                @Override public java.util.Collection<String> suggest(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {return completeCommand(source.getSender(),args);}
            });
            event.registrar().register(commandName() + "recipe","打开世界名酒配方图鉴",java.util.List.of(),new io.papermc.paper.command.brigadier.BasicCommand() {
                @Override public void execute(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {openRecipeCommand(source.getSender(),args);}
                @Override public java.util.Collection<String> suggest(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {return completeRecipeCommand(source.getSender(),args);}
                @Override public String permission() {return namespace() + ".recipe.browse";}
            });
        });
    }
    @Override protected boolean executeCommand(org.bukkit.command.CommandSender sender,String label,String[] args){
        if(args.length>0&&args[0].equalsIgnoreCase("brew")){brewCommand.run(sender,java.util.Arrays.copyOfRange(args,1,args.length));return true;}
        boolean result=super.executeCommand(sender,label,args);if(args.length==0&&sender.hasPermission("kaleidoscope_tavern.admin"))sender.sendMessage("/"+label+" brew <add|max>");return result;
    }
    @Override protected java.util.List<String> completeCommand(org.bukkit.command.CommandSender sender,String[] args){
        if(args.length==1&&sender.hasPermission("kaleidoscope_tavern.admin"))return java.util.stream.Stream.concat(super.completeCommand(sender,args).stream(),java.util.stream.Stream.of("brew")).filter(value->value.startsWith(args[0])).distinct().toList();
        if(args.length==2&&args[0].equalsIgnoreCase("brew"))return java.util.List.copyOf(brewCommand.suggestions(sender,java.util.Arrays.copyOfRange(args,1,args.length)));
        return super.completeCommand(sender,args);
    }
    @Override protected java.util.Set<String> additionalStations() { return java.util.Set.of("barrel", "pressing_tub", "tap", "freezer"); }
    @Override protected void additionalStatus(org.bukkit.command.CommandSender sender) {
        long drinks = net.momirealms.craftengine.bukkit.api.CraftEngineBlocks.loadedBlocks().values().stream()
                .filter(block -> block.defaultState().behavior().getFirst(DrinkBehavior.class) != null).count();
        sender.sendMessage("CE酒桶配方=" + barrelRecipes.all().size() + ", 压汁桶配方=" + pressingRecipes.all().size() + ", 已加载饮品/容器方块=" + drinks);
        if (grapeWorldgen != null) sender.sendMessage("葡萄自然生成配置=" + grapeWorldgen.profileCount() + ", 原生树记录=" + grapeWorldgen.boundTreeCount() + ", 就绪=" + grapeWorldgen.generationReady());
        if (freezerRecipes != null) sender.sendMessage("世界名酒冰柜配方=" + freezerRecipes.all().size());
        if (cabinetNative != null) sender.sendMessage("灯串原生轮廓绑定="+cabinetNative.lightStates()+"状态；持续挖掘就绪="+(lightMining!=null&&lightMining.ready()));
        if (luckLoot != null) sender.sendMessage("世界名酒幸运重抽就绪="+luckLoot.ready());
        if (brewAccelerator != null) sender.sendMessage("原生酿造加速附魔已注册="+brewAccelerator.ready());
        if (effects != null) sender.sendMessage("captain_gift非玩家碰撞桥="+effects.captainGiftReady()+"；原版玩家尚未支持客户端水面碰撞");
        if (effects != null) sender.sendMessage("reverse_gravity服务端动作桥="+effects.reverseGravityReady()+"；反重力运动与倒置需要配套 26.3 组件，纯原版只保留效果时钟");
    }
    @Override protected java.util.List<String> additionalRecipeDescriptions(String station) {
        var descriptions = new java.util.ArrayList<String>();
        if (freezerRecipes != null && (station.equals("all") || station.equals("freezer"))) descriptions.addAll(freezerRecipes.all().stream()
                .map(recipe -> "freezer: " + recipe.fluid() + " " + recipe.amount() + "mB + " + recipe.ingredients()
                        + " → " + recipe.result() + " ×" + recipe.count() + "，" + recipe.ticks() + "tick").toList());
        if (pressingRecipes != null && (station.equals("all") || station.equals("pressing_tub"))) descriptions.addAll(pressingRecipes.all().stream()
                .map(recipe -> "pressing_tub: " + String.join("/", recipe.ingredients()) + " ×1 → " + recipe.fluid() + " " + recipe.amount() + " mB；跳踩压汁，满1000 mB后用容器取出").toList());
        if (barrelRecipes != null && (station.equals("all") || station.equals("barrel"))) descriptions.addAll(barrelRecipes.all().stream().map(recipe -> "barrel: " + recipe.fluid() + " 4000 mB + "
                + String.join(" + ", recipe.ingredients().stream().map(group -> String.join("/", group)).toList())
                + " → " + recipe.result() + " ×最少一槽数量（纯液体为16）；出酒容器=" + String.join("/", recipe.carriers())).toList());
        return java.util.List.copyOf(descriptions);
    }
    public WorkstationController createController(BlockEntity entity, String station) {
        return switch (station) {
            case "pressing_tub" -> new PressingTubController(entity, this);
            case "barrel" -> new BarrelController(entity, this);
            case "shaker" -> new ShakerController(entity, this);
            case "tap" -> new TapController(entity, this);
            default -> new WorkstationController(entity, this, station);
        };
    }

    @Override
    public void onEnable() {
        var content=getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace());
        try{int changed=ict.minesunshineone.tavern.compat.FallbackProviders.apply(content);if(changed>0)getLogger().info("Selected optional SMC/Twilight fallback definitions/assets: "+changed+"; parked operator data retained for provider removal.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot select World Liquor fallback providers; retained configurations/backups",error);}
        try{int labels=ict.minesunshineone.tavern.compat.ItemLabels.migrate(content,getResource("pack.zip"));if(labels>0)getLogger().info("Filled "+labels+" missing item labels/use components; custom names/configuration backups retained.");}
        catch(java.io.IOException error){getLogger().log(java.util.logging.Level.WARNING,"Cannot migrate item labels; original configuration retained",error);}
        try{int count=applyConsumptionGuards(content,java.util.Set.of(namespace(),"kaleidoscope_world_liquor","kaleidoscope_twilight","smc"),namespace());if(count>0)getLogger().info("Protected "+count+" Tavern/World Liquor consumables with CE provider guards; original files backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate Tavern consumption guards; original configuration retained",error);}
        super.onEnable();
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.recipe.TavernRecipeDiscovery(this),this);
        fallbackGeneratedProviders=ict.minesunshineone.tavern.compat.FallbackGeneratedProviders.install(content);
        itemLabels=new ict.minesunshineone.tavern.compat.ItemLabels(this);itemLabels.start();
        chalkboards=new ict.minesunshineone.tavern.block.entity.Chalkboards(this);
        textBoards=new ict.minesunshineone.tavern.block.entity.TextBoards(this);
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:text_board"),(definition,section)->textBoards.template(definition));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:text_board"),ict.minesunshineone.tavern.block.entity.TextBoards.Drops::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:board_anchor"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BoardAnchorBehavior(block));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:board_anchor"),ict.minesunshineone.tavern.block.entity.BoardAnchorDrops::new);
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.block.behavior.BoardAnchorEvents(),this);
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:chalkboard"),(definition,section)->chalkboards.template(definition));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:chalkboard_group"),ict.minesunshineone.tavern.block.entity.Chalkboards.Drops::new);
        getServer().getPluginManager().registerEvents(chalkboards,this);
        cabinetItems=new ict.minesunshineone.tavern.recipe.CabinetItems(this);registerManagedParser(cabinetItems);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bar_cabinet"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BarCabinetBehavior(block,this,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:cellar_cabinet"),(block,section)->new ict.minesunshineone.tavern.block.behavior.CellarCabinetBehavior(block,this,section));
        circularRackParticles=new ict.minesunshineone.tavern.block.entity.CircularRackParticles(this);getServer().getPluginManager().registerEvents(circularRackParticles,this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bottle_rack"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BottleRackBehavior(block,this,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:glassware_holder"),(block,section)->new ict.minesunshineone.tavern.block.behavior.GlasswareHolderBehavior(block,this));
        cabinetNative=new ict.minesunshineone.tavern.block.behavior.StorageBlockShapes(ict.minesunshineone.tavern.block.WorldLiquorGlassware::isFixedSourceGlass);getServer().getPluginManager().registerEvents(cabinetNative,this);
        glasswareClientShapes = new ict.minesunshineone.tavern.block.GlasswareClientShapes(this);
        getServer().getPluginManager().registerEvents(glasswareClientShapes, this);
        stoolSeats=new ict.minesunshineone.tavern.item.StoolSeats(this);
        stoolSeats.registerRemovalHook(ict.minesunshineone.tavern.block.entity.WorldLiquorChairSeat::beforeRemove);
        getServer().getPluginManager().registerEvents(stoolSeats,this);
        incenseParticles=new ict.minesunshineone.tavern.block.entity.IncenseParticles(this);getServer().getPluginManager().registerEvents(incenseParticles,this);
        ict.minesunshineone.tavern.block.entity.IncenseController.validate();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:stool"),(block,section)->new ict.minesunshineone.tavern.block.behavior.StoolBehavior(block,stoolSeats,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:sofa"),(block,section)->{var sofa=new ict.minesunshineone.tavern.block.behavior.SofaBehavior(block,stoolSeats,section);connectionUpdates.add(sofa.connectionUpdates());return sofa;});
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bar_counter"),(block,section)->{var counter=new ict.minesunshineone.tavern.block.behavior.BarCounterBehavior(block,this);connectionUpdates.add(counter);return counter;});
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:stepladder"),ict.minesunshineone.tavern.block.behavior.StepladderBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:table"),(block,section)->{var table=new ict.minesunshineone.tavern.block.behavior.TableBehavior(block,this);connectionUpdates.add(table);return table;});
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener(){
            @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
            public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){connectionUpdates.removeIf(behavior->{behavior.clearPending(true);return !behavior.currentDefinition();});}
        },this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:pendant_lamp"),ict.minesunshineone.tavern.block.behavior.PendantLampBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:incense"),(block,section)->new ict.minesunshineone.tavern.block.behavior.IncenseBehavior(block,this,section));
        stoolNative=new ict.minesunshineone.tavern.block.behavior.StoolNative();getServer().getPluginManager().registerEvents(stoolNative,this);
        brewAccelerator=new ict.minesunshineone.tavern.item.BrewAccelerator(this);
        freezerRecipes = new ict.minesunshineone.tavern.recipe.FreezerRecipes(this);
        registerManagedParser(freezerRecipes);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:freezer"), (block, section) -> new ict.minesunshineone.tavern.block.behavior.FreezerBehavior(block,this));
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.block.behavior.FreezerEvents(),this);
        freezerNative = new ict.minesunshineone.tavern.block.behavior.FreezerNative();
        getServer().getPluginManager().registerEvents(freezerNative,this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:trellis"), ict.minesunshineone.tavern.block.behavior.TrellisBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:grape_crop"), ict.minesunshineone.tavern.block.behavior.GrapeCropBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:wild_grapevine"), ict.minesunshineone.tavern.block.behavior.WildGrapevineBehavior::new);
        grapeShapes = new ict.minesunshineone.tavern.crop.GrapeShapes();
        getServer().getPluginManager().registerEvents(grapeShapes, this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:source_painting"), ict.minesunshineone.tavern.block.behavior.PaintingBlockBehavior::new);
        paintingShapes = new ict.minesunshineone.tavern.block.behavior.PaintingShapes();
        getServer().getPluginManager().registerEvents(paintingShapes, this);
        paintingClientShapes = new ict.minesunshineone.tavern.block.PaintingClientShapes(this);
        getServer().getPluginManager().registerEvents(paintingClientShapes, this);
        shapeUnload=new net.kaleidoscope.lib.block.NativeShapeUnload(()->{if(lightMining!=null)lightMining.suspend();},cabinetNative::close,stoolNative::close,freezerNative::close,grapeShapes::close,paintingShapes::close);
        grapeWorldgen = new ict.minesunshineone.tavern.worldgen.WildVineWorldgen(this);
        registerManagedParser(grapeWorldgen);
        getServer().getPluginManager().registerEvents(grapeWorldgen, this);
        grapeWorldgen.install();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"), (block, section) -> new ict.minesunshineone.tavern.block.behavior.StringLightsBehavior(block));
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"),
                (definition, section) -> new ict.minesunshineone.tavern.block.behavior.StringLightsFurniture(definition, this));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"), (pack, path, id, section) -> new ict.minesunshineone.tavern.item.StringLightsItemBehavior(this,
                net.momirealms.craftengine.bukkit.item.behavior.FurnitureItemBehavior.FACTORY.create(pack, path, id, section)));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:sandwich_board"),(pack,path,id,section)->new ict.minesunshineone.tavern.item.SandwichBoardItemBehavior(this,net.momirealms.craftengine.bukkit.item.behavior.FurnitureItemBehavior.FACTORY.create(pack,path,id,section)));
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.block.behavior.StringLightsEvents(), this);
        lightMining=new ict.minesunshineone.tavern.item.StringLightMining(this);
        wornLights=new ict.minesunshineone.tavern.item.WornStringLights(this);wornLights.start();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:barrel"), (block, section) -> new BarrelBehavior(block, this));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:drink"), (block, section) -> new DrinkBehavior(block, this, section.getInt("max_count", 1), section.getBoolean("bottled", false),
                section.getString("stored_item", ""), section.getBoolean("populate_default", true)));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:pressing_tub"), (block, section) -> new PressingTubBehavior(block, this));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:tap"), (block, section) -> new TapBehavior(block, this));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:drink"), (pack, path, id, section) -> new DrinkItemBehavior(section.getNonNullIdentifier("block"), section.getBoolean("drinkable", true)));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:shaker"), (pack, path, id, section) -> new ShakerItemBehavior(section.getNonNullIdentifier("block"), this));
        getServer().getPluginManager().registerEvents(new BarrelEvents(), this);
        getServer().getPluginManager().registerEvents(new DrinkEvents(this), this);
        getServer().getPluginManager().registerEvents(new VanillaBottleListener(this), this);
        bottleDispenser=new ict.minesunshineone.tavern.block.dispenser.BottleDispenser(this);
        getServer().getPluginManager().registerEvents(new PressingTubEvents(), this);
        pressingTubDispenser = new PressingTubDispenser(this);
        effects = new TavernEffects(this);
        beheading = new ict.minesunshineone.tavern.effect.Beheading(this,effects);
        registerManagedParser(beheading);
        luckLoot = new ict.minesunshineone.tavern.loot.LuckLoot(this,effects);
        registerManagedParser(luckLoot);
        luckLoot.install();
        effects.start();
        barrelRecipes = new BarrelRecipes(this);
        barrelFluids = new BarrelFluids(this);
        cocktailIngredients = new CocktailIngredients(this);
        pressingRecipes = new PressingRecipes(this);
        tapSources = new TapSources(this);
        registerManagedParser(barrelRecipes);
        registerManagedParser(barrelFluids);
        registerManagedParser(cocktailIngredients);
        registerManagedParser(pressingRecipes);
        registerManagedParser(tapSources);
        drinkTooltips=new DrinkTooltips(this);
        shakerListener = new ShakerListener(this);
        drinkReturns = new net.kaleidoscope.lib.util.DeferredItemReturns(this,getDataFolder().toPath().resolve("pending-glassware-v1.tsv"));
        foodReturns = new net.kaleidoscope.lib.util.DeferredItemReturns(this,getDataFolder().toPath().resolve("pending-food-containers-v1.tsv"));
        getServer().getPluginManager().registerEvents(shakerListener, this);
        shakerOverlay=new ict.minesunshineone.tavern.item.ShakerOverlay(this);shakerOverlay.start();
        TavernListener listener = new TavernListener(this);
        registerConsumption(listener::consume);
        npcDrinks=new ict.minesunshineone.tavern.item.NpcDrinkConsumption(this, shakerListener::nativeUseTick);npcDrinks.install();
        molotovs = new MolotovManager(this);
        molotovs.start();
        getServer().getPluginManager().registerEvents(new MolotovListener(this), this);
        registerTavernRecipeHub();
    }

    private void checkDuplicatePluginJars() {
        java.nio.file.Path pluginsDir = getDataFolder().toPath().getParent();
        if (pluginsDir == null || !java.nio.file.Files.isDirectory(pluginsDir)) {
            return;
        }
        java.util.List<String> tavernJars = new java.util.ArrayList<>();
        java.util.List<String> worldLiquorJars = new java.util.ArrayList<>();
        java.util.List<String> sameNameJars = new java.util.ArrayList<>();
        String selfName = getName();
        try (java.util.stream.Stream<java.nio.file.Path> entries = java.nio.file.Files.list(pluginsDir)) {
            for (java.nio.file.Path entry : entries.sorted().toList()) {
                if (!java.nio.file.Files.isRegularFile(entry)) {
                    continue;
                }
                String fileName = entry.getFileName().toString();
                String lower = fileName.toLowerCase(java.util.Locale.ROOT);
                if (!lower.endsWith(".jar")) {
                    continue;
                }
                if (lower.startsWith("kaleidoscopetavernplugin")) {
                    tavernJars.add(fileName);
                } else if (lower.startsWith("kaleidoscopeworldliquorplugin")) {
                    worldLiquorJars.add(fileName);
                }
                if (jarDeclaresPluginName(entry, selfName)) {
                    sameNameJars.add(fileName);
                }
            }
        } catch (java.io.IOException ignored) {
            return;
        }
        if ((!tavernJars.isEmpty() && !worldLiquorJars.isEmpty()) || sameNameJars.size() > 1) {
            java.util.Set<String> conflictFiles = new java.util.LinkedHashSet<>();
            conflictFiles.addAll(tavernJars);
            conflictFiles.addAll(worldLiquorJars);
            conflictFiles.addAll(sameNameJars);
            getLogger().severe("================================================================");
            getLogger().severe("[冲突告警] 检测到 KaleidoscopeTavernPlugin 与 KaleidoscopeWorldLiquorPlugin 同时安装：" + String.join(" / ", conflictFiles));
            getLogger().severe("世界名酒（KaleidoscopeWorldLiquorPlugin）已完整包含森罗酒馆全部内容，二者严禁共存！");
            getLogger().severe("同时安装会导致配置互相覆盖、模型错乱、汉化丢失或 CraftEngine 仅显示原版酒馆！");
            getLogger().severe("请立即删除 plugins/ 中的 KaleidoscopeTavernPlugin*.jar，仅保留单个 KaleidoscopeWorldLiquorPlugin*.jar 后重启服务器。");
            getLogger().severe("================================================================");
        }
    }

    private static boolean jarDeclaresPluginName(java.nio.file.Path jarPath, String expectedName) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jarPath.toFile())) {
            java.util.zip.ZipEntry entry = zip.getEntry("paper-plugin.yml");
            if (entry == null) {
                entry = zip.getEntry("plugin.yml");
            }
            if (entry == null) {
                return false;
            }
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(zip.getInputStream(entry), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("name:")) {
                        String declared = trimmed.substring(5).trim();
                        if ((declared.startsWith("'") && declared.endsWith("'")) || (declared.startsWith("\"") && declared.endsWith("\""))) {
                            declared = declared.substring(1, declared.length() - 1);
                        }
                        return expectedName.equals(declared);
                    }
                }
            }
        } catch (java.io.IOException ignored) {
            return false;
        }
        return false;
    }

    private static int applyConsumptionGuards(java.nio.file.Path content, java.util.Set<String> namespaces, String ownerNamespace) throws java.io.IOException {
        java.nio.file.Path root = content.toRealPath();
        java.nio.file.Path configDir = root.resolve("configuration");
        java.util.Map<java.nio.file.Path, byte[]> beforeByFile = new java.util.LinkedHashMap<>();
        if (java.nio.file.Files.isDirectory(configDir)) {
            try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.walk(configDir)) {
                for (java.nio.file.Path file : files.filter(java.nio.file.Files::isRegularFile)
                        .filter(p -> p.toString().endsWith(".yml") || p.toString().endsWith(".yaml"))
                        .sorted().toList()) {
                    java.nio.file.Path real = file.toRealPath();
                    if (real.startsWith(root)) {
                        beforeByFile.put(real, java.nio.file.Files.readAllBytes(real));
                    }
                }
            }
        }
        int count = net.kaleidoscope.lib.consumption.ConsumptionGuards.apply(content, namespaces, ownerNamespace);
        if (count > 0) {
            for (java.util.Map.Entry<java.nio.file.Path, byte[]> entry : beforeByFile.entrySet()) {
                java.nio.file.Path file = entry.getKey();
                if (!java.nio.file.Files.isRegularFile(file)) {
                    continue;
                }
                byte[] after = java.nio.file.Files.readAllBytes(file);
                if (!java.util.Arrays.equals(entry.getValue(), after)) {
                    net.kaleidoscope.lib.plugin.ContentInstaller.recordMigration(root, file, entry.getValue(), after);
                }
            }
        }
        return count;
    }

    @Override
    public void reloadConfig() {
        super.reloadConfig();
        if (drinkTooltips != null) {
            drinkTooltips.reloadConfig();
        }
    }

    @Override public void onDisable() {
        try (var unload=shapeUnload;var nativeCabinets=cabinetNative;var nativeStools=stoolNative;var nativePaintings=paintingShapes;var seats=stoolSeats;var rackParticles=circularRackParticles;
             var clientGlass=glasswareClientShapes;var clientPaintings=paintingClientShapes;var effectSystems=effects;var npcDrinkBridge=npcDrinks;var shaker=shakerListener;var bottleActions=bottleDispenser;var pressingActions=pressingTubDispenser;var shakerHud=shakerOverlay;var heads=beheading;var loot=luckLoot;var projectiles=molotovs;var vines=grapeShapes;var worldgen=grapeWorldgen;
             var freezer=freezerNative;var items=cabinetItems;var labels=itemLabels;var fallbackParsers=fallbackGeneratedProviders;var worn=wornLights;var chalk=chalkboards;var tips=drinkTooltips;var mining=lightMining;var incense=incenseParticles;var text=textBoards) {
            try{connectionUpdates.forEach(behavior->behavior.clearPending(false));}finally{connectionUpdates.clear();}
            // Every scope must close even when an earlier native reset fails.
        } catch (Exception error) {
            getLogger().log(java.util.logging.Level.WARNING, "Failed to close Tavern/World Liquor scope cleanly", error);
        } finally {
            fallbackGeneratedProviders = null;
            ict.minesunshineone.tavern.compat.ItemLabels.clearTemplates();
            super.onDisable();
        }
    }
}
