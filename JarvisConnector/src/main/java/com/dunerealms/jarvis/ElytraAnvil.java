package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class ElytraAnvil implements Listener {
    private static final NamespacedKey RECEIPT = new NamespacedKey("dunerealms", "elytra_merge");
    private final Plugin plugin;
    private final ExchangeInventory inventory;
    private final QuestObservations observations;
    private final String server;
    private final Map<AnvilInventory, Preview> previews = new WeakHashMap<>();
    private final Map<UUID, Set<String>> checked = new HashMap<>();

    private record Preview(ItemStack chestplate, ItemStack wings, ItemStack output) {
        boolean matches(AnvilInventory anvil, ItemStack current) {
            return chestplate.equals(anvil.getFirstItem()) && wings.equals(anvil.getSecondItem())
                    && output.equals(current);
        }
    }

    static void register(Plugin plugin, ExchangeInventory inventory, QuestObservations observations, String server) {
        if (!server.equals("lobby")) new ElytraAnvil(plugin, inventory, observations, server);
    }

    private ElytraAnvil(Plugin plugin, ExchangeInventory inventory, QuestObservations observations, String server) {
        this.plugin = plugin;
        this.inventory = inventory;
        this.observations = observations;
        this.server = server;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if(plugin instanceof org.bukkit.plugin.java.JavaPlugin javaPlugin){
            var command=javaPlugin.getCommand("repairwingedstillsuit");
            if(command!=null)command.setExecutor((sender,ignored,label,args)->{
                if(!(sender instanceof org.bukkit.command.ConsoleCommandSender))return true;
                if(args.length!=3||!args[2].matches("[a-f0-9]{64}"))return false;
                try{
                    var player=Bukkit.getPlayer(UUID.fromString(args[0]));
                    if(player!=null&&inventory.restoreWingedStillsuit(player,UUID.fromString(args[1]),args[2])){
                        plugin.getLogger().info("Winged stillsuit repair verified for player "+player.getUniqueId()
                            +" using merge receipt "+args[1]);
                    }else sender.sendMessage("No matching equipped winged item was repaired.");
                }catch(Exception failure){
                    sender.sendMessage("The owned-inventory repair could not be completed.");
                    plugin.getLogger().warning("Winged stillsuit repair rejected: "+failure.getClass().getSimpleName());
                }
                return true;
            });
        }

    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(PrepareAnvilEvent event) {
        previews.remove(event.getInventory());
        if (!(event.getView().getPlayer() instanceof Player player) || !eligible(player)) return;
        var anvil = event.getInventory();
        var result = ElytraMerge.result(anvil.getFirstItem(), anvil.getSecondItem());
        if (result == null || event.getResult() != null && !event.getResult().isEmpty()) return;
        ItemOrigin.created(result, player.getWorld().getName());
        var meta = result.getItemMeta();
        meta.getPersistentDataContainer().set(RECEIPT, PersistentDataType.STRING,
                player.getUniqueId() + ":" + UUID.randomUUID() + ":" + server);
        result.setItemMeta(meta);
        event.getView().setRepairItemCountCost(1);
        event.getView().setRepairCost(0);
        event.setResult(result);
        previews.put(anvil, new Preview(anvil.getFirstItem().clone(), anvil.getSecondItem().clone(), result.clone()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void take(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView() instanceof AnvilView view) || event.getRawSlot() != 2) return;
        var anvil = view.getTopInventory();
        Preview expected = previews.get(anvil);
        if (expected == null) return;
        if (!eligible(player) || !expected.matches(anvil, event.getCurrentItem())
                || view.getRepairCost() != 0 || view.getRepairItemCountCost() != 1
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ALL_SLOT
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ONE_SLOT) {
            event.setCancelled(true);
            return;
        }
        // Vanilla alone moves the result and consumes the ingredients.
        later(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void itemMoved(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && token(event.getCursor()) != null) later(player);
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player && event.getView() instanceof AnvilView) later(player);
    }

    @EventHandler public void joined(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> recover(player, true), 40);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        checked.remove(event.getPlayer().getUniqueId());
    }

    private void later(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> recover(player, false));
    }

    private void recover(Player player, boolean replay) {
        if (!player.isOnline()) return;
        try {
            Set<String> seen = checked.computeIfAbsent(player.getUniqueId(), ignored -> new HashSet<>());
            for (ItemStack item : player.getInventory().getContents()) {
                String token = token(item);
                if (token == null || seen.contains(token)) continue;
                String[] parts = token.split(":", -1);
                if (parts.length != 3 || !player.getUniqueId().toString().equals(parts[0])) continue;
                var receipt = inventory.recordElytraMerge(player, UUID.fromString(parts[1]), parts[2]);
                if (receipt != null) observations.mergedElytra(player, receipt);
                seen.add(token);
            }
            if (replay) for (var receipt : inventory.mergedFlightReceipts(player)) observations.mergedElytra(player, receipt);
        } catch (Exception unavailable) {
            plugin.getLogger().warning("A winged chestplate receipt is available for retry on the next login.");
        }
    }

    private static String token(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return null;
        var meta = item.getItemMeta();
        return meta.isGlider() ? meta.getPersistentDataContainer().get(RECEIPT, PersistentDataType.STRING) : null;
    }

    private static boolean eligible(Player player) {
        return player.isOnline() && !player.isDead() && player.getWorld().getEnvironment() == World.Environment.NORMAL
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
}
