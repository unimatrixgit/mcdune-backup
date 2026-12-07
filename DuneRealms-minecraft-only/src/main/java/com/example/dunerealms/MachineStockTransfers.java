package com.example.dunerealms;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

/** Uses the owned inventory checkpoint so machine withdrawals and player inventory commit together. */
final class MachineStockTransfers {
    private final DuneCore core;

    MachineStockTransfers(DuneCore core) {
        this.core = core;
    }

    void withdrawAll(Player player, UUID machine, MachineLedger.Position home) throws Exception {
        change(player, machine, home, (stock, outputs) -> {
            if (stock.kind() == MachineLedger.Kind.HARVESTER) {
                int units = stock.cargo().units();
                if (units == 0) return stock;
                append(outputs, raw(player, stock.type()), units);
                return stock.advance(stock.cargo().unload(units));
            }
            var refinery = stock.refinery();
            if (refinery.raw() == 0 && refinery.refined() == 0 && refinery.water() == 0) return stock;
            if (refinery.raw() > 0) append(outputs, raw(player, stock.type()), refinery.raw());
            if (refinery.refined() > 0) append(outputs, refined(player), refinery.refined());
            if (refinery.water() > 0) {
                take(player, new ItemStack(Material.GLASS_BOTTLE), refinery.water());
                var water = new ItemStack(Material.POTION);
                var meta = (PotionMeta) water.getItemMeta();
                meta.setBasePotionType(PotionType.WATER);
                water.setItemMeta(meta);
                append(outputs, water, refinery.water());
            }
            return stock.advance(new MachineRules.RefineryStock(0, 0, 0, 0));
        });
    }

    void loadRefinery(Player owner, UUID machine, MachineLedger.Position home, int quantity) throws Exception {
        change(owner, machine, home, (stock, ignored) -> {
            if (stock.kind() != MachineLedger.Kind.REFINERY) throw new IllegalStateException("Select a refinery");
            var before = stock.refinery();
            if (quantity < 1 || quantity > MachineRules.RefineryStock.CAPACITY - before.raw())
                throw new IllegalArgumentException("Invalid refinery load");
            take(owner, raw(owner, stock.type()), quantity);
            return stock.advance(new MachineRules.RefineryStock(before.raw() + quantity, before.refined(), before.water(), before.progress()));
        });
    }

    void advanceRefinery(Player owner, UUID machine, MachineLedger.Position home, int elapsedTicks) throws Exception {
        if (elapsedTicks < 1 || elapsedTicks > 20) throw new IllegalArgumentException("Invalid refinery tick");
        change(owner, machine, home, (stock, ignored) -> {
            if (stock.kind() != MachineLedger.Kind.REFINERY) return stock;
            var next = stock.refinery().advance(MachineRules.refinery(stock.type()), elapsedTicks);
            return next.equals(stock.refinery()) ? stock : stock.advance(next);
        });
    }

    private void change(Player player, UUID machine, MachineLedger.Position home,
                        BiFunction<MachineLedger.Stock, List<ItemStack>, MachineLedger.Stock> operation) throws Exception {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Machine access requires the server thread");
        core.transactNetworkInventory(player, connection -> {
            try {
                var before = MachineLedger.lock(connection, machine, player.getUniqueId());
                if (before == null || !before.home().equals(home) || !MachineYardJournal.active(connection, machine))
                    throw new IllegalStateException("Machine is unavailable");
                var world = player.getWorld();
                if (!world.getUID().equals(home.world()) || !MachineProtection.eligible(player, world)
                    || !MachineRules.allowedIn(before.type(), world.getName(), "arrakis", "salusa_secundus")
                    || !world.isChunkLoaded(home.x() >> 4, home.z() >> 4))
                    throw new IllegalStateException("Machine is unavailable in this world");
                var block = world.getBlockAt(home.x(), home.y(), home.z());
                if (!MachineHome.matches(block, before)) throw new IllegalStateException("Machine home identity is unavailable");
                if (player.getLocation().distanceSquared(block.getLocation()) > 36)
                    throw new IllegalStateException("Stand next to your machine");
                var outputs = new ArrayList<ItemStack>();
                var after = operation.apply(before, outputs);
                if (after == before) return;
                // SharedDatabase restores the original inventory if any stack does not fit.
                if (!outputs.isEmpty() && !player.getInventory().addItem(outputs.toArray(ItemStack[]::new)).isEmpty())
                    throw new IllegalStateException("Make room in your inventory for all the machine stock");
                MachineLedger.write(connection, before, after);
            } catch (SQLException failure) {
                throw new IllegalStateException("Machine stock is temporarily unavailable", failure);
            }
        });
    }

    private static void take(Player player, ItemStack prototype, int quantity) {
        var inventory = player.getInventory();
        var storage = inventory.getStorageContents();
        int remaining = quantity;
        for (int slot = 0; slot < storage.length && remaining > 0; slot++) {
            var stack = storage[slot];
            if (stack == null || !stack.isSimilar(prototype)) continue;
            int amount = Math.min(remaining, stack.getAmount());
            storage[slot] = stack.getAmount() == amount ? null : stack.asQuantity(stack.getAmount() - amount);
            remaining -= amount;
        }
        if (remaining > 0) throw new IllegalStateException("You need " + quantity + " matching items in your inventory");
        inventory.setStorageContents(storage);
    }
    private ItemStack raw(Player actor, MachineRules.Type type) {
        try {
        if (type != MachineRules.Type.SARDAUKAR) return core.createMinedSpice(actor, 1, actor.getLocation());
        var controller = Class.forName("com.example.dunerealms.SalusaV2SalusaWorms", false, core.getClass().getClassLoader());
        return (ItemStack) controller.getDeclaredMethod("lightSpice", int.class).invoke(null, 1);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Light Spice definition is unavailable", failure);
        }
    }

    private static ItemStack refined(Player actor) {
        try {
        var plugins = Bukkit.getPluginManager();
        var score = plugins.getPlugin("SCore");
        if (score == null || !score.isEnabled() || !plugins.isPluginEnabled("ExecutableItems"))
            throw new IllegalStateException("ExecutableItems is unavailable");
        var loader = score.getClass().getClassLoader();
        var api = loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI");
        var manager = api.getMethod("getExecutableItemsManager").invoke(null);
        var managerType = loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");
        var definition = (Optional<?>) managerType.getMethod("getExecutableItem", String.class).invoke(manager, "refined_spice");
        var itemType = loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface");
        var stack = (ItemStack) itemType.getMethod("buildItem", int.class, Optional.class, Optional.class)
            .invoke(definition.orElseThrow(), 1, Optional.empty(), Optional.of(actor));
        if (stack.getType() != Material.ORANGE_DYE) throw new IllegalStateException("Refined Spice definition changed");
        return stack;
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("Refined Spice definition is unavailable", failure);
        }
    }

    static void append(List<ItemStack> target, ItemStack prototype, int quantity) {
        if (quantity < 1 || prototype == null || prototype.isEmpty())
            throw new IllegalArgumentException("Invalid machine output");
        int capacity = prototype.getMaxStackSize();
        if (capacity < 1) throw new IllegalStateException("Machine output has an invalid maximum stack size");
        while (quantity > 0) {
            int amount = Math.min(quantity, capacity);
            target.add(prototype.asQuantity(amount));
            quantity -= amount;
        }
    }
}
