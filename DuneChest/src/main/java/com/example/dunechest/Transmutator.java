package com.example.dunechest;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Hopper;
import org.bukkit.block.data.Directional;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/** The top two barrel rows are inputs, the bottom row is output only. */
final class Transmutator implements Listener {
    private static final NamespacedKey ID = new NamespacedKey("dunetekkit", "transmutator");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "tekkit/transmutator");
    static final int OUTPUT = 18;
    private static final int COST = 20;
    private final DuneChest plugin;
    private final TekkitPower power = new TekkitPower();
    private final MachineFaces faces = new MachineFaces();
    private final ArrayDeque<Block> queue = new ArrayDeque<>();
    private final Set<Block> active = new HashSet<>();
    private final Set<Block> pendingPull = new HashSet<>();
    private InventoryMoveItemEvent checkedTransfer;

    private Transmutator(DuneChest plugin) { this.plugin = plugin; }

    static ItemStack item() {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Transmutator"));
            meta.lore(java.util.List.of(Component.text("Two input rows • local output below"),
                Component.text("Requires a Machine Connector")));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    static Transmutator start(DuneChest plugin) {
        var machine = new Transmutator(plugin);
        var recipe = new ShapedRecipe(ID, item());
        recipe.shape("CEC", "ABA", "CRC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('E', Material.ENDER_PEARL);
        recipe.setIngredient('A', Material.AMETHYST_SHARD);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('R', Material.REDSTONE);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(machine, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) machine.load(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, machine::tick, 20L, 20L);
        return machine;
    }

    void stop() { faces.clear(); active.clear(); queue.clear(); pendingPull.clear(); Bukkit.removeRecipe(ID); }

    private static boolean marked(Barrel barrel) {
        return barrel.getPersistentDataContainer().has(ID, PersistentDataType.BYTE);
    }

    static boolean isMachine(Inventory inv) {
        return inv != null && inv.getType() == InventoryType.BARREL
            && inv.getHolder(false) instanceof Barrel barrel && marked(barrel);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var held = event.getItemInHand();
        if (held.getType() != Material.BARREL || !held.hasItemMeta()
                || !held.getItemMeta().getPersistentDataContainer().has(ID, PersistentDataType.BYTE)) return;
        var block = event.getBlockPlaced();
        if (!event.canBuild() || !(block.getState(false) instanceof Barrel barrel)) {
            event.setCancelled(true);
            return;
        }
        barrel.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
        barrel.customName(Component.text("Transmutator • Output ↓"));
        var facing = (Directional) barrel.getBlockData();
        facing.setFacing(event.getPlayer().getFacing().getOppositeFace());
        barrel.setBlockData(facing);
        if (!barrel.update(false, false)) { event.setCancelled(true); return; }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (loaded(block) && block.getState(false) instanceof Barrel placed && marked(placed)) track(placed);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel barrel) || !marked(barrel)) return;
        var block = event.getBlock();
        active.remove(block);
        queue.remove(block);
        faces.remove(block);
        for (var entity : event.getItems()) {
            var stack = entity.getItemStack();
            if (stack.getType() != Material.BARREL || stack.getAmount() != 1
                    || stack.hasItemMeta() && !stack.getItemMeta().getPersistentDataContainer().isEmpty()) continue;
            entity.setItemStack(item());
            break;
        }
    }

    private static boolean loaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4);
    }

    private void track(Barrel barrel) {
        var block = barrel.getBlock();
        if (active.add(block)) queue.addLast(block);
        faces.show(block, ((Directional) barrel.getBlockData()).getFacing(), MODEL);
    }

    private void load(Chunk chunk) {
        for (var state : chunk.getTileEntities(b -> b.getType() == Material.BARREL, false))
            if (state instanceof Barrel barrel && marked(barrel)) track(barrel);
    }

    @EventHandler public void load(ChunkLoadEvent event) { load(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.remove(chunk);
        queue.removeIf(b -> b.getWorld().equals(chunk.getWorld()) && b.getX() >> 4 == chunk.getX()
            && b.getZ() >> 4 == chunk.getZ() && active.remove(b));
    }

    private void tick() {
        for (int count = Math.min(64, queue.size()); count > 0; count--) {
            var block = queue.removeFirst();
            if (!loaded(block) || !(block.getState(false) instanceof Barrel barrel) || !marked(barrel)) {
                active.remove(block);
                faces.remove(block);
                continue;
            }
            queue.addLast(block);
            var inventory = barrel.getInventory();
            var next = plan(inventory.getStorageContents(), sample -> GuildOrigin.stamp(sample, block.getWorld().getName()),
                ticks -> power.draw(block, ticks));
            if (next != null) inventory.setStorageContents(next);
        }
    }

    private static boolean empty(ItemStack stack) { return stack == null || stack.isEmpty(); }

    static int room(ItemStack[] slots, int start, int end, ItemStack item) {
        int free = 0;
        for (int i = start; i < end; i++) {
            if (empty(slots[i])) free += item.getMaxStackSize();
            else if (item.isSimilar(slots[i])) free += Math.max(0, item.getMaxStackSize() - slots[i].getAmount());
        }
        return free;
    }

    private static void add(ItemStack[] slots, int start, int end, ItemStack item, int amount) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = start; i < end && amount > 0; i++) {
                if (pass == 0 ? empty(slots[i]) || !item.isSimilar(slots[i]) : !empty(slots[i])) continue;
                int present = empty(slots[i]) ? 0 : slots[i].getAmount();
                int n = Math.min(amount, item.getMaxStackSize() - present);
                if (n <= 0) continue;
                slots[i] = item.asQuantity(present + n);
                amount -= n;
            }
        }
        if (amount > 0) throw new IllegalStateException("Transmutator capacity changed");
    }

    // Jarvis accepts at most 200 ticks per draw. Only consume units whose draw succeeded.
    static ItemStack[] plan(ItemStack[] slots, Function<ItemStack,ItemStack> stamp, IntPredicate power) {
        for (int i = 0; i < OUTPUT; i++) {
            var input = slots[i];
            if (empty(input)) continue;
            var result = stamp.apply(input);
            if (empty(result) || result.getAmount() != input.getAmount()) continue;
            int requested = Math.min(Math.min(input.getAmount(), 64), room(slots, OUTPUT, slots.length, result));
            if (requested <= 0) continue;
            int done = 0;
            if (result.isSimilar(input)) done = requested;
            else while (done < requested) {
                int n = Math.min(200 / COST, requested - done);
                while (n > 0 && !power.test(n * COST)) n /= 2;
                if (n == 0) break;
                done += n;
            }
            if (done == 0) continue;
            var next = slots.clone();
            add(next, OUTPUT, slots.length, result, done);
            next[i] = input.getAmount() == done ? null : input.asQuantity(input.getAmount() - done);
            return next;
        }
        return null;
    }

    static int insert(Inventory dst, ItemStack part) {
        var slots = dst.getStorageContents();
        int n = Math.min(part.getAmount(), room(slots, 0, OUTPUT, part));
        if (n > 0) {
            add(slots, 0, OUTPUT, part, n);
            dst.setStorageContents(slots);
        }
        return part.getAmount() - n;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!isMachine(top)) return;
        int slot = event.getRawSlot();
        if (slot >= top.getSize() && event.isShiftClick()) {
            event.setCancelled(true);
            var held = event.getCurrentItem();
            if (empty(held)) return;
            int left = insert(top, held);
            event.setCurrentItem(left == 0 ? null : held.asQuantity(left));
        } else if (slot >= OUTPUT && slot < top.getSize()) {
            switch (event.getAction()) {
                case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME, MOVE_TO_OTHER_INVENTORY,
                     DROP_ALL_SLOT, DROP_ONE_SLOT -> { }
                default -> event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        var top = event.getView().getTopInventory();
        if (isMachine(top) && event.getRawSlots().stream().anyMatch(i -> i >= OUTPUT && i < top.getSize()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void transfer(InventoryMoveItemEvent event) {
        if (event == checkedTransfer || plugin.storage().isCheckedTransfer(event)) return;
        if (isMachine(event.getSource())) { event.setCancelled(true); return; }
        var dst = event.getDestination();
        if (!isMachine(dst)) return;
        // A native hopper inserts into the first accepting slot, in slot order.
        var part = event.getItem();
        if (room(dst.getStorageContents(), 0, OUTPUT, part) < part.getAmount()) event.setCancelled(true);
    }

    // Vanilla barrels expose their input slots first. Supply only the output row to a pulling hopper.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void search(HopperInventorySearchEvent event) {
        if (!isMachine(event.getInventory())) return;
        var block = event.getBlock();
        if (block.getType() != Material.HOPPER || !block.getRelative(BlockFace.UP).equals(event.getSearchBlock())) return;
        event.setInventory(null);
        if (!pendingPull.add(block)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            pendingPull.remove(block);
            if (!loaded(block) || !(block.getState(false) instanceof Hopper hopper) || hopper.getTransferCooldown() > 0
                    || !((org.bukkit.block.data.type.Hopper) block.getBlockData()).isEnabled()
                    || !(block.getRelative(BlockFace.UP).getState(false) instanceof Barrel barrel) || !marked(barrel)) return;
            var src = barrel.getInventory();
            var dst = hopper.getInventory();
            for (int i = OUTPUT; i < src.getSize(); i++) {
                var current = src.getItem(i);
                var out = current == null ? null : current.clone();
                if (empty(out) || room(dst.getStorageContents(), 0, dst.getSize(), out) <= 0) continue;
                var one = out.asOne();
                var move = new InventoryMoveItemEvent(src, one.clone(), dst, false);
                checkedTransfer = move;
                try { Bukkit.getPluginManager().callEvent(move); }
                finally { checkedTransfer = null; }
                if (move.isCancelled() || !one.equals(move.getItem()) || !out.equals(src.getItem(i))) return;
                if (!dst.addItem(one).isEmpty()) return;
                src.setItem(i, out.getAmount() == 1 ? null : out.asQuantity(out.getAmount() - 1));
                hopper.setTransferCooldown(8);
                return;
            }
        });
    }
}
