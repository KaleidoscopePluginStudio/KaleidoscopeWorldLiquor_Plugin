package ict.minesunshineone.tavern.loot;

import ict.minesunshineone.kaleidoscope.plugin.RetainingSectionParser;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.effect.TavernEffects;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.damagesource.DamageSourceProxy;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.loot.LootContext;
import net.momirealms.craftengine.core.loot.LootTable;
import net.momirealms.craftengine.core.plugin.context.parameter.DirectContextParameters;
import net.momirealms.craftengine.core.util.random.RandomUtils;
import net.momirealms.craftengine.bukkit.loot.BukkitLootContextParameters;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.Bukkit;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Global loot modifier using the original table, context, random source and output consumer. */
public final class LuckLoot extends RetainingSectionParser implements Listener,AutoCloseable {
    public static final String EFFECT="kaleidoscope_world_liquor:luck";
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final LoadingStage stage=new LoadingStage("world liquor luck loot");
    private final AtomicLong epoch=new AtomicLong();
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile float chance=Float.NaN;
    private volatile boolean closed;
    private float pending=Float.NaN;
    private boolean failed;
    private NativeLootGeneration hook;
    private record Dying(Object nativeEntity,EntityDeathEvent event,int amplifier) { }
    private final Map<UUID,Dying> dying=new ConcurrentHashMap<>();
    private static final class Native {
        static final Class<?> CONTEXT=type("net.minecraft.world.level.storage.loot.LootContext"), TABLE=type("net.minecraft.world.level.storage.loot.LootTable"),
                CONTEXT_KEY=type("net.minecraft.util.context.ContextKey"), LIVING=type("net.minecraft.world.entity.LivingEntity"), FISHING=type("net.minecraft.world.entity.projectile.FishingHook");
        static final Method OPTIONAL=method(CONTEXT,"getOptional",CONTEXT_KEY), RANDOM=method(CONTEXT,"getRandom"), LEVEL=method(CONTEXT,"getLevel"),
                OWNER=method(FISHING,"getPlayerOwner"), LAST_PLAYER=method(LIVING,"getLastHurtByPlayer"), FLOAT=method(type("net.minecraft.util.RandomSource"),"nextFloat"),
                RAW=method(TABLE,"getRandomItemsRaw",CONTEXT,Consumer.class), SPLIT=method(TABLE,"createStackSplitter",type("net.minecraft.server.level.ServerLevel"),Consumer.class);
        static final Object THIS=parameter("THIS_ENTITY");
        static final Field VISITED=field(CONTEXT,"visitedElements");
        static final Object[] PRIORITY={parameter("LAST_DAMAGE_PLAYER"),parameter("ATTACKING_ENTITY"),parameter("DIRECT_ATTACKING_ENTITY"),THIS};
        private static Object parameter(String name) {
            try { return type("net.minecraft.world.level.storage.loot.parameters.LootContextParams").getField(name).get(null); }
            catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
        }
    }
    private final class Frame {
        final Object table,context,random;
        final Consumer<Object> output;
        final Set<String> seen=new HashSet<>();
        final int amplifier;
        final float chance;
        final long version;
        final boolean ce;
        boolean valid=true;
        Frame(Object table,Object context,Object random,Consumer<Object> output,int amplifier,float chance,long version) {
            this.table=table; this.context=context; this.random=random; this.output=output; this.amplifier=amplifier; this.chance=chance; this.version=version;
            this.ce=table instanceof LootTable;
        }
        void accept(Object stack) {
            if (valid && !closed) try { String id=itemType(stack); if(id!=null) seen.add(id); }
            catch(RuntimeException error) { valid=false; report(error); }
            output.accept(stack);
        }
    }
    public LuckLoot(AddonPlugin plugin,TavernEffects effects) { this.plugin=plugin; this.effects=effects; plugin.getServer().getPluginManager().registerEvents(this,plugin); }
    public void install() {
        if(Native.RAW.getReturnType()!=void.class) throw new IllegalStateException("Unexpected native raw loot return type");
        hook=new NativeLootGeneration(getClass().getClassLoader(),this::handle);
    }
    public boolean ready() { return !closed && hook!=null && Float.isFinite(chance) && plugin.isEnabled() && !CraftEngine.instance().isReloading(); }
    @Override public Key type() { return Key.of("kaleidoscope_tavern:world_liquor_loot"); }
    @Override public String[] sectionId() { return new String[]{type().asString()}; }
    @Override public LoadingStage loadingStage() { return stage; }
    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.ITEM); }
    @Override public int count() { return Float.isFinite(pending)?1:0; }
    @Override public void preProcess() { pending=Float.NaN; failed=false; clearIdToPath(); epoch.incrementAndGet(); }
    @Override public void setErrorHandler(Consumer<ResourceException> handler) { super.setErrorHandler(error->{failed=true; handler.accept(error);}); }
    @Override protected void parseSection(Pack pack,Path path,Key id,ConfigSection section) {

        if (!id.asString().equals(EFFECT)) throw new IllegalArgumentException("Unknown World Liquor loot modifier: "+id);
        float value=section.getFloat("chance",.25f);
        if (!Float.isFinite(value) || value<0 || value>1) throw new IllegalArgumentException("Luck loot chance must be 0..1");
        pending=value;
    }
    @Override public void postProcess() {
        if (!failed) { chance=pending; reported.set(false); }
        else plugin.getLogger().warning("Luck loot reload failed; retaining the previous rule");
    }
    @EventHandler(priority=EventPriority.MONITOR) public void itemsReloaded(CraftEngineReloadEvent event) { epoch.incrementAndGet(); }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void deathSnapshot(EntityDeathEvent event) {
        if(!ready()) return;
        int amplifier=effects.luckAmplifier(event.getEntity()); if(amplifier<0) return;
        var snapshot=new Dying(net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy.INSTANCE.getEntity(event.getEntity()),event,amplifier);
        UUID id=event.getEntity().getUniqueId(); dying.put(id,snapshot);
        if(closed) { dying.remove(id,snapshot); return; }
        // CE death loot runs at MONITOR, after LivingEffects has cleared the dying entity's clock.
        try { Bukkit.getRegionScheduler().run(plugin,event.getEntity().getLocation(),task->dying.remove(id,snapshot)); }
        catch(org.bukkit.plugin.IllegalPluginAccessException disabled) { dying.remove(id,snapshot); }
    }
    @SuppressWarnings("unchecked")
    private Object handle(String operation,Object[] values) {
        if (operation.equals("begin")) {
            if (!ready()) return null;
            try {
                boolean ce=values[0] instanceof LootTable;
                int amplifier=ce?holder((LootContext)values[1]):holder(values[1]); if(amplifier<0) return null;
                var frame=new Frame(values[0],values[1],ce?null:call(Native.RANDOM,values[1]),(Consumer<Object>)values[2],amplifier,chance,epoch.get());
                return new Object[]{frame,(Consumer<Object>)frame::accept};
            } catch(RuntimeException error) { report(error); return null; }
        }
        if (!operation.equals("end")) throw new IllegalArgumentException("Unknown luck loot hook: "+operation);
        var frame=(Frame)values[0];
        if (values[1]!=null || !frame.valid || !ready() || frame.version!=epoch.get()) return null;
        List<Object> extra;
        try {
            extra=LuckRolls.bonus(frame.seen,frame.ce?new HashSet<>():(Set<Object>)Native.VISITED.get(frame.context),frame.amplifier,frame.chance,
                    ()->frame.ce?RandomUtils.generateRandomFloat():((Number)call(Native.FLOAT,frame.random)).doubleValue(),
                    consumer->{
                        if(frame.ce) ((LootTable)frame.table).getRandomItems((LootContext)frame.context,item->consumer.accept(item));
                        else call(Native.RAW,frame.table,frame.context,call(Native.SPLIT,null,call(Native.LEVEL,frame.context),consumer));
                    },LuckLoot::itemType);
        } catch(IllegalAccessException error) { report(new IllegalStateException(error)); return null;
        } catch(RuntimeException error) { report(error); return null; }
        for(Object stack:extra) frame.output.accept(stack);
        return null;
    }
    private int holder(Object context) {
        for(Object parameter:Native.PRIORITY) {
            Object candidate=call(Native.OPTIONAL,context,parameter);
            if (parameter==Native.THIS && Native.FISHING.isInstance(candidate)) candidate=call(Native.OWNER,candidate);
            if (Native.LIVING.isInstance(candidate)) {
                int amplifier=effects.luckAmplifier((LivingEntity)EntityProxy.INSTANCE.getBukkitEntity(candidate));
                if (amplifier>=0) return amplifier;
            }
        }
        return -1;
    }
    private static String itemType(Object stack) {
        if(stack instanceof Item item) return item.isEmpty()?null:item.id().asString();
        var mirror=ItemStackUtils.asCraftMirror(stack); return mirror.isEmpty()?null:Items.id(mirror);
    }
    private int holder(LootContext context) {
        var player=context.player(); if(player==null) player=context.getOptionalParameter(DirectContextParameters.PLAYER).orElse(null);
        int amplifier=player==null?-1:ceCandidate(player.minecraftEntity()); if(amplifier>=0) return amplifier;
        var victim=context.getOptionalParameter(DirectContextParameters.THIS_ENTITY).orElse(null);
        var entity=context.getOptionalParameter(DirectContextParameters.ENTITY).orElse(null);
        Object self=victim==null?(entity==null?null:entity.minecraftEntity()):victim.minecraftEntity();
        Object damage=context.getOptionalParameter(BukkitLootContextParameters.DAMAGE_SOURCE).orElse(null);
        if(damage!=null) {
            if(player==null && Native.LIVING.isInstance(self)) {
                amplifier=ceCandidate(call(Native.LAST_PLAYER,self)); if(amplifier>=0) return amplifier;
            }
            amplifier=ceCandidate(DamageSourceProxy.INSTANCE.getCausingEntity(damage)); if(amplifier>=0) return amplifier;
            amplifier=ceCandidate(DamageSourceProxy.INSTANCE.getDirectEntity(damage)); if(amplifier>=0) return amplifier;
        } else if(entity!=null) { amplifier=ceCandidate(entity.minecraftEntity()); if(amplifier>=0) return amplifier; }
        if(Native.FISHING.isInstance(self)) self=call(Native.OWNER,self);
        return ceCandidate(self);
    }
    private int ceCandidate(Object nativeEntity) {
        if(!Native.LIVING.isInstance(nativeEntity)) return -1;
        var entity=(LivingEntity)EntityProxy.INSTANCE.getBukkitEntity(nativeEntity);
        int amplifier=effects.luckAmplifier(entity); if(amplifier>=0) return amplifier;
        Dying snapshot=dying.get(entity.getUniqueId());
        return snapshot!=null && snapshot.nativeEntity==nativeEntity && Bukkit.isOwnedByCurrentRegion(entity) && !snapshot.event.isCancelled()?snapshot.amplifier:-1;
    }
    private void report(RuntimeException error) {
        if (reported.compareAndSet(false,true)) plugin.getLogger().log(java.util.logging.Level.WARNING,"Luck bonus failed; original loot was preserved",error);
    }
    private static Class<?> type(String name) {
        try { return Class.forName(name); } catch(ClassNotFoundException error) { throw new IllegalStateException(error); }
    }
    private static Method method(Class<?> owner,String name,Class<?>... args) {
        try { return owner.getMethod(name,args); } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static Field field(Class<?> owner,String name) {
        try { Field field=owner.getDeclaredField(name); field.setAccessible(true); return field; }
        catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static Object call(Method method,Object target,Object... args) {
        try { return method.invoke(target,args); }
        catch(InvocationTargetException error) {
            if(error.getCause() instanceof RuntimeException cause) throw cause;
            if(error.getCause() instanceof Error cause) throw cause;
            throw new IllegalStateException(error.getCause());
        } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    @Override public void close() { closed=true; epoch.incrementAndGet(); dying.clear(); if(hook!=null) { hook.close(); hook=null; } }
}
