package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.plugin.Plugin;

final class DoughMakerMenu implements Listener {
    private static final int WATER = 0, FLOUR = 1, SALT = 2, RESULT = 3;
    private record Menu(Block block, InventoryView view) {}

    private final FoodWorkshops workshops;
    private final Map<UUID, Menu> menus = new HashMap<>();

    DoughMakerMenu(Plugin plugin, FoodWorkshops workshops) {
        this.workshops = workshops;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || event.useInteractedBlock() == Event.Result.DENY) return;
        var block = event.getClickedBlock();
        if (block == null || !(block.getState(false) instanceof Furnace furnace) || !workshops.doughMaker(furnace)) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (player.isSneaking() && recoverLegacy(furnace, player)) return;
        boolean powered = BatBox.available(block, BatBox.TICKS_PER_CRAFT);
        var title = Component.text(powered ? "Dough Maker | Power On" : "Dough Maker | Power Off");
        if (!FloodgateViewer.bedrock(player)) {
            title = Component.text("\uE820\uE821\uE822").font(Key.key("dunerealms:dough_maker"))
                .color(NamedTextColor.WHITE).append(title.font(Key.key("minecraft:default")).color(NamedTextColor.DARK_GRAY));
        }
        var view = MenuType.SMITHING.builder().location(block.getLocation()).checkReachable(false)
            .title(title).build(player);
        view.open();
        if (player.getOpenInventory() == view) menus.put(player.getUniqueId(), new Menu(block, view));
    }

    private static boolean recoverLegacy(Furnace furnace, Player player) {
        var inv = furnace.getInventory();
        boolean present = false;
        for (int slot = 0; slot < inv.getSize(); slot++) {
            var item = inv.getItem(slot);
            if (empty(item)) continue;
            present = true;
            if (storageRoom(player, item) < item.getAmount()) continue;
            inv.setItem(slot, null);
            player.getInventory().addItem(item.clone());
        }
        if (present) player.sendActionBar(Component.text("Recovered old Dough Maker contents where inventory had room."));
        return present;
    }

    private Menu menu(InventoryView view) {
        var menu = menus.get(view.getPlayer().getUniqueId());
        return menu != null && menu.view() == view ? menu : null;
    }

    @EventHandler
    public void close(InventoryCloseEvent event) {
        if (menu(event.getView()) != null) menus.remove(event.getPlayer().getUniqueId());
        // The native smithing container returns its real input stacks on close.
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(PrepareSmithingEvent event) {
        if (menu(event.getView()) != null) event.setResult(preview(event.getView()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        if (menu(event.getView()) != null && event.getRawSlots().stream().anyMatch(slot -> slot >= 0 && slot <= RESULT))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        var view = event.getView();
        Menu menu = menu(view);
        if (menu == null || !(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        boolean top = slot >= 0 && slot <= RESULT;
        if (!top && !event.isShiftClick() && event.getAction() != InventoryAction.COLLECT_TO_CURSOR) return;
        event.setCancelled(true);
        if (!available(menu.block(), player) || event.getClickedInventory() == null) return;
        if (!top && event.isShiftClick()) {
            var item = event.getCurrentItem();
            for (int input = WATER; input <= SALT; input++) {
                if (!valid(input, item)) continue;
                if (put(view, input, item)) event.setCurrentItem(null);
                break;
            }
        } else if (top && slot == RESULT && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            craft(menu, event, player);
        } else if (top && slot < RESULT && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            var held = event.getCursor();
            var existing = view.getItem(slot);
            if (event.isShiftClick()) {
                if (!empty(existing) && storageRoom(player, existing) >= existing.getAmount()) {
                    view.setItem(slot, null);
                    player.getInventory().addItem(existing.clone());
                }
            } else if (empty(held)) {
                if (!empty(existing)) {
                    view.setItem(slot, null);
                    view.setCursor(existing);
                }
            } else if (valid(slot, held)) {
                view.setItem(slot, held.clone());
                view.setCursor(existing);
            }
        }
        view.setItem(RESULT, preview(view));
    }

    private boolean available(Block block, Player player) {
        return block.getWorld() == player.getWorld()
            && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
            && player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= 64
            && block.getState(false) instanceof Furnace furnace && workshops.doughMaker(furnace);
    }

    private ItemStack preview(InventoryView view) {
        for (int slot = WATER; slot <= SALT; slot++)
            if (!valid(slot, view.getItem(slot))) return null;
        return workshops.doughOutput();
    }

    private boolean valid(int slot, ItemStack item) {
        return switch (slot) {
            case WATER -> workshops.doughWaterBucket(item);
            case FLOUR -> workshops.doughIngredient(item, "flour_sack");
            case SALT -> workshops.doughIngredient(item, "sea_salt");
            default -> false;
        };
    }

    private void craft(Menu menu, InventoryClickEvent event, Player player) {
        var view = menu.view();
        var result = preview(view);
        if (result == null) return;
        var cursor = event.getCursor();
        if (event.isShiftClick()) {
            if (storageRoom(player, result) < result.getAmount()) return;
        } else if (!empty(cursor) && (!cursor.isSimilar(result) || cursor.getAmount() + result.getAmount() > result.getMaxStackSize())) return;
        if (!BatBox.draw(menu.block(), BatBox.TICKS_PER_CRAFT)) {
            player.sendActionBar(Component.text("Dough Maker needs a touching BatBox with Alchemical Coal."));
            return;
        }
        var water = view.getItem(WATER);
        if (water.getAmount() == 1) view.setItem(WATER, new ItemStack(Material.BUCKET));
        else {
            view.setItem(WATER, remainder(water));
            player.getInventory().addItem(new ItemStack(Material.BUCKET)).values()
                .forEach(extra -> player.getWorld().dropItemNaturally(player.getLocation(), extra));
        }
        view.setItem(FLOUR, remainder(view.getItem(FLOUR)));
        view.setItem(SALT, remainder(view.getItem(SALT)));
        if (event.isShiftClick()) player.getInventory().addItem(result);
        else view.setCursor(result.asQuantity(result.getAmount() + (empty(cursor) ? 0 : cursor.getAmount())));
    }

    private static boolean put(InventoryView view, int slot, ItemStack item) {
        var existing = view.getItem(slot);
        if (empty(existing)) view.setItem(slot, item.clone());
        else if (existing.isSimilar(item) && existing.getAmount() + item.getAmount() <= existing.getMaxStackSize())
            view.setItem(slot, existing.asQuantity(existing.getAmount() + item.getAmount()));
        else return false;
        return true;
    }

    private static int storageRoom(Player player, ItemStack item) {
        int room = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (empty(slot)) room += item.getMaxStackSize();
            else if (slot.isSimilar(item)) room += Math.max(0, item.getMaxStackSize() - slot.getAmount());
        }
        return room;
    }

    private static boolean empty(ItemStack item) { return item == null || item.isEmpty(); }
    private static ItemStack remainder(ItemStack item) { return item.getAmount() == 1 ? null : item.asQuantity(item.getAmount() - 1); }
}
