package ict.minesunshineone.tavern.effect;

import net.kaleidoscope.lib.effect.EffectCategory;
import net.kaleidoscope.lib.effect.LivingEffects;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import java.util.*;

public final class TavernEffects extends LivingEffects implements AutoCloseable {
    public static final double HIGH_HEELS_HEIGHT=.5,LONG_REACH_DISTANCE=3,ELBOW_KNOCKBACK=1;
    private static final Attribute ATTACK_KNOCKBACK = Objects.requireNonNull(
            net.kaleidoscope.lib.compat.RegistryCompat.attribute("attack_knockback", "generic.attack_knockback"),
            "Cannot resolve Bukkit attribute: attack_knockback");
    private static final String PREFIX = "kaleidoscope_tavern:";
    private static final String TIPSY = PREFIX + "slightly_tipsy";
    private static final Set<String> IDS = java.util.stream.Stream.concat(Set.of(TIPSY, PREFIX + "high_heels", PREFIX + "grass_stealth",
            PREFIX + "vision", PREFIX + "bloody_mary", PREFIX + "ardent_heat", PREFIX + "long_reach", PREFIX + "tomb_raider",
            PREFIX + "xp_drain", PREFIX + "upside_down", PREFIX + "zenith", PREFIX + "shriek_attack").stream(),WorldLiquorEffects.IDS.stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final Set<String> INSTANT_IDS = Set.of(PREFIX + "upside_down", PREFIX + "zenith", PREFIX + "shriek_attack",
            WorldLiquorEffects.LEVEL_BOOST, WorldLiquorEffects.CRAZY, WorldLiquorEffects.EXPLODE, WorldLiquorEffects.RESPAWN);
    private static final Set<String> FULL_IDS=IDS.stream().filter(id->!id.equals(CaptainGift.EFFECT)&&!id.equals(ReverseGravity.EFFECT)&&!id.equals(GrassStealth.EFFECT)&&!id.equals(TIPSY)).collect(java.util.stream.Collectors.toUnmodifiableSet());
    private final TrackedLivingEffect tipsyProjection;
    private final WorldLiquorMotion motion;
    private final HostileDetection hostile;
    private final TreasureSense treasure;
    private final WorldLiquorEffects liquorEffects;
    private final CaptainGift captain;
    private final ReverseGravity reverse;
    private final ExperienceDrain experience;
    private final Vision vision;
    private final GrassStealth grass;
    private final ArdentHeat ardent;
    private final BloodyMary bloody;
    private final TombRaider tomb;
    private final Zenith zenith;
    private final InstantWaves waves;
    private final CocktailRespawn cocktailRespawn;

    public TavernEffects(AddonPlugin plugin) {
        super(plugin, plugin.namespace());
        tipsyProjection = new TrackedLivingEffect(plugin, "tipsy_prediction/tracked_v1");
        var created=new ArrayList<AutoCloseable>();
        try {
            experience=new ExperienceDrain(plugin,this);created.add(experience);
            vision=new Vision(plugin,this);created.add(vision);
            grass=new GrassStealth(plugin,this);created.add(grass);
            ardent=new ArdentHeat(plugin,this);created.add(ardent);
            bloody=new BloodyMary(plugin,this);created.add(bloody);
            tomb=new TombRaider(plugin,this);created.add(tomb);
            zenith=new Zenith(plugin);created.add(zenith);
            waves=new InstantWaves(plugin);created.add(waves);
            cocktailRespawn=new CocktailRespawn(plugin);created.add(cocktailRespawn);
            motion=new WorldLiquorMotion(plugin,this);created.add(motion);
            hostile=new HostileDetection(plugin,this);created.add(hostile);
            treasure=new TreasureSense(plugin,this);created.add(treasure);
            liquorEffects=new WorldLiquorEffects(plugin,this);created.add(liquorEffects);
            captain=new CaptainGift(plugin,this);created.add(captain);
            reverse=new ReverseGravity(plugin,this);created.add(reverse);
        } catch(RuntimeException|Error failure) {
            // A later native binding failure must not leave earlier transformers or listeners active.
            for(var resource:created.reversed())try{resource.close();}catch(Exception|LinkageError cleanup){failure.addSuppressed(cleanup);}
            throw failure;
        }
    }
    @Override public EffectCategory effectCategory(String id) {
        return switch (id) {
            case TIPSY, PREFIX + "upside_down", PREFIX + "zenith",
                    WorldLiquorEffects.CRAZY, WorldLiquorEffects.EXPLODE, ReverseGravity.EFFECT -> EffectCategory.NEUTRAL;
            default -> EffectCategory.BENEFICIAL;
        };
    }
    // Grant the source Captain Gift state to all living consumers. The native collision hook
    // also supports the opt-in companion; diagnostic coverage still cannot imply vanilla-player prediction.
    @Override public Set<String> fullySupportedIds(){return FULL_IDS;}
    public boolean captainGiftReady(){return captain.ready();}
    boolean predictsLiquorMotion(Player player){return reverse.predicts(player);}
    public boolean reverseGravityReady(){return reverse.ready();}
    public boolean grassHidesModel(LivingEntity actor){return actor instanceof Player&&grass.hidden(actor,actor.getWorld());}
    @Override public void start() {tipsyProjection.start();grass.start();reverse.start();captain.start();super.start();hostile.start();}
    int effectLevel(LivingEntity entity,String id) { return amplifier(entity,id); }
    int worldLiquorLevel(LivingEntity entity,String id) { return amplifier(entity,id); }
    public static void addTooltipBonuses(String id,int amplifier,List<net.kaleidoscope.lib.effect.EffectTooltipText.Bonus> bonuses){
        switch(id){
            case PREFIX+"high_heels"->bonuses.add(new net.kaleidoscope.lib.effect.EffectTooltipText.Bonus("attribute.name.step_height",HIGH_HEELS_HEIGHT*(amplifier+1),0));
            case PREFIX+"long_reach"->{double amount=LONG_REACH_DISTANCE*(amplifier+1);bonuses.add(new net.kaleidoscope.lib.effect.EffectTooltipText.Bonus("attribute.name.block_interaction_range",amount,0));bonuses.add(new net.kaleidoscope.lib.effect.EffectTooltipText.Bonus("attribute.name.entity_interaction_range",amount,0));}
            case "smc:elbow_strike"->bonuses.add(new net.kaleidoscope.lib.effect.EffectTooltipText.Bonus("attribute.name.attack_knockback",ELBOW_KNOCKBACK*(amplifier+1),0));
        }
    }
    void endArdentHeat(Player player){remove(player,ArdentHeat.EFFECT);}
    public int luckAmplifier(LivingEntity entity) { return amplifier(entity,"kaleidoscope_world_liquor:luck"); }
    @Override protected int effectColor(String id){return color(id);}
    public static int color(String id) {
        return switch (id) {
            case TIPSY -> 0xFFD94A; case PREFIX + "high_heels" -> 0xE85BAA;
            case PREFIX + "grass_stealth" -> 0x71BDE7; case PREFIX + "vision" -> 0x408997;
            case PREFIX + "bloody_mary" -> 0xF73A36; case PREFIX + "ardent_heat" -> 0xFF6B35;
            case PREFIX + "long_reach" -> 0x8B6914; case PREFIX + "tomb_raider" -> 0xDAA520;
            case PREFIX + "xp_drain" -> 0x7CFC00; case PREFIX + "upside_down" -> 0x9B59B6;
            case PREFIX + "zenith" -> 0x87CEEB; case PREFIX + "shriek_attack" -> 0x0D4C4A;
            case "kaleidoscope_world_liquor:tequila" -> 16766720;
            case "kaleidoscope_world_liquor:ground_crit" -> 16737095;
            case "kaleidoscope_world_liquor:treasure_guide" -> 16766720;
            case "kaleidoscope_world_liquor:luck" -> 3978097;
            case "kaleidoscope_world_liquor:captain_gift" -> 2003199;
            case "kaleidoscope_world_liquor:frost_walker" -> 8900331;
            case "kaleidoscope_world_liquor:multi_jump", "kaleidoscope_world_liquor:boating_master" -> 52945;
            case "kaleidoscope_world_liquor:reverse_gravity" -> 65535;
            case "kaleidoscope_world_liquor:beheading" -> 9109504;
            case "kaleidoscope_world_liquor:treasure_sense" -> 16753920;
            case "kaleidoscope_world_liquor:hostile_detection" -> 16729344;
            case WorldLiquorEffects.CONTINUOUS_HEAL -> 16711680;
            case WorldLiquorEffects.DOUBLE_DAMAGE -> 16729344;
            case "smc:elbow_strike" -> 16762624;
            default -> 0x385DC6;
        };
    }
    protected Set<String> supported() { return IDS; }
    public boolean instant(String id) { return INSTANT_IDS.contains(id); }
    protected void departed(LivingEntity player) { tipsyProjection.departed(player); waves.departed(player);grass.departed(player); vision.departed(player);experience.departed(player);motion.departed(player.getUniqueId()); hostile.departed(player);treasure.clear(player);captain.departed(player);reverse.departed(player); }
    @EventHandler public void effectWorld(PlayerChangedWorldEvent event){experience.departed(event.getPlayer());vision.departed(event.getPlayer());grass.changedWorld(event.getPlayer());}

    @Override
    protected void changed(LivingEntity player) {
        if (player instanceof Player) tipsyProjection.update(player, has(player, TIPSY));
        vision.changed(player);
        grass.changed(player);
        experience.changed(player);
        motion.changed(player);
        hostile.changed(player);
        treasure.changed(player);
        captain.changed(player);
        reverse.changed(player);
        attribute(player, TavernAttributes.STEP_HEIGHT, "high_heels", HIGH_HEELS_HEIGHT * (amplifier(player, PREFIX + "high_heels") + 1));
        double reach = LONG_REACH_DISTANCE * (amplifier(player, PREFIX + "long_reach") + 1);
        attribute(player, TavernAttributes.BLOCK_INTERACTION_RANGE, "long_reach_block", reach);
        attribute(player, TavernAttributes.ENTITY_INTERACTION_RANGE, "long_reach_entity", reach);
        attribute(player, ATTACK_KNOCKBACK, "world_liquor_elbow_strike", ELBOW_KNOCKBACK * (amplifier(player, "smc:elbow_strike") + 1));
    }

    @Override
    protected void tick(LivingEntity player, int tick) {
        motion.tick(player);
        hostile.tick(player);
        treasure.tick(player,tick);
        experience.tick(player);
        WorldLiquorEffects.continuousHeal(player,amplifier(player,WorldLiquorEffects.CONTINUOUS_HEAL));
        if(has(player,Vision.EFFECT))vision.tick(player,remaining(player,Vision.EFFECT));
        if(has(player,GrassStealth.EFFECT))grass.tick(player,remaining(player,GrassStealth.EFFECT));
        if (player instanceof Player human && has(player, ArdentHeat.EFFECT)) ardent.tick(human,remaining(player,ArdentHeat.EFFECT));
    }

    @Override
    protected void performInstant(LivingEntity player, String id, int amplifier) {
        switch(id){case PREFIX+"zenith"->zenith.apply(player);case PREFIX+"upside_down"->waves.upsideDown(player);case PREFIX+"shriek_attack"->waves.shriek(player);
            case WorldLiquorEffects.LEVEL_BOOST->WorldLiquorEffects.levelBoost(player,amplifier);
            case WorldLiquorEffects.CRAZY->WorldLiquorEffects.crazy(player,amplifier);
            case WorldLiquorEffects.EXPLODE->WorldLiquorEffects.explode(player,amplifier);
            case WorldLiquorEffects.RESPAWN->cocktailRespawn.apply(player);default->throw new IllegalArgumentException("Unknown instant tavern effect: "+id);}
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if(event.getEntity() instanceof LivingEntity&&Bukkit.isOwnedByCurrentRegion(event.getEntity())&&event.getTarget()!=null&&grass.hidden(event.getTarget(),event.getEntity().getWorld()))event.setCancelled(true);
    }

    @Override public void close() {
        try(var movement=motion;var enemies=hostile;var containers=treasure;var liquor=liquorEffects;var water=captain;var gravity=reverse;var xp=experience;var sight=vision;var stealth=grass;var collision=ardent;var blood=bloody;var disarming=tomb;var summit=zenith;var instant=waves;var returnHome=cocktailRespawn;var tipsy=tipsyProjection){
            // Preserve shutdown order while attempting every native cleanup after a failure.
        }finally{super.close();}
    }
}
