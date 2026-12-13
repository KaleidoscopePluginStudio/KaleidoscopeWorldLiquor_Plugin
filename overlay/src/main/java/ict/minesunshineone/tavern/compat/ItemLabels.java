package ict.minesunshineone.tavern.compat;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import net.kaleidoscope.lib.compat.DataComponentCompat;
import net.kaleidoscope.lib.plugin.ContentInstaller;
import net.kaleidoscope.lib.scheduler.SafeScheduler;
import net.kaleidoscope.lib.util.AtomicFiles;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.util.VersionHelper;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import ict.minesunshineone.tavern.item.TavernDataComponents;
import net.momirealms.craftengine.core.item.component.DataComponentKeys;
import org.bukkit.inventory.ItemStack;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.nodes.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipInputStream;

/** Missing labels/use components are repaired without replacing quality, contents or renamed items. */
public final class ItemLabels implements Listener, AutoCloseable {
    private static final Set<String> JUICE = Set.of("grape_bucket","ice_grape_bucket","gold_grape_bucket","green_grape_bucket","sweet_berries_bucket","glow_berries_bucket");
    private record TemplateProfile(
            ItemStack template,
            boolean hasItemName,
            Component itemName,
            boolean hasLore,
            List<Component> lore,
            boolean light,
            boolean juice,
            boolean twilightFood,
            boolean drinkTemplate,
            Object exactConsumable,
            String expectedSound,
            Object expectedSoundRaw,
            boolean expectedHasParticles,
            int maxStackSize
    ) { }
    private static final Map<String,TemplateProfile> PROFILES = new java.util.concurrent.ConcurrentHashMap<>();
    private final KaleidoscopeTavernPlugin plugin;
    private final long activation;
    public ItemLabels(KaleidoscopeTavernPlugin plugin){this.plugin=plugin;activation=plugin.activation();}
    private boolean active(){return plugin.isEnabled()&&plugin.activation()==activation;}
    private static boolean owned(String id){return id.startsWith("kaleidoscope_tavern:")||id.startsWith("kaleidoscope_world_liquor:")||id.startsWith("kaleidoscope_twilight:")||id.startsWith("smc:")||id.startsWith("show:kaleidoscope_tavern/");}
    private static boolean juice(String id){return id.startsWith("kaleidoscope_tavern:")&&JUICE.contains(id.substring(id.indexOf(':')+1));}
    private static boolean twilightFood(String id){return switch(id){case "kaleidoscope_twilight:liangshan_ice_cone","kaleidoscope_twilight:kita_stuffed_crisp","kaleidoscope_twilight:pochi_pudding","kaleidoscope_twilight:magic_crispy_corner"->true;default->false;};}
    private static boolean candidate(ItemStack item){return item!=null&&!item.isEmpty()&&(item.getType()==Material.PAPER||item.getType()==Material.APPLE);}
    private static Object exactConsumable(ItemStack stack){
        if(!VersionHelper.isOrAbove1_21_2||stack==null||stack.isEmpty())return null;
        Item wrapped=DataComponentCompat.wrap(stack);
        return wrapped==null?null:wrapped.getExactComponent(DataComponentKeys.CONSUMABLE);
    }
    private static TemplateProfile profile(String id,java.util.function.Supplier<ItemStack> factory){
        return PROFILES.computeIfAbsent(id,unused->{
            ItemStack template=factory.get();
            var templateMeta=template.getItemMeta();
            boolean hasName=templateMeta!=null&&templateMeta.hasItemName();
            Component name=hasName?templateMeta.itemName():null;
            boolean hasLore=templateMeta!=null&&templateMeta.hasLore();
            List<Component> lore=hasLore?List.copyOf(Objects.requireNonNull(templateMeta.lore())):List.of();
            boolean light=StringLightRules.light(id);
            boolean bucket=juice(id);
            boolean twilight=twilightFood(id);
            Object exact=exactConsumable(template);
            Map<String,Object> expected=TavernDataComponents.consumableMap(template);
            boolean drink=expected!=null&&"drink".equals(TavernDataComponents.consumableAnimation(expected))&&TavernDataComponents.consumableSeconds(expected)==1.6f;
            String expectedSound=drink?TavernDataComponents.consumableSound(expected):null;
            Object expectedSoundRaw=drink?expected.get("sound"):null;
            boolean expectedParticles=!drink||TavernDataComponents.consumableHasParticles(expected);
            return new TemplateProfile(template,hasName,name,hasLore,lore,light,bucket,twilight,drink,exact,expectedSound,expectedSoundRaw,expectedParticles,template.getMaxStackSize());
        });
    }
    private static boolean needsRepair(ItemStack item,TemplateProfile profile){
        var meta=item.hasItemMeta()?item.getItemMeta():null;
        if(profile.hasItemName&&(meta==null||(!meta.hasItemName()&&!meta.hasDisplayName())))return true;
        if((profile.juice||profile.twilightFood)&&profile.hasLore&&(meta==null||!meta.hasLore()))return true;
        if(profile.light&&VersionHelper.isOrAbove1_21_2&&!TavernDataComponents.hasEquippable(item))return true;
        if(profile.juice){
            if(!TavernDataComponents.hasConsumable(item))return true;
            if(VersionHelper.isOrAbove1_21_2&&!TavernDataComponents.hasUseRemainder(item))return true;
            if(item.getMaxStackSize()==64&&item.getAmount()<=16&&profile.maxStackSize==16)return true;
        }
        if(profile.drinkTemplate&&VersionHelper.isOrAbove1_21_2){
            Object currentExact=exactConsumable(item);
            if(currentExact!=null&&!Objects.equals(currentExact,profile.exactConsumable))return true;
        }
        return false;
    }
    static ItemStack prepare(ItemStack original){
        if(!candidate(original))return null;
        var definition=CraftEngineItems.byItemStack(original);if(definition==null)return null;
        String id=definition.id().asString();if(!owned(id))return null;
        if(original.getType()!=Material.PAPER&&!twilightFood(id))return null;
        TemplateProfile profile=profile(id,definition::buildBukkitItem);
        if(!needsRepair(original,profile))return null;
        ItemStack template=profile.template;
        ItemStack result=original.clone();var meta=result.getItemMeta();boolean changed=false;
        if(profile.hasItemName&&!meta.hasItemName()&&!meta.hasDisplayName()){meta.itemName(profile.itemName);changed=true;}
        if((profile.juice||profile.twilightFood)&&profile.hasLore&&!meta.hasLore()){meta.lore(profile.lore);changed=true;}
        if(changed)result.setItemMeta(meta);
        if(profile.light&&VersionHelper.isOrAbove1_21_2&&!TavernDataComponents.hasEquippable(original)){
            if(TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.EQUIPPABLE))changed=true;
        }
        if(profile.juice&&!VersionHelper.isOrAbove1_21_2&&!TavernDataComponents.hasConsumable(original)){
            if(TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.FOOD))changed=true;
        }
        if(profile.drinkTemplate&&VersionHelper.isOrAbove1_21_2){
            Object currentExact=exactConsumable(original);
            if(currentExact==null&&profile.juice){
                if(TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.CONSUMABLE))changed=true;
            }else if(currentExact!=null&&!Objects.equals(currentExact,profile.exactConsumable)){
                Map<String,Object> current=TavernDataComponents.consumableMap(original);
                if(current!=null&&"drink".equals(TavernDataComponents.consumableAnimation(current))&&TavernDataComponents.consumableSeconds(current)==1.6f){
                    boolean update=false;
                    String currentSound=TavernDataComponents.consumableSound(current);
                    if("minecraft:entity.generic.eat".equals(currentSound)&&!Objects.equals(currentSound,profile.expectedSound)){current.put("sound",profile.expectedSoundRaw);update=true;}
                    if(TavernDataComponents.consumableHasParticles(current)&&!profile.expectedHasParticles){current.put("has_consume_particles",false);update=true;}
                    if(update){TavernDataComponents.setConsumableMap(result,current);changed=true;}
                }
            }
            if(profile.juice){
                if(!TavernDataComponents.hasUseRemainder(original)&&TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.USE_REMAINDER))changed=true;
                if(original.getMaxStackSize()==64&&original.getAmount()<=16&&profile.maxStackSize==16){TavernDataComponents.setMaxStackSize(result,16);changed=true;}
            }
        }
        return changed?result:null;
    }
    private void slot(Player player,int slot){
        if(!active()||!Bukkit.isOwnedByCurrentRegion(player)||slot<0||slot>=player.getInventory().getSize())return;
        ItemStack current=player.getInventory().getItem(slot);if(!candidate(current))return;
        ItemStack fixed=prepare(current);if(fixed==null)return;
        if(active()&&Objects.equals(player.getInventory().getItem(slot),current))player.getInventory().setItem(slot,fixed);
    }
    private void scan(Player player){if(!active()||!Bukkit.isOwnedByCurrentRegion(player))return;for(int i=0;i<player.getInventory().getSize();i++)slot(player,i);}
    public static void clearTemplates(){PROFILES.clear();}
    public void start(){PROFILES.clear();Bukkit.getPluginManager().registerEvents(this,plugin);for(Player player:Bukkit.getOnlinePlayers())SafeScheduler.runEntity(plugin,player,()->scan(player));}
    @Override public void close(){HandlerList.unregisterAll(this);PROFILES.clear();}
    @EventHandler public void join(PlayerJoinEvent event){SafeScheduler.runEntity(plugin,event.getPlayer(),()->scan(event.getPlayer()));}
    @EventHandler public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){PROFILES.clear();for(Player player:Bukkit.getOnlinePlayers())SafeScheduler.runEntity(plugin,player,()->scan(player));}
    @EventHandler(priority=EventPriority.MONITOR) public void changed(PlayerInventorySlotChangeEvent event){
        if(!active())return;var item=event.getNewItemStack();if(!candidate(item))return;var definition=CraftEngineItems.byItemStack(item);
        if(definition==null)return;
        String id=definition.id().asString();
        if(!owned(id)||(item.getType()!=Material.PAPER&&!twilightFood(id))||!needsRepair(item,profile(id,definition::buildBukkitItem)))return;
        int slot=event.getSlot();SafeScheduler.runEntity(plugin,event.getPlayer(),()->slot(event.getPlayer(),slot));
    }
    public static int migrate(Path pack,InputStream source)throws IOException{
        if(source==null)throw new IOException("Missing item label templates");Path root=pack.toRealPath();int count=0;var cocktailTemplates=new HashMap<String,byte[]>();var legacyCocktailItems=legacyCocktailItems(root);
        try(var zip=new ZipInputStream(source)){java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null){
            String name=entry.getName();
            if(name.equals("migrations/cocktail-ingredients.json")){byte[] bytes=zip.readNBytes(8_388_609);if(bytes.length>8_388_608)throw new IOException("Oversized cocktail migration");cocktailTemplates.put(name,bytes);continue;}
            if(entry.isDirectory()||!name.startsWith("configuration/")||!name.endsWith(".yml"))continue;
            Path file=root.resolve(name).normalize();if(!file.startsWith(root))throw new IOException("Item label path escapes pack");if(!Files.isRegularFile(file))continue;file=file.toRealPath();if(!file.startsWith(root))throw new IOException("Item label file points outside pack");
            byte[] template=zip.readNBytes(8_388_609);if(template.length>8_388_608)throw new IOException("Oversized label template");
            if(name.equals("configuration/recipe/cocktail_ingredients.yml")||name.equals("configuration/world_liquor/cocktail_ingredients.yml")){cocktailTemplates.put(name,template);continue;}
            if(name.equals("configuration/recipe/pressing_tub.yml")){
                var yaml=yaml();Node defaults=load(yaml,new String(template,StandardCharsets.UTF_8));String section="kaleidoscope_tavern:pressing_recipes",recipe="kaleidoscope_tavern:pressing_tub/grape_bucket";
                Node replacement=child(child(child(defaults,section),recipe),"ingredients");
                if(replacement instanceof SequenceNode list&&list.getValue().stream().anyMatch(node->node instanceof ScalarNode value&&(value.getValue().equals("#c:fruits/grapes")||value.getValue().equals("#forge:fruits/grapes")))){
                    byte[] before=Files.readAllBytes(file);Node current=load(yaml,new String(before,StandardCharsets.UTF_8)),recipes=child(current,section),installed=child(recipes,recipe),ingredients=child(installed,"ingredients");
                    if(installed instanceof MappingNode original&&ingredients instanceof SequenceNode old&&old.getValue().size()==1&&old.getValue().getFirst() instanceof ScalarNode id&&(id.getValue().equals("kaleidoscope_tavern:grape")||id.getValue().equals("#forge:fruits/grapes"))){
                        var next=copy(original);put(next,"ingredients",replacement);put((MappingNode)recipes,recipe,next);var output=new StringWriter();yaml.serialize(current,output);save(root,file,before,output.toString());count++;
                    }
                }
                continue;
            }
            String text=new String(template,StandardCharsets.UTF_8);if(!text.startsWith("items:")&&!text.contains("\nitems:"))continue;var yaml=yaml();Node defaults=load(yaml,text),fresh=child(defaults,"items");if(!(fresh instanceof MappingNode items))continue;
            byte[] before=Files.readAllBytes(file);
            String original=new String(before,StandardCharsets.UTF_8);
            Node current=load(yaml,original),installed=child(current,"items");
            int previousCount=count;
            boolean changed=false, componentsChanged=false;
            for(NodeTuple entryNode:items.getValue()){
                if(!(entryNode.getKeyNode() instanceof ScalarNode key))continue;String id=key.getValue();if(!owned(id))continue;
                Node section=child(installed,id),data=child(section,"data"),label=child(child(entryNode.getValueNode(),"data"),"item_name");if(!(section instanceof MappingNode item)||data!=null&&!(data instanceof MappingNode)||!(label instanceof ScalarNode expected))continue;
                Node old=child(data,"item_name");boolean placeholder=id.endsWith("_sandwich_board")&&old instanceof ScalarNode value&&Objects.equals(value.getValue(),"<!i><white>"+id.substring(id.indexOf(':')+1));
                if(old==null||placeholder){var nextData=data==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)data);var nextItem=copy(item);put(nextData,"item_name",new ScalarNode(Tag.STR,expected.getValue(),null,null,DumperOptions.ScalarStyle.PLAIN));put(nextItem,"data",nextData);put((MappingNode)installed,id,nextItem);changed=true;count++;}
                Node hint=child(child(entryNode.getValueNode(),"data"),"lore");
                if(twilightFood(id)&&child(child(installed,id),"data") instanceof MappingNode currentData&&child(currentData,"lore")==null&&hint!=null){
                    var nextData=copy(currentData);
                    put(nextData,"lore",hint);
                    var nextItem=copy((MappingNode)child(installed,id));
                    put(nextItem,"data",nextData);
                    put((MappingNode)installed,id,nextItem);
                    changed=true;count++;
                }
                if(child(child(entryNode.getValueNode(),"settings"),"tags") instanceof SequenceNode sourceTags){
                    var required=sourceTags.getValue().stream().filter(node->node instanceof ScalarNode tag&&(legacyCocktailItems.contains(id)&&tag.getValue().startsWith("kaleidoscope_tavern:cocktail_ingredient")||id.equals("kaleidoscope_tavern:grape")&&(tag.getValue().equals("c:fruits/grapes")||tag.getValue().equals("forge:fruits/grapes")))).toList();if(!required.isEmpty()){
                    var currentItem=(MappingNode)child(installed,id);Node oldSettings=child(currentItem,"settings");if(oldSettings!=null&&!(oldSettings instanceof MappingNode))throw new IOException("Invalid ingredient settings; original retained");
                    var settings=oldSettings==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)oldSettings);Node oldTags=child(settings,"tags");if(oldTags!=null&&!(oldTags instanceof SequenceNode))throw new IOException("Invalid ingredient tags; original retained");
                    var values=new ArrayList<Node>();if(oldTags instanceof SequenceNode tags)values.addAll(tags.getValue());
                    boolean append=false;for(Node requiredTag:required)if(values.stream().noneMatch(node->node instanceof ScalarNode tag&&tag.getValue().equals(((ScalarNode)requiredTag).getValue()))){values.add(requiredTag);append=true;}
                    if(append){put(settings,"tags",new SequenceNode(Tag.SEQ,values,DumperOptions.FlowStyle.BLOCK));var next=copy(currentItem);put(next,"settings",settings);put((MappingNode)installed,id,next);changed=true;count++;}
                    }
                }
                var upgraded=useComponents(id,(MappingNode)child(installed,id),entryNode.getValueNode());
                if(upgraded!=null){put((MappingNode)installed,id,upgraded);changed=true;componentsChanged=true;count++;}
            }
            if(changed){
                String output=render(yaml,current);
                // Recover the managed bytes only when undoing the old serializer's output leaves
                // exactly the bundled document, including its comments, scalar styles and order.
                if (componentsChanged && output.equals(render(yaml, defaults))
                        && original.equals(render(yaml, load(yaml, original)))) output = text;
                if (output.equals(original)) count = previousCount;
                else save(root, file, before, output);
            }
        }}return count+migrateCocktailTraits(root,cocktailTemplates);
    }
    private static Set<String> legacyCocktailItems(Path root)throws IOException{
        var legacy=new HashSet<String>();
        for(String relative:List.of("configuration/recipe/cocktail_ingredients.yml","configuration/world_liquor/cocktail_ingredients.yml")){
            Path file=root.resolve(relative);if(!Files.isRegularFile(file))continue;file=file.toRealPath();if(!file.startsWith(root))throw new IOException("Cocktail configuration escaped pack");
            Node section=child(load(yaml(),Files.readString(file,StandardCharsets.UTF_8)),"kaleidoscope_tavern:cocktail_ingredients");if(!(section instanceof MappingNode entries))continue;
            for(NodeTuple pair:entries.getValue())if(pair.getKeyNode() instanceof ScalarNode id&&child(pair.getValueNode(),"metadata_only")==null&&child(pair.getValueNode(),"color") instanceof ScalarNode){
                Node enabled=child(pair.getValueNode(),"enable");if(!(enabled instanceof ScalarNode value)||!value.getValue().equalsIgnoreCase("false"))legacy.add(id.getValue());
            }
        }
        return Set.copyOf(legacy);
    }
    private static int migrateCocktailTraits(Path root,Map<String,byte[]> templates)throws IOException{
        byte[] fingerprint=templates.get("migrations/cocktail-ingredients.json");if(fingerprint==null)return 0;
        var yaml=yaml();Node baseline=load(yaml,new String(fingerprint,StandardCharsets.UTF_8));int changed=0;
        for(var entry:templates.entrySet()){
            if(!entry.getKey().startsWith("configuration/"))continue;Path file=root.resolve(entry.getKey()).toRealPath();if(!file.startsWith(root))throw new IOException("Cocktail migration escaped pack");
            byte[] before=Files.readAllBytes(file);Node document=load(yaml,new String(before,StandardCharsets.UTF_8)),fresh=load(yaml,new String(entry.getValue(),StandardCharsets.UTF_8));String section="kaleidoscope_tavern:cocktail_ingredients";
            Node installed=child(document,section),defaults=child(fresh,section);boolean update=false;
            if(!(installed instanceof MappingNode current)||!(defaults instanceof MappingNode next))continue;
            for(NodeTuple pair:next.getValue()){
                if(!(pair.getKeyNode() instanceof ScalarNode key)||!(child(pair.getValueNode(),"metadata_only") instanceof ScalarNode flag)||!flag.getValue().equals("true"))continue;
                String id=key.getValue();Node old=child(current,id),expected=child(child(baseline,entry.getKey()),id);if(!(old instanceof MappingNode original)||!(expected instanceof MappingNode known)||child(old,"metadata_only")!=null)continue;
                boolean same=true;for(NodeTuple field:known.getValue())if(!(field.getKeyNode() instanceof ScalarNode name)||!(field.getValueNode() instanceof ScalarNode value)||!(child(old,name.getValue()) instanceof ScalarNode actual)||!actual.getValue().equals(value.getValue())){same=false;break;}
                if(!same)continue;var replacement=copy(original);replacement.getValue().removeIf(field->field.getKeyNode() instanceof ScalarNode name&&name.getValue().equals("color"));put(replacement,"metadata_only",flag);put(current,id,replacement);update=true;changed++;
            }
            if(update){var output=new StringWriter();yaml.serialize(document,output);save(root,file,before,output.toString());}
        }
        return changed;
    }
    private static final String MODERN = "$$>=1.21.2", LEGACY = "$$<1.21.2";
    private static final String CONSUMABLE = "minecraft:consumable", EQUIPPABLE = "minecraft:equippable", FOOD = "minecraft:food";

    private static MappingNode useComponents(String id, MappingNode installed, Node fresh) throws IOException {
        Node defaults = child(fresh, "data"), components = child(defaults, "components");
        boolean light = StringLightRules.light(id), bucket = juice(id);
        String key = light ? EQUIPPABLE : CONSUMABLE;
        Node expected = useValue(components, key);
        if (!(expected instanceof MappingNode) || (!light && !drink(expected, false))) return null;

        var data = editable(child(installed, "data"));
        if (data == null || otherDefinition(data, "components", null)) return null;
        var next = editable(child(data, "components"));
        if (next == null || conflict(next, key, expected)) return null;
        Node current = useValue(next, key);
        // Only buckets and lights historically gained a missing component. Do not enable other items.
        if (current == null && !light && !bucket) return null;
        if (current != null && !(current instanceof MappingNode)) return null;
        Node value = current == null ? expected : current;
        boolean standardDrink = !light && (current == null || drink(current, true));
        if (standardDrink && current instanceof MappingNode existing) {
            var repaired = copy(existing);
            boolean update = fill(repaired, expected, "sound");
            update |= fill(repaired, expected, "has_consume_particles");
            if (update) value = repaired;
        }
        boolean changed = writeUse(next, components, key, value);
        if (!light) {
            Node remainder = useValue(defaults, "use_remainder");
            if (remainder != null) {
                if (conflict(data, "use_remainder", remainder)) return null;
                Node old = useValue(data, "use_remainder");
                if (old != null || bucket) changed |= writeUse(data, defaults, "use_remainder", old == null ? remainder : old);
            }
            // Some drinks also have modern food. Only relocate a known stock definition;
            // custom unversioned food already applies on old versions and must not be shadowed.
            Node food = child(next, FOOD), modernFood = child(child(components, MODERN), FOOD);
            if (standardDrink && sameDefaults(food, modernFood) && child(child(next, MODERN), FOOD) == null) {
                changed |= writeUse(next, components, FOOD, food);
            }
            Node legacyFood = child(child(components, LEGACY), FOOD);
            if (standardDrink && legacyFood instanceof MappingNode && child(next, FOOD) == null
                    && !otherDefinition(next, FOOD, MODERN)) {
                var legacy = editable(child(next, LEGACY));
                if (legacy == null) return null;
                put(legacy, FOOD, legacyFood);
                put(next, LEGACY, legacy);
                changed = true;
            }
        }
        var item = copy(installed);
        if (bucket) {
            changed |= fill(next, components, "minecraft:max_stack_size");
            changed |= fill(data, defaults, "lore");
            var settings = editable(child(installed, "settings"));
            if (settings != null && fill(settings, child(fresh, "settings"), "craft_remainder")) {
                put(item, "settings", settings);
                changed = true;
            }
        }
        if (!changed) return null;
        put(data, "components", next);
        put(item, "data", data);
        return item;
    }

    private static boolean drink(Node node, boolean allowMissing) throws IOException {
        Node animation = child(node, "animation"), duration = child(node, "consume_seconds");
        return (animation == null ? allowMissing : animation instanceof ScalarNode type && type.getValue().equals("drink"))
                && (duration == null ? allowMissing : duration instanceof ScalarNode seconds && seconds.getValue().equals("1.6"));
    }

    private static MappingNode editable(Node node) {
        if (node == null) return new MappingNode(Tag.MAP, new ArrayList<>(), DumperOptions.FlowStyle.BLOCK);
        return node instanceof MappingNode map ? copy(map) : null;
    }

    private static Node useValue(Node parent, String key) throws IOException {
        Node guarded = child(child(parent, MODERN), key);
        return guarded != null ? guarded : child(parent, key);
    }

    // Do not shadow a shorthand component or a condition we cannot safely merge.
    private static boolean otherDefinition(MappingNode parent, String key, String allowedGuard) throws IOException {
        String alias = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : null;
        if (alias != null && child(parent, alias) != null) return true;
        for (NodeTuple pair : parent.getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode name) || !name.getValue().startsWith("$$")) continue;
            if (alias != null && child(pair.getValueNode(), alias) != null) return true;
            if (!name.getValue().equals(allowedGuard) && child(pair.getValueNode(), key) != null) return true;
        }
        return false;
    }

    private static boolean fill(MappingNode target, Node defaults, String key) throws IOException {
        Node value = child(defaults, key);
        if (value == null || child(target, key) != null || otherDefinition(target, key, null)) return false;
        put(target, key, value);
        return true;
    }

    // The faulty migration copied scalar-only stock maps beside their guarded originals.
    // Check both copies, including scalar types and extra keys, before dropping anything.
    private static boolean sameDefaults(Node value, Node expected) throws IOException {
        if (!(value instanceof MappingNode actual) || !(expected instanceof MappingNode stock)
                || !actual.getTag().equals(stock.getTag()) || actual.getValue().size() != stock.getValue().size()) return false;
        for (NodeTuple pair : stock.getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode key) || !(pair.getValueNode() instanceof ScalarNode field)
                    || !(child(actual, key.getValue()) instanceof ScalarNode found)
                    || !found.getTag().equals(field.getTag()) || !found.getValue().equals(field.getValue())) return false;
        }
        return true;
    }

    private static boolean conflict(MappingNode parent, String key, Node expected) throws IOException {
        Node modern = child(parent, MODERN);
        if (modern != null && !(modern instanceof MappingNode)) return true;
        if (otherDefinition(parent, key, MODERN)) return true;
        Node direct = child(parent, key), guarded = child(modern, key);
        return direct != null && guarded != null && !(sameDefaults(direct, expected) && sameDefaults(guarded, expected));
    }

    // Work on detached maps only. Keep the existing key (including its comments) when moving it.
    private static boolean writeUse(MappingNode parent, Node defaults, String key, Node value) throws IOException {
        Node direct = child(parent, key), modern = child(parent, MODERN), guarded = child(modern, key);
        boolean useGuard = guarded != null || child(child(defaults, MODERN), key) != null
                || (direct == null && (modern != null || child(parent, LEGACY) != null));
        if (!useGuard) {
            if (value == direct) return false;
            put(parent, key, value);
            return true;
        }
        if (direct == null && value == guarded) return false;
        var branch = editable(modern);
        if (direct != null) {
            for (var it = parent.getValue().iterator(); it.hasNext();) {
                NodeTuple entry = it.next();
                if (entry.getKeyNode() instanceof ScalarNode name && name.getValue().equals(key)) {
                    if (guarded == null) branch.getValue().add(entry);
                    it.remove();
                    break;
                }
            }
        }
        put(branch, key, value);
        put(parent, MODERN, branch);
        return true;
    }

    private static String render(Yaml yaml, Node node) {
        var writer = new StringWriter();
        yaml.serialize(node, writer);
        return writer.toString();
    }
    // CE permits an empty block-state key; Bukkit's path-based configuration cannot preserve it.
    static Yaml yaml(){var loader=new LoaderOptions();loader.setProcessComments(true);var dumper=new DumperOptions();dumper.setProcessComments(true);return new Yaml(new org.yaml.snakeyaml.constructor.SafeConstructor(loader),new org.yaml.snakeyaml.representer.Representer(dumper),dumper,loader);}
    static Node load(Yaml yaml,String value)throws IOException{try{return yaml.compose(new StringReader(value));}catch(org.yaml.snakeyaml.error.YAMLException error){throw new IOException("Invalid item configuration; original retained",error);}}
    static Node child(Node parent,String name)throws IOException{if(!(parent instanceof MappingNode map))return null;Node found=null;for(NodeTuple pair:map.getValue())if(pair.getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name)){if(found!=null)throw new IOException("Duplicate item configuration key: "+name);found=pair.getValueNode();}return found;}
    static MappingNode copy(MappingNode node){var copy=new MappingNode(node.getTag(),new ArrayList<>(node.getValue()),node.getFlowStyle());copy.setBlockComments(node.getBlockComments());copy.setInLineComments(node.getInLineComments());copy.setEndComments(node.getEndComments());return copy;}
    static void put(MappingNode map,String name,Node value){var entries=map.getValue();for(int i=0;i<entries.size();i++)if(entries.get(i).getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name)){entries.set(i,new NodeTuple(key,value));return;}entries.add(new NodeTuple(new ScalarNode(Tag.STR,name,null,null,DumperOptions.ScalarStyle.PLAIN),value));}
    private static void save(Path root,Path file,byte[] before,String value)throws IOException{
        String hash;try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path backup=file.resolveSibling(file.getFileName()+".pre-item-labels-"+hash+".bak");if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting item-label backup");}else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
        byte[] after=value.getBytes(StandardCharsets.UTF_8);
        Path temp=Files.createTempFile(file.getParent(),"item-labels-",".tmp");try{Files.write(temp,after);if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Item configuration changed during migration");AtomicFiles.moveReplace(temp,file);}finally{Files.deleteIfExists(temp);}
        ContentInstaller.recordMigration(root,file,before,after);
    }
}
