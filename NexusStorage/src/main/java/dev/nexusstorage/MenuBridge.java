package dev.nexusstorage;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Self-contained menu layer with no dependency on any other plugin: a plain chest GUI (native on Java; Geyser shows it on
 * Bedrock) that updates in place, so choosing a colour or an effect never closes and reopens the window.
 */
final class MenuBridge implements Listener {
    static final class Gui implements InventoryHolder {
        Inventory inventory; Map<Integer, Runnable> actions = new HashMap<>(); int size;
        @Override public Inventory getInventory() { return inventory; }
    }

    private static JavaPlugin plugin;

    static void init(JavaPlugin p) { plugin = p; Bukkit.getPluginManager().registerEvents(new MenuBridge(), p); }

    /** Column positions (0-8) that centre n tiles in a nine-wide row; spaced by one gap when n is even. Empty if n does not fit. */
    static int[] centred(int n) {
        if (n <= 0) return new int[0];
        if (n % 2 == 1) { if (n > 9) return new int[0]; int[] c = new int[n]; for (int i = 0; i < n; i++) c[i] = 4 - n / 2 + i; return c; }
        if (n > 8 || n < 2) return new int[0];
        int[] c = new int[n]; for (int i = 0; i < n; i++) c[i] = 4 - (n - 1) + i * 2; return c;
    }

    @SuppressWarnings("deprecation")
    static void open(JavaPlugin pl, Player player, String title, Inventory model, Map<Integer, Runnable> actions) {
        int size = model.getSize();
        var view = player.getOpenInventory();
        if (view.getTopInventory().getHolder() instanceof Gui g && g.size == size) {      // smooth: change the open window in place
            fill(g.inventory, model); g.actions = new HashMap<>(actions); view.setTitle(title); return;
        }
        Gui g = new Gui(); g.size = size; g.actions = new HashMap<>(actions);
        g.inventory = Bukkit.createInventory(g, size, title); fill(g.inventory, model);
        player.openInventory(g.inventory);
    }

    /** Sci-fi frame: cyan glass on the top and bottom rows, black glass elsewhere, tiles on top. */
    @SuppressWarnings("deprecation")
    private static void fill(Inventory target, Inventory model) {
        ItemStack edge = pane(Material.CYAN_STAINED_GLASS_PANE), dark = pane(Material.BLACK_STAINED_GLASS_PANE);
        int rows = target.getSize() / 9;
        for (int i = 0; i < target.getSize(); i++) {
            ItemStack s = i < model.getSize() ? model.getItem(i) : null;
            boolean border = i / 9 == 0 || i / 9 == rows - 1;
            target.setItem(i, s == null || s.getType().isAir() ? (border ? edge : dark).clone() : s.clone());
        }
    }
    @SuppressWarnings("deprecation")
    private static ItemStack pane(Material m) { ItemStack p = new ItemStack(m); ItemMeta meta = p.getItemMeta(); meta.setDisplayName(" "); p.setItemMeta(meta); return p; }

    @EventHandler public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot(); if (slot < 0 || slot >= g.size || !(e.getWhoClicked() instanceof Player pl)) return;
        Runnable action = g.actions.get(slot); if (action == null) return;
        pl.playSound(pl.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
        Bukkit.getScheduler().runTask(plugin, action);
    }
    @EventHandler public void drag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true); }
}
