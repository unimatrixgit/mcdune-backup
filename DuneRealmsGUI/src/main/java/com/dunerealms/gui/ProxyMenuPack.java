package com.dunerealms.gui;

import com.dunerealms.pack.PackSessionProof;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class ProxyMenuPack implements Listener {
    private static final long EXPIRY_MS = 15_000;
    private static final long PROOF_MAX_AGE_MS = 5_000;
    private final JavaPlugin plugin;
    private final UUID packId;
    private final byte[] hash;
    private final byte[] key;
    private final BiConsumer<Player, Boolean> onProof;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Challenge> pending = new HashMap<>();
    private final Map<UUID, Long> ready = new HashMap<>();

    private record Challenge(byte[] nonce, long issued) {}

    ProxyMenuPack(JavaPlugin plugin, UUID packId, byte[] hash, BiConsumer<Player, Boolean> onProof) throws Exception {
        this.plugin = plugin;
        this.packId = packId;
        this.hash = hash.clone();
        this.onProof = onProof;
        key = PackSessionProof.secret(Files.readString(plugin.getDataFolder().toPath().resolve("pack-session.key")));
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, PackSessionProof.CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, PackSessionProof.CHANNEL, this::receive);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 20L, 40L);
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        for (var player : Bukkit.getOnlinePlayers()) {
            if (BedrockForms.isBedrock(player)) continue;
            var id = player.getUniqueId();
            if (ready.containsKey(id) && now - ready.get(id) > EXPIRY_MS) revoke(player);
            byte[] nonce = new byte[16];
            random.nextBytes(nonce);
            pending.put(id, new Challenge(nonce, now));
            player.sendPluginMessage(plugin, PackSessionProof.CHANNEL, nonce);
        }
    }

    private void receive(String channel, Player player, byte[] payload) {
        if (!PackSessionProof.CHANNEL.equals(channel) || !player.isOnline()) return;
        var id = player.getUniqueId();
        var challenge = pending.get(id);
        long now = System.currentTimeMillis();
        if (challenge == null || now - challenge.issued() > PROOF_MAX_AGE_MS) return;
        Boolean verified = PackSessionProof.read(key, id, packId, hash, challenge.nonce(), payload);
        if (verified == null) return;
        pending.remove(id);
        if (verified) {
            ready.put(id, now);
            onProof.accept(player, true);
        } else revoke(player);
    }

    private void revoke(Player player) {
        if (ready.remove(player.getUniqueId()) != null) onProof.accept(player, false);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        var player = event.getPlayer();
        pending.remove(player.getUniqueId());
        revoke(player);
    }
}
