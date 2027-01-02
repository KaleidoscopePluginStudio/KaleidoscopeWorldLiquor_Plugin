package ict.minesunshineone.worldliquor.effect;

import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.scheduler.SafeScheduler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Survival-safe creative flight handler for {@code kaleidoscope_world_liquor:creative_flight}.
 * Disabled by default via {@code world_liquor.creative_flight_enabled: false} to preserve survival balance.
 */
final class CreativeFlight implements Listener, AutoCloseable {
    static final String EFFECT = "kaleidoscope_world_liquor:creative_flight";
    static final String CONFIG_KEY = "world_liquor.creative_flight_enabled";
    static final int COLOR = 8900346;
    private static final NamespacedKey GRANTED_PDC_KEY = new NamespacedKey("kaleidoscope_world_liquor", "temp_creative_flight");

    private final AddonPlugin plugin;
    private final WorldLiquorEffectManager effects;
    // Tracks ONLY players whose allowFlight was granted by this effect; never touches Creative/Spectator or pre-existing flight.
    private final Set<UUID> granted = ConcurrentHashMap.newKeySet();
    private final Set<UUID> notifiedDisabled = ConcurrentHashMap.newKeySet();
    private volatile boolean enabled;
    private volatile boolean closed;

    CreativeFlight(AddonPlugin plugin, WorldLiquorEffectManager effects) {
        this.plugin = plugin;
        this.effects = effects;
        this.enabled = plugin.getConfig().getBoolean(CONFIG_KEY, false);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    boolean enabled() {
        return this.enabled;
    }

    private static boolean naturallyFlies(Player player) {
        GameMode mode = player.getGameMode();
        return mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
    }

    void changed(LivingEntity entity) {
        if (!(entity instanceof Player player) || !Bukkit.isOwnedByCurrentRegion(player)) {
            return;
        }
        UUID id = player.getUniqueId();
        boolean active = !closed && player.isOnline() && !player.isDead() && effects.effectLevel(player, EFFECT) >= 0;
        if (!active) {
            notifiedDisabled.remove(id);
            revoke(player);
            return;
        }
        if (!enabled()) {
            revoke(player);
            if (notifiedDisabled.add(id)) {
                player.sendMessage(Component.translatable("message.kaleidoscope_world_liquor.creative_flight.disabled")
                        .fallback("服务器当前未开启「那个，我也想喝喝看」的创造飞行能力。")
                        .color(NamedTextColor.GRAY));
            }
            return;
        }
        notifiedDisabled.remove(id);
        if (naturallyFlies(player)) {
            granted.remove(id);
            markGrantedPdc(player, false);
            return;
        }
        if (granted.contains(id)) {
            markGrantedPdc(player, true);
            if (!player.getAllowFlight()) {
                player.setAllowFlight(true);
            }
            return;
        }
        // Never adopt or later revoke flight that the player already had from another plugin/permission.
        if (player.getAllowFlight()) {
            return;
        }
        granted.add(id);
        markGrantedPdc(player, true);
        player.setAllowFlight(true);
    }

    void tick(LivingEntity entity) {
        if (!(entity instanceof Player player) || !Bukkit.isOwnedByCurrentRegion(player)) {
            return;
        }
        UUID id = player.getUniqueId();
        if (!granted.contains(id)) {
            return;
        }
        if (closed || !enabled() || !player.isOnline() || player.isDead() || effects.effectLevel(player, EFFECT) < 0) {
            revoke(player);
            return;
        }
        if (naturallyFlies(player)) {
            granted.remove(id);
            markGrantedPdc(player, false);
        }
    }

    void departed(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return;
        }
        notifiedDisabled.remove(player.getUniqueId());
        revoke(player);
    }

    void changedWorld(Player player) {
        if (player == null) {
            return;
        }
        // Safely revoke temporary flight on world change so flight can never leak across world rules.
        if (granted.contains(player.getUniqueId())) {
            revoke(player);
            if (!closed && Bukkit.isOwnedByCurrentRegion(player) && effects.has(player, EFFECT)) {
                effects.remove(player, EFFECT);
            }
        }
        notifiedDisabled.remove(player.getUniqueId());
    }

    void reloadConfig() {
        this.enabled = plugin.getConfig().getBoolean(CONFIG_KEY, false);
        if (closed || !plugin.isEnabled()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            SafeScheduler.runEntity(plugin, player, () -> {
                if (!closed && player.isOnline()) {
                    changed(player);
                }
            });
        }
    }

    private static boolean hasGrantedPdc(Player player) {
        return player.getPersistentDataContainer().has(GRANTED_PDC_KEY, PersistentDataType.BYTE);
    }

    private static void markGrantedPdc(Player player, boolean active) {
        if (active) {
            player.getPersistentDataContainer().set(GRANTED_PDC_KEY, PersistentDataType.BYTE, (byte) 1);
        } else {
            player.getPersistentDataContainer().remove(GRANTED_PDC_KEY);
        }
    }

    private void revoke(Player player) {
        boolean tracked = granted.remove(player.getUniqueId());
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            if (tracked) {
                scheduleOffRegionRevoke(player);
            }
            return;
        }
        boolean hadPdc = hasGrantedPdc(player);
        if (!tracked && !hadPdc) {
            return;
        }
        markGrantedPdc(player, false);
        clearFlight(player);
    }

    private void scheduleOffRegionRevoke(Player player) {
        if (Bukkit.isStopping()) {
            return;
        }
        Plugin schedulerOwner = plugin.isEnabled() ? plugin : Bukkit.getPluginManager().getPlugin("CraftEngine");
        if (schedulerOwner == null || !schedulerOwner.isEnabled()) {
            return;
        }
        final NamespacedKey pdcKey = GRANTED_PDC_KEY;
        player.getScheduler().run(schedulerOwner, task -> {
            player.getPersistentDataContainer().remove(pdcKey);
            GameMode mode = player.getGameMode();
            if (mode != GameMode.CREATIVE && mode != GameMode.SPECTATOR) {
                player.setFlying(false);
                player.setAllowFlight(false);
            }
        }, null);
    }

    private static void clearFlight(Player player) {
        if (!naturallyFlies(player)) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!Bukkit.isOwnedByCurrentRegion(player) || !hasGrantedPdc(player)) {
            return;
        }
        if (naturallyFlies(player)) {
            markGrantedPdc(player, false);
            return;
        }
        if (!closed && enabled() && effects.effectLevel(player, EFFECT) >= 0) {
            granted.add(player.getUniqueId());
            if (!player.getAllowFlight()) {
                player.setAllowFlight(true);
            }
        } else {
            markGrantedPdc(player, false);
            clearFlight(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        notifiedDisabled.remove(player.getUniqueId());
        revoke(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        notifiedDisabled.remove(player.getUniqueId());
        if (Bukkit.isOwnedByCurrentRegion(player)) {
            revoke(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        changedWorld(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        GameMode next = event.getNewGameMode();
        if (next == GameMode.CREATIVE || next == GameMode.SPECTATOR) {
            // Relinquish ownership so we never strip Creative/Spectator flight later.
            granted.remove(player.getUniqueId());
            if (Bukkit.isOwnedByCurrentRegion(player)) {
                markGrantedPdc(player, false);
            }
        } else if (effects.has(player.getUniqueId(), EFFECT)) {
            // The server resets abilities after this event. Re-evaluate on the owning region next tick.
            SafeScheduler.runEntity(plugin, player, () -> {
                if (!closed && player.isOnline() && !player.isDead()) changed(player);
            });
        }
    }

    @Override
    public void close() {
        closed = true;
        HandlerList.unregisterAll(this);
        for (UUID id : Set.copyOf(granted)) {
            if (!granted.remove(id)) {
                continue;
            }
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            if (Bukkit.isOwnedByCurrentRegion(player)) {
                markGrantedPdc(player, false);
                clearFlight(player);
            } else if (!Bukkit.isStopping()) {
                scheduleOffRegionRevoke(player);
            }
        }
        granted.clear();
        notifiedDisabled.clear();
    }
}
