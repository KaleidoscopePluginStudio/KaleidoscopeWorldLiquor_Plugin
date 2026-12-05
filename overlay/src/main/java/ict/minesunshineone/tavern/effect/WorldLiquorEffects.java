package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import io.papermc.paper.registry.*;
import io.papermc.paper.registry.tag.TagKey;
import org.bukkit.damage.DamageType;
import org.bukkit.block.data.BlockData;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.block.behavior.CropBlockBehavior;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;

/** Shares Tavern's one effect clock, persistence, milk handling and region ownership. */
final class WorldLiquorEffects implements Listener {
    static final String PREFIX="kaleidoscope_world_liquor:";
    static final String CONTINUOUS_HEAL=PREFIX+"continuous_heal", LEVEL_BOOST=PREFIX+"level_boost",
            CRAZY=PREFIX+"crazy", EXPLODE=PREFIX+"explosion", DOUBLE_DAMAGE=PREFIX+"double_damage", RESPAWN=PREFIX+"respawn";
    static final Set<String> IDS=Set.of(CONTINUOUS_HEAL,LEVEL_BOOST,CRAZY,EXPLODE,DOUBLE_DAMAGE,RESPAWN,PREFIX+"tequila",PREFIX+"ground_crit",PREFIX+"treasure_guide",PREFIX+"luck","smc:elbow_strike",
            WorldLiquorMotion.MULTI,WorldLiquorMotion.BOAT,WorldLiquorMotion.FROST,Beheading.EFFECT,HostileDetection.EFFECT,TreasureSense.EFFECT,CaptainGift.EFFECT,ReverseGravity.EFFECT);
    private static final TagKey<DamageType> PROJECTILE=TagKey.create(RegistryKey.DAMAGE_TYPE,net.kyori.adventure.key.Key.key("minecraft:is_projectile")),
            EXPLOSION=TagKey.create(RegistryKey.DAMAGE_TYPE,net.kyori.adventure.key.Key.key("minecraft:is_explosion"));
    private static final List<Key> LOOT_TAGS=java.util.stream.Stream.of("minecraft:crops","c:ores","minecraft:coal_ores","minecraft:copper_ores",
            "minecraft:iron_ores","minecraft:gold_ores","minecraft:redstone_ores","minecraft:lapis_ores","minecraft:diamond_ores","minecraft:emerald_ores").map(Key::of).toList();
    private static final class Native {
        static final java.lang.reflect.Method CRIT=critical();
        private static java.lang.reflect.Method critical() {
            try { return Class.forName("net.minecraft.world.entity.player.Player").getMethod("crit",Class.forName("net.minecraft.world.entity.Entity")); }
            catch (ReflectiveOperationException error) { throw new IllegalStateException("Missing native critical-hit animation",error); }
        }
    }
    private static final class CocktailNative {
        static final java.lang.reflect.Method EXPLODE,KILL_CREDIT,BUKKIT_ENTITY,ADD_PARTICLE;
        static final Object TNT,CRIT_PARTICLE;
        static {
            try {
                var level=Class.forName("net.minecraft.world.level.Level");
                var actor=Class.forName("net.minecraft.world.entity.Entity");
                var living=Class.forName("net.minecraft.world.entity.LivingEntity");
                var mode=Class.forName("net.minecraft.world.level.Level$ExplosionInteraction");
                var particle=Class.forName("net.minecraft.core.particles.ParticleOptions");
                EXPLODE=level.getMethod("explode",actor,double.class,double.class,double.class,float.class,boolean.class,mode);
                TNT=mode.getField("TNT").get(null);
                KILL_CREDIT=living.getMethod("getKillCredit");BUKKIT_ENTITY=actor.getMethod("getBukkitEntity");
                ADD_PARTICLE=level.getMethod("addParticle",particle,double.class,double.class,double.class,double.class,double.class,double.class);
                CRIT_PARTICLE=Class.forName("net.minecraft.core.particles.ParticleTypes").getField("CRIT").get(null);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("Missing World Liquor cocktail bindings",e); }
        }
    }

    private final TavernEffects effects;
    WorldLiquorEffects(AddonPlugin plugin,TavernEffects effects) {
        this.effects=effects; plugin.getServer().getPluginManager().registerEvents(this,plugin);
    }
    private int level(LivingEntity entity,String id) { return effects.worldLiquorLevel(entity,id); }

    static void continuousHeal(LivingEntity entity,int amplifier) {
        if (amplifier<0) return;
        var max=entity.getAttribute(Attribute.MAX_HEALTH);
        if (max!=null && WorldLiquorRules.shouldContinuouslyHeal((float)entity.getHealth(),(float)max.getValue())) {
            entity.heal(WorldLiquorRules.continuousHealAmount(amplifier),EntityRegainHealthEvent.RegainReason.CUSTOM);
        }
    }

    static void levelBoost(LivingEntity entity,int amplifier) {
        if (entity instanceof Player player) player.giveExpLevels(WorldLiquorRules.levelBoostLevels(amplifier));
    }

    static void crazy(LivingEntity entity,int amplifier) {
        var registry=RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT);
        for(String name:WorldLiquorRules.CRAZY_ORIGINAL_ORDER) {
            var type=registry.get(NamespacedKey.minecraft(name));
            if(type==null)throw new IllegalStateException("Missing original Crazy effect: "+name);
            entity.addPotionEffect(new PotionEffect(type,200,amplifier,false,false,false));
        }
        entity.getWorld().playSound(entity.getLocation(),Sound.BLOCK_BEACON_ACTIVATE,SoundCategory.PLAYERS,1f,1.5f);
    }

    static void explode(LivingEntity entity,int amplifier) {
        var at=entity.getLocation();
        try {
            CocktailNative.EXPLODE.invoke(CraftWorldProxy.INSTANCE.getWorld(at.getWorld()),CraftEntityProxy.INSTANCE.getEntity(entity),
                    at.getX(),at.getY(),at.getZ(),WorldLiquorRules.explosionPower(amplifier),false,CocktailNative.TNT);
        } catch(ReflectiveOperationException error) { throw new IllegalStateException("Cannot execute the World Liquor TNT-mode explosion",error); }
    }

    private static LivingEntity killCredit(LivingEntity target) {
        try {
            var raw=CocktailNative.KILL_CREDIT.invoke(CraftEntityProxy.INSTANCE.getEntity(target));
            return raw!=null&&CocktailNative.BUKKIT_ENTITY.invoke(raw) instanceof LivingEntity credited&&Bukkit.isOwnedByCurrentRegion(credited)?credited:null;
        } catch(ReflectiveOperationException error) { throw new IllegalStateException("Cannot read original-style kill credit",error); }
    }

    private static void doubleDamageFeedback(LivingEntity credited,LivingEntity target) {
        var world=credited.getWorld();
        world.playSound(credited.getLocation(),Sound.ENTITY_PLAYER_ATTACK_CRIT,SoundCategory.PLAYERS,1f,1.5f);
        try {
            if(credited instanceof Player player) {
                Native.CRIT.invoke(CraftEntityProxy.INSTANCE.getEntity(player),CraftEntityProxy.INSTANCE.getEntity(target));
            } else {
                var at=target.getLocation();var random=ThreadLocalRandom.current();var level=CraftWorldProxy.INSTANCE.getWorld(world);
                for(int i=0;i<5;i++)CocktailNative.ADD_PARTICLE.invoke(level,CocktailNative.CRIT_PARTICLE,
                        at.getX()+random.nextDouble(-1,1),at.getY()+target.getHeight()/2,at.getZ()+random.nextDouble(-1,1),0d,-.1d,0d);
            }
        } catch(ReflectiveOperationException error) { throw new IllegalStateException("Cannot send double damage feedback",error); }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    @SuppressWarnings("removal")
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || !Bukkit.isOwnedByCurrentRegion(target)) return;
        Entity direct=event.getDamageSource().getDirectEntity();
        LivingEntity attacker=event instanceof EntityDamageByEntityEvent && direct instanceof LivingEntity living && Bukkit.isOwnedByCurrentRegion(living)?living:null;
        int critical=attacker==null?-1:level(attacker,PREFIX+"ground_crit");
        boolean elbow=attacker!=null && level(attacker,"smc:elbow_strike")>=0;
        int tequila=level(target,PREFIX+"tequila");
        LivingEntity credited=killCredit(target);
        int doubleDamage=credited==null?-1:level(credited,DOUBLE_DAMAGE);
        if (critical<0 && !elbow && tequila<0 && doubleDamage<0) return;
        if (elbow)
            attacker.getWorld().playSound(attacker.getLocation(),PREFIX+"ice_tea_eat",SoundCategory.PLAYERS,.6f,1);
        double absorption=event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)?event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION):0;
        double before=event.getFinalDamage()-absorption, damage=before;
        if (!Double.isFinite(before) || before<0) return;
        if (attacker!=null) {
            if (critical>=0 && attacker instanceof Player player && event.getDamageSource().getCausingEntity()==attacker
                    && melee(event) && !nativeCritical(player) && ThreadLocalRandom.current().nextDouble()<WorldLiquorRules.criticalChance(critical)) {
                damage=WorldLiquorRules.criticalDamage((float)damage);
                try { Native.CRIT.invoke(CraftEntityProxy.INSTANCE.getEntity(player),CraftEntityProxy.INSTANCE.getEntity(target)); }
                catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot send the native critical-hit animation",error); }
            }
        }
        if (tequila>=0) {
            var maxHealth=target.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth!=null) damage=Math.min(damage,WorldLiquorRules.damageCap((float)maxHealth.getValue(),tequila));
        }
        if (doubleDamage>=0 && ThreadLocalRandom.current().nextFloat()<WorldLiquorRules.doubleDamageChance(doubleDamage)) {
            damage=WorldLiquorRules.doubleDamage((float)damage);
            doubleDamageFeedback(credited,target);
        }
        if (damage==before) return;
        var modifier=event.isApplicable(EntityDamageEvent.DamageModifier.MAGIC)?EntityDamageEvent.DamageModifier.MAGIC:EntityDamageEvent.DamageModifier.BASE;
        var changed=WorldLiquorRules.adjust(event.getDamage(modifier),before,damage,target.getAbsorptionAmount());
        // Apply the delta after armor/resistance without changing the raw hit used for armor durability.
        event.setDamage(modifier,changed.modifier());
        if (event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) event.setDamage(EntityDamageEvent.DamageModifier.ABSORPTION,changed.absorption());
    }
    private static boolean nativeCritical(Player player) {
        return !player.isOnGround() && !player.isClimbing() && !player.isInWater() && !player.hasPotionEffect(PotionEffectType.BLINDNESS)
                && !player.isInsideVehicle() && player.getVelocity().getY()<0;
    }
    private static boolean melee(EntityDamageEvent event) {
        var registry=RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE);
        var type=TypedKey.create(RegistryKey.DAMAGE_TYPE,event.getDamageSource().getDamageType().key());
        return !registry.getTag(PROJECTILE).contains(type) && !registry.getTag(EXPLOSION).contains(type);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void mobDrops(EntityDeathEvent event) {
        Entity causing=event.getDamageSource().getCausingEntity();
        if (!(causing instanceof LivingEntity attacker)) return;
        int amplifier=level(attacker,PREFIX+"treasure_guide");
        if (amplifier<0 || ThreadLocalRandom.current().nextDouble()>=WorldLiquorRules.treasureChance(amplifier)) return;
        List<ItemStack> extra=event.getDrops().stream().map(ItemStack::clone).toList(); event.getDrops().addAll(extra);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockDrops(BlockDropItemEvent event) {
        int amplifier=level(event.getPlayer(),PREFIX+"treasure_guide");
        if (amplifier<0 || !eligible(event.getBlockState().getBlockData()) || ThreadLocalRandom.current().nextDouble()>=WorldLiquorRules.treasureChance(amplifier)) return;
        duplicateDrops(event);
    }
    static void duplicateDrops(BlockDropItemEvent event) {
        if(event.isCancelled())return;
        var extra=new ArrayList<Item>();
        for(var original:event.getItems()) {
            Location location=original.getLocation();
            if(!Bukkit.isOwnedByCurrentRegion(location))return;
            ItemStack stack=original.getItemStack();
            if(stack.isEmpty())continue;
            Item bonus=location.getWorld().createEntity(location,Item.class);
            bonus.setItemStack(stack.clone());
            extra.add(bonus);
        }
        // Unspawned copies share the native drop list, cancellation and ItemSpawnEvent pipeline.
        event.getItems().addAll(extra);
    }
    private static boolean eligible(BlockData data) {
        var custom=BlockStateUtils.getOptionalCustomBlockState(BlockStateUtils.blockDataToBlockState(data));
        if(custom.isPresent()) {
            var state=custom.get();
            if(state.isEmpty())return false;
            if(state.behavior().getFirst(CropBlockBehavior.class)!=null||WorldLiquorRules.sourceCrop(state.owner().value().id().asString()))return true;
            for(Key tag:LOOT_TAGS)if(state.settings().tags().contains(tag))return true;
            return false;
        }
        for (Key tag:LOOT_TAGS) if (BlockStateUtils.isTag(data,tag)) return true;
        Material material=data.getMaterial();
        return material==Material.NETHER_QUARTZ_ORE || material==Material.ANCIENT_DEBRIS;
    }
}
