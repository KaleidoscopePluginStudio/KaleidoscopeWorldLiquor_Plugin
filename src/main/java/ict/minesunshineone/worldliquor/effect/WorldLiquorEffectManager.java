package ict.minesunshineone.worldliquor.effect;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.kaleidoscope.lib.compat.RegistryCompat;
import net.kaleidoscope.lib.effect.EffectCategory;
import net.kaleidoscope.lib.effect.EffectTooltipText;
import net.kaleidoscope.lib.effect.LivingEffects;
import net.kaleidoscope.lib.effect.TrackedLivingEffect;
import net.kaleidoscope.lib.hud.ClientEnhancedHandshake;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.plugin.FeatureSwitches;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Standalone LivingEffects manager owning all World Liquor and optional fallback status effects.
 * Registers all effects into {@link net.kaleidoscope.lib.effect.EffectService} automatically.
 */
public final class WorldLiquorEffectManager extends LivingEffects implements AutoCloseable {
    public static final double ELBOW_KNOCKBACK = 0.25;
    private static final Attribute ATTACK_KNOCKBACK = Objects.requireNonNull(
            RegistryCompat.attribute("attack_knockback", "generic.attack_knockback"),
            "Cannot resolve Bukkit attribute: attack_knockback");

    private static final Set<String> IDS = WorldLiquorEffects.IDS;
    private static final Set<String> INSTANT_IDS = Set.of(
            WorldLiquorEffects.LEVEL_BOOST,
            WorldLiquorEffects.CRAZY,
            WorldLiquorEffects.EXPLODE,
            WorldLiquorEffects.RESPAWN);
    private static final Set<String> FULL_IDS = IDS.stream()
            .filter(id -> !id.equals(CaptainGift.EFFECT) && !id.equals(ReverseGravity.EFFECT))
            .collect(Collectors.toUnmodifiableSet());

    private final FeatureSwitches features;
    private volatile boolean treasureSenseEnabled;
    private volatile boolean hostileDetectionEnabled;
    private volatile boolean reverseGravityEnabled;
    private volatile boolean waterWalkingEnabled;
    private volatile LiquorBalance balance;
    private final Set<UUID> combatHolders = ConcurrentHashMap.newKeySet();
    private final Set<UUID> treasureGuideHolders = ConcurrentHashMap.newKeySet();
    private final Set<UUID> beheadingHolders = ConcurrentHashMap.newKeySet();
    private volatile BiConsumer<UUID, Boolean> luckHolderListener;

    LiquorBalance balance() { return balance; }
    boolean hasCombatHolders() { return !combatHolders.isEmpty(); }
    boolean hasTreasureGuideHolders() { return !treasureGuideHolders.isEmpty(); }
    boolean hasBeheadingHolders() { return !beheadingHolders.isEmpty(); }
    public void setLuckHolderListener(BiConsumer<UUID, Boolean> listener) { this.luckHolderListener = listener; }
    private final TrackedLivingEffect ohhYeYeProjection;
    private final CocktailRespawn cocktailRespawn;
    private final WorldLiquorMotion motion;
    private final HostileDetection hostile;
    private final TreasureSense treasure;
    private final WorldLiquorEffects liquorEffects;
    private final CaptainGift captain;
    private final ReverseGravity reverse;
    private final CreativeFlight creativeFlight;

    public WorldLiquorEffectManager(AddonPlugin plugin) {
        super(plugin, plugin.namespace());
        this.features = plugin.features();
        refreshFeatureFlags();
        this.balance = LiquorBalance.DEFAULTS.reload(plugin);
        this.ohhYeYeProjection = new TrackedLivingEffect(plugin, "ohh_ye_ye/tracked_v1");
        List<AutoCloseable> created = new ArrayList<>();
        try {
            this.cocktailRespawn = new CocktailRespawn(plugin);
            created.add(this.cocktailRespawn);
            this.motion = new WorldLiquorMotion(plugin, this);
            created.add(this.motion);
            this.hostile = new HostileDetection(plugin, this);
            created.add(this.hostile);
            this.treasure = new TreasureSense(plugin, this);
            created.add(this.treasure);
            this.liquorEffects = new WorldLiquorEffects(plugin, this);
            created.add(this.liquorEffects);
            this.captain = new CaptainGift(plugin, this);
            created.add(this.captain);
            this.reverse = new ReverseGravity(plugin, this);
            created.add(this.reverse);
            this.creativeFlight = new CreativeFlight(plugin, this);
            created.add(this.creativeFlight);
        } catch (RuntimeException | Error failure) {
            for (AutoCloseable resource : created.reversed()) {
                try {
                    resource.close();
                } catch (Exception | LinkageError cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    @Override
    public EffectCategory effectCategory(String id) {
        return switch (id) {
            case WorldLiquorEffects.CRAZY, WorldLiquorEffects.EXPLODE, ReverseGravity.EFFECT -> EffectCategory.NEUTRAL;
            default -> EffectCategory.BENEFICIAL;
        };
    }

    @Override
    public Set<String> fullySupportedIds() {
        return FULL_IDS;
    }

    private void refreshFeatureFlags() {
        this.treasureSenseEnabled = this.features.enabled("treasure-sense");
        this.hostileDetectionEnabled = this.features.enabled("hostile-detection");
        this.reverseGravityEnabled = this.features.enabled("reverse-gravity");
        this.waterWalkingEnabled = this.features.enabled("water-walking");
    }

    // Keep the effect registry stable; only application, restoration and gameplay are gated.
    @Override
    public boolean effectEnabled(String id) {
        return switch (id) {
            case TreasureSense.EFFECT -> this.treasureSenseEnabled;
            case HostileDetection.EFFECT -> this.hostileDetectionEnabled;
            case ReverseGravity.EFFECT -> this.reverseGravityEnabled;
            case CaptainGift.EFFECT -> this.waterWalkingEnabled;
            default -> true;
        };
    }

    boolean active(UUID actor, String id) {
        return has(actor, id) && effectEnabled(id);
    }

    public boolean captainGiftReady() {
        return effectEnabled(CaptainGift.EFFECT) && this.captain.ready();
    }

    boolean predictsLiquorMotion(Player player) {
        return this.reverse.predicts(player);
    }

    public boolean reverseGravityReady() {
        return effectEnabled(ReverseGravity.EFFECT) && this.reverse.ready();
    }

    public boolean creativeFlightEnabled() {
        return this.creativeFlight.enabled();
    }

    public void reloadConfig() {
        refreshFeatureFlags();
        LiquorBalance previous = balance;
        balance = previous.reload(plugin);
        if (previous.elbowPerLevel() != balance.elbowPerLevel() || previous.elbowCap() != balance.elbowCap()) {
            refreshActiveEffects();
        }
        this.creativeFlight.reloadConfig();
    }

    @Override
    public void start() {
        refreshFeatureFlags();
        this.ohhYeYeProjection.start();
        this.reverse.start();
        this.captain.start();
        ClientEnhancedHandshake.instance().onEnhanced(this.plugin, this::onEnhanced);
        super.start();
        this.hostile.start();
    }

    private void onEnhanced(Player player) {
        this.hostile.onEnhanced(player);
        this.treasure.onEnhanced(player);
        this.motion.onEnhanced(player);
    }

    public int effectLevel(LivingEntity entity, String id) {
        return effectEnabled(id) ? amplifier(entity, id) : -1;
    }

    public int luckAmplifier(LivingEntity entity) {
        return amplifier(entity, "kaleidoscope_world_liquor:luck");
    }

    public void addConfiguredBonuses(String id, int amplifier, List<EffectTooltipText.Bonus> bonuses) {
        addTooltipBonuses(balance, id, amplifier, bonuses);
    }

    private static void addTooltipBonuses(LiquorBalance policy, String id, int amplifier, List<EffectTooltipText.Bonus> bonuses) {
        if ("smc:elbow_strike".equals(id)) {
            bonuses.add(new EffectTooltipText.Bonus("attribute.name.attack_knockback", policy.elbow(amplifier), 0));
        }
    }

    @Override
    protected int effectColor(String id) {
        return color(id);
    }

    public static int color(String id) {
        return switch (id) {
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
            case CreativeFlight.EFFECT -> CreativeFlight.COLOR;
            case "smc:elbow_strike" -> 16762624;
            case WorldLiquorEffects.OHH_YE_YE -> 0x65534F;
            default -> 0x385DC6;
        };
    }

    @Override
    protected Set<String> supported() {
        return IDS;
    }

    @Override
    public boolean instant(String id) {
        return INSTANT_IDS.contains(id);
    }

    @Override
    protected void departed(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        this.combatHolders.remove(id);
        this.treasureGuideHolders.remove(id);
        this.beheadingHolders.remove(id);
        BiConsumer<UUID, Boolean> luckListener = this.luckHolderListener;
        if (luckListener != null) luckListener.accept(id, false);
        this.ohhYeYeProjection.departed(entity);
        this.motion.departed(id);
        this.hostile.departed(entity);
        this.treasure.clear(entity);
        this.captain.departed(entity);
        this.reverse.departed(entity);
        this.creativeFlight.departed(entity);
    }

    @Override
    protected void changed(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        boolean hasCombat = has(id, WorldLiquorEffects.PREFIX + "ground_crit")
                || has(id, "smc:elbow_strike")
                || has(id, WorldLiquorEffects.PREFIX + "tequila")
                || has(id, WorldLiquorEffects.DOUBLE_DAMAGE);
        if (hasCombat) this.combatHolders.add(id); else this.combatHolders.remove(id);
        if (has(id, WorldLiquorEffects.PREFIX + "treasure_guide")) this.treasureGuideHolders.add(id); else this.treasureGuideHolders.remove(id);
        if (has(id, Beheading.EFFECT)) this.beheadingHolders.add(id); else this.beheadingHolders.remove(id);
        BiConsumer<UUID, Boolean> luckListener = this.luckHolderListener;
        if (luckListener != null) luckListener.accept(id, has(id, "kaleidoscope_world_liquor:luck"));
        this.ohhYeYeProjection.update(entity, has(entity, WorldLiquorEffects.OHH_YE_YE));
        this.motion.changed(entity);
        this.hostile.changed(entity);
        this.treasure.changed(entity);
        this.captain.changed(entity);
        this.reverse.changed(entity);
        this.creativeFlight.changed(entity);
        attribute(entity, ATTACK_KNOCKBACK, "world_liquor_elbow_strike",
                balance.elbow(amplifier(entity, "smc:elbow_strike")));
    }

    private void removeDisabled(LivingEntity entity, String id) {
        if (!effectEnabled(id) && has(entity, id)) remove(entity, id);
    }

    @Override
    protected void tick(LivingEntity entity, int tick) {
        // LivingEffects defers removal to the end of this entity's frame, including HUD and PDC cleanup.
        if (!this.treasureSenseEnabled) removeDisabled(entity, TreasureSense.EFFECT);
        if (!this.hostileDetectionEnabled) removeDisabled(entity, HostileDetection.EFFECT);
        if (!this.reverseGravityEnabled) removeDisabled(entity, ReverseGravity.EFFECT);
        if (!this.waterWalkingEnabled) removeDisabled(entity, CaptainGift.EFFECT);
        this.motion.tick(entity);
        this.creativeFlight.tick(entity);
        this.hostile.tick(entity);
        this.treasure.tick(entity, tick);
        LiquorBalance policy = balance;
        if (tick % policy.healInterval() == 0) {
            float amount = policy.heal(amplifier(entity, WorldLiquorEffects.CONTINUOUS_HEAL));
            if (amount > 0) WorldLiquorEffects.continuousHeal(entity, amount);
        }
    }

    @Override
    protected void performInstant(LivingEntity entity, String id, int amplifier) {
        switch (id) {
            case WorldLiquorEffects.LEVEL_BOOST -> WorldLiquorEffects.levelBoost(entity, amplifier);
            case WorldLiquorEffects.CRAZY -> WorldLiquorEffects.crazy(entity, amplifier);
            case WorldLiquorEffects.EXPLODE -> WorldLiquorEffects.explode(entity, amplifier);
            case WorldLiquorEffects.RESPAWN -> this.cocktailRespawn.apply(entity);
            default -> throw new IllegalArgumentException("Unknown instant World Liquor effect: " + id);
        }
    }

    @Override
    public void close() {
        this.combatHolders.clear();
        this.treasureGuideHolders.clear();
        this.beheadingHolders.clear();
        this.luckHolderListener = null;
        ClientEnhancedHandshake.instance().unregisterCallbacks(this.plugin);
        try (var flight = this.creativeFlight;
             var movement = this.motion;
             var enemies = this.hostile;
             var containers = this.treasure;
             var liquor = this.liquorEffects;
             var water = this.captain;
             var gravity = this.reverse;
             var returnHome = this.cocktailRespawn;
             var ohhYeYe = this.ohhYeYeProjection) {
            // Preserve shutdown order while attempting every cleanup after any failure.
        } finally {
            super.close();
        }
    }
}
