package com.example.dunerealms;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;
import java.util.function.BiFunction;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

/** Uses the owned inventory checkpoint so machine withdrawals and player inventory commit together. */
final class MachineStockTransfers {
    private static final NamespacedKey ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey ORIGIN = new NamespacedKey("dunerealms", "origin_world");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final NamespacedKey LIGHT = new NamespacedKey("dunerealms", "salusa_light_spice");
    private static final Set<String> ORDINARY_BOTTLE_METADATA = Set.of("origin_world", "quality", "equipment_mark", "item_class",
        "metadata_policy", "metadata_lore_header");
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
                take(player, MachineStockTransfers::ordinaryBottle, refinery.water());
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
            take(owner, stack -> authenticRaw(stack, stock.type()), quantity);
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

    int cargo(Player owner, MachineRoutes.Route route) throws Exception {
        int[] stock = {-1};
        core.transactNetworkInventory(owner, connection -> {
            try {
                var current = MachineLedger.lock(connection, route.machine(), owner.getUniqueId());
                if (current != null && current.kind() == MachineLedger.Kind.HARVESTER && current.home().equals(route.home())
                    && MachineYardJournal.active(connection, route.machine())) stock[0] = current.cargo().units();
            } catch (SQLException failure) {
                throw new IllegalStateException("Harvester cargo could not be read", failure);
            }
        });
        return stock[0];
    }

    boolean swallow(Player owner, MachineRoutes.Route route) throws Exception {
        boolean[] lost = {false};
        core.transactNetworkInventory(owner, connection -> {
            try {
                var stock = MachineLedger.lock(connection, route.machine(), owner.getUniqueId());
                if (stock == null || stock.kind() != MachineLedger.Kind.HARVESTER || !stock.home().equals(route.home())) return;
                var yard = MachineYardJournal.lock(connection, stock);
                if (yard == null || yard.phase() != MachineYardJournal.Phase.ACTIVE) return;
                int units = stock.cargo().units();
                if (units > 0) MachineLedger.write(connection, stock, stock.advance(stock.cargo().unload(units)));
                MachineRoutes.remove(connection, route.machine());
                MachineYardJournal.phase(connection, yard, MachineYardJournal.Phase.LOST);
                lost[0] = true;
            } catch (SQLException failure) {
                throw new IllegalStateException("Harvester loss could not be saved", failure);
            }
        });
        return lost[0];
    }
    void deliverToRefinery(Player owner, MachineRoutes.Route route, MachineProtection protection) throws Exception {
        UUID receiverId = route.refinery();
        if (receiverId == null || route.machine().equals(receiverId)) return;
        var world = owner.getWorld();
        if (!MachineProtection.eligible(owner, world) || !world.getUID().equals(route.home().world())) return;
        core.transactNetworkInventory(owner, connection -> {
            try {
                boolean sourceFirst = route.machine().compareTo(receiverId) < 0;
                var first = MachineLedger.lock(connection, sourceFirst ? route.machine() : receiverId, owner.getUniqueId());
                var second = MachineLedger.lock(connection, sourceFirst ? receiverId : route.machine(), owner.getUniqueId());
                var source = sourceFirst ? first : second;
                var receiver = sourceFirst ? second : first;
                if (source == null || !source.home().equals(route.home()) || !MachineRoutes.compatible(source, receiver)
                    || !MachineYardJournal.active(connection, source.id()) || !MachineYardJournal.active(connection, receiverId)) return;
                var spec = MachineRules.harvester(source.type(), world.getName().equals("salusa_secundus"));
                if (source.cargo().units() <= 0 || spec.capacity() - source.cargo().units() >= spec.yield()) return;
                var recipient = receiver.home();
                if (!world.isChunkLoaded(recipient.x() >> 4, recipient.z() >> 4)) return;
                var home = world.getBlockAt(recipient.x(), recipient.y(), recipient.z());
                if (!MachineHome.matches(home, receiver) || !protection.allowed(owner, home, MachineProtection.Edit.BREAK)) return;
                var refinery = receiver.refinery();
                int count = Math.min(source.cargo().units(), MachineRules.RefineryStock.CAPACITY - refinery.raw());
                if (count < 1) return;
                MachineLedger.write(connection, source, source.advance(source.cargo().unload(count)));
                MachineLedger.write(connection, receiver, receiver.advance(new MachineRules.RefineryStock(
                    refinery.raw() + count, refinery.refined(), refinery.water(), refinery.progress())));
            } catch (SQLException failure) {
                throw new IllegalStateException("Machine delivery could not be saved", failure);
            }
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

    private static void take(Player player, Predicate<ItemStack> input, int quantity) {
        var inventory = player.getInventory();
        var storage = inventory.getStorageContents();
        int remaining = quantity;
        for (int slot = 0; slot < storage.length && remaining > 0; slot++) {
            var stack = storage[slot];
            if (stack == null || !input.test(stack)) continue;
            int amount = Math.min(remaining, stack.getAmount());
            storage[slot] = stack.getAmount() == amount ? null : stack.asQuantity(stack.getAmount() - amount);
            remaining -= amount;
        }
        if (remaining > 0) throw new IllegalStateException("You need " + quantity + " matching items in your inventory");
        inventory.setStorageContents(storage);
    }
    static boolean ordinaryBottle(ItemStack stack) {
        if (stack.getType() != Material.GLASS_BOTTLE) return false;
        var meta = stack.getItemMeta();
        if (meta == null) return true;
        if (meta.hasItemModel() || meta.hasCustomModelData()) return false;
        return meta.getPersistentDataContainer().getKeys().stream()
            .allMatch(key -> key.getNamespace().equals("dunerealms") && ORDINARY_BOTTLE_METADATA.contains(key.getKey()));
    }

    static boolean authenticRaw(ItemStack stack, MachineRules.Type type) {
        if (!stack.hasItemMeta()) return false;
        var data = stack.getItemMeta().getPersistentDataContainer();
        if (data.has(PREVIEW) || data.has(new NamespacedKey("executableitems", "ei-id"))) return false;
        String id = data.get(ITEM, PersistentDataType.STRING);
        String origin = data.get(ORIGIN, PersistentDataType.STRING);
        if (type == MachineRules.Type.SARDAUKAR) {
            return stack.getType() == Material.YELLOW_DYE && "light_spice".equals(id) && "salusa_secundus".equals(origin)
                && Byte.valueOf((byte) 1).equals(data.get(LIGHT, PersistentDataType.BYTE));
        }
        return stack.getType() == Material.ORANGE_DYE && "spice".equals(id) && "arrakis".equals(origin) && !data.has(LIGHT);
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
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(ORIGIN,
            PersistentDataType.STRING, actor.getWorld().getName()));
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
