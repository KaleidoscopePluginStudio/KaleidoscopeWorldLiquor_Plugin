package ict.minesunshineone.worldliquor.effect;

import ict.minesunshineone.tavern.effect.NativeWaterWalking;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Source post-collision water surface, with a connection-scoped opt-in for predicted player movement. */
final class CaptainGift implements AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:captain_gift";
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final NativeWaterWalking nativeHook;
    static final String CHANNEL = "ict_kaleidoscope:captain_collision_v1";
    private final ClientCapabilityChannel channel;
    private final TrackedLivingEffect tracked;
    private final Set<UUID> failed=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean bindingFailed=new AtomicBoolean();
    private volatile boolean closed;
    CaptainGift(AddonPlugin plugin,WorldLiquorEffectManager effects) {
        this.plugin=plugin;this.effects=effects;
        this.channel = new ClientCapabilityChannel(plugin, "ict_kaleidoscope", "captain_collision_v1", this::changed, this::departed);
        tracked = new TrackedLivingEffect(plugin, "captain_prediction/tracked_v1");
        nativeHook=new NativeWaterWalking(plugin.getClass().getClassLoader(),this::adjust);
    }
    void start() {
        this.channel.start();
        tracked.start();
    }
    void changed(LivingEntity entity) {
        UUID id=entity.getUniqueId();
        boolean enabled = !closed && !bindingFailed.get() && effects.effectLevel(entity,EFFECT)>=0;
        boolean active = enabled && (!(entity instanceof Player player) || this.channel.acknowledged(player));
        if(!active)failed.remove(id);nativeHook.active(id,active&&!failed.contains(id));
        if(bindingFailed.get())nativeHook.active(id,false);
        tracked.update(entity, active && !failed.contains(id));
    }
    void departed(LivingEntity actor){var id=actor.getUniqueId();nativeHook.active(id,false);failed.remove(id);tracked.departed(actor);
        if (actor instanceof Player player) { this.channel.remove(player); }}
    boolean ready(){return !closed&&!bindingFailed.get()&&nativeHook.ready();}
    @SuppressWarnings("removal") private Object adjust(Object nativeActor,Object original) {
        if(closed||bindingFailed.get()||!plugin.isEnabled())return original;
        LivingEntity entity=null;
        try {
            var raw=EntityProxy.INSTANCE.getBukkitEntity(nativeActor);
            if(!(raw instanceof LivingEntity living)||living instanceof Player player && !this.channel.acknowledged(player) || !Bukkit.isOwnedByCurrentRegion(living)||!living.isValid()
                    ||effects.effectLevel(living,EFFECT)<0)return original;
            entity=living;
            Object adjusted = WorldLiquorEffectBridge.INSTANCE.adjustWaterWalk(nativeActor, original, entity);
            if (adjusted == original || closed || !plugin.isEnabled() || effects.effectLevel(entity, EFFECT) < 0) {
                return original;
            }
            return adjusted;
        } catch(VirtualMachineError|ThreadDeath fatal){throw fatal;}
        catch(Throwable error) {
            if(entity==null) {
                boolean report=bindingFailed.compareAndSet(false,true);nativeHook.disableAll();
                if(report)plugin.getLogger().log(java.util.logging.Level.SEVERE,"Water walking bindings failed; original collision movement preserved",error);
            } else {
                UUID id=entity.getUniqueId();nativeHook.active(id,false);
                if(failed.add(id))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Water walking stopped for this entity; original collision movement preserved",error);
            }
            return original;
        }
    }
    @Override public void close(){
        closed=true;
        this.channel.close();
        failed.clear();
        try {tracked.close();} finally {nativeHook.close();}
    }
}
