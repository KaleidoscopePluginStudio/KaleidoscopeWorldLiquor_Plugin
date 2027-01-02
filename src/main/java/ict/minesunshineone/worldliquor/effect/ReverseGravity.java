package ict.minesunshineone.worldliquor.effect;

import java.nio.ByteBuffer;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kaleidoscope.lib.compat.IdentifierCompat;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** The paired motion protocol never replaces an unmodified client's player prediction. */
final class ReverseGravity implements AutoCloseable {
    static final String EFFECT="kaleidoscope_world_liquor:reverse_gravity";
    private static final Object MULTI_JUMP = IdentifierCompat.of("ict_kaleidoscope", "multi_jump_prediction/self_v1");
    private final TrackedLivingEffect tracked;
    private final ClientCapabilityChannel channel;
    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    private final ReverseGravityHandle nativeHook;
    private final Set<UUID> failed=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean bindingFailed=new AtomicBoolean();
    private volatile boolean closed;
    ReverseGravity(AddonPlugin plugin,WorldLiquorEffectManager effects) {
        this.plugin=plugin;this.effects=effects;
        this.channel = new ClientCapabilityChannel(plugin, "ict_kaleidoscope", "liquor_motion_v1", this::changed, this::departed);
        tracked = new TrackedLivingEffect(plugin, "reverse_gravity_prediction/gated_v1");
        nativeHook=WorldLiquorEffectBridge.INSTANCE.installReverseGravity(plugin.getClass().getClassLoader(),this::handle);
    }
    void start() {
        this.channel.start();
        tracked.start();
    }
    boolean predicts(Player player) {
        return !closed && this.channel.acknowledged(player);
    }
    void changed(LivingEntity entity) {
        if(!(entity instanceof Player player))return;
        var id=player.getUniqueId();var session=this.channel.current(player);
        boolean paired=!closed&&session!=null&&session.acknowledged;
        boolean active=paired&&!bindingFailed.get()&&effects.effectLevel(entity,EFFECT)>=0;
        if(!active)failed.remove(id);
        active=active&&!failed.contains(id);
        nativeHook.active(id,active);
        tracked.update(player,active);
        if(paired) {
            int multi=effects.effectLevel(player,WorldLiquorMotion.MULTI);
            if(multi!=session.multiJump){session.multiJump=multi;sendMulti(session,multi);}
        }
    }
    private static void sendMulti(ClientCapabilityChannel.Session session,int amplifier) {
        ClientCapabilityChannel.sendPayload(session.user, MULTI_JUMP, ByteBuffer.allocate(Integer.BYTES).putInt(amplifier).array());
    }
    void departed(LivingEntity entity) {
        if(!(entity instanceof Player player))return;
        var id=player.getUniqueId();
        this.channel.remove(player);
        nativeHook.active(id,false);failed.remove(id);tracked.departed(player);
    }
    boolean ready(){return !closed&&!bindingFailed.get()&&nativeHook.ready();}
    @SuppressWarnings("removal") private Object handle(Object actor,Object phase) {
        Object fallback=phase instanceof String?Boolean.FALSE:phase;Player player=null;
        if(closed||bindingFailed.get()||!plugin.isEnabled())return fallback;
        try {
            var raw=EntityProxy.INSTANCE.getBukkitEntity(actor);
            if(!(raw instanceof Player human)||!Bukkit.isOwnedByCurrentRegion(human)||!human.isValid()||!predicts(human)||effects.effectLevel(human,EFFECT)<0)return fallback;player=human;
            if(!(phase instanceof String stage)) {
                double offset = ReverseGravityRules.eyeOffset((float) player.getHeight(), (float) player.getEyeHeight());
                return WorldLiquorEffectBridge.INSTANCE.reverseGravityEye(phase, offset);
            }
            if(stage.equals("fall")||stage.equals("jump"))return Boolean.TRUE;
            if(stage.equals("floating_motion"))return !player.isFlying()&&!player.isInWater()&&!player.isInLava()
                    &&!player.hasPotionEffect(PotionEffectType.LEVITATION);
            if(stage.equals("ceiling_support"))return Boolean.TRUE.equals(ceilingSupport(player, actor));
            if(stage.equals("tail")){ceiling(player,actor);return Boolean.FALSE;}
            var levitation=player.getPotionEffect(PotionEffectType.LEVITATION);
            if(stage.equals("head")) {
                double boost=ReverseGravityRules.boost(player.isFlying(),player.isInWater(),player.isInLava(),levitation!=null,player.hasPotionEffect(PotionEffectType.SLOW_FALLING));
                if(boost!=0)WorldLiquorEffectBridge.INSTANCE.addReverseGravityVerticalBoost(actor,boost);
            } else if(stage.equals("travel")&&levitation!=null&&!player.isFlying()&&!player.isInWater()&&!player.isInLava()) {
                WorldLiquorEffectBridge.INSTANCE.setReverseGravityVerticalVelocity(actor,ReverseGravityRules.levitation(levitation.getAmplifier()));
            }
            return Boolean.FALSE;
        } catch(VirtualMachineError|ThreadDeath fatal){throw fatal;}
        catch(Throwable error) {
            if(player==null){boolean report=bindingFailed.compareAndSet(false,true);nativeHook.disableAll();if(report){
                plugin.getLogger().log(java.util.logging.Level.SEVERE,"Reverse gravity bindings failed; native behavior preserved",error);
                for(var online:Bukkit.getOnlinePlayers())online.getScheduler().run(plugin,t->tracked.update(online,false),null);
            }}
            else {UUID id=player.getUniqueId();nativeHook.active(id,false);tracked.update(player,false);if(failed.add(id))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Reverse gravity server hooks stopped for this player",error);}
            return fallback;
        }
    }
    private void ceiling(Player player,Object actor) {
        Boolean supported = ceilingSupport(player, actor);
        if (supported != null) {
            WorldLiquorEffectBridge.INSTANCE.setEntityOnGround(actor, supported);
        }
    }
    private Boolean ceilingSupport(Player player, Object actor) {
        return WorldLiquorEffectBridge.INSTANCE.checkReverseGravityCeiling(player.getWorld(), actor);
    }
    @Override public void close() {
        closed=true;
        try {
            for(var session:this.channel.sessions())if(session.acknowledged&&session.multiJump>=0)sendMulti(session,-1);
        }finally {
            this.channel.close();
            failed.clear();
            try {tracked.close();}finally {nativeHook.close();}
        }
    }
}
