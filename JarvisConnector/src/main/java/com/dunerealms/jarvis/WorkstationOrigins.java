package com.dunerealms.jarvis;

import io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareInventoryResultEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class WorkstationOrigins implements Listener {
    private static final Set<InventoryType> PREPARED = Set.of(InventoryType.ANVIL, InventoryType.CARTOGRAPHY,
            InventoryType.GRINDSTONE, InventoryType.LOOM, InventoryType.SMITHING, InventoryType.STONECUTTER);
    private final Plugin plugin;
    private final BiFunction<ItemStack, World, ItemStack> stamp;
    private boolean moveFailureLogged;

    WorkstationOrigins(Plugin plugin, BiFunction<ItemStack, World, ItemStack> stamp) {
        this.plugin = plugin;
        this.stamp = stamp;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(new ComposterOrigins(), plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepared(PrepareInventoryResultEvent event) {
        if (!PREPARED.contains(event.getInventory().getType())) return;
        var world = world(event.getInventory(), event.getView());
        var output = event.getInventory().getType() == InventoryType.STONECUTTER
                ? stamp.apply(event.getResult(), world)
                : withOrigin(event.getResult(), world);
        if (output != null) event.setResult(output);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void selected(PlayerStonecutterRecipeSelectEvent event) {
        refresh(event.getPlayer(), event.getStonecutterInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void stonecut(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory() instanceof StonecutterInventory inventory)
                || event.getClickedInventory() != inventory || event.getSlotType() != InventoryType.SlotType.RESULT) return;
        var origin = world(inventory, event.getView());
        var result = stamp.apply(event.getCurrentItem(), origin);
        if (result == null) return;
        if (event.isShiftClick() && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            var nativeBatch = NativeBatch.find(event.getView(), player);
            event.setCancelled(true);
            if (nativeBatch == null || inventory.getInputItem() == null) {
                player.sendMessage("Bulk stonecutting is unavailable here. Take the result one at a time.");
                return;
            }
            var originalInput = inventory.getInputItem().clone();
            var originalOutput = event.getCurrentItem().clone();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (event.isCancelled() && player.isOnline() && player.getOpenInventory().getTopInventory() == inventory
                        && Objects.equals(originalInput, inventory.getInputItem())
                        && (Objects.equals(originalOutput, inventory.getResult())
                            || Objects.equals(result, inventory.getResult()))) {
                    completeBatch(player, inventory, origin, nativeBatch);
                }
            });
            return;
        }
        // Paper decides the InventoryAction before this callback. A tagged cursor and
        // a freshly rebuilt vanilla result can be reported as NOTHING until the result is tagged.
        if (!result.equals(event.getCurrentItem())) event.setCurrentItem(result);
        refresh(player, inventory);
    }

    void completeBatch(Player player, StonecutterInventory inventory, World origin, NativeBatch batch) {
        try {
            int remaining = count(inventory.getInputItem());
            while (remaining > 0 && player.getOpenInventory().getTopInventory() == inventory && batch.valid()) {
                var next = stamp.apply(inventory.getResult(), origin);
                if (next == null) break;
                inventory.setResult(next);
                // Each call is the vanilla move, including capacity, input consumption,
                // advancement, recipe awards and crafting sound. Never insert an item ourselves.
                batch.moveOne();
                int after = count(inventory.getInputItem());
                if (after >= remaining) break;
                remaining = after;
            }
            player.updateInventory();
        } catch (ReflectiveOperationException failure) {
            if (!moveFailureLogged) {
                moveFailureLogged = true;
                plugin.getLogger().warning("A native stonecutting batch could not finish: " + failure.getClass().getSimpleName());
            }
            player.updateInventory();
            player.sendMessage("The stonecutter stopped processing. Check your inventory before retrying.");
        }
    }

    private void refresh(Player player, StonecutterInventory inventory) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != inventory) return;
            var result = stamp.apply(inventory.getResult(), world(inventory, player.getOpenInventory()));
            if (result != null && !result.equals(inventory.getResult())) inventory.setResult(result);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void brewed(BrewEvent event) {
        for (int i = 0; i < event.getResults().size(); i++) {
            var output = event.getResults().get(i);
            var input = i < 3 ? event.getContents().getItem(i) : null;
            if (output == null || output.isEmpty() || output.isSimilar(input)) continue;
            var marked = output.clone();
            if (input != null && input.hasItemMeta()) {
                var original = input.getItemMeta().getPersistentDataContainer().get(ItemOrigin.WORLD, PersistentDataType.STRING);
                ItemOrigin.created(marked, original);
            }
            ItemOrigin.created(marked, event.getBlock().getWorld().getName());
            if (!marked.equals(output)) event.getResults().set(i, marked);
        }
    }

    static void originAt(ItemStack item, BlockEvent event) {
        ItemOrigin.created(item, event.getBlock().getWorld().getName());
    }

    static void originAt(ItemStack item, InventoryEvent event) {
        var world = world(event.getInventory(), event.getView());
        if (world != null) ItemOrigin.created(item, world.getName());
    }

    private static ItemStack withOrigin(ItemStack output, World world) {
        if (output == null || output.isEmpty() || world == null) return null;
        var marked = output.clone();
        ItemOrigin.created(marked, world.getName());
        return marked.equals(output) ? null : marked;
    }

    private static World world(Inventory inventory, InventoryView view) {
        var location = inventory.getLocation();
        return location == null ? view.getPlayer().getWorld() : location.getWorld();
    }

    private static int count(ItemStack input) {
        return input == null || input.isEmpty() ? 0 : input.getAmount();
    }

    record NativeBatch(Object menu, Object player, Method stillValid, Method quickMove,
                       Method selection, int recipeIndex) {
        static NativeBatch find(InventoryView view, Player player) {
            try {
                Object menu = view.getClass().getMethod("getHandle").invoke(view);
                Class<?> type = menu.getClass();
                if (!type.getName().equals("net.minecraft.world.inventory.StonecutterMenu")) return null;
                Class<?> nativePlayer = Class.forName("net.minecraft.world.entity.player.Player", false, type.getClassLoader());
                Object handle = player.getClass().getMethod("getHandle").invoke(player);
                var selected = type.getMethod("getSelectedRecipeIndex");
                return new NativeBatch(menu, handle, type.getMethod("stillValid", nativePlayer),
                        type.getMethod("quickMoveStack", nativePlayer, int.class), selected, (Integer) selected.invoke(menu));
            } catch (ReflectiveOperationException unsupported) {
                return null;
            }
        }

        boolean valid() throws ReflectiveOperationException {
            return recipeIndex == (Integer) selection.invoke(menu) && Boolean.TRUE.equals(stillValid.invoke(menu, player));
        }
        void moveOne() throws ReflectiveOperationException { quickMove.invoke(menu, player, 1); }
    }
}
