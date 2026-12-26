package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.compat.GameRuleCompat;
import net.kaleidoscope.lib.plugin.RetainingSectionParser;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.item.Items;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.damage.CraftDamageSourceProxy;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One cancellable hit; failed/blocked strikes never leave a persistent head-drop marker. */
public final class Beheading extends RetainingSectionParser implements Listener,AutoCloseable {
    public static final String EFFECT="kaleidoscope_world_liquor:beheading";
    private record Rule(Set<String> bosses,EnumSet<EntityType> bossTypes) { }
    private static final class Attempt {
        final EntityDamageByEntityEvent event;
        final Object source;
        boolean armed;
        Attempt(EntityDamageByEntityEvent event) { this.event=event;source=CraftDamageSourceProxy.INSTANCE.getHandle(event.getDamageSource()); }
    }
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final LoadingStage stage=new LoadingStage("world liquor beheading exclusions");
    private final Map<UUID,Attempt> attempts=new ConcurrentHashMap<>();
    private final Drops drops=new Drops();
    private volatile Rule rule;
    private volatile boolean closed;
    private Rule pending;
    private boolean failed;
    public Beheading(AddonPlugin plugin,WorldLiquorEffectManager effects) {
        this.plugin=plugin;this.effects=effects;plugin.getServer().getPluginManager().registerEvents(this,plugin);
        plugin.getServer().getPluginManager().registerEvents(drops,plugin);
    }
    @Override public Key type() { return Key.of("kaleidoscope_tavern:beheading"); }
    @Override public String[] sectionId() { return new String[]{type().asString()}; }
    @Override public LoadingStage loadingStage() { return stage; }
    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.ITEM); }
    @Override public int count() { return pending==null?0:1; }
    @Override public void preProcess() { pending=null;failed=false;clearIdToPath(); }
    @Override public void setErrorHandler(Consumer<ResourceException> handler) { super.setErrorHandler(error->{failed=true;handler.accept(error);}); }
    @Override protected void parseSection(Pack pack,Path path,Key id,ConfigSection section) {

        if(!id.asString().equals(EFFECT)) throw new IllegalArgumentException("Unknown beheading rule: "+id);
        Set<String> bosses=new HashSet<>();EnumSet<EntityType> bossTypes=EnumSet.noneOf(EntityType.class);
        for(String value:section.getStringList("bosses")) {
            if(value.startsWith("#")) {
                var key=NamespacedKey.fromString(value.substring(1));
                Tag<EntityType> tag=key==null?null:Bukkit.getTag("entity_types",key,EntityType.class);
                if(tag==null) throw new IllegalArgumentException("Unknown beheading boss tag: "+value);
                bossTypes.addAll(tag.getValues());
            } else bosses.add(Key.of(value).asString());
        }
        pending=new Rule(Set.copyOf(bosses),bossTypes);
    }
    @Override public void postProcess() {
        if(!failed) rule=pending;
        else plugin.getLogger().warning("Beheading exclusions failed to reload; retaining the previous rule");
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void rebind(CraftEngineReloadEvent event) {
        // CE's MONITOR death loot may replace vanilla drops; append the head after those listeners.
        HandlerList.unregisterAll(drops); if(!closed && plugin.isEnabled()) plugin.getServer().getPluginManager().registerEvents(drops,plugin);
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void strike(EntityDamageByEntityEvent event) {
        if(closed || !effects.hasBeheadingHolders()) return;
        Rule snapshot=rule;
        if(!plugin.isEnabled() || snapshot==null || CraftEngine.instance().isReloading()
                || !(event.getEntity() instanceof LivingEntity target) || !Bukkit.isOwnedByCurrentRegion(target) || target.isDead()
                || !(event.getDamageSource().getDirectEntity() instanceof LivingEntity attacker) || (!attempts.isEmpty() && attempts.containsKey(target.getUniqueId()))) return;
        int amplifier=effects.effectLevel(attacker,EFFECT); if(amplifier<0) return;
        var policy = effects.balance();
        if (target instanceof Player && !policy.beheadPlayers()) return;
        if(snapshot.bossTypes.contains(target.getType())) return;
        String id=CraftEngine.instance().entityManager().getEntityId(BukkitAdaptor.adapt(target)).asString();
        if(snapshot.bosses.contains(id)) return;
        if(ThreadLocalRandom.current().nextDouble()>=Math.min(policy.beheadCap(), WorldLiquorRules.beheadChance(amplifier))) return;
        var attempt=new Attempt(event); attempts.put(target.getUniqueId(),attempt);
        if(closed || !plugin.isEnabled()) {attempts.remove(target.getUniqueId(),attempt);return;}
        event.setDamage(10000); // Keep immunity, armor, totems, other effects and protection plugins in the native pipeline.
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void commit(EntityDamageEvent event) {
        if(attempts.isEmpty() || !(event.getEntity() instanceof LivingEntity target)) return;
        UUID id=target.getUniqueId(); Attempt attempt=attempts.get(id); if(attempt==null || attempt.event!=event) return;
        if(closed || event.isCancelled() || !WorldLiquorRules.lethal(event.getFinalDamage(),target.getHealth())) { attempts.remove(id,attempt);return; }
        attempt.armed=true;
        try { target.getScheduler().run(plugin,task->attempts.remove(id,attempt),()->attempts.remove(id,attempt)); }
        catch(org.bukkit.plugin.IllegalPluginAccessException disabled) { attempts.remove(id,attempt); }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void resurrect(EntityResurrectEvent event) { if(!attempts.isEmpty()) attempts.remove(event.getEntity().getUniqueId()); }
    private final class Drops implements Listener {
        @EventHandler(priority=EventPriority.MONITOR)
        public void death(EntityDeathEvent event) {
            if(attempts.isEmpty()) return;
            Attempt attempt=attempts.remove(event.getEntity().getUniqueId());
            if(closed || attempt==null || !attempt.armed || event.isCancelled() || attempt.event.isCancelled()
                    || attempt.source!=CraftDamageSourceProxy.INSTANCE.getHandle(event.getDamageSource())) return;
            if(!(event.getEntity() instanceof Player) && !GameRuleCompat.mobDrops(event.getEntity().getWorld())) return;
            ItemStack head=head(event.getEntity());
            if(head!=null && event.getDrops().stream().noneMatch(stack->stack.isSimilar(head))) event.getDrops().add(head);
        }
    }
    private static ItemStack head(LivingEntity entity) {
        if(entity instanceof Player player) {
            var head=new ItemStack(Material.PLAYER_HEAD);head.editMeta(SkullMeta.class,meta->meta.setPlayerProfile(player.getPlayerProfile()));return head;
        }
        String vanilla=switch(entity.getType()) {
            case ZOMBIE->"zombie_head";case SKELETON->"skeleton_skull";case CREEPER->"creeper_head";
            case WITHER_SKELETON->"wither_skeleton_skull";case PIGLIN->"piglin_head";default->null;
        };
        if(vanilla!=null) return Items.create("minecraft:"+vanilla,1);
        String id=CraftEngine.instance().entityManager().getEntityId(BukkitAdaptor.adapt(entity)).asString();
        for(String candidate:headCandidates(id)) { ItemStack head=Items.create(candidate,1);if(head!=null) return head; }
        return null;
    }
    static List<String> headCandidates(String id) {
        Key key=Key.of(id);String name=key.value(),prefix=key.namespace()+":";
        return List.of(prefix+name+"_head",prefix+name+"_skull",prefix+"skull_"+name,prefix+"head_"+name,prefix+"dead_"+name,prefix+name+"_item");
    }
    @Override public void close() { closed=true;attempts.clear();HandlerList.unregisterAll(this);HandlerList.unregisterAll(drops); }
}
