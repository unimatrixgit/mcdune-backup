package com.dunerealms.menus;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class MenuListener implements Listener {
    private final Map<UUID, Long> last = new HashMap<>();
    private final DuneMenusPlugin plugin;

    MenuListener(DuneMenusPlugin plugin) { this.plugin = plugin; }

    static boolean isCodex(org.bukkit.inventory.ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        var string = org.bukkit.persistence.PersistentDataType.STRING;
        return "menu_opener".equals(data.get(new org.bukkit.NamespacedKey("dunerealms", "item"), string))
                || "dr_imperial_codex".equals(data.get(new org.bukkit.NamespacedKey("executableitems", "ei-id"), string));
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectMenuViewer(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Player player && plugin.hasOpenMenu(player)) event.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        var top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);                                   // menu items can never be taken
        if (e.getClickedInventory() != top) return;
        long now = System.currentTimeMillis();
        Long before = last.put(e.getWhoClicked().getUniqueId(), now);
        if (before != null && now - before < 150) return;      // swallow double-clicks so nothing is bought twice
        menu.handle(e.getSlot(), e.getClick());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu menu) menu.closed();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        last.remove(e.getPlayer().getUniqueId());
        plugin.forgetPack(e.getPlayer());
        plugin.dismiss(e.getPlayer());
    }

    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> plugin.requestPackStatus(event.getPlayer()), 5);

    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        plugin.dismiss(e.getPlayer());
    }
}
