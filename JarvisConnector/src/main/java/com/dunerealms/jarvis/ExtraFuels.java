package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlastFurnace;
import org.bukkit.block.Furnace;
import org.bukkit.block.Smoker;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Extra furnace fuels: plain redstone (75% of a lava bucket) and infused charcoal (150% of a lava bucket,
 * exactly 150 smelts), and alchemical coal (500 smelts; made by burning infused charcoal). Vanilla furnaces reject redstone, so it is moved into the fuel slot by this class
 * and lit by it; infused charcoal is a charcoal-based item whose burn time is raised on the native burn event.
 */
final class ExtraFuels implements Listener {
    static final int SMELT_TICKS = 200;
    static final int BLAST_SMELT_TICKS = 100;
    static final int SEGMENT_TICKS = 32000; // furnace timers are stored as shorts, so long burns are paid out in segments
    static final int LAVA_BUCKET_TICKS = 100 * SMELT_TICKS;
    static final int REDSTONE_TICKS = LAVA_BUCKET_TICKS * 3 / 4;
    static final int INFUSED_SMELTS = 150;
    static final int INFUSED_TICKS = INFUSED_SMELTS * SMELT_TICKS;
    static final String INFUSED_ID = "infused_charcoal";
    static final int ALCHEMICAL_SMELTS = 500;
    static final int ALCHEMICAL_TICKS = ALCHEMICAL_SMELTS * SMELT_TICKS;
    static final String ALCHEMICAL_ID = "alchemical_coal";
    private static final int FUEL_SLOT = 1;
    private static final NamespacedKey CUSTOM_ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey PREPAID = new NamespacedKey("dunerealms", "extra_fuel_prepaid");

    private final Plugin plugin;
    private final Set<Location> watched = new HashSet<>();
    private final List<CookingRecipe<?>> recipes = new ArrayList<>();

    static void start(Plugin plugin) { new ExtraFuels(plugin); }

    private ExtraFuels(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTask(plugin, () -> {
            var all = Bukkit.recipeIterator();
            while (all.hasNext()) if (all.next() instanceof CookingRecipe<?> cooking && !(cooking instanceof org.bukkit.inventory.CampfireRecipe))
                recipes.add(cooking);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20, 20);
    }

    /** Smelts one fuel item pays for, or 0 when it is not an item-counted extra fuel. */
    static int smelts(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return 0;
        String id = item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING);
        if (INFUSED_ID.equals(id) && item.getType() == Material.CHARCOAL) return INFUSED_SMELTS;
        if ((ALCHEMICAL_ID.equals(id) || "fuel_rod".equals(id)) && item.getType().isFuel()) return ALCHEMICAL_SMELTS;
        if ("tar".equals(id) && item.getType()==Material.COAL) return LAVA_BUCKET_TICKS / SMELT_TICKS;
        return 0;
    }

    /** Burn ticks for {@code smelts} items in this kind of cooker; spice-infused cookers smelt twice as fast. */
    static int ticksFor(int smelts, Material cooker, boolean spiceInfused) {
        int base = cooker == Material.FURNACE ? SMELT_TICKS : BLAST_SMELT_TICKS;
        return Math.max(1, (spiceInfused ? CookSpeed.doubled(base) : base) * smelts);
    }

    /** Burn time this item adds in a furnace, or 0 when it is not one of the extra fuels. */
    static int burnTicks(ItemStack item, Material cooker, boolean spiceInfused) {
        int smelts = smelts(item);
        if (smelts > 0) return ticksFor(smelts, cooker, spiceInfused);
        return plainRedstone(item) ? REDSTONE_TICKS : 0;
    }

    private static boolean plainRedstone(ItemStack item) {
        if (item == null || item.isEmpty() || item.getType() != Material.REDSTONE) return false;
        if (!item.hasItemMeta()) return true;
        var data = item.getItemMeta().getPersistentDataContainer();
        return !data.has(RegionalFoodItem.ENGINE_ID) && !data.has(RegionalFoodItem.FOOD_ID) && !data.has(CUSTOM_ITEM);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void burn(FurnaceBurnEvent event) {
        var state = event.getBlock().getState(false);
        int total = burnTicks(event.getFuel(), event.getBlock().getType(), SpiceFurnaces.marked(state));
        if (total <= 0) return;
        event.setBurning(true);
        event.setBurnTime(Math.min(total, SEGMENT_TICKS));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void acceptedBurn(FurnaceBurnEvent event) {
        if (!event.isBurning() || event.getBurnTime() != SEGMENT_TICKS
            || !(event.getBlock().getState(false) instanceof Furnace furnace)) return;
        int total = burnTicks(event.getFuel(), event.getBlock().getType(), SpiceFurnaces.marked(furnace));
        if (total <= SEGMENT_TICKS) return;
        // Only track the remaining burn after other listeners have accepted the fuel.
        furnace.getPersistentDataContainer().set(PREPAID, PersistentDataType.INTEGER, total - SEGMENT_TICKS);
        watched.add(furnace.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory() instanceof FurnaceInventory furnace)
            || !(event.getWhoClicked() instanceof Player player)) return;
        var top = event.getView().getTopInventory();
        ItemStack source;
        boolean cursor;
        if (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT) {
            if (event.getClickedInventory() != top || event.getSlot() != FUEL_SLOT) return;
            source = event.getCursor();
            cursor = true;
        } else if (event.getClick() == ClickType.SHIFT_LEFT || event.getClick() == ClickType.SHIFT_RIGHT) {
            if (event.getClickedInventory() == null || event.getClickedInventory() == top) return;
            source = event.getCurrentItem();
            cursor = false;
        } else return;
        if (!plainRedstone(source)) return;
        var fuel = furnace.getFuel();
        boolean empty = fuel == null || fuel.isEmpty();
        if (!empty && !fuel.isSimilar(source)) return;
        int room = (empty ? source.getMaxStackSize() : fuel.getMaxStackSize()) - (empty ? 0 : fuel.getAmount());
        int move = Math.min(room, cursor && event.getClick() == ClickType.RIGHT ? 1 : source.getAmount());
        if (move <= 0) return;
        event.setCancelled(true);
        furnace.setFuel(source.asQuantity((empty ? 0 : fuel.getAmount()) + move));
        int left = source.getAmount() - move;
        var remainder = left <= 0 ? null : source.asQuantity(left);
        if (cursor) player.setItemOnCursor(remainder); else event.setCurrentItem(remainder);
        player.updateInventory();
        if (furnace.getHolder() instanceof Furnace holder) watch(holder.getLocation());
    }

    private void watch(Location at) {
        watched.add(at);
        Bukkit.getScheduler().runTask(plugin, () -> light(at));
    }

    @EventHandler
    public void loaded(org.bukkit.event.world.ChunkLoadEvent event) {
        for (var tile : event.getChunk().getTileEntities(false))
            if (tile instanceof Furnace furnace && furnace.getPersistentDataContainer().has(PREPAID, PersistentDataType.INTEGER))
                watched.add(furnace.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) { watched.remove(event.getBlock().getLocation()); }

    private void tick() {
        for (var at : new ArrayList<>(watched)) light(at);
    }

    private void light(Location at) {
        var world = at.getWorld();
        if (world == null || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
            || !(at.getBlock().getState() instanceof Furnace furnace)) { watched.remove(at); return; }
        if (BatBox.externalMachine(furnace)) {
            watched.remove(at);
            return;
        }
        var inventory = furnace.getInventory();
        var data = furnace.getPersistentDataContainer();
        int prepaid = data.getOrDefault(PREPAID, PersistentDataType.INTEGER, 0);
        var fuel = inventory.getFuel();
        if (prepaid > 0) {
            if (furnace.getBurnTime() <= 0 && ready(furnace)) {
                int segment = Math.min(prepaid, SEGMENT_TICKS);
                furnace.setBurnTime((short) segment);
                if (prepaid - segment > 0) data.set(PREPAID, PersistentDataType.INTEGER, prepaid - segment);
                else data.remove(PREPAID);
                furnace.update();
            }
            return;
        }
        if (!plainRedstone(fuel)) {
            if (furnace.getBurnTime() <= 0) watched.remove(at);
            return;
        }
        if (furnace.getBurnTime() > 0 || !ready(furnace)) return;
        furnace.setBurnTime((short) REDSTONE_TICKS);
        inventory.setFuel(fuel.getAmount() <= 1 ? null : fuel.asQuantity(fuel.getAmount() - 1));
        furnace.update();
    }

    /** True when the furnace holds a smeltable input of its own kind and the result has room. */
    private boolean ready(Furnace furnace) {
        var input = furnace.getInventory().getSmelting();
        if (input == null || input.isEmpty()) return false;
        for (var recipe : recipes) {
            boolean kind = furnace instanceof BlastFurnace ? recipe instanceof BlastingRecipe
                : furnace instanceof Smoker ? recipe instanceof SmokingRecipe : recipe instanceof FurnaceRecipe;
            if (!kind || !recipe.getInputChoice().test(input)) continue;
            var result = furnace.getInventory().getResult();
            var made = recipe.getResult();
            return result == null || result.isEmpty()
                || result.isSimilar(made) && result.getAmount() + made.getAmount() <= result.getMaxStackSize();
        }
        return false;
    }
}
