package ict.minesunshineone.worldliquor.effect;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kaleidoscope.lib.compat.IdentifierCompat;
import net.kaleidoscope.lib.compat.PacketTransport;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.plugin.user.BukkitServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** Connection-scoped empty-ACK capability handshake shared by World Liquor client motion protocols. */
final class ClientCapabilityChannel implements Listener, PluginMessageListener, AutoCloseable {
    static final class Session {
        final BukkitServerPlayer user;
        volatile boolean acknowledged;
        volatile int multiJump = -1;

        Session(BukkitServerPlayer user) {
            this.user = user;
        }
    }

    private static final byte[] EMPTY = new byte[0];

    private final AddonPlugin plugin;
    private final String channelName;
    private final Object offerChannel;
    private final Consumer<Player> onAcknowledged;
    private final Consumer<Player> onDepart;
    private final ConcurrentHashMap<UUID, Session> sessions = new ConcurrentHashMap<>();
    private volatile boolean closed;

    ClientCapabilityChannel(
            AddonPlugin plugin,
            String namespace,
            String path,
            Consumer<Player> onAcknowledged,
            Consumer<Player> onDepart) {
        this.plugin = plugin;
        this.channelName = namespace + ":" + path;
        this.offerChannel = IdentifierCompat.of(namespace, path);
        this.onAcknowledged = onAcknowledged;
        this.onDepart = onDepart;
    }

    void start() {
        var server = this.plugin.getServer();
        server.getMessenger().registerIncomingPluginChannel(this.plugin, this.channelName, this);
        server.getPluginManager().registerEvents(this, this.plugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.getScheduler().run(this.plugin, task -> offer(player), null);
        }
    }

    static void sendPayload(BukkitServerPlayer user, Object channel, byte[] bytes) {
        PacketTransport.sendCustomPayload(user, channel, bytes);
    }

    private void offer(Player player) {
        if (this.closed || !player.isOnline()) {
            return;
        }
        BukkitServerPlayer user = BukkitAdaptor.adapt(player);
        if (user == null) {
            return;
        }
        UUID id = player.getUniqueId();
        Session previous = this.sessions.get(id);
        if (previous != null && previous.user == user) {
            return;
        }
        this.sessions.put(id, new Session(user));
        sendPayload(user, this.offerChannel, EMPTY);
    }

    Session current(Player player) {
        Session session = this.sessions.get(player.getUniqueId());
        return session != null && session.user.platformPlayer() == player ? session : null;
    }

    boolean acknowledged(Player player) {
        Session session = current(player);
        return !this.closed && session != null && session.acknowledged;
    }

    Collection<Session> sessions() {
        return this.sessions.values();
    }

    void remove(Player player) {
        this.sessions.computeIfPresent(player.getUniqueId(),
                (id, existing) -> existing.user.platformPlayer() == player ? null : existing);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        offer(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        remove(player);
        if (this.onDepart != null) {
            this.onDepart.accept(player);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        if (this.closed || !this.channelName.equals(channel) || data.length != 0) {
            return;
        }
        Session invited = this.sessions.get(player.getUniqueId());
        if (invited == null) {
            return;
        }
        player.getScheduler().run(this.plugin, task -> {
            if (!this.closed && player.isOnline() && current(player) == invited && !invited.acknowledged) {
                invited.acknowledged = true;
                this.onAcknowledged.accept(player);
            }
        }, null);
    }

    @Override
    public void close() {
        this.closed = true;
        HandlerList.unregisterAll(this);
        this.plugin.getServer().getMessenger().unregisterIncomingPluginChannel(this.plugin, this.channelName, this);
        this.sessions.clear();
    }
}
