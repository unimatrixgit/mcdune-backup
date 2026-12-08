package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

final class PoweredWorkshopMenu implements Listener {
    private static final int INPUT = 2;
    private static final int POWER = 4;
    private static final int RESULT = 6;
    private static final int RECOVER_FUEL = 8;

    private record Viewer(Player player, Menu menu) {}

    private static final class Menu implements InventoryHolder {
        private final Block block;
        private final Inventory inventory;

        Menu(Block block, Component title) {
            this.block = block;
            this.inventory = Bukkit.createInventory(this, 9, title);
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final FoodWorkshops workshops;
    private final Map<UUID, Viewer> viewers = new HashMap<>();

    PoweredWorkshopMenu(Plugin plugin, FoodWorkshops workshops) {
        this.workshops = workshops;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 5, 5);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || event.useInteractedBlock() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        if (block == null || !(block.getState(false) instanceof Furnace furnace) || !supported(furnace)) return;
        event.setCancelled(true);
        var title = furnace.customName();
        var menu = new Menu(block, title != null ? title : Component.text("Blast Furnace"));
        render(menu, furnace);
        Player player = event.getPlayer();
        if (player.openInventory(menu.inventory) != null)
            viewers.put(player.getUniqueId(), new Viewer(player, menu));
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu)
            viewers.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        for (var viewer : new ArrayList<>(viewers.values()))
            if (viewer.menu().block.equals(event.getBlock())) viewer.player().closeInventory();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
        if (event.getRawSlots().stream().anyMatch(slot -> slot < event.getView().getTopInventory().getSize()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)
            || !(event.getWhoClicked() instanceof Player player)) return;
        boolean top = event.getRawSlot() >= 0 && event.getRawSlot() < menu.inventory.getSize();
        if (!top && !event.isShiftClick() && event.getAction() != InventoryAction.COLLECT_TO_CURSOR) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null) return;
        Furnace furnace = current(player, menu);
        if (furnace == null) return;
        if (top) handleTop(event, furnace, player);
        else if (event.isShiftClick()) shiftIn(event, furnace, player);
        render(menu, furnace);
    }

    private void handleTop(InventoryClickEvent event, Furnace furnace, Player player) {
        int slot = event.getRawSlot();
        if (slot == RECOVER_FUEL && event.getClick().isLeftClick()) {
            var inventory = furnace.getInventory();
            var legacy = inventory.getFuel();
            if (!empty(legacy)) {
                var leftovers = player.getInventory().addItem(legacy.clone());
                inventory.setFuel(leftovers.get(0));
            }
            return;
        }
        if (event.isShiftClick()) {
            if (slot == INPUT || slot == RESULT) shiftOut(furnace, player, slot);
            return;
        }
        if (!event.getClick().isLeftClick() && !event.getClick().isRightClick()) return;
        ItemStack cursor = event.getCursor();
        if (slot != INPUT && slot != RESULT) return;
        ItemStack existing = get(furnace, slot);
        boolean right = event.getClick().isRightClick();
        if (empty(cursor) || slot == RESULT) {
            if (empty(existing) || !empty(cursor) && !cursor.isSimilar(existing)) return;
            int room = empty(cursor) ? existing.getMaxStackSize() : cursor.getMaxStackSize() - cursor.getAmount();
            int amount = Math.min(room, right ? (existing.getAmount() + 1) / 2 : existing.getAmount());
            if (amount <= 0) return;
            event.getView().setCursor(existing.asQuantity(amount + (empty(cursor) ? 0 : cursor.getAmount())));
            set(furnace, slot, remaining(existing, amount));
            if (slot == RESULT) award(furnace, player, existing, amount);
        } else if (valid(furnace, slot, cursor)) {
            if (!empty(existing) && !existing.isSimilar(cursor)) {
                if (right) return;
                set(furnace, slot, cursor.clone());
                event.getView().setCursor(existing);
                return;
            }
            int amount = insert(furnace, slot, cursor, right ? 1 : cursor.getAmount());
            if (amount > 0) event.getView().setCursor(remaining(cursor, amount));
        }
    }

    private void shiftIn(InventoryClickEvent event, Furnace furnace, Player player) {
        ItemStack source = event.getCurrentItem();
        if (empty(source)) return;
        if (!valid(furnace, INPUT, source)) return;
        int amount = insert(furnace, INPUT, source, source.getAmount());
        if (amount > 0) event.setCurrentItem(remaining(source, amount));
    }

    private void shiftOut(Furnace furnace, Player player, int slot) {
        ItemStack source = get(furnace, slot);
        if (empty(source)) return;
        var leftovers = player.getInventory().addItem(source.clone());
        int amount = source.getAmount() - leftovers.values().stream().mapToInt(ItemStack::getAmount).sum();
        if (amount == 0) return;
        set(furnace, slot, remaining(source, amount));
        if (slot == RESULT) award(furnace, player, source, amount);
    }

    private boolean valid(Furnace furnace, int slot, ItemStack item) {
        return slot == INPUT && workshops.poweredInput(furnace, item);
    }

    private static int insert(Furnace furnace, int slot, ItemStack source, int requested) {
        ItemStack current = get(furnace, slot);
        if (!empty(current) && !current.isSimilar(source)) return 0;
        int already = empty(current) ? 0 : current.getAmount();
        int move = Math.min(requested, source.getMaxStackSize() - already);
        if (move > 0) set(furnace, slot, source.asQuantity(already + move));
        return move;
    }

    private static ItemStack get(Furnace furnace, int slot) {
        var inv = furnace.getInventory();
        return switch (slot) {
            case INPUT -> inv.getSmelting();
            case RESULT -> inv.getResult();
            default -> throw new IllegalArgumentException("Invalid Dough Maker slot");
        };
    }

    private static void set(Furnace furnace, int slot, ItemStack stack) {
        var inv = furnace.getInventory();
        switch (slot) {
            case INPUT -> inv.setSmelting(stack);
            case RESULT -> inv.setResult(stack);
            default -> throw new IllegalArgumentException("Invalid Dough Maker slot");
        }
    }

    private static boolean empty(ItemStack item) { return item == null || item.isEmpty(); }

    private static ItemStack remaining(ItemStack item, int amount) {
        return item.getAmount() == amount ? null : item.asQuantity(item.getAmount() - amount);
    }

    private static void award(Furnace furnace, Player player, ItemStack result, int amount) {
        var recipes = new HashMap<>(furnace.getRecipesUsed());
        furnace.setRecipesUsed(Map.of());
        int xp = 0;
        for (var entry : recipes.entrySet()) {
            player.discoverRecipe(entry.getKey().getKey());
            double reward = entry.getKey().getExperience() * entry.getValue();
            int whole = (int) reward;
            xp += whole + (ThreadLocalRandom.current().nextDouble() < reward - whole ? 1 : 0);
        }
        var event = new FurnaceExtractEvent(player, furnace.getBlock(), result.getType(), amount, xp);
        Bukkit.getPluginManager().callEvent(event);
        if (event.getExpToDrop() > 0)
            player.getWorld().spawn(player.getLocation(), ExperienceOrb.class, orb -> orb.setExperience(event.getExpToDrop()));
    }

    private Furnace current(Player player, Menu menu) {
        Block block = menu.block;
        if (player.getWorld() != block.getWorld() || player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) > 64
            || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) return null;
        return block.getState(false) instanceof Furnace furnace && supported(furnace) ? furnace : null;
    }

    private void refresh() {
        for (var viewer : new ArrayList<>(viewers.values())) {
            Furnace furnace = current(viewer.player(), viewer.menu());
            if (furnace == null) viewer.player().closeInventory();
            else render(viewer.menu(), furnace);
        }
    }

    private boolean supported(Furnace furnace) {
        return furnace instanceof org.bukkit.block.BlastFurnace || workshops.poweredWorkshop(furnace);
    }

    private void render(Menu menu, Furnace furnace) {
        boolean enabled = furnace.getBurnTime() > 0 || BatBox.available(furnace.getBlock(), 1);
        show(menu.inventory, INPUT, get(furnace, INPUT), Material.PAPER, "Ingredient");
        show(menu.inventory, POWER, null, enabled ? Material.LIME_DYE : Material.RED_DYE,
            enabled ? "Power On" : "Power Off");
        show(menu.inventory, RESULT, get(furnace, RESULT), Material.HOPPER, "Output");
        if (empty(furnace.getInventory().getFuel())) menu.inventory.setItem(RECOVER_FUEL, null);
        else show(menu.inventory, RECOVER_FUEL, null, Material.CHEST, "Retrieve old fuel");
    }

    private static void show(Inventory menu, int slot, ItemStack item, Material icon, String label) {
        if (!empty(item)) {
            menu.setItem(slot, item.clone());
            return;
        }
        var placeholder = new ItemStack(icon);
        placeholder.editMeta(meta -> meta.displayName(Component.text(label)));
        menu.setItem(slot, placeholder);
    }
}
