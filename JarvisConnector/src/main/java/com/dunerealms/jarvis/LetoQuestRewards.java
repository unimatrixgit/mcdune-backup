package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Delivers only rewards backed by central claims through the existing atomic item-grant ledger. */
final class LetoQuestRewards implements Listener {
    private static final NamespacedKey REWARD = new NamespacedKey("dunerealms", "golden_path_reward");
    private record Template(Material material, NamespacedKey model, String title, String lore) {}

    private final JavaPlugin plugin;
    private final SharedGameApi api;
    private final ExchangeInventory inventory;
    private final Map<String, Template> templates;
    private final Set<UUID> pending = new HashSet<>();
    private final Map<UUID, Set<UUID>> delivered = new HashMap<>();

    static void register(JavaPlugin plugin, SharedGameApi api, ExchangeInventory inventory, String server) {
        // Native item grants require a shared planetary inventory transaction.
        if (!server.equals("lobby") && plugin.getConfig().getBoolean("golden-path.enabled", false)) {
            new LetoQuestRewards(plugin, api, inventory);
        }
    }

    private LetoQuestRewards(JavaPlugin plugin, SharedGameApi api, ExchangeInventory inventory) {
        this.plugin = plugin;
        this.api = api;
        this.inventory = inventory;
        this.templates = templates(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::refresh), 200, 1200);
    }

    private static Map<String, Template> templates(JavaPlugin plugin) {
        var items = new HashMap<String, Template>();
        try (var stream = plugin.getResource("leto-item-templates.json")) {
            if (stream == null) throw new IllegalStateException("Missing Golden Path item templates");
            var catalogue = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : catalogue.getAsJsonArray("items")) {
                var row = entry.getAsJsonObject();
                String id = row.get("id").getAsString();
                Material material = Material.matchMaterial(row.get("material").getAsString());
                NamespacedKey model = NamespacedKey.fromString(row.get("model").getAsString());
                if (material == null || !material.isItem() || !id.matches("leto/[a-z-]+")
                        || model == null || !model.toString().equals("dunerealms:" + id)
                        || items.putIfAbsent(id, new Template(material, model, row.get("name").getAsString(),
                        row.get("description").getAsString())) != null) {
                    throw new IllegalArgumentException("Invalid Golden Path item template");
                }
            }
        } catch (Exception failure) {
            throw new IllegalStateException("Invalid Golden Path item catalogue", failure);
        }
        if (items.size() != 8) throw new IllegalStateException("Expected eight Golden Path item templates");
        return Map.copyOf(items);
    }

    private void refresh(Player player) {
        UUID id = player.getUniqueId();
        if (!eligible(player) || !pending.add(id)) return;
        var request = new JsonObject();
        request.addProperty("action", "read_leto_rewards");
        request.addProperty("uuid", id.toString());
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            JsonObject result = null;
            try { result = api.quests(request); } catch (Exception unavailable) { /* Retry on the next poll. */ }
            JsonObject response = result;
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (eligible(player) && Bukkit.getPlayer(id) == player && response != null) deliver(player, response);
                } finally {
                    pending.remove(id);
                }
            });
        });
    }

    private void deliver(Player player, JsonObject result) {
        UUID id = player.getUniqueId();
        if (!result.has("ok") || !result.get("ok").getAsBoolean() || !result.has("uuid")
                || !id.toString().equals(result.get("uuid").getAsString()) || !result.has("items")
                || !result.get("items").isJsonArray() || result.getAsJsonArray("items").size() > templates.size()) return;
        var acknowledged = delivered.computeIfAbsent(id, unused -> new HashSet<>());
        for (var entry : result.getAsJsonArray("items")) {
            try {
                var row = entry.getAsJsonObject();
                String itemId = row.get("itemId").getAsString();
                UUID receipt = UUID.fromString(row.get("receiptId").getAsString());
                Template template = templates.get(itemId);
                if (template == null || acknowledged.contains(receipt)) continue;
                ItemStack item = new ItemStack(template.material());
                var meta = item.getItemMeta();
                meta.setItemModel(template.model());
                meta.displayName(Component.text(template.title(), NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
                meta.lore(java.util.List.of(Component.text(template.lore(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
                meta.getPersistentDataContainer().set(REWARD, PersistentDataType.STRING, itemId);
                item.setItemMeta(meta);
                ItemOrigin.created(item, "jarvis-hq");
                int granted = inventory.grantKit(player, receipt, ExchangeInventory.hash("golden-path\n" + id + "\n" + itemId),
                        java.util.List.of(item), false);
                acknowledged.add(receipt);
                if (granted > 0) player.sendMessage("The Golden Path reward received: " + template.title());
            } catch (Exception retryLater) { /* No grant acknowledgement on failure, including a full inventory. */ }
        }
    }

    private static boolean eligible(Player player) {
        return player.isOnline() && !player.isDead()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        delivered.remove(event.getPlayer().getUniqueId());
    }
}
