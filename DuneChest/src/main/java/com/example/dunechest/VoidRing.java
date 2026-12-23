package com.example.dunechest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** A portable view of the wearer's private reserved DuneTekkit chest frequency. */
final class VoidRing implements Listener {
    private static final String GEMS = "precious_gems";
    private static final NamespacedKey ID = new NamespacedKey("dunetekkit", "void_ring");
    private static final NamespacedKey MERGE = new NamespacedKey("dunetekkit", "universal_void_ring");
    private static final NamespacedKey WORLD = new NamespacedKey("dunetekkit", "void_ring_world");
    private static final String UNIVERSAL = "*";
    private static final Set<String> WORLDS = Set.of("arrakis", "caladan", "giedi_prime", "kaitain",
        "sigma_draconis_iv", "salusa_secundus");
    private static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "void_ring_owner");
    private static final NamespacedKey ENGINE_ID = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey REGIONAL_ID = new NamespacedKey("dunerealms", "regional_food");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final List<Integer> GEM_SLOTS = List.of(1, 3, 5, 7);

    private final StorageModule storage;

    private VoidRing(StorageModule storage) { this.storage = storage; }

    static void start(Plugin plugin, StorageModule storage) {
        var recipe = new ShapedRecipe(ID, item(null, null));
        recipe.shape(" G ", "GPG", " G ");
        recipe.setIngredient('G', Material.PRISMARINE_CRYSTALS);
        recipe.setIngredient('P', Material.ENDER_PEARL);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Could not register the Voidring recipe");
        var merge = new ShapelessRecipe(MERGE, item(null, UNIVERSAL));
        merge.addIngredient(6, Material.AMETHYST_SHARD);
        if (!Bukkit.addRecipe(merge)) throw new IllegalStateException("Could not register the universal Voidring recipe");
        Bukkit.getPluginManager().registerEvents(new VoidRing(storage), plugin);
    }

    static void stop() { Bukkit.removeRecipe(ID); Bukkit.removeRecipe(MERGE); }

    private static ItemStack item(UUID owner, String world) {
        var ring = new ItemStack(Material.AMETHYST_SHARD);
        ring.editMeta(meta -> {
            boolean universal = UNIVERSAL.equals(world);
            meta.displayName(Component.text(universal ? "Universal Voidring" : "Voidring"));
            meta.lore(List.of(Component.text(universal ? "Links to your local Void Chest in any world."
                : world == null ? "One per player in each world." : "Bound to " + world.replace('_', ' ')),
                Component.text("Right-click to open your private Void Chest.")));
            String model = universal ? "voidring_universal" : world != null && WORLDS.contains(world)
                ? "voidring_" + world : "voidring";
            meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/" + model));
            meta.setMaxStackSize(1);
            var tags = meta.getPersistentDataContainer();
            tags.set(ID, PersistentDataType.BYTE, (byte) 1);
            if (owner == null) tags.set(PREVIEW, PersistentDataType.BYTE, (byte) 1);
            else {
                tags.set(OWNER, PersistentDataType.STRING, owner.toString());
                tags.set(WORLD, PersistentDataType.STRING, world);
            }
        });
        return ring;
    }

    private static boolean recipe(Recipe recipe, NamespacedKey key) {
        return recipe instanceof Keyed keyed && key.equals(keyed.getKey());
    }

    private static String world(ItemStack ring) {
        return ring.getItemMeta().getPersistentDataContainer().get(WORLD, PersistentDataType.STRING);
    }

    private static boolean collection(ItemStack[] matrix, UUID player) {
        var worlds = new HashSet<String>();
        for (var ring : matrix) {
            if (ring == null || ring.isEmpty()) continue;
            if (ring.getAmount() != 1 || !owned(ring, player)) return false;
            String world = world(ring);
            if (world == null || !WORLDS.contains(world) || !worlds.add(world)) return false;
        }
        return worlds.equals(WORLDS);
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
        boolean merge = recipe(event.getRecipe(), MERGE);
        if (!merge && !recipe(event.getRecipe(), ID)) return;
        if (!(event.getView().getPlayer() instanceof Player player)
            || (merge ? !collection(event.getInventory().getMatrix(), player.getUniqueId())
                : storage.hasVoidRing(player) || !ingredients(event.getInventory().getMatrix()))) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        boolean merge = recipe(event.getRecipe(), MERGE);
        if (!merge && !recipe(event.getRecipe(), ID)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getSlotType() != InventoryType.SlotType.RESULT
            || !normalCraft(event.getClick(), event.getAction(), event.getCursor())) return;

        var table = event.getInventory();
        var before = table.getMatrix();
        if (merge ? !collection(before, player.getUniqueId()) : !ingredients(before)) return;
        var inventory = player.getInventory();
        int slot = inventory.firstEmpty();
        if (slot < 0) {
            player.sendMessage(Component.text("Free one inventory slot to craft your Voidring."));
            return;
        }
        var remaining = consumeOne(before);
        var ring = item(player.getUniqueId(), merge ? UNIVERSAL : player.getWorld().getName());
        if (!merge && !storage.claimVoidRing(player)) {
            if (storage.hasVoidRing(player)) table.setResult(null);
            return;
        }
        try {
            table.setMatrix(remaining);
            table.setResult(null);
            var destination = inventory.getItem(slot);
            if (destination != null && !destination.isEmpty()) {
                table.setMatrix(before);
                if (!merge) storage.releaseUnissuedVoidRing(player);
                player.sendMessage(Component.text("The inventory slot is no longer free. Craft your Voidring again."));
                return;
            }
            inventory.setItem(slot, ring);
        } catch (RuntimeException failure) {
            if (!owned(inventory.getItem(slot), player.getUniqueId())) {
                table.setMatrix(before);
                if (!merge) storage.releaseUnissuedVoidRing(player);
            }
            throw failure;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void automate(CrafterCraftEvent event) {
        if (recipe(event.getRecipe(), ID) || recipe(event.getRecipe(), MERGE)) event.setCancelled(true);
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
        String origin = world(event.getItem());
        if (!UNIVERSAL.equals(origin) && !player.getWorld().getName().equals(origin)) {
            player.sendMessage(Component.text("This Voidring only works in its crafting world."));
            return;
        }
        var inventory = storage.voidRingInventory(player);
        if (inventory == null) player.sendMessage(Component.text("Place your Voidring Ender Chest on this world first."));
        else player.openInventory(inventory);
    }
}
