package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.HashSet;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

final class ItemRedeemCommand {
    static void register(JarvisTranslator plugin, SharedGameApi api, NativeKitGrant delivery) {
        var running = new HashSet<UUID>();
        var command = Objects.requireNonNull(plugin.getCommand("redeem"));
        command.setTabCompleter((sender, cmd, label, args) -> List.of());
        command.setExecutor((sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Redeem an item gift from Minecraft.");
                return true;
            }
            if (args.length != 1 || !args[0].matches("ITM-[a-f0-9]{32}")) return false;
            UUID uuid = player.getUniqueId();
            if (!running.add(uuid)) {
                player.sendMessage("A redemption is already in progress.");
                return true;
            }
            var data = new JsonObject();
            data.addProperty("uuid", uuid.toString());
            data.addProperty("key", args[0]);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                String message;
                boolean accepted;
                try {
                    var result = api.redeemItem(data);
                    accepted = result.has("ok") && result.get("ok").getAsBoolean();
                    message = result.get("message").getAsString();
                } catch (Exception failure) {
                    accepted = false;
                    message = "The gift register is unavailable. Retry the same key.";
                }
                String feedback = message;
                boolean refresh = accepted;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    running.remove(uuid);
                    Player online = Bukkit.getPlayer(uuid);
                    if (online == null) return;
                    online.sendMessage(feedback);
                    if (refresh) delivery.refresh(online);
                });
            });
            return true;
        });
    }
}
