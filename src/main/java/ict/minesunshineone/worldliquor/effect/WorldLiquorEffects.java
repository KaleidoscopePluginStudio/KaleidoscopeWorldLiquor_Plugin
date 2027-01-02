package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.compat.GameRuleCompat;
import net.kaleidoscope.lib.compat.RegistryCompat;
import net.kaleidoscope.lib.item.Items;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import io.papermc.paper.registry.*;
import io.papermc.paper.registry.tag.TagKey;
import net.momirealms.craftengine.bukkit.block.behavior.CropBlockBehavior;
import net.momirealms.craftengine.bukkit.loot.DatapackLootTable;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.block.property.IntegerProperty;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.damage.CraftDamageSourceProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.damagesource.DamageSourceProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.LivingEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.storage.loot.LootParamsProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.storage.loot.LootTableProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.storage.loot.parameters.LootContextParamsProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.Vec3Proxy;

/** Shares Tavern's one effect clock, persistence, milk handling and region ownership. */
final class WorldLiquorEffects implements Listener, AutoCloseable {
    static final String PREFIX="kaleidoscope_world_liquor:";
    static final String CONTINUOUS_HEAL=PREFIX+"continuous_heal", LEVEL_BOOST=PREFIX+"level_boost",
            CRAZY=PREFIX+"crazy", EXPLODE=PREFIX+"explosion", DOUBLE_DAMAGE=PREFIX+"double_damage", RESPAWN=PREFIX+"respawn",
            OHH_YE_YE="smc:ohh_ye_ye";
    static final Set<String> IDS=Set.of(CONTINUOUS_HEAL,LEVEL_BOOST,CRAZY,EXPLODE,DOUBLE_DAMAGE,RESPAWN,PREFIX+"tequila",PREFIX+"ground_crit",PREFIX+"treasure_guide",PREFIX+"luck","smc:elbow_strike",OHH_YE_YE,
            WorldLiquorMotion.MULTI,WorldLiquorMotion.BOAT,WorldLiquorMotion.FROST,Beheading.EFFECT,HostileDetection.EFFECT,TreasureSense.EFFECT,CaptainGift.EFFECT,ReverseGravity.EFFECT,CreativeFlight.EFFECT);
    private static final Attribute MAX_HEALTH = RegistryCompat.maxHealth();
    private static final Attribute LUCK = RegistryCompat.attribute("luck", "generic.luck");
    private static final NamespacedKey EMPTY_LOOT_TABLE = NamespacedKey.minecraft("empty");
    private static final Registry<DamageType> DAMAGE_TYPE_REGISTRY = RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE);
    private static final Set<DamageType> NON_MELEE_TYPES = resolveDamageTagSet(
            TagKey.create(RegistryKey.DAMAGE_TYPE, net.kyori.adventure.key.Key.key("minecraft:is_projectile")),
            TagKey.create(RegistryKey.DAMAGE_TYPE, net.kyori.adventure.key.Key.key("minecraft:is_explosion")));
    private static final Set<DamageType> BYPASSES_INVULNERABILITY_TYPES = resolveBypassesInvulnerability();
    private static final PotionEffectType[] CRAZY_EFFECTS = resolveCrazyEffects();
    private static final Key CROP_TAG = Key.of("minecraft:crops");
    private static final List<Key> ORE_TAGS=java.util.stream.Stream.of("c:ores","minecraft:coal_ores","minecraft:copper_ores",
            "minecraft:iron_ores","minecraft:gold_ores","minecraft:redstone_ores","minecraft:lapis_ores","minecraft:diamond_ores","minecraft:emerald_ores").map(Key::of).toList();
    private enum BlockDropKind { NONE, MATURE_CROP, ORE }

    @SafeVarargs
    private static Set<DamageType> resolveDamageTagSet(TagKey<DamageType>... keys) {
        Set<DamageType> result = new HashSet<>();
        for (TagKey<DamageType> tagKey : keys) {
            if (DAMAGE_TYPE_REGISTRY.hasTag(tagKey)) {
                for (TypedKey<DamageType> entry : DAMAGE_TYPE_REGISTRY.getTag(tagKey)) {
                    DamageType value = DAMAGE_TYPE_REGISTRY.get(entry);
                    if (value != null) result.add(value);
                }
            }
        }
        return Set.copyOf(result);
    }

    private static Set<DamageType> resolveBypassesInvulnerability() {
        Set<DamageType> result = new HashSet<>(resolveDamageTagSet(
                TagKey.create(RegistryKey.DAMAGE_TYPE, net.kyori.adventure.key.Key.key("minecraft:bypasses_invulnerability"))));
        result.add(DamageType.OUT_OF_WORLD);
        result.add(DamageType.GENERIC_KILL);
        return Set.copyOf(result);
    }

    private static PotionEffectType[] resolveCrazyEffects() {
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT);
        PotionEffectType[] types = new PotionEffectType[WorldLiquorRules.CRAZY_ORIGINAL_ORDER.size()];
        for (int i = 0; i < types.length; i++) {
            String name = WorldLiquorRules.CRAZY_ORIGINAL_ORDER.get(i);
            PotionEffectType type = registry.get(NamespacedKey.minecraft(name));
            if (type == null) throw new IllegalStateException("Missing original Crazy effect: " + name);
            types[i] = type;
        }
        return types;
    }

    private final WorldLiquorEffectManager effects;
    WorldLiquorEffects(AddonPlugin plugin,WorldLiquorEffectManager effects) {
        this.effects=effects; plugin.getServer().getPluginManager().registerEvents(this,plugin);
    }
    private int level(LivingEntity entity,String id) { return effects.effectLevel(entity,id); }

    static void continuousHeal(LivingEntity entity, float amount) {
        var max=entity.getAttribute(MAX_HEALTH);
        if (max!=null && WorldLiquorRules.shouldContinuouslyHeal((float)entity.getHealth(),(float)max.getValue())) {
            entity.heal(amount,EntityRegainHealthEvent.RegainReason.CUSTOM);
        }
    }

    static void levelBoost(LivingEntity entity,int amplifier) {
        if (entity instanceof Player player) player.giveExpLevels(WorldLiquorRules.levelBoostLevels(amplifier));
    }

    static void crazy(LivingEntity entity,int amplifier) {
        for(PotionEffectType type:CRAZY_EFFECTS) {
            entity.addPotionEffect(new PotionEffect(type,200,amplifier,false,false,false));
        }
        entity.getWorld().playSound(entity.getLocation(),Sound.BLOCK_BEACON_ACTIVATE,SoundCategory.PLAYERS,1f,1.5f);
    }

    static void explode(LivingEntity entity,int amplifier) {
        Location at = entity.getLocation();
        WorldLiquorEffectBridge.INSTANCE.explodeTnt(entity, at.getX(), at.getY(), at.getZ(), WorldLiquorRules.explosionPower(amplifier));
    }

    private static void doubleDamageFeedback(LivingEntity credited,LivingEntity target) {
        World world = credited.getWorld();
        world.playSound(credited.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1f, 1.5f);
        if (credited instanceof Player player) {
            WorldLiquorEffectBridge.INSTANCE.playerCrit(player, target);
        } else {
            Location at = target.getLocation();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int i = 0; i < 5; i++) {
                WorldLiquorEffectBridge.INSTANCE.sendCritParticles(
                        world,
                        at.getX() + random.nextDouble(-1, 1),
                        at.getY() + target.getHeight() / 2,
                        at.getZ() + random.nextDouble(-1, 1));
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    @SuppressWarnings("removal")
    public void damage(EntityDamageEvent event) {
        if (!effects.hasCombatHolders() || !(event.getEntity() instanceof LivingEntity target) || !Bukkit.isOwnedByCurrentRegion(target)) return;
        Entity direct=event.getDamageSource().getDirectEntity();
        Entity causing=event.getDamageSource().getCausingEntity();
        LivingEntity attacker=event instanceof EntityDamageByEntityEvent && direct instanceof LivingEntity living && Bukkit.isOwnedByCurrentRegion(living)?living:null;
        int critical=attacker==null?-1:level(attacker,PREFIX+"ground_crit");
        boolean elbow=attacker!=null && level(attacker,"smc:elbow_strike")>=0;
        int tequila=level(target,PREFIX+"tequila");
        LivingEntity credited=causing instanceof LivingEntity living && Bukkit.isOwnedByCurrentRegion(living)?living:null;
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
                WorldLiquorEffectBridge.INSTANCE.playerCrit(player, target);
            }
        }
        if (doubleDamage>=0 && ThreadLocalRandom.current().nextFloat()<WorldLiquorRules.doubleDamageChance(doubleDamage)) {
            damage=WorldLiquorRules.doubleDamage((float)damage);
            doubleDamageFeedback(credited,target);
        }
        if (tequila>=0 && !bypassesInvulnerability(event)) {
            var maxHealth=target.getAttribute(MAX_HEALTH);
            if (maxHealth!=null) damage=Math.min(damage,WorldLiquorRules.damageCap((float) maxHealth.getValue(), tequila, (float) effects.balance().tequilaFloor()));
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
    private static boolean bypassesInvulnerability(EntityDamageEvent event) {
        return BYPASSES_INVULNERABILITY_TYPES.contains(event.getDamageSource().getDamageType());
    }
    private static boolean melee(EntityDamageEvent event) {
        return !NON_MELEE_TYPES.contains(event.getDamageSource().getDamageType());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void mobDrops(EntityDeathEvent event) {
        if (!effects.hasTreasureGuideHolders()) return;
        LivingEntity victim=event.getEntity();
        if (victim instanceof Player || !Bukkit.isOwnedByCurrentRegion(victim)) return;
        if (!GameRuleCompat.mobDrops(victim.getWorld())) return;
        if (victim instanceof Animals animal && !animal.isAdult()) return;
        if (!(victim instanceof Lootable lootable)) return;
        Entity causing=event.getDamageSource().getCausingEntity();
        if (!(causing instanceof LivingEntity attacker)) return;
        int amplifier=level(attacker,PREFIX+"treasure_guide");
        if (amplifier<0 || ThreadLocalRandom.current().nextDouble()>=WorldLiquorRules.treasureChance(amplifier)) return;
        List<ItemStack> extra=rollMobLootTable(victim,lootable,attacker,event.getDamageSource());
        if (!extra.isEmpty()) event.getDrops().addAll(extra);
    }
    private static List<ItemStack> rollMobLootTable(LivingEntity victim, Lootable lootable, LivingEntity attacker, DamageSource damageSource) {
        LootTable bukkitTable=lootable.getLootTable();
        if (bukkitTable==null || EMPTY_LOOT_TABLE.equals(bukkitTable.getKey())) return List.of();
        Key tableKey=Key.of(bukkitTable.getKey().getNamespace(),bukkitTable.getKey().getKey());
        Object nmsTable=DatapackLootTable.resolve(tableKey);
        if (nmsTable==null || nmsTable==LootTableProxy.EMPTY) return List.of();
        Object nmsDamage=CraftDamageSourceProxy.INSTANCE.getHandle(damageSource);
        if (nmsDamage==null) return List.of();
        Object nmsWorld=CraftWorldProxy.INSTANCE.getWorld(victim.getWorld());
        Object nmsVictim=CraftEntityProxy.INSTANCE.getEntity(victim);
        Location loc=victim.getLocation();
        Object builder=LootParamsProxy.BuilderProxy.INSTANCE.newInstance(nmsWorld);
        LootParamsProxy.BuilderProxy.INSTANCE.withParameter(builder,LootContextParamsProxy.THIS_ENTITY,nmsVictim);
        LootParamsProxy.BuilderProxy.INSTANCE.withParameter(builder,LootContextParamsProxy.ORIGIN,
                Vec3Proxy.INSTANCE.newInstance(loc.getX(),loc.getY(),loc.getZ()));
        LootParamsProxy.BuilderProxy.INSTANCE.withParameter(builder,LootContextParamsProxy.DAMAGE_SOURCE,nmsDamage);
        LootParamsProxy.BuilderProxy.INSTANCE.withOptionalParameter(builder,LootContextParamsProxy.ATTACKING_ENTITY,
                DamageSourceProxy.INSTANCE.getCausingEntity(nmsDamage));
        LootParamsProxy.BuilderProxy.INSTANCE.withOptionalParameter(builder,LootContextParamsProxy.DIRECT_ATTACKING_ENTITY,
                DamageSourceProxy.INSTANCE.getDirectEntity(nmsDamage));
        Object killerPlayer=attacker instanceof Player
                ? CraftEntityProxy.INSTANCE.getEntity(attacker)
                : (VersionHelper.isOrAbove1_21_5
                        ? LivingEntityProxy.INSTANCE.getLastHurtByPlayer(nmsVictim)
                        : LivingEntityProxy.INSTANCE.getLastHurtByPlayerField(nmsVictim));
        if (killerPlayer!=null) {
            LootParamsProxy.BuilderProxy.INSTANCE.withOptionalParameter(builder,LootContextParamsProxy.LAST_DAMAGE_PLAYER,killerPlayer);
        }
        float luck=0f;
        if (attacker instanceof Player player && LUCK!=null && Bukkit.isOwnedByCurrentRegion(player)) {
            var attr=player.getAttribute(LUCK);
            if (attr!=null) luck=(float)attr.getValue();
        }
        LootParamsProxy.BuilderProxy.INSTANCE.withLuck(builder,luck);
        Object lootParams=LootParamsProxy.BuilderProxy.INSTANCE.create(builder,DatapackLootTable.ALL_OPTIONAL_PARAMS);
        List<Object> rolled=LootTableProxy.INSTANCE.getRandomItems(nmsTable,lootParams);
        if (rolled==null || rolled.isEmpty()) return List.of();
        var extra=new ArrayList<ItemStack>(rolled.size());
        for (Object nmsStack : rolled) {
            if (nmsStack==null) continue;
            ItemStack stack=ItemStackUtils.getBukkitStack(nmsStack);
            if (stack==null || stack.isEmpty() || isContainerItem(stack)) continue;
            extra.add(stack.clone());
        }
        return extra;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockDrops(BlockDropItemEvent event) {
        if (!effects.hasTreasureGuideHolders()) return;
        Player player=event.getPlayer();
        int amplifier=level(player,PREFIX+"treasure_guide");
        if (amplifier<0 || hasSilkTouch(player.getInventory().getItemInMainHand())) return;
        BlockDropKind kind=classify(event.getBlockState().getBlockData());
        if (kind==BlockDropKind.NONE || ThreadLocalRandom.current().nextDouble()>=WorldLiquorRules.treasureChance(amplifier)) return;
        duplicateDrops(event,kind);
    }
    private static void duplicateDrops(BlockDropItemEvent event, BlockDropKind kind) {
        if (event.isCancelled() || kind==BlockDropKind.NONE) return;
        BlockData broken=event.getBlockState().getBlockData();
        String customBlockId=null;
        Material brokenMaterial=null;
        if (kind==BlockDropKind.ORE) {
            var custom=BlockStateUtils.getOptionalCustomBlockState(BlockStateUtils.blockDataToBlockState(broken));
            if (custom.isPresent() && !custom.get().isEmpty()) {
                customBlockId=custom.get().owner().value().id().asString();
            } else {
                brokenMaterial=broken.getMaterial();
            }
        }
        var extra=new ArrayList<Item>();
        for (var original : event.getItems()) {
            Location location=original.getLocation();
            if (!Bukkit.isOwnedByCurrentRegion(location)) return;
            ItemStack stack=original.getItemStack();
            if (stack.isEmpty() || isContainerItem(stack)) continue;
            if (kind==BlockDropKind.ORE && isSelfDrop(stack,brokenMaterial,customBlockId)) continue;
            Item bonus=location.getWorld().createEntity(location,Item.class);
            bonus.setItemStack(stack.clone());
            extra.add(bonus);
        }
        // Unspawned copies share the native drop list, cancellation and ItemSpawnEvent pipeline.
        event.getItems().addAll(extra);
    }
    private static boolean hasSilkTouch(ItemStack tool) {
        return tool!=null && !tool.isEmpty() && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH)>0;
    }
    private static boolean isSelfDrop(ItemStack stack, Material brokenMaterial, String customBlockId) {
        if (customBlockId!=null) {
            return WorldLiquorRules.isSelfDropId(customBlockId,Items.id(stack));
        }
        return brokenMaterial!=null && brokenMaterial.isItem()
                && stack.getType()==brokenMaterial
                && !ItemStackUtils.isCustomItem(stack);
    }
    static boolean isContainerItem(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return false;
        Material type=stack.getType();
        if (Tag.SHULKER_BOXES.isTagged(type) || WorldLiquorRules.isBundleMaterialName(type.name())) return true;
        if (!type.isBlock() || !stack.hasItemMeta()) return false;
        ItemMeta meta=stack.getItemMeta();
        if (meta instanceof BundleMeta) return true;
        if (meta instanceof BlockStateMeta blockStateMeta && blockStateMeta.hasBlockState()) {
            var state=blockStateMeta.getBlockState();
            return state instanceof Container || state instanceof InventoryHolder;
        }
        return false;
    }
    private static BlockDropKind classify(BlockData data) {
        var custom=BlockStateUtils.getOptionalCustomBlockState(BlockStateUtils.blockDataToBlockState(data));
        if (custom.isPresent()) {
            var state=custom.get();
            if (state.isEmpty()) return BlockDropKind.NONE;
            var crop=net.kaleidoscope.lib.block.CropRegistry.find(state);
            if (crop!=null) {
                return crop.bonusLoot() && crop.mature(state) ? BlockDropKind.MATURE_CROP : BlockDropKind.NONE;
            }
            var cropBehavior=state.behavior().getFirst(CropBlockBehavior.class);
            if (cropBehavior!=null) {
                return cropBehavior.ageProperty.max>0 && cropBehavior.isMaxAge(state)
                        ? BlockDropKind.MATURE_CROP : BlockDropKind.NONE;
            }
            var tags=state.settings().tags();
            if (tags.contains(CROP_TAG)) {
                var prop=state.<Integer>getProperty("age");
                return prop instanceof IntegerProperty integer && WorldLiquorRules.matureCropAge(state.get(integer),integer.max)
                        ? BlockDropKind.MATURE_CROP : BlockDropKind.NONE;
            }
            for (Key tag : ORE_TAGS) {
                if (tags.contains(tag)) return BlockDropKind.ORE;
            }
            return BlockDropKind.NONE;
        }
        Material material=data.getMaterial();
        if (material==Material.ANCIENT_DEBRIS) return BlockDropKind.NONE;
        if (BlockStateUtils.isTag(data,CROP_TAG)) {
            if (material==Material.TORCHFLOWER_CROP) return BlockDropKind.NONE;
            return data instanceof org.bukkit.block.data.Ageable ageable
                    && WorldLiquorRules.matureCropAge(ageable.getAge(),ageable.getMaximumAge())
                    ? BlockDropKind.MATURE_CROP : BlockDropKind.NONE;
        }
        for (Key tag : ORE_TAGS) {
            if (BlockStateUtils.isTag(data,tag)) return BlockDropKind.ORE;
        }
        return material==Material.NETHER_QUARTZ_ORE ? BlockDropKind.ORE : BlockDropKind.NONE;
    }

    @Override
    public void close() {
        HandlerList.unregisterAll(this);
    }
}
