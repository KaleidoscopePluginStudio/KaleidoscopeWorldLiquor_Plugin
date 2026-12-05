package ict.minesunshineone.tavern.block;

import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.block.BukkitBlockManager;
import net.momirealms.craftengine.bukkit.plugin.network.BukkitNetworkManager;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Advertises a fixed shape only when the actual CE vanilla packet map reserves both carriers. */
public final class GlasswareClientShapes implements Listener, AutoCloseable {
    private static final Identifier STATUS = Identifier.fromNamespaceAndPath("ict_kaleidoscope", "glassware_shape/v1");
    private final JavaPlugin plugin;
    private final Map<UUID, ServerGamePacketListenerImpl> enabled = new HashMap<>();
    private boolean reserved;
    private boolean closed;

    public GlasswareClientShapes(JavaPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void reload(CraftEngineReloadEvent event) {
        var manager = event.plugin().blockManager();
        var network = event.plugin().networkManager();
        boolean safe;
        try { safe = exclusive(manager, network); }
        catch (RuntimeException failure) {
            safe = false;
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Cannot check CraftEngine's outgoing glassware carriers", failure);
        }
        synchronized (this) {
            if (closed) return;
            reserved = safe;
        }
        if (!safe) plugin.getLogger().warning("World Liquor glassware carrier reservation is incomplete or shared; companion collision stays vanilla.");
        for (var player : plugin.getServer().getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> publish(player), null);
        }
    }

    static boolean exclusive(BukkitBlockManager blocks, BukkitNetworkManager network) {
        int dry = blocks.createVanillaBlockState(WorldLiquorGlassware.carrier(false)).registryId();
        int wet = blocks.createVanillaBlockState(WorldLiquorGlassware.carrier(true)).registryId();
        int n = blocks.vanillaBlockStateCount();
        if (dry == wet || Math.min(dry, wet) < 0 || Math.max(dry, wet) >= n) return false;
        // Check every vanilla input, not just that the two original slab IDs are remapped away.
        for (int i = 0; i < n; i++) {
            int outbound = network.remapBlockState(i, false);
            if (outbound == dry || outbound == wet) return false;
        }
        int glassDefinitions = 0;
        for (var definition : blocks.loadedBlocks().values()) {
            boolean glass = WorldLiquorGlassware.isFixedSourceGlass(definition.id().asString());
            if (glass) glassDefinitions++;
            int dryCount = 0;
            int wetCount = 0;
            for (var state : definition.variantProvider().states()) {
                int outbound = network.remapBlockState(state.customBlockState().registryId(), false);
                if (glass) {
                    var waterlogged = state.getProperty("waterlogged");
                    if (waterlogged == null || !(state.get(waterlogged) instanceof Boolean hasWater) || outbound != (hasWater ? wet : dry)) return false;
                    if (hasWater) wetCount++; else dryCount++;
                } else if (outbound == dry || outbound == wet) return false;
            }
            if (glass && (dryCount != 4 || wetCount != 4)) return false;
        }
        return glassDefinitions == 6;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) { publish(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public synchronized void quit(PlayerQuitEvent event) { enabled.remove(event.getPlayer().getUniqueId()); }

    private synchronized void publish(Player player) {
        if (closed || !(CraftEntityProxy.INSTANCE.getEntity(player) instanceof ServerPlayer nativePlayer)) return;
        var id = player.getUniqueId();
        var connection = nativePlayer.connection;
        if (connection == null || !player.isOnline()) return;
        if (reserved) {
            enabled.put(id, connection);
            send(connection, true);
        } else if (enabled.remove(id, connection)) {
            send(connection, false);
        }
    }

    private static void send(ServerGamePacketListenerImpl connection, boolean active) {
        connection.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(STATUS, new byte[]{(byte) (active ? 1 : 0)})));
    }

    @Override public synchronized void close() {
        closed = true;
        try { enabled.values().forEach(connection -> send(connection, false)); }
        finally { enabled.clear(); }
    }
}
