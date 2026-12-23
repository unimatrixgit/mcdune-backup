package com.example.dunechest;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.data.Directional;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/** The native 27-slot inventory is both the intake buffer and the output queue. */
final class BoxingMachine implements Listener {
    private static final NamespacedKey ID = new NamespacedKey("dunetekkit", "boxing_machine");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "tekkit/boxing_machine");
    private static final NamespacedKey SELECTION = new NamespacedKey("dunetekkit", "boxing_recipe");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final int POWER_TICKS = 20;
    private final DuneChest plugin;
    private final TekkitPower power = new TekkitPower();
    private final MachineFaces faces = new MachineFaces();
    private final ArrayDeque<Block> queue = new ArrayDeque<>();
    private final Set<Block> active = new HashSet<>();
    private final Set<Block> blocked = new HashSet<>();

    private BoxingMachine(DuneChest plugin) { this.plugin = plugin; }

    static ItemStack item() {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Boxing Machine"));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    static BoxingMachine start(DuneChest plugin) {
        var machine = new BoxingMachine(plugin);
        var recipe = new ShapedRecipe(ID, item());
        recipe.shape("CHC", "PBP", "CRC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('H', Material.HOPPER);
        recipe.setIngredient('P', Material.PISTON);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('R', Material.REDSTONE);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(machine, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) machine.load(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, machine::tick, 20L, 20L);
        return machine;
    }

    void stop() { faces.clear(); active.clear(); queue.clear(); Bukkit.removeRecipe(ID); }

    private static boolean marked(Barrel barrel) {
        return barrel.getPersistentDataContainer().has(ID, PersistentDataType.BYTE);
    }

    static boolean isMachine(Inventory inv) {
        return inv != null && inv.getType() == InventoryType.BARREL
            && inv.getHolder(false) instanceof Barrel barrel && marked(barrel);
    }

    static boolean canPull(Inventory from, ItemStack item) {
        return !isMachine(from) || GuildFreight.isBox(item);
    }

    static boolean canPush(Inventory to, ItemStack item) {
        if (!isMachine(to)) return true;
        String key = selected((Barrel) to.getHolder(false));
        return key != null && key.equals(GuildFreight.freightKey(item));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void transfer(InventoryMoveItemEvent event) {
        // Vanilla hoppers can stop on the first protected input. Defer any reordering until
        // after Paper has restored the cancelled item, so it cannot overwrite a packed box.
        var from = event.getSource();
        if (isMachine(from) && !GuildFreight.isBox(event.getItem())) {
            event.setCancelled(true);
            var block = ((Barrel) from.getHolder(false)).getBlock();
            if (blocked.add(block)) Bukkit.getScheduler().runTask(plugin, () -> {
                blocked.remove(block);
                if (!loaded(block) || !(block.getState(false) instanceof Barrel barrel) || !marked(barrel)) return;
                var inv = barrel.getInventory();
                var slots = inv.getStorageContents();
                if (prioritize(slots, GuildFreight::isBox)) inv.setStorageContents(slots);
            });
        } else if (event.getDestination().getType() == InventoryType.BARREL
                && !canPush(event.getDestination(), event.getItem())) event.setCancelled(true);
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
        barrel.customName(Component.text("Boxing Machine"));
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
            if (stack.getType() != Material.BARREL || stack.getAmount() != 1 || stack.hasItemMeta() && !stack.getItemMeta().getPersistentDataContainer().isEmpty()) continue;
            entity.setItemStack(item());
            break;
        }
    }

    private static boolean loaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4);
    }

    private void track(Barrel barrel) {
        var block = barrel.getBlock();
        if (selected(barrel) == null) {
            if (active.remove(block)) queue.remove(block);
        } else if (active.add(block)) queue.addLast(block);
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
            var next = plan(inventory.getStorageContents(), selected(barrel), plugin::freightKey, plugin::packFreight);
            if (next != null && power.draw(block, POWER_TICKS)) inventory.setStorageContents(next);
        }
    }

    record Batch(int slot, int count) {}

    static Batch batch(ItemStack[] contents, String key, Function<ItemStack,String> identify) {
        var best = new Batch(-1, 0);
        if (key == null) return best;
        boolean[] seen = new boolean[contents.length];
        for (int i = 0; i < contents.length; i++) {
            var sample = contents[i];
            if (seen[i] || sample == null || sample.isEmpty() || !key.equals(identify.apply(sample))) continue;
            int units = sample.getAmount();
            for (int j = i + 1; j < contents.length && units < GuildFreight.CAPACITY; j++) {
                if (!seen[j] && contents[j] != null && sample.isSimilar(contents[j])) {
                    seen[j] = true;
                    units += contents[j].getAmount();
                }
            }
            if (units >= GuildFreight.CAPACITY) return new Batch(i, GuildFreight.CAPACITY);
            if (units > best.count()) best = new Batch(i, units);
        }
        return best;
    }

    // Only the selected recipe. Do not spend power or change inputs unless the complete box fits.
    static ItemStack[] plan(ItemStack[] contents, String key, Function<ItemStack,String> identify,
                            Function<ItemStack,ItemStack> pack) {
        var batch = batch(contents, key, identify);
        if (batch.count() < GuildFreight.CAPACITY) return null;
        var result = pack.apply(contents[batch.slot()]);
        if (result == null) return null;
        var next = GuildFreight.plan(contents, batch.slot(), GuildFreight.CAPACITY, result);
        if (next == null) return null;
        prioritize(next, result::isSimilar);
        return next;
    }

    static boolean prioritize(ItemStack[] slots, java.util.function.Predicate<ItemStack> output) {
        int front = 0;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null || !output.test(slots[i])) continue;
            if (i == front) { front++; continue; }
            var displaced = slots[front];
            slots[front] = slots[i];
            slots[i] = displaced;
            return true;
        }
        return false;
    }

    private static String selected(Barrel barrel) {
        return barrel.getPersistentDataContainer().get(SELECTION, PersistentDataType.STRING);
    }

    private static final class Panel implements InventoryHolder {
        final Block block;
        final Inventory inventory;
        final java.util.Map<Integer, String> choices = new java.util.HashMap<>();
        final int page;
        Panel(Block block, int page) {
            this.block = block;
            this.page = page;
            inventory = Bukkit.createInventory(this, page < 0 ? 9 : 54, Component.text(
                page < 0 ? "Boxing Machine" : "Boxing recipes • " + (page + 1)));
        }
        public Inventory getInventory() { return inventory; }
    }

    private static ItemStack icon(Material type, String title) {
        var item = new ItemStack(type);
        item.editMeta(meta -> meta.displayName(Component.text(title)));
        return item;
    }

    private static ItemStack preview(String key) {
        var result = icon(Material.BARREL, GuildFreight.label(key) + " × 16");
        result.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey("dunerealms", "freight/" + key.replace(':', '/')));
            meta.getPersistentDataContainer().set(PREVIEW, PersistentDataType.BYTE, (byte) 1);
        });
        return result;
    }

    private void show(org.bukkit.entity.Player player, Barrel barrel, int page) {
        var panel = new Panel(barrel.getBlock(), page);
        var inv = panel.inventory;
        if (page < 0) {
            var key = selected(barrel);
            if (key != null && GuildFreight.label(key) == null) key = null;
            inv.setItem(0, icon(Material.CRAFTING_TABLE, "Choose a packaging recipe"));
            inv.setItem(2, key == null ? icon(Material.GRAY_DYE, "No recipe selected") : preview(key));
            int progress = key == null ? 0 : batch(barrel.getInventory().getStorageContents(), key, GuildFreight::freightKey).count();
            inv.setItem(4, icon(Material.ARROW, progress + " / 16 matching inputs"));
            inv.setItem(6, icon(Material.CHEST, "Open storage"));
            inv.setItem(8, icon(Material.BARRIER, "Clear recipe"));
        } else {
            var available = new java.util.LinkedHashSet<String>();
            for (var inventory : new Inventory[]{barrel.getInventory(), player.getInventory()}) {
                for (var stack : inventory.getStorageContents()) {
                    String key = plugin.freightKey(stack);
                    if (key != null) available.add(key);
                }
            }
            var recipes = java.util.List.copyOf(available);
            if (recipes.isEmpty()) inv.setItem(22, icon(Material.PAPER, "Bring raw goods, spice or filled buckets"));
            for (int i = 0; i < 45 && page * 45 + i < recipes.size(); i++) {
                String choice = recipes.get(page * 45 + i);
                panel.choices.put(i, choice);
                inv.setItem(i, preview(choice));
            }
            if (page > 0) inv.setItem(45, icon(Material.ARROW, "Previous page"));
            inv.setItem(47, icon(Material.BARRIER, "Clear recipe"));
            inv.setItem(49, icon(Material.CRAFTING_TABLE, "Back to machine"));
            inv.setItem(51, icon(Material.PAPER, "Or click a packable item in your inventory"));
            if ((page + 1) * 45 < recipes.size()) inv.setItem(53, icon(Material.ARROW, "Next page"));
        }
        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void use(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY
                || (event.getPlayer().isSneaking() && event.hasItem())) return;
        var block = event.getClickedBlock();
        if (block == null || block.getType() != Material.BARREL
                || !(block.getState(false) instanceof Barrel barrel) || !marked(barrel)) return;
        event.setCancelled(true);
        String code = GuildFreight.freightKey(event.getItem());
        if (code != null) {
            barrel.getPersistentDataContainer().set(SELECTION, PersistentDataType.STRING, code);
            if (barrel.update(false, false)) {
                track(barrel);
                event.getPlayer().sendActionBar(Component.text("Boxing: " + GuildFreight.label(code) + " × 16"));
            } else event.getPlayer().sendMessage("Could not save the boxing recipe.");
            return;
        }
        show(event.getPlayer(), barrel, event.getPlayer().isSneaking() ? 0 : -1);
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Panel) event.setCancelled(true);
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Panel panel)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof org.bukkit.entity.Player player)
                || !(event.isLeftClick() || event.isRightClick())) return;
        int slot = event.getRawSlot();
        if (slot < 0) return;
        String sample = event.getClickedInventory() == player.getInventory() ? plugin.freightKey(event.getCurrentItem()) : null;
        Bukkit.getScheduler().runTask(plugin, () -> {
            var block = panel.block;
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != panel
                    || !player.getWorld().equals(block.getWorld()) || !loaded(block)
                    || player.getLocation().distanceSquared(block.getLocation()) > 64
                    || !(block.getState(false) instanceof Barrel barrel) || !marked(barrel)) return;
            if (panel.page < 0 && slot == 6) { player.openInventory(barrel.getInventory()); return; }
            if (panel.page < 0 && (slot == 0 || slot == 2)) { show(player, barrel, 0); return; }
            if (panel.page >= 0 && slot == 49) { show(player, barrel, -1); return; }
            if (panel.page > 0 && slot == 45) { show(player, barrel, panel.page - 1); return; }
            if (panel.page >= 0 && slot == 53 && panel.inventory.getItem(53) != null) {
                show(player, barrel, panel.page + 1);
                return;
            }
            String key = panel.choices.getOrDefault(slot, sample);
            if (key != null) barrel.getPersistentDataContainer().set(SELECTION, PersistentDataType.STRING, key);
            else if (slot == (panel.page < 0 ? 8 : 47)) barrel.getPersistentDataContainer().remove(SELECTION);
            else return;
            if (barrel.update(false, false)) {
                track(barrel);
                show(player, barrel, -1);
            }
        });
    }
}
