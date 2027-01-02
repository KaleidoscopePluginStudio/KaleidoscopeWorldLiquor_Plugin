package ict.minesunshineone.worldliquor.block.entity;

import net.kaleidoscope.lib.block.LoadedControllers;
import net.kaleidoscope.lib.compat.GameRuleCompat;
import net.kaleidoscope.lib.recipe.CraftingPolicy;
import net.kaleidoscope.lib.item.Items;
import net.kaleidoscope.lib.util.PreparedPlayerOutput;
import ict.minesunshineone.tavern.recipe.BarrelFluids;
import ict.minesunshineone.worldliquor.block.entity.render.FreezerContents;
import ict.minesunshineone.worldliquor.plugin.KaleidoscopeWorldLiquorPlugin;
import ict.minesunshineone.worldliquor.recipe.*;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.bukkit.world.BukkitContainer;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.entity.tick.BlockEntityTicker;
import net.momirealms.craftengine.core.block.entity.tick.SleepingBlockEntityTicker;
import net.momirealms.craftengine.core.block.entity.render.element.BlockEntityElement;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.*;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.inventory.CraftInventoryProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.inventory.*;
import org.bukkit.entity.*;
import org.bukkit.event.block.BlockRedstoneEvent;
import net.kyori.adventure.text.Component;
import java.util.*;
import java.util.function.BooleanSupplier;

/** One item per input slot; automation callbacks only mark state dirty and never start a batch reentrantly. */
public final class FreezerController extends BlockEntityController implements net.kaleidoscope.lib.fluid.FluidPort {
    private static final LoadedControllers<FreezerController> LOADED = new LoadedControllers<>();
    private static final int[] SLOTS_EMPTY = new int[0];
    private static final int[] SLOTS_OUTPUT = new int[] { 4 };
    private static final int[] SLOTS_INPUT = new int[] { 0, 1, 2, 3 };
    private final SleepingBlockEntityTicker<FreezerController> ticker =
            new SleepingBlockEntityTicker<>((level, pos, block, controller) -> controller.tick());
    private final KaleidoscopeWorldLiquorPlugin plugin;
    private final FreezerState state = new FreezerState();
    private final ItemStack[] inputs = {ItemStack.empty(),ItemStack.empty(),ItemStack.empty(),ItemStack.empty()};
    private ItemStack product = ItemStack.empty();
    private final FreezerContents contents;
    private final Object container;
    private final Inventory inventory;
    private final int chunkX, chunkZ;
    private boolean matchDirty=true, renderDirty=true, suppressDrops, powered, initialized, delivering, destroyed;
    private Boolean pendingPower;
    private long recipeVersion=-1, revision, previewRevision = -1, previewRecipeVersion = -1;
    private int lastSignal=-1, saveCounter;
    private FreezerRecipe matched;
    private ItemStack cachedPreview = ItemStack.empty();
    private Object previewPolicy, matchPolicy;
    public FreezerController(BlockEntity entity, KaleidoscopeWorldLiquorPlugin plugin) {
        super(entity); this.plugin=plugin; this.chunkX=entity.pos.x()>>4; this.chunkZ=entity.pos.z()>>4; contents=new FreezerContents(plugin,entity.pos);
        container=CraftEngine.instance().platform().createContainer(new Container()); inventory=CraftInventoryProxy.INSTANCE.newInstance(container);
    }
    private org.bukkit.World world() { return (org.bukkit.World) blockEntity.world.world().platformWorld(); }
    public Location location() {
        return new Location(world(), blockEntity.pos.x()+.5, blockEntity.pos.y()+.5, blockEntity.pos.z()+.5);
    }
    public static void clearLoaded() { LOADED.clear(); }
    public static void wakeAll() {
        LOADED.onRegions(controller -> {
            controller.previewRevision = -1;
            controller.matchDirty = true;
            controller.renderDirty = true;
            controller.ticker.wakeUp();
        });
    }
    private static ItemStack copy(ItemStack item) {
        return item == null || item.isEmpty() ? ItemStack.empty() : ItemStackUtils.ensureCraftItemStack(item.clone());
    }
    private boolean sourceOwned() {
        if (destroyed || !plugin.isEnabled() || blockEntity.world == null || !blockEntity.isValid()) return false;
        org.bukkit.World current=world();
        return current.isChunkLoaded(chunkX,chunkZ)
                && Bukkit.isOwnedByCurrentRegion(current,chunkX,chunkZ)
                && blockEntity.world.getBlockEntityAtIfLoaded(blockEntity.pos,false)==blockEntity
                && blockEntity.world.getBlockStateAtIfLoaded(blockEntity.pos)==blockEntity.blockState;
    }
    public boolean owned() { return !delivering && sourceOwned(); }
    private Object level() { return blockEntity.world.world().minecraftWorld(); }
    private Object pos() { return LocationUtils.toBlockPos(blockEntity.pos); }
    public boolean open() { return blockEntity.blockState.get(blockEntity.blockState.<Boolean>getProperty("open")); }
    public String fluid() { return state.fluid(); }
    public int fluidAmount() { return state.amount(); }
    @Override public int amount() { return state.amount(); }
    @Override public int capacity() { return BUCKET; }
    @Override public boolean insertExact(String id, int volume, boolean simulate) {
        if (volume != BUCKET || !owned() || !open() || net.momirealms.craftengine.core.plugin.CraftEngine.instance().isReloading()
                || !("minecraft:milk".equals(id) || plugin.tavern().barrelFluids().byFluid(id) != null)
                || state.fill(id, volume, true) != volume) return false;
        return simulate || fill(id, volume, false) == volume;
    }
    @Override public boolean extractExact(String id, int volume, boolean simulate) {
        if (volume != BUCKET || !owned() || !open() || net.momirealms.craftengine.core.plugin.CraftEngine.instance().isReloading()
                || !state.fluid().equals(id) || state.drain(volume, true) != volume) return false;
        if (!simulate) { state.drain(volume, false); changed(); }
        return true;
    }
    public boolean working() { return state.working(); }
    public boolean hasOutput() { return state.hasOutput(); }
    public int remainingTicks() { return state.remaining(); }
    public int totalTicks() { return state.batch() == null ? 0 : state.batch().ticks(); }
    public int outputCount() { return state.output(); }
    public int batchMaxCount() { return state.batch() == null ? 0 : state.batch().count(); }
    public ItemStack snapshotProduct() { return product.isEmpty() ? ItemStack.empty() : product.clone(); }
    public Set<String> requiredCarriers() { return state.batch() == null ? Set.of() : state.batch().carriers(); }
    public List<ItemStack> snapshotInputs() {
        List<ItemStack> list = new ArrayList<>(4);
        for (ItemStack item : inputs) {
            if (!item.isEmpty()) list.add(item.clone());
        }
        return list;
    }
    public ItemStack previewMatchedOutput() {
        if (!owned() || !state.mutable()) return ItemStack.empty();
        long currentRecipeVersion = plugin.freezerRecipes().version();
        Object policy = CraftingPolicy.revision();
        if (previewPolicy == policy && previewRevision == revision && previewRecipeVersion == currentRecipeVersion) {
            return this.cachedPreview.isEmpty() ? ItemStack.empty() : this.cachedPreview.clone();
        }
        match();
        ItemStack result = (matched == null || !matched.allowed())
                ? ItemStack.empty()
                : Items.create(matched.result(), matched.count());
        this.cachedPreview = result == null ? ItemStack.empty() : result;
        this.previewPolicy = policy;
        this.previewRevision = this.revision;
        this.previewRecipeVersion = currentRecipeVersion;
        return this.cachedPreview.isEmpty() ? ItemStack.empty() : this.cachedPreview.clone();
    }
    public int signal() { int filled=0; for (ItemStack item:inputs) if (!item.isEmpty()) filled++; return state.signal(filled); }
    public Object container() { return owned() && !state.working() ? container : null; }
    private void changed() { revision++; matchDirty=true; renderDirty=true; ticker.wakeUp(); if (blockEntity.world!=null) blockEntity.world.blockEntityChanged(blockEntity.pos); }
    private boolean set(boolean open) {
        ImmutableBlockState current=blockEntity.blockState;
        ImmutableBlockState next=current.with(current.<Boolean>getProperty("open"),open);
        var workingProp=next.<Boolean>getProperty("working");
        if (workingProp!=null) next=next.with(workingProp,state.working());
        if (next==current) return true;
        return LevelWriterProxy.INSTANCE.setBlock(level(),pos(),next.customBlockState().minecraftState(),UpdateFlags.UPDATE_ALL);
    }
    private boolean blocked() {
        return ict.minesunshineone.worldliquor.block.behavior.FreezerNative.blocked(level(),pos());
    }
    public boolean acceptsTap(String fluid) { return insertExact(fluid, BUCKET, true); }
    public boolean fillTap(String fluid) { return insertExact(fluid, BUCKET, false); }
    public int fill(String fluid,int amount,boolean simulate) {
        if (!owned()) return 0;
        java.util.Objects.requireNonNull(fluid, "fluid");
        int filled=state.fill(fluid,amount,simulate); if (!simulate && filled>0) changed(); return filled;
    }
    private void match() {
        Object policy = CraftingPolicy.revision();
        if (!state.mutable() || (!matchDirty && matchPolicy == policy && recipeVersion == plugin.freezerRecipes().version())) return;
        List<String> ids=new ArrayList<>(); for (ItemStack item:inputs) if (!item.isEmpty()) ids.add(Items.id(item));
        matched=plugin.freezerRecipes().match(state.fluid(),state.amount(),ids); matchPolicy=policy; matchDirty=false;
    }
    private boolean begin() {
        if (!state.mutable()) return false;
        match(); if (matched==null || !matched.allowed()) { matched=null; return false; }
        ItemStack result=Items.create(matched.result(),1); if (result==null) { matched=null; return false; }
        // The batch owns its ingredients and fluid from begin onwards, including on disk.
        // Never gate tick/take or a reload would strand an already paid-for product.
        if (!state.begin(matched)) return false;
        product=result; Arrays.fill(inputs,ItemStack.empty()); changed(); set(false); return true;
    }
    public boolean interact(Player player,EquipmentSlot hand) {
        if (delivering) return true;
        if (!owned() || !Bukkit.isOwnedByCurrentRegion(player)||player.getWorld()!=world()) return false;
        if (state.working()) { player.sendActionBar(Component.translatable("message.kaleidoscope_world_liquor.freezer.remaining_time",Component.text(state.remaining()/20))); return true; }
        if (player.isSneaking()) {
            if (open()) { if (!begin()) { set(false); changed(); } sound("minecraft:block.barrel.close"); }
            else if (!blocked()) { set(true); changed(); sound("minecraft:block.barrel.open"); }
            else player.sendMessage(Component.translatable("message.kaleidoscope_world_liquor.freezer.blocked"));
            return true;
        }
        if (!open()) return false;
        ItemStack held=player.getInventory().getItem(hand).clone();
        if (state.hasOutput()) {
            if (!state.batch().carriers().isEmpty() && !state.batch().carriers().contains(Items.id(held))) {
                player.sendActionBar(Component.translatable("message.kaleidoscope_world_liquor.freezer.need_item",carrierLabel(state.batch().carriers()))); return true;
            }
            ItemStack result=product.asOne();
            boolean delivered=deliver(player,List.of(result),state.batch().carriers().isEmpty()?null:hand,()->state.take(1));
            if (!delivered) return true;
            sound("minecraft:entity.item.pickup"); return true;
        }
        if (held.isEmpty()) {
            for (int slot=3; slot>=0; slot--) if (!inputs[slot].isEmpty()) {
                ItemStack item=inputs[slot].clone();int index=slot;
                boolean delivered=deliver(player,List.of(item),null,()->inputs[index]=ItemStack.empty());
                if (delivered) sound("minecraft:entity.item_frame.remove_item"); break;
            }
            return true;
        }
        String heldId = Items.id(held);
        BarrelFluids.Container filled=plugin.tavern().barrelFluids().filled(heldId);
        boolean milkBucket = held.getType()==org.bukkit.Material.MILK_BUCKET;
        String fluid=milkBucket ? "minecraft:milk" : filled==null ? "" : filled.fluid();
        int amount=milkBucket ? 1000 : filled==null ? 0 : filled.amount();
        if (!fluid.isEmpty()) {
            if (state.fill(fluid,amount,true)==amount) {
                String empty=milkBucket ? "minecraft:bucket" : filled.empty();
                ItemStack result=Items.create(empty,1); if (result==null) return true;
                boolean creative=player.getGameMode()==GameMode.CREATIVE;
                boolean delivered=deliver(player,creative?List.of():List.of(result),creative?null:hand,()->state.fill(fluid,amount,false));
                if (!delivered) return true;
                sound("minecraft:item.bucket.empty"); return true;
            }
            return true;
        }
        if ("minecraft:bucket".equals(heldId) && "minecraft:milk".equals(state.fluid()) && state.amount()>=1000) {
            ItemStack result=Items.create("minecraft:milk_bucket",1); if (result==null) return true;
            boolean creative=player.getGameMode()==GameMode.CREATIVE;
            boolean delivered=deliver(player,creative?List.of():List.of(result),creative?null:hand,()->state.drain(1000,false));
            if (!delivered) return true;
            sound("minecraft:item.bucket.fill"); return true;
        }
        var drained=plugin.tavern().barrelFluids().empty(heldId,state.fluid(),state.amount());
        if (drained!=null) {
            ItemStack result=Items.create(drained.filled(),1); if (result==null) return true;
            boolean creative=player.getGameMode()==GameMode.CREATIVE;
            boolean delivered=deliver(player,creative?List.of():List.of(result),creative?null:hand,()->state.drain(drained.amount(),false));
            if (!delivered) return true;
            sound("minecraft:item.bucket.fill"); return true;
        }
        if (plugin.tavern().barrelFluids().container(heldId)) return true;
        for (int slot=0; slot<4; slot++) if (inputs[slot].isEmpty()) {
            ItemStack single = held.asOne();
            if (single.hasItemMeta() && single.serializeAsBytes().length > 2_250_000) return true;
            int index=slot;ItemStack added=copy(single),remaining=player.getGameMode()==GameMode.CREATIVE?held:held.asQuantity(held.getAmount()-1);
            if(transfer(player,()->inputs[index]=added,(allowed,commit)->PreparedPlayerOutput.replaceHand(player,hand,held,remaining,List.of(),plugin,allowed,commit)))sound("minecraft:entity.item_frame.add_item");return true;
        }
        return true;
    }
    private static Component carrierLabel(Set<String> carriers) {
        var builder = Component.text();
        boolean first = true;
        for (String id : carriers) {
            if (!first) {
                builder.append(Component.text("/"));
            }
            first = false;
            ItemStack sample = Items.create(id, 1);
            if (sample != null && !sample.isEmpty()) {
                builder.append(ict.minesunshineone.tavern.item.TavernDataComponents.effectiveName(sample));
            } else {
                builder.append(Component.text(id));
            }
        }
        return builder.build();
    }
    private boolean deliver(Player player,List<ItemStack> rewards,EquipmentSlot hand,Runnable remove) {
        return transfer(player,remove,(allowed,commit)->hand==null?PreparedPlayerOutput.claim(player,rewards,plugin,allowed,commit):PreparedPlayerOutput.exchange(player,hand,rewards.getFirst(),plugin,allowed,commit));
    }
    private boolean transfer(Player player,Runnable remove,java.util.function.BiFunction<BooleanSupplier,BooleanSupplier,Boolean> publish){
        if(!owned())return false;
        long version=revision;var world=blockEntity.world;var block=blockEntity.blockState;
        var before=Arrays.stream(inputs).map(ItemStack::clone).toArray(ItemStack[]::new);var originalProduct=product.clone();String fluid=state.fluid();int amount=state.amount(),remaining=state.remaining(),output=state.output();var batch=state.batch();
        BooleanSupplier same=()->sourceOwned()&&revision==version&&blockEntity.world==world&&blockEntity.blockState==block&&Arrays.equals(before,inputs)&&originalProduct.equals(product)
                &&fluid.equals(state.fluid())&&amount==state.amount()&&remaining==state.remaining()&&output==state.output()&&Objects.equals(batch,state.batch());
        BooleanSupplier allowed=()->same.getAsBoolean()&&Bukkit.isOwnedByCurrentRegion(player)&&player.getWorld()==world()
                &&BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.INTERACT,location())&&same.getAsBoolean();
        BooleanSupplier commit=()->{if(!same.getAsBoolean())return false;remove.run();return true;};
        delivering=true;
        try {
            boolean done=publish.apply(allowed,commit);
            if(done)changed();return done;
        } finally { delivering=false; drainPendingPower(); }
    }
    private void sound(String id) { world().playSound(location(),id,1,1); }
    public void powerChanged(boolean value) {
        if (delivering) { pendingPower = value; ticker.wakeUp(); return; }
        if (!owned() || value==powered) return;
        delivering = true;
        try {
            var event=new BlockRedstoneEvent(location().getBlock(),powered?15:0,value?15:0);
            if (!event.callEvent() || !sourceOwned()) return;
            value=event.getNewCurrent()>0; if (value==powered) return;
            powered=value; changed();
            if (value && !open()) { if (!state.working() && !blocked()) { set(true); sound("minecraft:block.barrel.open"); } }
            else if (!value && open()) { if (!begin()) set(false); sound("minecraft:block.barrel.close"); }
        } finally {
            delivering = false;
        }
        drainPendingPower();
    }
    private void drainPendingPower() {
        while (pendingPower != null && owned()) {
            boolean next = pendingPower;
            pendingPower = null;
            powerChanged(next);
        }
    }
    @Override public <C extends BlockEntityController> BlockEntityTicker<C> createBlockEntityTicker(CEWorld world,ImmutableBlockState state) {
        return createTickerHelper(ticker);
    }
    private boolean canSleep(FreezerRecipes recipes) {
        // A paid batch cannot match again until its last serving is taken. Extraction calls changed().
        return !state.working() && pendingPower == null && !renderDirty && recipeVersion == recipes.version()
                && (state.hasOutput() || !matchDirty && (matched == null || open()));
    }
    private void tick() {
        FreezerRecipes recipes = plugin.freezerRecipes();
        if (recipes == null) return;
        if (pendingPower != null && owned()) drainPendingPower();
        if (canSleep(recipes)) {
            ticker.sleep();
            return;
        }
        if (!owned()) return;
        if (recipeVersion != recipes.version()) { recipeVersion = recipes.version(); matchDirty = true; renderDirty = true; contents.invalidate(); }
        if (state.working()) {
            if (state.tick()) { set(false); changed(); }
            else if (++saveCounter>=20) { saveCounter=0; blockEntity.world.blockEntityChanged(blockEntity.pos); }
        } else if (state.mutable()) { match(); if (!open() && matched!=null) begin(); }
        render();
        if (canSleep(recipes)) ticker.sleep();
    }
    private void render() {
        if (!renderDirty || !owned()) return;
        int signal=signal(); if (signal!=lastSignal) { lastSignal=signal; LevelProxy.INSTANCE.updateNeighbourForOutputSignal(level(),pos(),BlockStateUtils.getBlockOwner(blockEntity.blockState.customBlockState().minecraftState())); }
        if (!open()) contents.display.publish(List.of());
        else contents.rebuild(inputs,state.fluid(),state.amount(),state.batch()==null?"":state.batch().texture(),state.output(),state.batch()==null?0:state.batch().count(),blockEntity.blockState.get(blockEntity.blockState.<Direction>getProperty("facing")));
        renderDirty=false;
    }
    @Override public boolean hasElement() { return true; }
    @Override public void gatherElements(java.util.function.Consumer<BlockEntityElement> consumer) { consumer.accept(contents.display); }
    @Override public void preBlockStateChange(ImmutableBlockState state) { revision++; renderDirty=true; ticker.wakeUp(); }
    @Override public void onLoad() {
        matchDirty = renderDirty = true;
        previewRevision = -1;
        LOADED.add(this, plugin);
        contents.display.activate();
        ticker.wakeUp();
        if (owned()) { if (!initialized) { powered=open() && SignalGetterProxy.INSTANCE.hasNeighborSignal(level(),pos()); initialized=true; } set(open()); render(); }
    }
    @Override public void onUnload() { LOADED.remove(this); contents.display.deactivate(); }
    public void suppressDrops(boolean value) { suppressDrops=value; }
    @Override public void onRemove() {
        if (destroyed) return;
        destroyed = true;
        LOADED.remove(this);
        contents.display.deactivate();
        ItemStack[] drops = Arrays.stream(inputs).map(FreezerController::copy).toArray(ItemStack[]::new);
        Arrays.fill(inputs, ItemStack.empty()); // Source drops unused inputs; fluid and virtual finished/processing contents are discarded.
        if (blockEntity.world!=null && !suppressDrops && GameRuleCompat.blockDrops(world()))
            for (ItemStack input:drops) if (!input.isEmpty()) world().dropItem(location(),input);
    }
    @Override public void saveCustomData(CompoundTag tag) {
        var data=new CompoundTag(); data.putInt("version",1); data.putString("fluid",state.fluid()); data.putInt("amount",state.amount());
        data.putInt("remaining",state.remaining()); data.putInt("output",state.output()); data.putBoolean("powered",powered); data.putBoolean("initialized",initialized);
        for (int i=0;i<4;i++) if (!inputs[i].isEmpty()) data.putString("input"+i,encode(inputs[i]));
        if (state.batch()!=null) {
            var batch=state.batch(); data.putString("recipe",batch.recipe()); data.putString("result",batch.result()); data.putInt("count",batch.count());
            data.putInt("ticks",batch.ticks()); data.putString("texture",batch.texture()); data.putString("carriers",String.join("|",batch.carriers())); data.putString("product",encode(product));
        }
        tag.put("ict:kaleidoscope_tavern_freezer",data);
    }
    @Override public void loadCustomData(CompoundTag tag) {
        previewRevision = -1;
        revision++;
        var data=tag.getCompound("ict:kaleidoscope_tavern_freezer"); if (data==null) return;
        if (data.getInt("version",0)!=1) throw new IllegalArgumentException("Unknown freezer data version");
        ItemStack[] restored=new ItemStack[4];
        for (int i=0;i<4;i++) { restored[i]=data.containsKey("input"+i)?copy(decode(data.getString("input"+i))):ItemStack.empty(); if (restored[i].getAmount()>1) throw new IllegalArgumentException("Too many freezer inputs"); }
        FreezerState.Batch batch=null; ItemStack product=ItemStack.empty();
        if (data.containsKey("recipe")) {
            String carriers=data.getString("carriers","");
            batch=new FreezerState.Batch(data.getString("recipe"),data.getString("result"),data.getInt("count",0),data.getInt("ticks",0),data.getString("texture"),carriers.isEmpty()?Set.of():Set.copyOf(Arrays.asList(carriers.split("\\|"))));
            product=decode(data.getString("product")); if (product.isEmpty() || product.getAmount()!=1) throw new IllegalArgumentException("Invalid frozen freezer product");
        }
        String fluid=data.getString("fluid",""); if (!fluid.isEmpty()) net.momirealms.craftengine.core.util.Key.of(fluid);
        if (batch!=null) {
            net.momirealms.craftengine.core.util.Key.of(batch.recipe()); net.momirealms.craftengine.core.util.Key.of(batch.result()); net.momirealms.craftengine.core.util.Key.of(batch.texture());
            for (String carrier:batch.carriers()) net.momirealms.craftengine.core.util.Key.of(carrier);
        }
        var checked=new FreezerState(); checked.restore(fluid,data.getInt("amount",0),batch,data.getInt("remaining",0),data.getInt("output",0));
        if (checked.working() || checked.hasOutput()) for (ItemStack input:restored) if (!input.isEmpty()) throw new IllegalArgumentException("Busy freezer also owns unconsumed inputs");
        state.restore(fluid,checked.amount(),batch,checked.remaining(),checked.output());
        System.arraycopy(restored,0,inputs,0,4); this.product=product; powered=data.getBoolean("powered",false); initialized=data.getBoolean("initialized",false); matchDirty=renderDirty=true;
    }
    private static String encode(ItemStack item) { return net.kaleidoscope.lib.item.Items.encodeBytes(item); }
    private static ItemStack decode(String data) { return net.kaleidoscope.lib.item.Items.decodeBytes(data); }
    private final class Container implements BukkitContainer,WorldlyContainer,InventoryHolder {
        @Override public int containerSize() { return 5; }
        @Override public boolean isEmpty() {
            if (!owned() || state.working()) return true;
            for (ItemStack input : inputs) if (!input.isEmpty()) return false;
            // Products requiring a carrier are not visible to hoppers (same as getItem(4)).
            return !state.hasOutput() || !state.batch().carriers().isEmpty();
        }
        @Override public Item getItem(int slot) {
            if (!owned() || state.working()) return Item.empty();
            if (slot>=0 && slot<4) return inputs[slot].isEmpty()?Item.empty():ItemStackUtils.wrap(inputs[slot]);
            return slot==4 && state.hasOutput() && state.batch().carriers().isEmpty()?ItemStackUtils.wrap(product.asQuantity(state.output())):Item.empty();
        }
        @Override public Item removeItem(int slot,int amount) {
            if (!owned() || state.working() || amount<=0) return Item.empty();
            if (slot>=0 && slot<4) { ItemStack item=inputs[slot]; if (item.isEmpty()) return Item.empty(); inputs[slot]=ItemStack.empty(); changed(); return ItemStackUtils.wrap(item); }
            if (slot!=4 || !state.hasOutput() || !state.batch().carriers().isEmpty()) return Item.empty();
            int count=state.take(amount); changed(); return ItemStackUtils.wrap(product.asQuantity(count));
        }
        @Override public Item removeItemNoUpdate(int slot) { return removeItem(slot,Integer.MAX_VALUE); }
        @Override public void setItem(int slot,Item item) {
            if (!owned() || state.working()) return;
            ItemStack stack=item.isEmpty()?ItemStack.empty():copy((ItemStack)item.platformItem());
            if (slot>=0 && slot<4) { if (stack.getAmount()>1) throw new IllegalArgumentException("Freezer input slots hold one item"); inputs[slot]=stack; }
            else if (slot==4 && state.batch()!=null) { if (!stack.isEmpty() && !stack.isSimilar(product)) throw new IllegalArgumentException("Wrong freezer rollback product"); state.output(stack.getAmount()); }
            else return;
            changed();
        }
        @Override public int maxStackSize() { return 1; }
        @Override public void setMaxStackSize(int size) { }
        @Override public void setChanged() { if (owned()) changed(); }
        @Override public boolean stillValid(net.momirealms.craftengine.core.entity.player.Player player) { return owned() && blockEntity.isValid(); }
        @Override public void clearContent() { if (owned() && !state.working()) { Arrays.fill(inputs,ItemStack.empty()); if (state.batch()!=null) state.output(0); changed(); } }
        @Override public List<Item> contents() { return List.of(getItem(0),getItem(1),getItem(2),getItem(3),getItem(4)); }
        @Override public WorldPosition position() { return blockEntity.world==null?null:new WorldPosition(blockEntity.world.world(),blockEntity.pos.x(),blockEntity.pos.y(),blockEntity.pos.z()); }
        @Override public int[] getSlotsForFace(Direction side) { return !owned() || state.working() ? SLOTS_EMPTY : side == Direction.DOWN && state.hasOutput() ? SLOTS_OUTPUT : SLOTS_INPUT; }
        @Override public boolean canPlaceItem(int slot,Item item) { return owned() && state.mutable() && slot>=0 && slot<4 && inputs[slot].isEmpty() && !item.isEmpty(); }
        @Override public boolean canPlaceItemThroughFace(int slot,Item item,Direction side) { return canPlaceItem(slot,item); }
        @Override public boolean canTakeItemThroughFace(int slot,Item item,Direction side) { return owned() && !state.working() && (slot>=0 && slot<4 || slot==4 && side==Direction.DOWN && state.batch()!=null && state.batch().carriers().isEmpty()); }
        @Override public void onOpen(HumanEntity player) { }
        @Override public void onClose(HumanEntity player) { }
        @Override public List<HumanEntity> getViewers() { return List.of(); }
        @Override public InventoryHolder getOwner() { return this; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
