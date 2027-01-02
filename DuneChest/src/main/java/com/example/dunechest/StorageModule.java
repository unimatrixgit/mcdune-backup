package com.example.dunechest;

import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Barrel;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Custom storage blocks for DuneChest, per planet and without client mods: colour-coded Ender Chests (a tagged barrel, vanilla
 * chests untouched), faster Speed Hoppers with item filters, and Auto Crafters. Vanilla barrels, hoppers and crafting tables
 * behave normally; only blocks placed from the custom items are tracked.
 */
public final class StorageModule implements Listener, CommandExecutor {
    @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
    public void refreshBrushes(org.bukkit.event.player.PlayerJoinEvent event) {
        var player=event.getPlayer();
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!player.isOnline())return;
            var inventory=player.getInventory();
            for(int i=0;i<inventory.getSize();i++){
                var stack=inventory.getItem(i);
                if(items.refreshBrush(stack) || items.refreshSplitter(stack))inventory.setItem(i,stack);
            }
        },40L);
    }

    private static final NamespacedKey IXIAN_LINK = new NamespacedKey("dunerealms", "ixian_farm_chest_link");
    private static final NamespacedKey IXIAN_DETACHED = new NamespacedKey("dunerealms", "ixian_detached_output");
    private static final NamespacedKey IXIAN_OWNER = new NamespacedKey("dunerealms", "ixian_farm_owner");
    private static final NamespacedKey VOID_CHEST = new NamespacedKey("dunetekkit", "voidring_ender_chest");
    private static final NamespacedKey VOID_CHEST_MODEL = new NamespacedKey("dunerealms", "tekkit/voidring_ender_chest");
    private static final int[] VOID_COLORS = { DyeColor.BLACK.ordinal(), DyeColor.PURPLE.ordinal(), DyeColor.LIGHT_BLUE.ordinal() };
    private final JavaPlugin plugin; private final StorageData data; final StorageItems items;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Map<String, List<UUID>> displays = new HashMap<>(); private final Map<String, String> signatures = new HashMap<>();
    private int counter;
    private InventoryMoveItemEvent checkedTransfer;
    boolean isCheckedTransfer(InventoryMoveItemEvent event) { return checkedTransfer == event; }
    private Plugin itemGrader;
    private Method markCreatedItem;
    private final Map<UUID, RecipeSession> recipeSessions = new HashMap<>();
    private record RecipeSession(InventoryView view, Menu menu) {}

    private Menu menuOf(InventoryView view) {
        if (view.getTopInventory().getHolder() instanceof Menu menu) return menu;
        RecipeSession session = recipeSessions.get(view.getPlayer().getUniqueId());
        return session != null && session.view() == view ? session.menu() : null;
    }

    /** Menu holder: kind is tune, filter or recipe; blockKey names the tracked block. */
    private static final class Menu implements InventoryHolder {
        final String kind, blockKey;
        final StorageData.Placed recipeBlock;
        StorageData.Placed boundHopper;
        Inventory inventory;
        Menu(String kind, String blockKey) { this(kind, blockKey, null); }
        Menu(String kind, String blockKey, StorageData.Placed recipeBlock) {
            this.kind = kind;
            this.blockKey = blockKey;
            this.recipeBlock = recipeBlock;
        }
        @Override public Inventory getInventory() { return inventory; }
    }

    public StorageModule(JavaPlugin plugin) { this.plugin = plugin; this.data = new StorageData(plugin); this.items = new StorageItems(plugin); }

    public void start() {
        var voidChest = new org.bukkit.inventory.ShapelessRecipe(VOID_CHEST, voidChestItem());
        voidChest.addIngredient(new org.bukkit.inventory.RecipeChoice.ExactChoice(new ItemStack(Material.ENDER_CHEST)));
        voidChest.addIngredient(Material.AMETHYST_SHARD);
        voidChest.addIngredient(Material.ENDER_PEARL);
        Bukkit.addRecipe(voidChest);
        itemGrader = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (itemGrader != null && itemGrader.isEnabled()) {
            try {
                markCreatedItem = itemGrader.getClass().getMethod("markCreatedItem", ItemStack.class);
            } catch (NoSuchMethodException unavailable) {
                plugin.getLogger().warning("JARVIS item grading API is unavailable.");
            }
        }
        data.load(); items.registerRecipes();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 2L));
    }
    public void stop() { Bukkit.removeRecipe(VOID_CHEST); tasks.forEach(BukkitTask::cancel); displays.values().forEach(l -> l.forEach(this::kill)); displays.clear(); data.save(); }

    /** For the JARVIS Exchange: build a custom item by id (ender_chest, speed_hopper with tier, auto_crafter). */
    public ItemStack issue(String id, int tier) {
        ItemStack item = items.create(id, tier);
        gradeCreated(item);
        return item;
    }

    private void gradeCreated(ItemStack item) {
        if (markCreatedItem == null || !itemGrader.isEnabled()) return;
        try {
            markCreatedItem.invoke(itemGrader, item);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("JARVIS could not grade the DuneChest output", failure);
        }
    }

    // ---------- helpers ----------
    private static boolean isDye(Material m) { return m.name().endsWith("_DYE") && dyeIndex(m) >= 0; }
    private static int dyeIndex(Material m) { try { return DyeColor.valueOf(m.name().substring(0, m.name().length() - 4)).ordinal(); } catch (IllegalArgumentException e) { return -1; } }
    private static Material wool(int c) { return Material.valueOf(DyeColor.values()[StorageRules.wrap(c)].name() + "_WOOL"); }
    private static Material dye(int c) { return Material.valueOf(DyeColor.values()[StorageRules.wrap(c)].name() + "_DYE"); }
    private static Component text(String s, NamedTextColor c) { return Component.text(s, c).decoration(TextDecoration.ITALIC, false); }
    private void say(Player p, String s) { p.sendMessage(Component.text(s, NamedTextColor.GRAY)); }

    private Location locate(String key, StorageData.Placed p) {
        if (p.loc != null) return p.loc;
        String[] a = key.split(";"); World w = Bukkit.getWorld(a[0]); if (w == null) return null;
        return p.loc = new Location(w, Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
    }
    private BlockFace front(Block b) { return b.getBlockData() instanceof Directional facing ? facing.getFacing() : BlockFace.SOUTH; }
    private static String freq(String world, StorageData.Placed placed) {
        return StorageData.scoped(world, StorageData.channel(placed));
    }

    private static String voidRingFrequency(Player player) {
        return StorageData.scoped(player.getWorld().getName(), "voidring:" + player.getUniqueId());
    }

    public boolean hasVoidRing(Player player) { return data.voidRingOwners.contains(voidRingFrequency(player)); }

    public boolean claimVoidRing(Player player) {
        String frequency = voidRingFrequency(player);
        if (!Bukkit.isPrimaryThread() || !data.voidRingOwners.add(frequency)) return false;
        data.dirty = true;
        data.save();
        if (!data.dirty) return true;
        data.voidRingOwners.remove(frequency);
        return false;
    }

    public void releaseUnissuedVoidRing(Player player) {
        if (Bukkit.isPrimaryThread() && data.voidRingOwners.remove(voidRingFrequency(player))) {
            data.dirty = true;
            data.save();
        }
    }

    private boolean hasVoidChest(String world, UUID owner) {
        return data.blocks.entrySet().stream().anyMatch(entry -> StorageData.worldOf(entry.getKey()).equals(world)
            && entry.getValue().voidRingChest && owner.equals(entry.getValue().owner));
    }

    private static boolean reserved(int[] colors) { return Arrays.equals(colors, VOID_COLORS); }

    private boolean canTune(Player player, String key, StorageData.Placed placed) {
        if (data.blocks.get(key) != placed || placed.kind != StorageData.Kind.ENDER_CHEST
                || placed.voidRingChest || !canUse(player, placed) || !canManage(player, placed)) return false;
        Location at = locate(key, placed);
        return at != null && player.getWorld().equals(at.getWorld()) && at.isChunkLoaded()
            && player.getLocation().distanceSquared(at) <= 64 && (at.getBlock().getType() == Material.BARREL
                || at.getBlock().getType() == Material.ENDER_CHEST);
    }

    private boolean matchesDock(Player player, String key, StorageData.Placed chest, int[] colors) {
        return StorageAccess.ownedDock(data.blocks, key, chest, player.getUniqueId(), colors);
    }

    private boolean changeColor(Player player, String key, StorageData.Placed placed, int pad, int color) {
        var next = placed.colors.clone();
        next[pad] = color;
        return saveFrequency(player, key, placed, next);
    }

    private boolean saveFrequency(Player player, String key, StorageData.Placed placed, int[] next) {
        if (!canTune(player, key, placed) || placed.owner == null) return false;
        if (reserved(next)) {
            say(player, "Black / Purple / Light Blue is reserved for the Voidring.");
            return false;
        }
        if (placed.harvesterOutput) {
            // Each dock writes directly to its physical barrel. Never shadow another dock or stored items.
            var proposed = new StorageData.Placed();
            proposed.owner = placed.owner;
            proposed.colors = next;
            String target = StorageData.scoped(StorageData.worldOf(key), StorageData.channel(proposed));
            if (data.blocks.entrySet().stream().anyMatch(entry -> entry.getValue() != placed
                    && entry.getValue().harvesterOutput && target.equals(freq(StorageData.worldOf(entry.getKey()), entry.getValue())))) {
                say(player, "Another Ixian dock uses these colours. Choose a different frequency.");
                return false;
            }
            var holder = data.inventories.get(target);
            if (holder != null && holder.inventory != null && (!holder.inventory.isEmpty() || !holder.inventory.getViewers().isEmpty())) {
                say(player, "Empty and close the destination chest before linking this dock.");
                return false;
            }
        }
        boolean pending = placed.awaitingCode;
        int[] previous = placed.colors;
        UUID owner = placed.owner;
        var guests = new HashSet<>(placed.guests);
        if (!pending && (!Arrays.equals(previous, next))) {
            var oldInventory = data.inventory(freq(StorageData.worldOf(key), placed));
            if (oldInventory != null) {
                for (var viewer : List.copyOf(oldInventory.getViewers()))
                    if (guests.contains(viewer.getUniqueId())) viewer.closeInventory();
            }
        }
        placed.awaitingCode = false;
        placed.colors = next.clone();
        if (!Arrays.equals(previous, next)) placed.guests.clear();
        changed(key, placed);
        data.save();
        if (!data.dirty) {
            if (matchesDock(player, key, placed, next))
                say(player, "Harvester linked.");
            return true;
        }
        placed.awaitingCode = pending;
        placed.colors = previous;
        placed.owner = owner;
        placed.guests.addAll(guests);
        data.save();
        say(player, "Could not save your chest frequency.");
        return false;
    }

    public Inventory voidRingInventory(Player player) {
        UUID owner = player.getUniqueId();
        boolean registered = hasVoidChest(player.getWorld().getName(), owner);
        return registered ? data.inventory(voidRingFrequency(player)) : null;
    }

    private static ItemStack voidChestItem() {
        var item = new ItemStack(Material.ENDER_CHEST);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Voidring Ender Chest"));
            meta.setItemModel(VOID_CHEST_MODEL);
            meta.getPersistentDataContainer().set(VOID_CHEST, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
            meta.lore(List.of(Component.text("Fixed frequency: Black / Purple / Light Blue")));
        });
        return item;
    }

    private static boolean voidChest(ItemStack stack) {
        return stack.getType() == Material.ENDER_CHEST && stack.hasItemMeta()
            && stack.getItemMeta().getPersistentDataContainer().has(VOID_CHEST, org.bukkit.persistence.PersistentDataType.BYTE);
    }
    private void openLinkedInventory(Player player, StorageData.Placed placed) {
        if (placed.awaitingCode) { say(player, "Set a colour code first."); return; }
        Inventory inventory = data.inventory(freq(player.getWorld().getName(), placed));
        if (inventory == null) say(player, "The linked dock is unavailable. Load its chunk to access this inventory.");
        else player.openInventory(inventory);
    }

    private boolean canManage(Player player, StorageData.Placed placed) {
        return player.getUniqueId().equals(placed.owner)
            || player.hasPermission("dune.admin");
    }

    private boolean canUse(Player player, StorageData.Placed placed) {
        return player.hasPermission("dunetekkit.chest.use")
            && StorageAccess.mayUse(placed, player.getUniqueId(), player.hasPermission("dune.admin"));
    }

    Inventory stationInventory(Block at, UUID owner) {
        var binding = data.at(at);
        if (binding == null || binding.kind != StorageData.Kind.ENDER_CHEST || binding.harvesterOutput
                || binding.awaitingCode || !owner.equals(binding.owner)) return null;
        return data.inventory(freq(at.getWorld().getName(), binding));
    }
    void stationChanged() { data.dirty = true; }
    void undoStationChest(Block at) { remove(StorageData.key(at)); data.save(); }

    public boolean bindHarvesterOutput(Block at, Player owner) {
        return bindDock(at, owner, true, "Ixian output");
    }
    boolean bindDock(Block at, Player owner, boolean physical, String label) {
        if (!Bukkit.isPrimaryThread() || at.getType() != Material.BARREL || data.at(at) != null) return false;
        var binding = new StorageData.Placed();
        binding.kind = StorageData.Kind.ENDER_CHEST;
        binding.owner = owner.getUniqueId();
        binding.harvesterOutput = physical;
        binding.loc = at.getLocation();
        var used = new HashSet<String>(data.inventories.keySet());
        data.blocks.forEach((position, block) -> used.add(freq(StorageData.worldOf(position), block)));
        for (int color = 0; color < 4096; color++) {
            binding.colors = new int[] { color >> 8, color >> 4 & 15, color & 15 };
            if (reserved(binding.colors) || used.contains(freq(at.getWorld().getName(), binding))) continue;
            String key = StorageData.key(at);
            data.blocks.put(key, binding);
            data.dirty = true;
            data.save();
            if (data.dirty) { remove(key); return false; }
            displays(key, at, binding);
            owner.sendMessage(label + " frequency: " + describe(binding.colors) + ".");
            return true;
        }
        return false;
    }

    public ItemStack releaseHarvesterOutput(Block at, UUID owner) {
        if (!Bukkit.isPrimaryThread()) return null;
        var binding = data.at(at);
        if (binding == null || !binding.harvesterOutput || !owner.equals(binding.owner)) return null;
        var item = items.fromPlaced(binding);
        remove(StorageData.key(at));
        return item;
    }

    // ---------- placing / breaking ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void place(BlockPlaceEvent e) {
        boolean isVoidChest = voidChest(e.getItemInHand());
        String id = items.typeOf(e.getItemInHand());
        if (!isVoidChest && id == null) return;
        var p = isVoidChest ? new StorageData.Placed() : items.toPlaced(e.getItemInHand(), e.getPlayer().getUniqueId());
        if (isVoidChest) {
            UUID owner = e.getPlayer().getUniqueId();
            if (hasVoidChest(e.getBlock().getWorld().getName(), owner)) {
                e.setCancelled(true);
                say(e.getPlayer(), "You can place one Voidring Ender Chest in this world.");
                return;
            }
            p.kind = StorageData.Kind.ENDER_CHEST;
            p.owner = e.getPlayer().getUniqueId();
            p.voidRingChest = true;
            p.colors = VOID_COLORS.clone();
        }
        if (!isVoidChest && p.kind == StorageData.Kind.ENDER_CHEST && reserved(p.colors)) {
            e.setCancelled(true);
            say(e.getPlayer(), "That color combination is reserved for the Voidring.");
            return;
        }
        Block b = e.getBlockPlaced();
        if (p.kind == StorageData.Kind.ENDER_CHEST && b.getBlockData() instanceof Barrel bar) {
            bar.setFacing(e.getPlayer().getFacing().getOppositeFace()); bar.setOpen(false); b.setBlockData(bar);
        }
        if (p.kind == StorageData.Kind.ENDER_CHEST && b.getBlockData() instanceof org.bukkit.block.data.type.EnderChest chest) {
            chest.setFacing(e.getPlayer().getFacing().getOppositeFace());
            b.setBlockData(chest);
        }
        if (p.awaitingCode) say(e.getPlayer(), "Inactive. Right-click to apply colours or paste a charged brush code.");
        if (p.kind == StorageData.Kind.AUTO_CRAFTER) p.owner = e.getPlayer().getUniqueId();
        if (p.kind == StorageData.Kind.SPEED_HOPPER) {
            p.owner = e.getPlayer().getUniqueId();
            if (p.splitter) {
                p.facing = SIDES.indexOf(e.getPlayer().getFacing());
                e.getPlayer().sendActionBar(Component.text(splitLabel(p), NamedTextColor.GOLD));
            } else if (b.getBlockData() instanceof org.bukkit.block.data.type.Hopper h)
                e.getPlayer().sendActionBar(Component.text("Hopper output " + outlet(h.getFacing()), NamedTextColor.GOLD));
        }
        data.blocks.put(StorageData.key(b), p); data.dirty = true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void breakBlock(BlockBreakEvent e) {
        var p = data.at(e.getBlock()); if (p == null) return;
        if (p.kind == StorageData.Kind.SPEED_HOPPER && !canManage(e.getPlayer(), p)) {
            e.setCancelled(true);
            return;
        }
        if (p.kind == StorageData.Kind.ENDER_CHEST && (!canUse(e.getPlayer(), p) || !canManage(e.getPlayer(), p))) {
            e.setCancelled(true); return;
        }
        if (p.kind == StorageData.Kind.ENDER_CHEST && !p.harvesterOutput
                && e.getBlock().getState(false) instanceof org.bukkit.block.Barrel barrel
                && MachineDock.link(barrel) != null && hasLinkedDockOrUnloadedNeighbor(e.getBlock())) {
            e.setCancelled(true);
            say(e.getPlayer(), "Remove the station first.");
            return;
        }
        if (p.harvesterOutput && (!Objects.equals(p.owner, e.getPlayer().getUniqueId())
            || hasLinkedDockOrUnloadedNeighbor(e.getBlock()))) {
            e.setCancelled(true);
            say(e.getPlayer(), "Dismantle the machine dock to remove its linked output.");
            return;
        }
        if (p.harvesterOutput && e.getBlock().getState(false) instanceof Container chest && e.isDropItems()) {
            var inventory = chest.getInventory();
            for (var viewer : List.copyOf(inventory.getViewers())) viewer.closeInventory();
            for (var stack : inventory.getContents()) {
                if (stack != null && !stack.isEmpty())
                    e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation().add(.5, .5, .5), stack);
            }
            inventory.clear();
        }
        boolean drops = e.isDropItems();
        e.setDropItems(false); String key = StorageData.key(e.getBlock());
        if (drops && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation().add(0.5, 0.5, 0.5), p.voidRingChest ? voidChestItem() : pickupItem(p));
        remove(key);
    }
    ItemStack pickupItem(StorageData.Placed p) {
        // Filters belong to the placement. Reissue the canonical name, grade and world of origin.
        return p.kind == StorageData.Kind.SPEED_HOPPER ? issue(p.splitter ? StorageItems.SPLITTER : StorageItems.HOPPER, p.tier) : items.fromPlaced(p);
    }

    private static boolean hasLinkedDockOrUnloadedNeighbor(Block output) {
        if (!(output.getState(false) instanceof TileState state)) return true;
        if (state.getPersistentDataContainer().has(IXIAN_DETACHED, org.bukkit.persistence.PersistentDataType.BYTE)) return false;
        var link = state.getPersistentDataContainer().get(IXIAN_LINK, org.bukkit.persistence.PersistentDataType.STRING);
        if (link == null || link.isBlank()) return true;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                var neighbor = output.getRelative(dx, 0, dz);
                if (!output.getWorld().isChunkLoaded(neighbor.getX() >> 4, neighbor.getZ() >> 4)) return true;
                if (neighbor.getType() == Material.BARREL && neighbor.getState(false) instanceof TileState dock) {
                    var tags = dock.getPersistentDataContainer();
                    if ((tags.has(IXIAN_OWNER) || MachineDock.machine(dock) || dock instanceof org.bukkit.block.Barrel animal && Livestock.kind(animal)!=null) && link.equals(tags.get(IXIAN_LINK, org.bukkit.persistence.PersistentDataType.STRING)))
                        return true;
                }
            }
        }
        return false;
    }

    private void remove(String key) {
        data.blocks.remove(key); data.dirty = true; signatures.remove(key);
        var l = displays.remove(key); if (l != null) l.forEach(this::kill);
    }
    private void kill(UUID id) { Entity en = Bukkit.getEntity(id); if (en != null) en.remove(); }

    @EventHandler(ignoreCancelled = true) public void piston(BlockPistonExtendEvent e) { for (Block b : e.getBlocks()) if (data.at(b) != null) { e.setCancelled(true); return; } }
    @EventHandler(ignoreCancelled = true) public void piston(BlockPistonRetractEvent e) { for (Block b : e.getBlocks()) if (data.at(b) != null) { e.setCancelled(true); return; } }
    @EventHandler(ignoreCancelled = true) public void explode(EntityExplodeEvent e) { e.blockList().removeIf(b -> data.at(b) != null); }
    @EventHandler(ignoreCancelled = true) public void explode(BlockExplodeEvent e) { e.blockList().removeIf(b -> data.at(b) != null); }

    // ---------- interaction ----------
    /** The wrench is built on a knowledge book, which vanilla consumes on right-click. Never let any right-click use it up. */
    @EventHandler(priority = EventPriority.LOWEST) public void wrenchNotConsumed(PlayerInteractEvent e) {
        var a = e.getAction(); if (a != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && a != org.bukkit.event.block.Action.RIGHT_CLICK_AIR) return;
        ItemStack held = e.getItem(); if (held == null || !StorageItems.WRENCH.equals(items.typeOf(held))) return;
        e.setUseItemInHand(Event.Result.DENY);
    }

    /** Wrench: left-click a storage block to open its panel (works on Bedrock, and picks the exact block when several are adjacent). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void wrench(PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.LEFT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        if (!StorageItems.WRENCH.equals(items.typeOf(e.getPlayer().getInventory().getItemInMainHand()))) return;
        var p = data.at(e.getClickedBlock()); if (p == null) return;
        e.setCancelled(true); panel(e.getPlayer(), e.getClickedBlock(), p);
    }
    // Right-click delegates to Paper so mining and wrench removal use the same protection and drop path.
    private final Map<UUID, Block> wrenchBreak = new HashMap<>();

    static boolean chestWrench(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        String namespace, key;
        if (item.getType() == Material.KNOWLEDGE_BOOK) {
            namespace = "dunechest";
            key = "storage_type";
        } else if (item.getType() == Material.SHEARS) {
            namespace = "dunerealms";
            key = "machine_supply";
        } else return false;
        return StorageItems.WRENCH.equals(item.getItemMeta().getPersistentDataContainer().get(
            new NamespacedKey(namespace, key), org.bukkit.persistence.PersistentDataType.STRING));
    }

    private void dismantleChest(Player player, Block block, StorageData.Placed chest) {
        if (!canUse(player, chest) || !canManage(player, chest)) {
            say(player, "You need an invitation to use this chest.");
            return;
        }
        if (chest.harvesterOutput) {
            say(player, "Dismantle the machine dock to remove its linked output.");
            return;
        }
        var id = player.getUniqueId();
        if (wrenchBreak.putIfAbsent(id, block) != null) return;
        try {
            player.breakBlock(block);
        } finally {
            wrenchBreak.remove(id);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST) public void wrenchNoBreak(BlockBreakEvent e) {
        if (e.getBlock().equals(wrenchBreak.get(e.getPlayer().getUniqueId()))) return;
        if (StorageItems.WRENCH.equals(items.typeOf(e.getPlayer().getInventory().getItemInMainHand())) && data.at(e.getBlock()) != null) e.setCancelled(true);
    }
    private void panel(Player pl, Block b, StorageData.Placed p) {
        String key = StorageData.key(b);
        switch (p.kind) {
            case ENDER_CHEST -> { if (!canUse(pl, p)) say(pl, "You need an invitation to use this chest."); else tuneMenu(pl, key); }
            case SPEED_HOPPER -> openFilter(pl, key, p);
            case AUTO_CRAFTER -> openRecipe(pl, key, p);
            case BEACON -> beaconMenu(pl, key);
        }
    }
    @EventHandler(priority = EventPriority.HIGH)
    public void paint(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getItem() == null
                || event.getItem().getType() != Material.BRUSH
                || !StorageItems.PAINTBRUSH.equals(items.typeOf(event.getItem()))) return;
        var player = event.getPlayer();
        var brush = player.getInventory().getItemInMainHand();
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR && player.isSneaking()) {
            event.setCancelled(true);
            items.setBrush(brush, null, "");
            player.getInventory().setItemInMainHand(brush);
            say(player, "Brush cleared.");
            return;
        }
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        var chest = data.at(event.getClickedBlock());
        if (chest != null && chest.kind == StorageData.Kind.SPEED_HOPPER) {
            event.setCancelled(true);
            if (!canManage(player, chest)) { say(player, "You cannot manage this hopper."); return; }
            if (player.isSneaking()) {
                var copy = new HopperFilter.Snapshot(chest.whitelist, chest.filter);
                String label = (copy.whitelist() ? "Whitelist" : "Blacklist") + " (" + copy.entries().size() + ")";
                items.setBrush(brush, null, label, copy);
                player.getInventory().setItemInMainHand(brush);
                say(player, "Copied hopper " + label);
                return;
            }
            var copy = items.brushFilter(brush);
            if (copy == null) { say(player, "Sneak + right-click a hopper to copy its filter first."); return; }
            if (!copy.fits(chest.tier)) {
                say(player, "This hopper holds " + HopperFilter.capacity(chest.tier)
                    + " filters. The brush has " + copy.entries().size() + ". Nothing changed.");
                return;
            }
            for (var viewer : Bukkit.getOnlinePlayers()) {
                var menu = menuOf(viewer.getOpenInventory());
                if (menu != null && menu.boundHopper == chest) {
                    say(player, "Close the hopper filter menu before pasting."); return;
                }
            }
            chest.filter = new ArrayList<>(copy.entries());
            chest.whitelist = copy.whitelist();
            data.dirty = true;
            say(player, "Applied hopper " + (chest.whitelist ? "whitelist" : "blacklist")
                + " (" + chest.filter.size() + " entries).");
            return;
        }
        if (chest == null || chest.kind != StorageData.Kind.ENDER_CHEST) return;
        event.setCancelled(true);
        var key = StorageData.key(event.getClickedBlock());
        if (!canTune(player, key, chest) || !player.getUniqueId().equals(chest.owner)) {
            say(player, "Use your own adjustable Ender Chest.");
            return;
        }
        if (player.isSneaking()) {
            if (chest.awaitingCode) { say(player, "No saved code to copy."); return; }
            items.setBrush(brush, chest.colors, describe(chest.colors));
            player.getInventory().setItemInMainHand(brush);
            say(player, "Copied " + describe(chest.colors));
            return;
        }
        var code = items.brushCode(brush);
        if (code == null) {
            say(player, "Sneak + right-click a chest to charge the brush.");
            return;
        }
        if (saveFrequency(player, key, chest, code))
            say(player, "Applied " + describe(code));
    }

    // Reserve placement before later container listeners can open a menu.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void attachHopper(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        var placed = data.at(event.getClickedBlock());
        if (placed != null && placed.kind == StorageData.Kind.ENDER_CHEST) placeHopper(event);
    }

    // All Ixian tiers use the vanilla hopper carrier. Let Paper handle facing, protection and cost.
    static boolean placeHopper(PlayerInteractEvent event) {
        var item = event.getItem();
        boolean hopper = item != null && item.getType() == Material.HOPPER;
        boolean offhandNext = event.getHand() == EquipmentSlot.HAND && (item == null || item.isEmpty())
            && event.getPlayer().getInventory().getItemInOffHand().getType() == Material.HOPPER;
        if (!hopper && !offhandNext) return false;
        // Sneaking already bypasses the container. Preserve native placement and protection decisions.
        if (event.getPlayer().isSneaking()) return true;
        event.setUseInteractedBlock(Event.Result.DENY);
        if (hopper && event.useItemInHand() != Event.Result.DENY) event.setUseItemInHand(Event.Result.ALLOW);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void interact(PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock(); var p = data.at(b); if (p == null) return;
        if (p.kind == StorageData.Kind.SPEED_HOPPER && !canManage(e.getPlayer(), p)) {
            e.setCancelled(true);
            return;
        }
        if (p.kind == StorageData.Kind.ENDER_CHEST && !p.voidRingChest && e.getHand() == EquipmentSlot.HAND
                && !e.getPlayer().isSneaking() && chestWrench(e.getItem())) {
            e.setCancelled(true);
            dismantleChest(e.getPlayer(), b, p);
            return;
        }
        if (p.kind == StorageData.Kind.ENDER_CHEST && placeHopper(e)) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player pl = e.getPlayer(); ItemStack hand = pl.getInventory().getItemInMainHand(); boolean sneak = pl.isSneaking();
        boolean empty = hand.getType().isAir() || (sneak && tool(hand.getType()) && !StorageItems.PAINTBRUSH.equals(items.typeOf(hand)));
        String key = StorageData.key(b);
        switch (p.kind) {
            case ENDER_CHEST -> {
                if (sneak && !empty) {
                    e.setUseInteractedBlock(Event.Result.DENY);
                    return;
                }
                e.setCancelled(true);
                if (!canUse(pl, p)) { say(pl, "You need an invitation to use this chest."); return; }
                if (!canManage(pl, p)) { openLinkedInventory(pl, p); return; }
                if (p.voidRingChest && (isDye(hand.getType()) || sneak)) {
                    say(pl, "Voidring frequency is fixed.");
                    return;
                }
                if (isDye(hand.getType()) && e.getBlockFace() == BlockFace.UP && e.getInteractionPoint() != null) {
                    int pad = StorageRules.padAt(front(b), e.getInteractionPoint().getX() - b.getX(), e.getInteractionPoint().getZ() - b.getZ());
                    if (changeColor(pl,key,p,pad,dyeIndex(hand.getType()))) say(pl, "Frequency: " + describe(p.colors));
                    return;
                }
                if (p.awaitingCode) { tuneMenu(pl, key); return; }
                if (sneak) { tuneMenu(pl, key); return; }
                openLinkedInventory(pl, p);
            }
            case SPEED_HOPPER -> {
                if (sneak && empty) { e.setCancelled(true); openFilter(pl, key, p); }
                else if (p.splitter && !sneak) { e.setCancelled(true); openSplit(pl,key,p); }
            }
            case AUTO_CRAFTER -> { if (sneak && !empty) return; e.setCancelled(true); openRecipe(pl, key, p); }
            case BEACON -> { if (sneak && !empty) return; e.setCancelled(true); beaconMenu(pl, key); }
        }
    }
    private String describe(int[] c) { return DyeColor.values()[c[0]].name() + " / " + DyeColor.values()[c[1]].name() + " / " + DyeColor.values()[c[2]].name(); }
    private void changed(String key, StorageData.Placed p) { data.dirty = true; signatures.remove(key); }

    // ---------- menus ----------
    private Inventory menu(String kind, String key, int size, String title) {
        var h = new Menu(kind, key); h.inventory = Bukkit.createInventory(h, size, Component.text(title)); return h.inventory;
    }
    private ItemStack icon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m); ItemMeta meta = i.getItemMeta(); meta.displayName(text(name, NamedTextColor.WHITE));
        meta.lore(Arrays.stream(lore).map(s -> text(s, NamedTextColor.GRAY)).toList()); i.setItemMeta(meta); return i;
    }
    // ---------- colour menu: the shared DuneMenus screen model (Java canvas, Bedrock form, dialog fallback) ----------
    @SuppressWarnings("deprecation")
    private ItemStack legacyIcon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m); ItemMeta meta = i.getItemMeta(); meta.setDisplayName(ChatColor.WHITE + name);
        meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList()); i.setItemMeta(meta); return i;
    }
    private static String colourName(int c) { String n = DyeColor.values()[StorageRules.wrap(c)].name().toLowerCase(Locale.ROOT).replace('_', ' '); return Character.toUpperCase(n.charAt(0)) + n.substring(1); }

    private static ChatColor chat(int c) {
        return switch (DyeColor.values()[StorageRules.wrap(c)]) {
            case WHITE -> ChatColor.WHITE; case ORANGE -> ChatColor.GOLD; case MAGENTA -> ChatColor.LIGHT_PURPLE; case LIGHT_BLUE -> ChatColor.AQUA;
            case YELLOW -> ChatColor.YELLOW; case LIME -> ChatColor.GREEN; case PINK -> ChatColor.LIGHT_PURPLE; case GRAY -> ChatColor.DARK_GRAY;
            case LIGHT_GRAY -> ChatColor.GRAY; case CYAN -> ChatColor.DARK_AQUA; case PURPLE -> ChatColor.DARK_PURPLE; case BLUE -> ChatColor.BLUE;
            case BROWN -> ChatColor.GOLD; case GREEN -> ChatColor.DARK_GREEN; case RED -> ChatColor.RED; case BLACK -> ChatColor.DARK_GRAY;
        };
    }
    private String coloured(int[] c) { return chat(c[0]) + colourName(c[0]) + ChatColor.GRAY + " \u00b7 " + chat(c[1]) + colourName(c[1]) + ChatColor.GRAY + " \u00b7 " + chat(c[2]) + colourName(c[2]); }

    void tuneMenu(Player pl, String key) {
        var p = data.blocks.get(key); if (p == null || p.kind != StorageData.Kind.ENDER_CHEST) return;
        if (!canUse(pl, p)) { say(pl, "You need an invitation to use this chest."); return; }
        if (!canManage(pl, p)) { openLinkedInventory(pl, p); return; }
        if (p.voidRingChest) { say(pl, "Voidring frequency is fixed."); return; }
        pickerMenu(pl, key, p, 0, p.colors.clone());
    }

    private void pickerMenu(Player pl, String key, StorageData.Placed p, int active, int[] draft) {
        if (!canTune(pl, key, p)) return;
        boolean matchingDock = matchesDock(pl, key, p, draft);
        Inventory model = Bukkit.createInventory(null, 27);
        Map<Integer, Runnable> actions = new HashMap<>();
        for (int i = 0; i < 3; i++) {
            final int pad = i;
            ItemStack swatch = legacyIcon(wool(draft[i]), ChatColor.GOLD + (i == active ? "> " : "") + "Pad " + (i + 1),
                chat(draft[i]) + colourName(draft[i]), i == active ? "Choose a dye below" : "Select this pad");
            if (i == active) swatch.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            model.setItem(i, swatch);
            actions.put(i, () -> pickerMenu(pl, key, p, pad, draft));
        }
        if (pl.getUniqueId().equals(p.owner) && pl.hasPermission("dunetekkit.chest.share")) {
            model.setItem(4, legacyIcon(Material.PLAYER_HEAD, ChatColor.GREEN + "Invite player",
                "Type a username in chat to allow deposits and withdrawals.", "Hopper access stays unchanged."));
            actions.put(4, () -> {
                if (!canTune(pl,key,p) || !pl.getUniqueId().equals(p.owner)) return;
                if (p.awaitingCode || !Arrays.equals(p.colors,draft)) { say(pl,"Apply the colours before inviting."); return; }
                var prompt = new Invite(key,p,p.colors.clone());
                UUID id = pl.getUniqueId();
                pl.closeInventory();
                invites.put(id,prompt);
                say(pl,"Type a player name in chat to grant chest access, or cancel. Expires in 60 seconds.");
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (invites.remove(id,prompt) && pl.isOnline()) say(pl,"Chest invitation expired.");
                },1200L);
            });
        }
        if (matchingDock) {
            boolean linked = !p.awaitingCode && Arrays.equals(p.colors, draft);
            model.setItem(5, legacyIcon(Material.LIME_CONCRETE, ChatColor.GREEN + (linked ? "Harvester linked" : "Apply to link harvester"),
                "Use your dock inventory."));
        }
        if (p.awaitingCode) model.setItem(6, legacyIcon(Material.GRAY_DYE, "Inactive", "Apply colours to activate storage."));
        else model.setItem(6, legacyIcon(Material.BARREL, ChatColor.AQUA + "Open storage", "Saved colours: " + coloured(p.colors), "Discards pending changes"));
        if (!p.awaitingCode) actions.put(6, () -> { if (canTune(pl, key, p)) openLinkedInventory(pl, p); });
        model.setItem(8, legacyIcon(Material.LIME_CONCRETE, ChatColor.GREEN + "Apply", coloured(draft),
            p.harvesterOutput ? "Links the dock to this frequency" : "Items stay on their original frequency"));
        actions.put(8, () -> {
            if (matchingDock != matchesDock(pl, key, p, draft)) {
                say(pl, "Dock changed. Check the frequency and apply again.");
                pickerMenu(pl, key, p, active, draft);
                return;
            }
            if (saveFrequency(pl, key, p, draft)) {
                say(pl, "Frequency: " + describe(p.colors));
                openLinkedInventory(pl, p);
            } else pickerMenu(pl, key, p, active, draft);
        });
        for (int c = 0; c < 16; c++) {
            final int colour = c;
            int slot = 9 + c + c / 8;
            ItemStack icon = legacyIcon(dye(c), chat(c) + colourName(c), "Set pad " + (active + 1));
            if (draft[active] == c) icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            model.setItem(slot, icon);
            actions.put(slot, () -> {
                int[] next = draft.clone();
                next[active] = colour;
                pickerMenu(pl, key, p, (active + 1) % 3, next);
            });
        }
        com.example.dunegui.NativeMenus.inventory(plugin, pl, "Ender Chest - Pad " + (active + 1), model, actions);
    }

    static String outlet(BlockFace direction) {
        return switch (direction) {
            case NORTH -> "↑ North (-Z)";
            case EAST -> "→ East (+X)";
            case SOUTH -> "↓ South (+Z)";
            case WEST -> "← West (-X)";
            default -> "⬇ Down (-Y)";
        };
    }

    static boolean tool(Material mat) {
        String id = mat.name();
        return id.endsWith("_PICKAXE") || id.endsWith("_AXE") || id.endsWith("_SWORD")
            || id.endsWith("_SHOVEL") || id.endsWith("_HOE") || id.endsWith("_SPEAR")
            || switch (mat) {
                case SHEARS, FISHING_ROD, TRIDENT, MACE, BOW, CROSSBOW, FLINT_AND_STEEL, BRUSH -> true;
                default -> false;
            };
    }

    private static final java.util.List<BlockFace> SIDES = java.util.List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST);
    private static BlockFace side(StorageData.Placed p, int index) {
        return SIDES.get((p.facing + (index == 0 ? 3 : 1)) % 4);
    }
    private static String splitLabel(StorageData.Placed p) {
        return "Left " + side(p,0) + " x" + p.left + " | Right " + side(p,1) + " x" + p.right;
    }
    private void openSplit(Player player,String key,StorageData.Placed p) {
        var inv = menu("split", key, 9, "Ixian Splitter MK 3");
        ((Menu)inv.getHolder()).boundHopper = p;
        inv.setItem(0,icon(Material.HOPPER,"Filters"));
        inv.setItem(6,icon(Material.CHEST,"Open storage"));
        inv.setItem(8,icon(Material.BARRIER,"Reset to 1 / 1"));
        drawSplit(inv,p);
        player.openInventory(inv);
    }
    private void drawSplit(Inventory inv, StorageData.Placed p) {
        for(int i=0;i<2;i++){
            int n=i==0?p.left:p.right;
            var button=icon(i==0?Material.LIGHT_BLUE_DYE:Material.ORANGE_DYE,
                (i==0?"Left ":"Right ")+side(p,i)+" x"+n,
                "Click with a stack to set its count", "Empty cursor: left +1, right -1");
            button.setAmount(n);
            inv.setItem(2+i,button);
        }
        inv.setItem(4,icon(Material.ARROW,splitLabel(p),"Waits if an output is blocked"));
    }

    private void openFilter(Player pl, String key, StorageData.Placed p) {
        if (!canManage(pl, p)) { say(pl, "Only the owner can change this hopper."); return; }
        int limit = HopperFilter.capacity(p.tier);
        int size = HopperFilter.menuSize(p.tier);
        Inventory inv = menu("filter", key, size, StorageItems.hopperName(p.tier));
        for (int i = 0; i < limit && i < p.filter.size(); i++) inv.setItem(i, HopperFilter.icon(p.filter.get(i)));
        for (int i = limit; i < size - 2; i++)
            inv.setItem(i, icon(Material.GRAY_STAINED_GLASS_PANE, " "));
        Location location = locate(key, p);
        if (location != null && location.isChunkLoaded()
                && location.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Hopper h)
            inv.setItem(size - 2, icon(Material.ARROW, p.splitter ? splitLabel(p) : "Output " + outlet(h.getFacing()),
                h.isEnabled() ? "Enabled" : "Locked by redstone", "Compass directions, north is up"));
        ((Menu) inv.getHolder()).boundHopper = p;
        inv.setItem(size - 3, icon(p.whitelist ? Material.LIME_DYE : Material.RED_DYE, p.whitelist ? "Whitelist" : "Blacklist", "Click to switch", "Empty filter accepts everything."));
        inv.setItem(size - 1, icon(Material.PAPER, "Click a slot with an item to set it", "Click with an empty cursor to clear"));
        pl.openInventory(inv);
    }
    /** Vanilla crafting-table window: slot 0 is the result, slots 1-9 the 3x3 grid. */
    private static int gridSlot(int g) { return g + 1; }
    private void openRecipe(Player pl, String key, StorageData.Placed p) {
        Menu holder = new Menu("recipe", key, p);
        InventoryView view = pl.openInventory(recipePreview(holder, pl.getWorld()));
        if (view != null && view.getType() == InventoryType.WORKBENCH) {
            recipeSessions.put(pl.getUniqueId(), new RecipeSession(view, holder));
        }
    }

    private Inventory recipePreview(Menu holder, World world) {
        StorageData.Placed placed = holder.recipeBlock;
        Inventory preview = Bukkit.createInventory(holder, InventoryType.WORKBENCH, Component.text(StorageItems.REPLICATOR_NAME));
        holder.inventory = preview;
        for (int g = 0; g < placed.recipe.length; g++) {
            ItemStack item = placed.recipe[g];
            preview.setItem(gridSlot(g), item == null ? null : item.clone());
        }
        previewRecipe(preview, world);
        return preview;
    }

    private void previewRecipe(Inventory inv, World w) {
        ItemStack[] m = new ItemStack[9]; for (int g = 0; g < 9; g++) m[g] = inv.getItem(gridSlot(g));
        Recipe r = Bukkit.getCraftingRecipe(m, w); inv.setItem(0, r == null ? null : r.getResult());
    }

    @EventHandler public void click(InventoryClickEvent e) {
        var top = e.getView().getTopInventory();
        if (top.getHolder() instanceof StorageData.FreqHolder) { data.dirty = true; return; }
        Menu m = menuOf(e.getView());
        if (m == null) return;
        int rawSlot = e.getRawSlot();
        if (rawSlot >= top.getSize()
                && e.getClickedInventory() != null
                && StorageRules.canUseRecipeCursor(e.getClick(), e.getAction())) {
            return;
        }
        e.setCancelled(true);
        var p = data.blocks.get(m.blockKey); if (p == null || !(e.getWhoClicked() instanceof Player pl)) return;
        if (rawSlot < 0 || rawSlot >= top.getSize()) return;
        int slot = e.getRawSlot(); ItemStack cursor = e.getCursor();
        switch (m.kind) {
            case "split" -> {
                if (m.boundHopper != p || !p.splitter || !canManage(pl,p)) return;
                if (slot == 0 || slot == 6) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!pl.isOnline() || pl.getOpenInventory().getTopInventory()!=top
                            || data.blocks.get(m.blockKey)!=p || !canManage(pl,p)) return;
                        var loc=locate(m.blockKey,p);
                        if(loc==null || !loc.isChunkLoaded() || !pl.getWorld().equals(loc.getWorld())
                            || pl.getLocation().distanceSquared(loc)>64) return;
                        if(slot==0) openFilter(pl,m.blockKey,p);
                        else if(loc.getBlock().getState(false) instanceof org.bukkit.block.Hopper h)
                            pl.openInventory(h.getInventory());
                    });
                    return;
                }
                if (!e.isLeftClick() && !e.isRightClick()) return;
                if(slot==8) { p.left=1; p.right=1; }
                else if(slot==2 || slot==3) {
                    int n=cursor!=null && !cursor.isEmpty()?cursor.getAmount():
                        (slot==2?p.left:p.right)+(e.isRightClick()?-1:1);
                    if(slot==2)p.left=Math.clamp(n,1,64); else p.right=Math.clamp(n,1,64);
                } else return;
                p.phase=0; data.dirty=true; drawSplit(top,p);
            }
            case "filter" -> {
                if (m.boundHopper != p || !canManage(pl, p)) return;
                if (slot >= 0 && slot < HopperFilter.capacity(p.tier)) { top.setItem(slot, cursor == null || cursor.getType().isAir() ? null : HopperFilter.icon(HopperFilter.key(cursor))); }
                if (slot == top.getSize() - 3) { p.whitelist = !p.whitelist; top.setItem(slot, icon(p.whitelist ? Material.LIME_DYE : Material.RED_DYE, p.whitelist ? "Whitelist" : "Blacklist", "Click to switch", "Empty filter accepts everything.")); data.dirty = true; }
            }
            case "recipe" -> {
                if (p != m.recipeBlock) return;
                for (int g = 0; g < 9; g++) if (slot == gridSlot(g)) { top.setItem(slot, cursor == null || cursor.getType().isAir() ? null : cursor.asOne()); previewRecipe(top, pl.getWorld()); }
            }
            default -> { }
        }
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (menuOf(e.getView()) == null) return;
        int size = e.getView().getTopInventory().getSize();
        if (e.getRawSlots().stream().anyMatch(slot -> slot < size)) e.setCancelled(true);
    }
    @EventHandler public void close(InventoryCloseEvent e) {
        var inv = e.getInventory();
        if (inv.getHolder() instanceof StorageData.FreqHolder) { data.dirty = true; signatures.clear(); return; }
        Menu m = menuOf(e.getView());
        if (m == null) return;
        recipeSessions.computeIfPresent(e.getPlayer().getUniqueId(),
                (id, session) -> session.view() == e.getView() ? null : session);
        var p = data.blocks.get(m.blockKey);
        if (m.recipeBlock != null) {
            saveRecipeAndClearPreview(inv, m.recipeBlock == p ? p : null);
            return;
        }
        if (p == null) return;
        if (m.kind.equals("filter") && m.boundHopper == p && e.getPlayer() instanceof Player user && canManage(user, p)) {
            p.filter = new ArrayList<>(); for (int i = 0; i < HopperFilter.capacity(p.tier); i++) { var s = inv.getItem(i); if (s != null && !s.getType().isAir()) HopperFilter.restore(p.filter, HopperFilter.iconKey(s), p.tier); }
            data.dirty = true;
        }
    }

    private void saveRecipeAndClearPreview(Inventory preview, StorageData.Placed target) {
        try {
            if (target == null) return;
            for (int g = 0; g < target.recipe.length; g++) {
                ItemStack item = preview.getItem(gridSlot(g));
                target.recipe[g] = item == null || item.isEmpty() ? null : item.asOne();
            }
            data.dirty = true;
        } finally {
            // Nothing in the recipe window is a real player item.
            preview.clear();
        }
    }

    // ---------- vanilla hopper interplay ----------
    @EventHandler(ignoreCancelled = true) public void move(InventoryMoveItemEvent e) {
        // Only our exact permission probe may pass. Third-party listeners still receive it.
        if (e == checkedTransfer) return;
        var init = data.at(e.getInitiator().getLocation()); if (init != null && init.kind == StorageData.Kind.SPEED_HOPPER) { e.setCancelled(true); return; }
        var src = data.at(e.getSource().getLocation()); var dst = data.at(e.getDestination().getLocation());
        if (src != null && (src.kind != StorageData.Kind.SPEED_HOPPER || src.owner != null)) e.setCancelled(true);
        if (dst != null && (dst.kind != StorageData.Kind.SPEED_HOPPER || !HopperFilter.accepts(dst.whitelist, dst.filter, e.getItem()))) e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true) public void pickup(InventoryPickupItemEvent e) {
        var p = data.at(e.getInventory().getLocation()); if (p != null && p.kind == StorageData.Kind.SPEED_HOPPER) e.setCancelled(true);
    }

    // ---------- engine ----------
    private void tick() {
        counter++;
        for (var en : new ArrayList<>(data.blocks.entrySet())) {
            var p = en.getValue(); Location loc = locate(en.getKey(), p); if (loc == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) continue;
            Block b = loc.getBlock();
            switch (p.kind) {
                // Keep the native hopper geometry so the visible spout always matches its output.
                case SPEED_HOPPER -> { if (b.getType() != Material.HOPPER) { remove(en.getKey()); continue; } hopper(b, p); if (p.splitter && counter % 25 == 0) splitterRim(en.getKey(), b); }
                case AUTO_CRAFTER -> { if (b.getType() != Material.CRAFTING_TABLE) { remove(en.getKey()); continue; } if (counter % 10 == 0) crafter(b, p); }
                case BEACON -> { if (b.getType() != Material.SEA_LANTERN) { remove(en.getKey()); continue; }
                    if (counter % 40 == 0) beaconPulse(b, p); if (counter % 25 == 0) beaconDisplay(en.getKey(), b); }
                case ENDER_CHEST -> { if (b.getType() != Material.BARREL && b.getType() != Material.ENDER_CHEST) { remove(en.getKey()); continue; } if (counter % 25 == 0) displays(en.getKey(), b, p); }
            }
        }
        if (counter % 300 == 0 && data.dirty) data.save();
    }

    private Inventory containerAt(Block b) {
        if (GuildCrates.isCrate(b)) return null;
        var p = data.at(b);
        if (p != null && p.kind == StorageData.Kind.ENDER_CHEST) return p.awaitingCode || p.voidRingChest ? null : data.inventory(freq(b.getWorld().getName(), p));
        if (p != null && p.kind == StorageData.Kind.AUTO_CRAFTER) return null;
        return b.getState(false) instanceof Container c ? c.getInventory() : null;
    }

    private Inventory hopperEndpoint(Block b, StorageData.Placed hopper) {
        var target = data.at(b);
        if (!StorageAccess.connects(hopper, target)) return null;
        if (target != null && target.kind == StorageData.Kind.SPEED_HOPPER
                && !Objects.equals(hopper.owner, target.owner)) return null;
        return containerAt(b);
    }

    private int pushSide(Block out, StorageData.Placed p, Inventory own, int amount, boolean down) {
        if (!out.getWorld().isChunkLoaded(out.getX()>>4,out.getZ()>>4)) return 0;
        var target=hopperEndpoint(out,p);
        if (target==null || !StorageRules.transferable(target.getType().name())) return 0;
        var receiver=data.at(out);
        return move(own,target,amount,s -> receiver==null || receiver.kind!=StorageData.Kind.SPEED_HOPPER
            || HopperFilter.accepts(receiver.whitelist,receiver.filter,s),down,false);
    }

    private void hopper(Block b, StorageData.Placed p) {
        p.cooldown -= 2; if (p.cooldown > 0) return;
        if (!(b.getBlockData() instanceof org.bukkit.block.data.type.Hopper hd) || !hd.isEnabled()) return;
        if (!(b.getState(false) instanceof org.bukkit.block.Hopper hs)) return;
        var tier = StorageRules.Tier.of(p.tier); Inventory own = hs.getInventory(); boolean moved = false;
        Block out = b.getRelative(hd.getFacing());
        if (p.splitter) {
            int before=p.phase;
            boolean[] pushed={false};
            p.phase=StorageRules.split(p.left,p.right,p.phase,tier.amount,(index,amount)->{
                int sent=pushSide(b.getRelative(side(p,index)),p,own,amount,false);
                if(sent>0)pushed[0]=true;
                return sent;
            });
            moved=pushed[0];
            if (moved || before!=p.phase) data.dirty=true;
        } else moved=pushSide(out,p,own,tier.amount,hd.getFacing()==BlockFace.DOWN)>0;
        Block above = b.getRelative(BlockFace.UP); Inventory source = hopperEndpoint(above, p);
        if (data.at(above) != null && data.at(above).splitter) { p.cooldown = tier.interval; return; }
        Predicate<ItemStack> ok = s -> HopperFilter.accepts(p.whitelist, p.filter, s);
        if (source != null && StorageRules.transferable(source.getType().name())) { if (move(source, own, tier.amount, ok, true, true) > 0) moved = true; }
        else if (source == null && suck(b, own, tier.amount, ok) > 0) moved = true;
        if (moved && (data.at(out) != null || data.at(above) != null)) data.dirty = true;
        p.cooldown = tier.interval;
    }

    /** The vanilla pickup area covers the hopper bowl and the block above. */
    private int suck(Block hopper, Inventory own, int max, Predicate<ItemStack> ok) {
        int moved = 0;
        BoundingBox area = new BoundingBox(hopper.getX(), hopper.getY() + 11.0 / 16, hopper.getZ(),
                hopper.getX() + 1, hopper.getY() + 2, hopper.getZ() + 1);
        for (Entity en : hopper.getWorld().getNearbyEntities(area, entity -> entity instanceof Item item && item.isValid())) {
            Item item = (Item) en; ItemStack s = item.getItemStack(); if (!ok.test(s)) continue;
            int take = Math.min(max - moved, s.getAmount()); ItemStack part = s.clone(); part.setAmount(take);
            var left = own.addItem(part); int done = take - (left.isEmpty() ? 0 : left.values().iterator().next().getAmount());
            if (done > 0) { s.setAmount(s.getAmount() - done); if (s.getAmount() <= 0) item.remove(); else item.setItemStack(s); moved += done; }
            if (moved >= max) break;
        }
        return moved;
    }

    /** Moves up to max items; returns how many moved. Furnaces are handled slot-correctly. */
    private static boolean hopperHasRoom(Inventory dst, ItemStack item) {
        if (dst.getType() != InventoryType.HOPPER || dst.firstEmpty() >= 0) return true;
        for (int slot = 0; slot < dst.getSize(); slot++) {
            var stack = dst.getItem(slot);
            if (stack == null || stack.isEmpty() || (stack.getType() == item.getType()
                    && stack.getAmount() < stack.getMaxStackSize() && stack.isSimilar(item))) return true;
        }
        return false;
    }

    private int move(Inventory src, Inventory dst, int max, Predicate<ItemStack> ok, boolean down, boolean pulling) {
        int moved = 0;
        for (int i = 0; i < src.getSize() && moved < max; i++) {
            ItemStack s = src.getItem(i); if (s == null || s.getType().isAir() || !ok.test(s)) continue;
            if (src instanceof FurnaceInventory && i != 2) continue;
            if (i < Transmutator.OUTPUT && Transmutator.isMachine(src)) continue;
            if (!BoxingMachine.canPull(src, s) || !BoxingMachine.canPush(dst, s)) continue;
            if (!hopperHasRoom(dst, s)) continue;
            int take = Math.min(max - moved, s.getAmount()); ItemStack part = s.clone(); part.setAmount(take);
            if (harvesterInventory(src) || harvesterInventory(dst) || Transmutator.isMachine(dst) || Transmutator.isMachine(src)) {
                var permission = new InventoryMoveItemEvent(src, part.clone(), dst, !pulling);
                var prior = checkedTransfer;
                checkedTransfer = permission;
                try { Bukkit.getPluginManager().callEvent(permission); }
                finally { checkedTransfer = prior; }
                if (permission.isCancelled() || !part.equals(permission.getItem())) continue;
            }
            int left = insert(dst, part, down);
            int done = take - left; if (done <= 0) continue;
            s.setAmount(s.getAmount() - done); src.setItem(i, s.getAmount() <= 0 ? null : s); moved += done;
        }
        return moved;
    }

    private boolean harvesterInventory(Inventory inventory) {
        var binding = data.at(inventory.getLocation());
        return binding != null && binding.harvesterOutput;
    }

    private int insert(Inventory dst, ItemStack part, boolean down) {
        if (Transmutator.isMachine(dst)) return Transmutator.insert(dst, part);
        if (dst instanceof FurnaceInventory f) {
            int slot = down ? 0 : 1; ItemStack cur = f.getItem(slot);
            if (cur == null || cur.getType().isAir()) { f.setItem(slot, part); return 0; }
            if (!cur.isSimilar(part)) return part.getAmount();
            int room = cur.getMaxStackSize() - cur.getAmount(), add = Math.min(room, part.getAmount()); cur.setAmount(cur.getAmount() + add); f.setItem(slot, cur); return part.getAmount() - add;
        }
        var left = dst.addItem(part); return left.isEmpty() ? 0 : left.values().iterator().next().getAmount();
    }

    private void crafter(Block b, StorageData.Placed p) {
        boolean any = false; for (ItemStack s : p.recipe) if (s != null) { any = true; break; } if (!any) return;
        for (var face : List.of(BlockFace.UP, BlockFace.DOWN)) {
            var endpoint = data.at(b.getRelative(face));
            if (endpoint != null && (endpoint.kind == StorageData.Kind.ENDER_CHEST || endpoint.kind == StorageData.Kind.SPEED_HOPPER)
                    && (p.owner == null || !p.owner.equals(endpoint.owner))) return;
        }
        Inventory src = containerAt(b.getRelative(BlockFace.UP)), dst = containerAt(b.getRelative(BlockFace.DOWN));
        if (src == null || dst == null || !StorageRules.transferable(src.getType().name()) || !StorageRules.transferable(dst.getType().name())) return;
        if (Transmutator.isMachine(src) || Transmutator.isMachine(dst)) return;
        if (BoxingMachine.isMachine(src) || BoxingMachine.isMachine(dst)) return;
        Recipe r = Bukkit.getCraftingRecipe(p.recipe.clone(), b.getWorld()); if (r == null) return;
        ItemStack[] ingredients = src.getStorageContents();
        ItemStack[] actualGrid = new ItemStack[p.recipe.length];
        int[] consumption = StorageRules.matchIngredients(p.recipe, ingredients, actualGrid, items::matchesCraftingIngredient);
        if (consumption == null) return;
        Recipe actual = Bukkit.getCraftingRecipe(actualGrid, b.getWorld());
        if (!(r instanceof Keyed expected) || !(actual instanceof Keyed matched)
                || !expected.getKey().equals(matched.getKey())) return;
        ItemStack result = actual.getResult().clone();
        gradeCreated(result);
        Inventory probe = Bukkit.createInventory(null, Math.min(54, Math.max(9, (dst.getSize() + 8) / 9 * 9)));
        for (int i = 0; i < dst.getSize() && i < probe.getSize(); i++) probe.setItem(i, dst.getItem(i));
        if (!probe.addItem(result.clone()).isEmpty()) return;
        for (int slot = 0; slot < consumption.length; slot++) {
            if (consumption[slot] == 0) continue;
            ItemStack stack = ingredients[slot];
            int remaining = stack.getAmount() - consumption[slot];
            src.setItem(slot, remaining == 0 ? null : stack.asQuantity(remaining));
        }
        dst.addItem(result); data.dirty = true;
    }


    // ---------- Dune Beacon: vanilla beacon rules without the beam or the sky requirement ----------
    private static final Set<Material> PAYMENT = Set.of(Material.IRON_INGOT, Material.GOLD_INGOT, Material.EMERALD, Material.DIAMOND, Material.NETHERITE_INGOT);
    private static PotionEffectType effect(String name) {
        return switch (name) { case "SPEED" -> PotionEffectType.SPEED; case "HASTE" -> PotionEffectType.HASTE; case "RESISTANCE" -> PotionEffectType.RESISTANCE;
            case "JUMP_BOOST" -> PotionEffectType.JUMP_BOOST; case "STRENGTH" -> PotionEffectType.STRENGTH; case "REGENERATION" -> PotionEffectType.REGENERATION; default -> null; };
    }
    private static String pretty(String name) { String n = name.toLowerCase(Locale.ROOT).replace('_', ' '); return Character.toUpperCase(n.charAt(0)) + n.substring(1); }
    private static Material effectIcon(String name) {
        return switch (name) { case "SPEED" -> Material.SUGAR; case "HASTE" -> Material.GOLDEN_PICKAXE; case "RESISTANCE" -> Material.IRON_CHESTPLATE;
            case "JUMP_BOOST" -> Material.RABBIT_FOOT; case "STRENGTH" -> Material.BLAZE_POWDER; default -> Material.GOLDEN_APPLE; };
    }
    /** Pyramid level 0-4 from the layers of beacon base blocks below, exactly like vanilla. */
    private int beaconLevel(Block b) {
        int level = 0;
        for (int layer = 1; layer <= 4; layer++) {
            int y = b.getY() - layer; if (y < b.getWorld().getMinHeight()) break;
            boolean full = true;
            for (int x = -layer; x <= layer && full; x++) for (int z = -layer; z <= layer; z++)
                if (!b.getWorld().isChunkLoaded((b.getX() + x) >> 4, (b.getZ() + z) >> 4)
                        || !Tag.BEACON_BASE_BLOCKS.isTagged(b.getWorld().getBlockAt(b.getX() + x, y, b.getZ() + z).getType())) { full = false; break; }
            if (!full) break; level = layer;
        }
        return level;
    }
    private void beaconPulse(Block b, StorageData.Placed p) {
        if (p.primary == null) return;
        int level = beaconLevel(b); if (!BeaconRules.validChoice(level, p.primary, p.secondary)) return;
        int range = BeaconRules.range(level), dur = BeaconRules.durationTicks(level);
        var primary = effect(p.primary); if (primary == null) return;
        int amp = BeaconRules.primaryAmplifier(level, p.primary, p.secondary); boolean regen = BeaconRules.regeneration(level, p.primary, p.secondary);
        BoundingBox area = new BoundingBox(b.getX() - range, b.getY() - range, b.getZ() - range,
                b.getX() + 1 + range, b.getY() + 1 + range + b.getWorld().getMaxHeight() - b.getWorld().getMinHeight(),
                b.getZ() + 1 + range);
        for (Player pl : b.getWorld().getPlayers()) {
            if (pl.getGameMode() == GameMode.SPECTATOR || !area.overlaps(pl.getBoundingBox())) continue;
            pl.addPotionEffect(new PotionEffect(primary, dur, amp, true, true, true));
            if (regen) pl.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, dur, 0, true, true, true));
        }
    }
    private void splitterRim(String key, Block b) {
        var ids = displays.get(key);
        if ("splitter".equals(signatures.get(key)) && ids != null && ids.size() == 1
                && Bukkit.getEntity(ids.get(0)) instanceof ItemDisplay existing && existing.isValid()) return;
        if (ids != null) ids.forEach(this::kill);
        var rim = new ItemStack(Material.HOPPER);
        rim.editMeta(meta -> meta.setItemModel(new NamespacedKey("dunerealms", "splitter_rim")));
        var display = b.getWorld().spawn(b.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, id -> {
            id.setPersistent(false);
            id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            id.setItemStack(rim);
        });
        displays.put(key, new ArrayList<>(List.of(display.getUniqueId())));
        signatures.put(key, "splitter");
    }

    private void beaconDisplay(String key, Block b) {
        String sig = "beacon"; var ids = displays.get(key);
        if (sig.equals(signatures.get(key)) && ids != null && ids.stream().allMatch(id -> { Entity en = Bukkit.getEntity(id); return en != null && en.isValid(); })) return;
        if (ids != null) ids.forEach(this::kill);
        var body = b.getWorld().spawn(b.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, id -> {
            id.setItemStack(items.create(StorageItems.BEACON, 1)); id.setPersistent(false); id.setBrightness(new Display.Brightness(15, 15)); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.002f, 1.002f, 1.002f), new AxisAngle4f()));
        });
        displays.put(key, new ArrayList<>(List.of(body.getUniqueId()))); signatures.put(key, sig);
    }
    private String payText() { return "Costs 1 iron ingot, gold ingot, emerald, diamond or netherite ingot"; }

    private void beaconMenu(Player pl, String key) {
        var p = data.blocks.get(key); if (p == null || p.kind != StorageData.Kind.BEACON) return;
        Block b = currentBeacon(pl, key, p);
        if (b == null) return;
        int level = beaconLevel(b);
        Inventory model = Bukkit.createInventory(null, 27); Map<Integer, Runnable> actions = new HashMap<>();
        String now = p.primary == null ? "No effect set" : pretty(p.primary) + (p.secondary == null ? "" : " + " + (p.secondary.equals(p.primary) ? "power II" : pretty(p.secondary)));
        model.setItem(4, legacyIcon(Material.SEA_LANTERN, StorageItems.POWERCORE_NAME, level == 0 ? "No pyramid below - build iron, gold, emerald, diamond or netherite blocks" : "Level " + level + " - range " + BeaconRules.range(level) + " blocks", now));
        var options = BeaconRules.primaries(level); int slot = 10;
        for (String name : options) { final String choice = name; int sl = slot++;
            model.setItem(sl, legacyIcon(effectIcon(name), pretty(name), level >= 4 ? "Choose, then pick a secondary" : "Click to set", level >= 4 ? "" : payText()));
            actions.put(sl, () -> { if (level >= 4) beaconSecondary(pl, key, p, choice); else beaconConfirm(pl, key, p, choice, null); });
        }
        com.example.dunegui.NativeMenus.inventory(plugin, pl, StorageItems.POWERCORE_NAME, model, actions);
    }
    private void beaconSecondary(Player pl, String key, StorageData.Placed expected, String primary) {
        Block block = currentBeacon(pl, key, expected);
        if (block == null) return;
        int level = beaconLevel(block);
        if (level < 4) { beaconMenu(pl, key); return; }
        Inventory model = Bukkit.createInventory(null, 27); Map<Integer, Runnable> actions = new HashMap<>();
        model.setItem(4, legacyIcon(effectIcon(primary), pretty(primary), "Pick the secondary effect", payText()));
        int slot = 10;
        for (String sec : BeaconRules.secondaries(level, primary)) { final String choice = sec; int sl = slot++;
            model.setItem(sl, legacyIcon(effectIcon(sec), sec.equals(primary) ? pretty(primary) + " II" : pretty(sec), "Click to set"));
            actions.put(sl, () -> beaconConfirm(pl, key, expected, primary, choice)); }
        model.setItem(slot, legacyIcon(Material.BARRIER, "No secondary", "Primary only"));
        actions.put(slot, () -> beaconConfirm(pl, key, expected, primary, null));
        com.example.dunegui.NativeMenus.inventory(plugin, pl, StorageItems.POWERCORE_NAME, model, actions);
    }
    private static boolean beaconPayment(ItemStack item) {
        if (item == null || item.isEmpty() || !PAYMENT.contains(item.getType())) return false;
        ItemMeta meta = item.getItemMeta();
        return !meta.hasDisplayName() && !meta.hasItemName() && !meta.hasItemModel()
                && !meta.hasCustomModelData() && !meta.hasEnchants()
                && BeaconRules.ordinaryPaymentMetadata(meta.getPersistentDataContainer().getKeys().stream()
                        .map(NamespacedKey::toString).collect(java.util.stream.Collectors.toSet()));
    }

    private Block currentBeacon(Player player, String key, StorageData.Placed expected) {
        if (data.blocks.get(key) != expected) return null;
        Location at = locate(key, expected);
        if (at == null || !at.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(at) > 64
                || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return null;
        Block block = at.getBlock();
        return block.getType() == Material.SEA_LANTERN ? block : null;
    }

    private void beaconConfirm(Player pl, String key, StorageData.Placed p, String primary, String secondary) {
        Block block = currentBeacon(pl, key, p);
        if (block == null) { say(pl, "This beacon is no longer in reach."); return; }
        int level = beaconLevel(block);
        if (!BeaconRules.validChoice(level, primary, secondary)) { say(pl, "That effect is not available at this beacon's level."); return; }
        if (pl.getGameMode() != GameMode.CREATIVE) {
            Inventory inventory = pl.getInventory();
            ItemStack[] slots = inventory.getStorageContents();
            int paymentSlot = 0;
            while (paymentSlot < slots.length) {
                ItemStack item = slots[paymentSlot];
                if (beaconPayment(item)) break;
                paymentSlot++;
            }
            if (paymentSlot == slots.length) { say(pl, payText() + "."); return; }
            ItemStack payment = slots[paymentSlot];
            inventory.setItem(paymentSlot, payment.getAmount() == 1 ? null : payment.asQuantity(payment.getAmount() - 1));
        }
        p.primary = primary; p.secondary = secondary; data.dirty = true;
        say(pl, StorageItems.POWERCORE_NAME + " set: " + pretty(primary) + (secondary == null ? "" : " + " + (secondary.equals(primary) ? "power II" : pretty(secondary))) + ".");
        beaconPulse(block, p);
    }

    // ---------- display entities (pads on top, most common item on the front) ----------
    private void displays(String key, Block b, StorageData.Placed p) {
        boolean barrel = b.getType() == Material.BARREL;
        BlockFace f = front(b);
        Inventory linked = p.awaitingCode ? null : data.inventory(freq(b.getWorld().getName(), p));
        Material common = linked == null ? null : StorageRules.mostCommon(Arrays.asList(linked.getContents()));
        String sig = f + "|" + p.awaitingCode + "|" + StorageRules.colorsToString(p.colors) + "|" + common;
        var ids = displays.get(key);
        if (sig.equals(signatures.get(key)) && ids != null && ids.stream().allMatch(id -> { Entity en = Bukkit.getEntity(id); return en != null && en.isValid(); })) return;
        if (ids != null) ids.forEach(this::kill);
        List<UUID> made = new ArrayList<>(); World w = b.getWorld();
        Location centre = b.getLocation().add(0.5, 0.5, 0.5);
        centre.setYaw(switch (f) { case WEST -> 90f; case NORTH -> 180f; case EAST -> -90f; default -> 0f; });
        var body = w.spawn(centre, ItemDisplay.class, id -> {
            ItemStack shell = p.voidRingChest ? voidChestItem() : items.create(StorageItems.ENDER, 1);
            if (barrel) {
                ItemMeta meta = shell.getItemMeta();
                meta.setItemModel(new NamespacedKey("dunerealms", "ender_chest_barrel_display"));
                shell.setItemMeta(meta);
            }
            id.setItemStack(shell); id.setPersistent(false); id.setBrightness(new Display.Brightness(15, 15)); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.01f, 1.01f, 1.01f), new AxisAngle4f()));
        });
        made.add(body.getUniqueId());
        for (int i = 0; i < (p.voidRingChest || p.awaitingCode ? 0 : 3); i++) {
            double[] c = StorageRules.padCentre(f, i); final int idx = i;
            float width = barrel ? 0.27f : 0.20f;
            float padY = barrel ? 1.012f : 0.879f;
            var d = w.spawn(b.getLocation(), BlockDisplay.class, bd -> {
                bd.setBlock(wool(p.colors[idx]).createBlockData()); bd.setPersistent(false); bd.setBrightness(new Display.Brightness(15, 15));
                bd.setTransformation(new Transformation(new Vector3f((float) (c[0] - width / 2), padY, (float) (c[1] - width / 2)),
                        new AxisAngle4f(), new Vector3f(width, barrel ? 0.05f : 0.035f, width), new AxisAngle4f()));
            });
            made.add(d.getUniqueId());
        }
        if (common != null) {
            double depth = barrel ? 0.52 : 0.45;
            Location at = b.getLocation().add(0.5 + f.getModX() * depth, barrel ? 0.55 : 0.30, 0.5 + f.getModZ() * depth);
            at.setYaw(switch (f) { case WEST -> 90f; case NORTH -> 180f; case EAST -> -90f; default -> 0f; });
            var d = w.spawn(at, ItemDisplay.class, id -> {
                id.setItemStack(new ItemStack(common)); id.setPersistent(false); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(barrel ? 0.45f : 0.32f), new AxisAngle4f()));
            });
            made.add(d.getUniqueId());
        }
        displays.put(key, made); signatures.put(key, sig);
    }

    /** Click-free way in for clients that cannot sneak-click: opens the settings of the storage block being looked at (within 5 blocks). */
    private void settingsAtCrosshair(Player pl) {
        Block b = pl.getTargetBlockExact(5); var p = b == null ? null : data.at(b);
        if (p == null) { say(pl, "Look at a DuneChest device within 5 blocks, or left-click it with a Wrench."); return; }
        panel(pl, b, p);
    }
    private record Invite(String key, StorageData.Placed chest, int[] colors) {}
    private final Map<UUID,Invite> invites = new java.util.concurrent.ConcurrentHashMap<>();

    @EventHandler public void leaveInvite(org.bukkit.event.player.PlayerQuitEvent e) {
        invites.remove(e.getPlayer().getUniqueId());
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void inviteName(io.papermc.paper.event.player.AsyncChatEvent event) {
        Player owner=event.getPlayer();
        Invite invite=invites.remove(owner.getUniqueId());
        if (invite==null || event.isCancelled()) return;
        event.setCancelled(true);
        event.viewers().clear();
        String name=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.originalMessage()).strip();
        Bukkit.getScheduler().runTask(plugin,()->{
            if (!owner.isOnline()) return;
            if (name.equalsIgnoreCase("cancel")) {say(owner,"Invitation cancelled.");return;}
            if (!name.matches("[.]?[a-zA-Z0-9_]{1,16}")) {say(owner,"Invalid username. No access granted.");return;}
            var chest=invite.chest();
            if (!canTune(owner,invite.key(),chest) || !owner.getUniqueId().equals(chest.owner)
                || !owner.hasPermission("dunetekkit.chest.share") || chest.awaitingCode
                || !Arrays.equals(invite.colors(),chest.colors)) {
                say(owner,"Chest changed or out of reach. No access granted.");return;
            }
            updateGuest(owner,locate(invite.key(),chest).getBlock(),chest,name,true);
        });
    }

    private void shareChest(Player owner, String[] args) {
        if (!owner.hasPermission("dunetekkit.chest.use") || !owner.hasPermission("dunetekkit.chest.share")) {
            say(owner, "You do not have permission to share Tekkit chests.");
            return;
        }
        Block block = owner.getTargetBlockExact(5);
        var placed = block == null ? null : data.at(block);
        if (placed == null || placed.kind != StorageData.Kind.ENDER_CHEST
            || placed.voidRingChest || !Objects.equals(placed.owner, owner.getUniqueId())) {
            say(owner, "Look at a Tekkit Ender Chest you own.");
            return;
        }
        if (placed.awaitingCode) { say(owner, "Set a colour code before sharing."); return; }
        if (args.length != 3 || !(args[1].equalsIgnoreCase("add") || args[1].equalsIgnoreCase("remove"))) {
            say(owner, "Use /dunetekkit chest add <username> or /dunetekkit chest remove <username>.");
            return;
        }
        updateGuest(owner,block,placed,args[2],args[1].equalsIgnoreCase("add"));
    }

    private void updateGuest(Player owner, Block block, StorageData.Placed placed, String name, boolean add) {
        OfflinePlayer guest = Bukkit.getPlayerExact(name);
        if (guest == null) guest = Bukkit.getOfflinePlayerIfCached(name);
        if (guest == null || guest.getUniqueId().equals(owner.getUniqueId())) {
            say(owner, "Choose another player who has joined before.");
            return;
        }
        UUID id = guest.getUniqueId();
        boolean updated = add ? placed.guests.add(id) : placed.guests.remove(id);
        if (!updated) {
            say(owner, add ? "That player already has access." : "That player has no access to this chest.");
            return;
        }
        data.dirty = true;
        data.save();
        if (data.dirty) {
            if (add) placed.guests.remove(id); else placed.guests.add(id);
            data.save();
            say(owner, "Could not save your chest access change.");
            return;
        }
        var online = guest.getPlayer();
        if (!add && online != null && online.getOpenInventory().getTopInventory().equals(
            data.inventory(freq(block.getWorld().getName(), placed)))) online.closeInventory();
        say(owner, (add ? "Chest access granted to " : "Chest access removed for ") + name + ".");
    }

    // ---------- /dunechest give ----------
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("chest") && s instanceof Player owner) { shareChest(owner, a); return true; }
        if (a.length >= 1 && a[0].equalsIgnoreCase("panel") && s instanceof Player pl) { settingsAtCrosshair(pl); return true; }
        if (!s.hasPermission("dune.admin")) { s.sendMessage("Look at a DuneChest device and use a Wrench or /dunechest panel."); return true; }
        if (a.length < 2 || !a[0].equalsIgnoreCase("give")) { s.sendMessage("/dunechest give <player> <ender|hopper1|hopper2|hopper3|splitter|crafter|wrench|beacon|brush|transporter_pad|transporter_console> [amount]"); return true; }
        Player t = Bukkit.getPlayerExact(a[1]); if (t == null || a.length < 3) { s.sendMessage("Player offline or missing item."); return true; }
        ItemStack item = switch (a[2].toLowerCase(Locale.ROOT)) { case "ender" -> items.create(StorageItems.ENDER, 1); case "brush", "paintbrush" -> items.create(StorageItems.PAINTBRUSH, 1); case "hopper1" -> items.create(StorageItems.HOPPER, 1);
            case "hopper2" -> items.create(StorageItems.HOPPER, 2); case "splitter" -> items.create(StorageItems.SPLITTER, 3); case "hopper3" -> items.create(StorageItems.HOPPER, 3); case "crafter" -> items.create(StorageItems.CRAFTER, 1); case "wrench" -> items.create(StorageItems.WRENCH, 1); case "beacon" -> items.create(StorageItems.BEACON, 1); case "transporter_pad", "pad" -> Transporter.padItem(); case "transporter_console", "console" -> Transporter.consoleItem(); default -> null; };
        if (item == null) { s.sendMessage("Unknown item."); return true; }
        int n = 1; try { if (a.length > 3) n = Math.max(1, Math.min(64, Integer.parseInt(a[3]))); } catch (NumberFormatException ignored) { }
        gradeCreated(item);
        item.setAmount(n); t.getInventory().addItem(item).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r)); s.sendMessage("Gave " + n + " " + a[2] + " to " + t.getName()); return true;
    }
}
