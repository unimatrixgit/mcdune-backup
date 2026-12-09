package com.example.dunechest;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** A portable view of the wearer's private reserved DuneTekkit chest frequency. */
final class VoidRing implements Listener {
    private static final String GEMS = "precious_gems";
    private static final NamespacedKey ID = new NamespacedKey("dunetekkit", "void_ring");
    private static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "void_ring_owner");
    private static final NamespacedKey ENGINE_ID = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey REGIONAL_ID = new NamespacedKey("dunerealms", "regional_food");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final List<Integer> GEM_SLOTS = List.of(1, 3, 5, 7);

    private final StorageModule storage;

    private VoidRing(StorageModule storage) { this.storage = storage; }

    static void start(Plugin plugin, StorageModule storage) {
        var recipe = new ShapedRecipe(ID, item(null));
        recipe.shape(" G ", "GPG", " G ");
        recipe.setIngredient('G', Material.PRISMARINE_CRYSTALS);
        recipe.setIngredient('P', Material.ENDER_PEARL);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Could not register the Voidring recipe");
        Bukkit.getPluginManager().registerEvents(new VoidRing(storage), plugin);
    }

    static void stop() { Bukkit.removeRecipe(ID); }

    private static ItemStack item(UUID owner) {
        var ring = new ItemStack(Material.AMETHYST_SHARD);
        ring.editMeta(meta -> {
            meta.displayName(Component.text("Voidring"));
            meta.lore(List.of(Component.text("One per player. Bound to its crafter."),
                Component.text("Right-click to open your private Void Chest.")));
            meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/voidring"));
            meta.setMaxStackSize(1);
            var tags = meta.getPersistentDataContainer();
            tags.set(ID, PersistentDataType.BYTE, (byte) 1);
            if (owner == null) tags.set(PREVIEW, PersistentDataType.BYTE, (byte) 1);
            else tags.set(OWNER, PersistentDataType.STRING, owner.toString());
        });
        return ring;
    }

    private static boolean ours(Recipe recipe) {
        return recipe instanceof Keyed keyed && ID.equals(keyed.getKey());
    }

    private static boolean marked(ItemStack stack) {
        if (stack == null || stack.getType() != Material.AMETHYST_SHARD || !stack.hasItemMeta()) return false;
        var tags = stack.getItemMeta().getPersistentDataContainer();
        return !tags.has(PREVIEW) && tags.has(ID, PersistentDataType.BYTE);
    }

    private static boolean genuineGem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getType() != Material.PRISMARINE_CRYSTALS || !stack.hasItemMeta())
            return false;
        var tags = stack.getItemMeta().getPersistentDataContainer();
        return !tags.has(PREVIEW) && GEMS.equals(tags.get(ENGINE_ID, PersistentDataType.STRING))
            && GEMS.equals(tags.get(REGIONAL_ID, PersistentDataType.STRING));
    }

    static boolean ingredients(ItemStack[] matrix) {
        if (matrix.length != 9 || matrix[4] == null || matrix[4].isEmpty() || matrix[4].getType() != Material.ENDER_PEARL)
            return false;
        for (int slot = 0; slot < matrix.length; slot++) {
            if (GEM_SLOTS.contains(slot)) {
                if (!genuineGem(matrix[slot])) return false;
            } else if (slot != 4 && matrix[slot] != null && !matrix[slot].isEmpty()) return false;
        }
        return true;
    }

    static boolean normalCraft(ClickType click, InventoryAction action, ItemStack cursor) {
        if ((click != ClickType.LEFT && click != ClickType.RIGHT) || (cursor != null && !cursor.isEmpty())) return false;
        return action == InventoryAction.PICKUP_ALL || action == InventoryAction.PICKUP_HALF || action == InventoryAction.PICKUP_ONE;
    }

    static ItemStack[] consumeOne(ItemStack[] matrix) {
        var remaining = matrix.clone();
        for (int slot = 0; slot < remaining.length; slot++) {
            var stack = remaining[slot];
            if (stack == null || stack.isEmpty()) continue;
            remaining[slot] = stack.getAmount() == 1 ? null : stack.asQuantity(stack.getAmount() - 1);
        }
        return remaining;
    }

    private static boolean owned(ItemStack ring, UUID player) {
        return marked(ring) && player.toString().equals(ring.getItemMeta().getPersistentDataContainer()
            .get(OWNER, PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent event) {
        if (!ours(event.getRecipe())) return;
        if (!(event.getView().getPlayer() instanceof Player player) || storage.hasVoidRing(player)
            || !ingredients(event.getInventory().getMatrix())) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (!ours(event.getRecipe())) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getSlotType() != InventoryType.SlotType.RESULT
            || !normalCraft(event.getClick(), event.getAction(), event.getCursor())) return;

        var table = event.getInventory();
        var before = table.getMatrix();
        if (!ingredients(before)) return;
        var inventory = player.getInventory();
        int slot = inventory.firstEmpty();
        if (slot < 0) {
            player.sendMessage(Component.text("Free one inventory slot to craft your Voidring."));
            return;
        }
        var remaining = consumeOne(before);
        var ring = item(player.getUniqueId());
        if (!storage.claimVoidRing(player)) {
            if (storage.hasVoidRing(player)) table.setResult(null);
            return;
        }
        try {
            table.setMatrix(remaining);
            table.setResult(null);
            var destination = inventory.getItem(slot);
            if (destination != null && !destination.isEmpty()) {
                table.setMatrix(before);
                storage.releaseUnissuedVoidRing(player);
                player.sendMessage(Component.text("The inventory slot is no longer free. Craft your Voidring again."));
                return;
            }
            inventory.setItem(slot, ring);
        } catch (RuntimeException failure) {
            if (!owned(inventory.getItem(slot), player.getUniqueId())) {
                table.setMatrix(before);
                storage.releaseUnissuedVoidRing(player);
            }
            throw failure;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void automate(CrafterCraftEvent event) {
        if (ours(event.getRecipe())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void open(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !marked(event.getItem())) return;
        var action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (action == Action.RIGHT_CLICK_BLOCK && (event.useInteractedBlock() == Event.Result.DENY
            || event.useItemInHand() == Event.Result.DENY)) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        var player = event.getPlayer();
        if (!owned(event.getItem(), player.getUniqueId())) {
            player.sendMessage(Component.text("Only this Voidring’s crafter can use it."));
            return;
        }
        var inventory = storage.voidRingInventory(player);
        if (inventory == null) player.sendMessage(Component.text("Place your Voidring Ender Chest on this world first."));
        else player.openInventory(inventory);
    }
}
