package dev.nexusstorage;

import java.util.*;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.type.EnderChest;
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
import org.bukkit.util.BoundingBox;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Custom storage blocks for NexusStorage, per world and without client mods: colour-coded Quantum Chests (a tagged barrel, vanilla
 * chests untouched), faster Turbo Hoppers with item filters, and Auto Fabricators. Vanilla barrels, hoppers and crafting tables
 * behave normally; only blocks placed from the custom items are tracked.
 */
public final class StorageModule implements Listener, CommandExecutor {
    private final JavaPlugin plugin; private final StorageData data; final StorageItems items;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Map<String, List<UUID>> displays = new HashMap<>(); private final Map<String, String> signatures = new HashMap<>();
    private int counter;

    /** Menu holder: kind is tune, filter or recipe; blockKey names the tracked block. */
    private static final class Menu implements InventoryHolder {
        final String kind, blockKey; Inventory inventory;
        Menu(String kind, String blockKey) { this.kind = kind; this.blockKey = blockKey; }
        @Override public Inventory getInventory() { return inventory; }
    }

    public StorageModule(JavaPlugin plugin) { this.plugin = plugin; this.data = new StorageData(plugin); this.items = new StorageItems(plugin); }

    public void start() {
        data.load(); items.registerRecipes();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 2L));
    }
    public void stop() { tasks.forEach(BukkitTask::cancel); displays.values().forEach(l -> l.forEach(this::kill)); displays.clear(); data.save(); }

    /** API for other plugins (shops, rewards): build a custom item by id (ender_chest, speed_hopper with tier 1-3, auto_crafter, stasis_beacon, calibrator). */
    public ItemStack issue(String id, int tier) { return items.create(id, tier); }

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
    private BlockFace front(Block b) { return b.getBlockData() instanceof EnderChest ec ? ec.getFacing() : BlockFace.SOUTH; }
    private String freq(StorageData.Placed p) { return StorageRules.frequency(p.colors, p.priv ? p.owner : null); }
    private boolean canUse(Player pl, StorageData.Placed p) { return !p.priv || p.owner == null || p.owner.equals(pl.getUniqueId()) || pl.hasPermission("nexusstorage.bypass"); }

    // ---------- crafting permission ----------
    @EventHandler public void prepareCraft(org.bukkit.event.inventory.PrepareItemCraftEvent e) {
        var r = e.getInventory().getResult(); if (r == null || items.typeOf(r) == null) return;
        if (e.getView().getPlayer() instanceof Player pl && !pl.hasPermission("nexusstorage.craft")) e.getInventory().setResult(null);
    }
    @EventHandler public void craft(org.bukkit.event.inventory.CraftItemEvent e) {
        if (items.typeOf(e.getRecipe().getResult()) == null) return;
        if (e.getWhoClicked() instanceof Player pl && !pl.hasPermission("nexusstorage.craft")) { e.setCancelled(true); say(pl, "You may not craft this."); }
    }

    // ---------- placing / breaking ----------
    @EventHandler(ignoreCancelled = true) public void place(BlockPlaceEvent e) {
        String id = items.typeOf(e.getItemInHand()); if (id == null) return;
        if (!e.getPlayer().hasPermission("nexusstorage.place")) { e.setCancelled(true); say(e.getPlayer(), "You may not place this."); return; }
        var p = items.toPlaced(e.getItemInHand(), e.getPlayer().getUniqueId());
        Block b = e.getBlockPlaced();
        if (p.kind == StorageData.Kind.ENDER_CHEST && b.getBlockData() instanceof EnderChest ec) {
            ec.setFacing(e.getPlayer().getFacing().getOppositeFace()); b.setBlockData(ec);
        }
        data.blocks.put(StorageData.key(b), p); data.dirty = true;
    }

    @EventHandler(ignoreCancelled = true) public void breakBlock(BlockBreakEvent e) {
        var p = data.at(e.getBlock()); if (p == null) return;
        e.setDropItems(false); String key = StorageData.key(e.getBlock());
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation().add(0.5, 0.5, 0.5), items.fromPlaced(p));
        remove(key);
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

    /** Calibrator: left-click a storage block to open its panel (works on Bedrock, and picks the exact block when several are adjacent). */
    @EventHandler(priority = EventPriority.HIGH) public void wrench(PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.LEFT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        if (!StorageItems.WRENCH.equals(items.typeOf(e.getPlayer().getInventory().getItemInMainHand()))) return;
        var p = data.at(e.getClickedBlock()); if (p == null) return;
        e.setCancelled(true);
        if (!e.getPlayer().hasPermission("nexusstorage.calibrator")) { say(e.getPlayer(), "You may not use the Calibrator."); return; }
        panel(e.getPlayer(), e.getClickedBlock(), p);
    }
    @EventHandler(priority = EventPriority.LOWEST) public void wrenchNoBreak(BlockBreakEvent e) {
        if (StorageItems.WRENCH.equals(items.typeOf(e.getPlayer().getInventory().getItemInMainHand())) && data.at(e.getBlock()) != null) e.setCancelled(true);
    }
    private void panel(Player pl, Block b, StorageData.Placed p) {
        String key = StorageData.key(b);
        switch (p.kind) {
            case ENDER_CHEST -> { if (!canUse(pl, p)) say(pl, "This Quantum Chest is private."); else tuneMenu(pl, key); }
            case SPEED_HOPPER -> openFilter(pl, key, p);
            case AUTO_CRAFTER -> openRecipe(pl, key, p);
            case BEACON -> beaconMenu(pl, key);
        }
    }
    @EventHandler public void interact(PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock(); var p = data.at(b); if (p == null) return;
        Player pl = e.getPlayer(); ItemStack hand = pl.getInventory().getItemInMainHand(); boolean empty = hand.getType().isAir(), sneak = pl.isSneaking();
        if (!pl.hasPermission("nexusstorage.use")) { e.setCancelled(true); say(pl, "You may not use this."); return; }
        String key = StorageData.key(b);
        switch (p.kind) {
            case ENDER_CHEST -> {
                if (sneak && !empty) return;
                e.setCancelled(true);
                if (!canUse(pl, p)) { say(pl, "This Quantum Chest is private."); return; }
                if (isDye(hand.getType()) && e.getBlockFace() == BlockFace.UP && e.getInteractionPoint() != null) {
                    int pad = StorageRules.padAt(front(b), e.getInteractionPoint().getX() - b.getX(), e.getInteractionPoint().getZ() - b.getZ());
                    p.colors[pad] = dyeIndex(hand.getType()); changed(key, p); say(pl, "Frequency: " + describe(p.colors)); return;
                }
                if (hand.getType() == Material.DIAMOND && pl.hasPermission("nexusstorage.private")) {
                    p.priv = !p.priv; p.owner = p.priv ? pl.getUniqueId() : null; changed(key, p);
                    say(pl, p.priv ? "Quantum Chest is now private to you." : "Quantum Chest is now shared."); return;
                }
                if (sneak) { tuneMenu(pl, key); return; }
                pl.openInventory(data.inventory(freq(p)));
            }
            case SPEED_HOPPER -> { if (sneak && empty) { e.setCancelled(true); openFilter(pl, key, p); } }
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
    // ---------- colour menu (centred chest GUI, updates in place) ----------
    @SuppressWarnings("deprecation")
    private ItemStack legacyIcon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m); ItemMeta meta = i.getItemMeta(); meta.setDisplayName(ChatColor.WHITE + name);
        meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList()); i.setItemMeta(meta); return i;
    }
    private static String colourName(int c) { String n = DyeColor.values()[StorageRules.wrap(c)].name().toLowerCase(Locale.ROOT).replace('_', ' '); return Character.toUpperCase(n.charAt(0)) + n.substring(1); }

    private void tuneMenu(Player pl, String key) {
        var p = data.blocks.get(key); if (p == null || p.kind != StorageData.Kind.ENDER_CHEST) return;
        if (!canUse(pl, p)) { say(pl, "This Quantum Chest is private."); return; }
        Inventory model = Bukkit.createInventory(null, 27); Map<Integer, Runnable> actions = new HashMap<>();
        model.setItem(4, legacyIcon(Material.ENDER_EYE, ChatColor.AQUA + "Frequency", describe(p.colors), p.priv ? "Private - only you can open it" : "Shared by every chest with this frequency"));
        int[] pads = {11, 13, 15};                                    // centred: columns 2, 4, 6
        for (int i = 0; i < 3; i++) { final int pad = i;
            model.setItem(pads[i], legacyIcon(wool(p.colors[i]), ChatColor.AQUA + "Pad " + (i + 1), colourName(p.colors[i]), "Click to change"));
            actions.put(pads[i], () -> pickerMenu(pl, key, pad)); }
        model.setItem(21, legacyIcon(Material.DIAMOND, p.priv ? ChatColor.YELLOW + "Private" : ChatColor.GREEN + "Shared", p.priv ? "Click to share it" : "Click to make it private"));
        actions.put(21, () -> {
            var q = data.blocks.get(key); if (q == null) return;
            if (!pl.hasPermission("nexusstorage.private")) { say(pl, "You may not make chests private."); return; }
            q.priv = !q.priv; q.owner = q.priv ? pl.getUniqueId() : null; changed(key, q); tuneMenu(pl, key); });
        model.setItem(23, legacyIcon(Material.ENDER_CHEST, ChatColor.AQUA + "Open storage", "27 slots shared by this frequency"));
        actions.put(23, () -> { var q = data.blocks.get(key); if (q != null && canUse(pl, q)) pl.openInventory(data.inventory(freq(q))); });
        MenuBridge.open(plugin, pl, "Quantum Chest", model, actions);
    }

    private void pickerMenu(Player pl, String key, int pad) {
        var p = data.blocks.get(key); if (p == null || !canUse(pl, p)) return;
        Inventory model = Bukkit.createInventory(null, 36); Map<Integer, Runnable> actions = new HashMap<>();
        model.setItem(4, legacyIcon(Material.ENDER_EYE, ChatColor.AQUA + "Pad " + (pad + 1), "Now: " + colourName(p.colors[pad]), "Pick a colour"));
        int[] slotOf = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 30, 32};   // 7 + 7 + 2, with Back centred between the last two
        for (int c = 0; c < 16; c++) { final int colour = c; int slot = slotOf[c]; boolean cur = p.colors[pad] == c;
            ItemStack icon = legacyIcon(dye(c), colourName(c) + (cur ? ChatColor.GREEN + " (current)" : ""), cur ? "Already set" : "Set pad " + (pad + 1) + " to this colour");
            if (cur) { ItemMeta m = icon.getItemMeta(); m.setEnchantmentGlintOverride(true); icon.setItemMeta(m); }
            model.setItem(slot, icon);
            actions.put(slot, () -> { var q = data.blocks.get(key); if (q == null) return; q.colors[pad] = colour; changed(key, q); tuneMenu(pl, key); });
        }
        model.setItem(31, legacyIcon(Material.ARROW, ChatColor.GRAY + "Back"));
        actions.put(31, () -> tuneMenu(pl, key));
        MenuBridge.open(plugin, pl, "Quantum Chest - Pad " + (pad + 1), model, actions);
    }

    private void openFilter(Player pl, String key, StorageData.Placed p) {
        Inventory inv = menu("filter", key, 9, "Hopper Filter");
        for (int i = 0; i < 5 && i < p.filter.size(); i++) inv.setItem(i, new ItemStack(p.filter.get(i)));
        inv.setItem(6, icon(p.whitelist ? Material.LIME_DYE : Material.RED_DYE, p.whitelist ? "Whitelist" : "Blacklist", "Click to switch", "Empty filter accepts everything."));
        inv.setItem(8, icon(Material.PAPER, "Click a slot with an item to set it", "Click with an empty cursor to clear"));
        pl.openInventory(inv);
    }
    /** A workbench-type view may not report our holder, so recipe screens are also tracked per player. */
    private final Map<UUID, Menu> recipeSessions = new HashMap<>();
    private Menu menuOf(InventoryView view, HumanEntity who) {
        if (view.getTopInventory().getHolder() instanceof Menu m) return m;
        return view.getType() == InventoryType.WORKBENCH ? recipeSessions.get(who.getUniqueId()) : null;
    }
    /** Vanilla crafting-table window: slot 0 is the result, slots 1-9 the 3x3 grid. */
    private static int gridSlot(int g) { return g + 1; }
    private void openRecipe(Player pl, String key, StorageData.Placed p) {
        var h = new Menu("recipe", key);
        Inventory inv = Bukkit.createInventory(h, InventoryType.WORKBENCH, Component.text("Auto Fabricator Recipe")); h.inventory = inv;
        for (int g = 0; g < 9; g++) inv.setItem(gridSlot(g), p.recipe[g] == null ? null : p.recipe[g].clone());
        previewRecipe(inv, pl.getWorld()); pl.openInventory(inv);
        if (pl.getOpenInventory().getType() == InventoryType.WORKBENCH) recipeSessions.put(pl.getUniqueId(), h);
    }
    private void previewRecipe(Inventory inv, World w) {
        ItemStack[] m = new ItemStack[9]; for (int g = 0; g < 9; g++) m[g] = inv.getItem(gridSlot(g));
        Recipe r = Bukkit.getCraftingRecipe(m, w); inv.setItem(0, r == null ? null : r.getResult());
    }

    @EventHandler public void click(InventoryClickEvent e) {
        var top = e.getView().getTopInventory();
        if (top.getHolder() instanceof StorageData.FreqHolder) { data.dirty = true; return; }
        Menu m = menuOf(e.getView(), e.getWhoClicked()); if (m == null) return;
        // Clicks in the player's own inventory must stay free so an item can be picked up onto the cursor; only the moves that
        // would push items into (or pull them out of) the template window are blocked.
        boolean inTop = e.getRawSlot() >= 0 && e.getRawSlot() < top.getSize();
        if (inTop || e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY || e.getAction() == InventoryAction.COLLECT_TO_CURSOR) e.setCancelled(true);
        var p = data.blocks.get(m.blockKey); if (p == null || !(e.getWhoClicked() instanceof Player pl)) return;
        if (e.getRawSlot() < 0 || e.getRawSlot() >= top.getSize()) return;
        int slot = e.getRawSlot(); ItemStack cursor = e.getCursor();
        switch (m.kind) {
            case "filter" -> {
                if (slot >= 0 && slot < 5) { top.setItem(slot, cursor == null || cursor.getType().isAir() ? null : new ItemStack(cursor.getType())); }
                if (slot == 6) { p.whitelist = !p.whitelist; top.setItem(6, icon(p.whitelist ? Material.LIME_DYE : Material.RED_DYE, p.whitelist ? "Whitelist" : "Blacklist", "Click to switch", "Empty filter accepts everything.")); data.dirty = true; }
            }
            case "recipe" -> {
                for (int g = 0; g < 9; g++) if (slot == gridSlot(g)) { top.setItem(slot, cursor == null || cursor.getType().isAir() ? null : cursor.asOne()); previewRecipe(top, pl.getWorld()); }
            }
            default -> { }
        }
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (menuOf(e.getView(), e.getWhoClicked()) == null) return;
        int size = e.getView().getTopInventory().getSize();
        if (e.getRawSlots().stream().anyMatch(sl -> sl < size)) e.setCancelled(true);   // dragging inside the player's own inventory stays free
    }
    @EventHandler public void close(InventoryCloseEvent e) {
        var inv = e.getInventory();
        if (inv.getHolder() instanceof StorageData.FreqHolder) { data.dirty = true; signatures.clear(); return; }
        Menu m = menuOf(e.getView(), e.getPlayer()); if (m == null) return; recipeSessions.remove(e.getPlayer().getUniqueId());
        var p = data.blocks.get(m.blockKey); if (p == null) return;
        if (m.kind.equals("filter")) {
            p.filter = new ArrayList<>(); for (int i = 0; i < 5; i++) { var s = inv.getItem(i); if (s != null && !s.getType().isAir() && !p.filter.contains(s.getType())) p.filter.add(s.getType()); }
            data.dirty = true;
        } else if (m.kind.equals("recipe")) {
            for (int g = 0; g < 9; g++) { var s = inv.getItem(gridSlot(g)); p.recipe[g] = s == null || s.getType().isAir() ? null : s.asOne(); }
            data.dirty = true;
            // The grid only holds template copies: clear it so the vanilla window cannot hand them back to the player.
            for (int i = 0; i < 10; i++) inv.setItem(i, null);
        }
    }

    // ---------- vanilla hopper interplay ----------
    @EventHandler(ignoreCancelled = true) public void move(InventoryMoveItemEvent e) {
        var init = data.at(e.getInitiator().getLocation()); if (init != null && init.kind == StorageData.Kind.SPEED_HOPPER) { e.setCancelled(true); return; }
        var src = data.at(e.getSource().getLocation()); var dst = data.at(e.getDestination().getLocation());
        if (src != null && src.kind != StorageData.Kind.SPEED_HOPPER) e.setCancelled(true);
        if (dst != null && (dst.kind != StorageData.Kind.SPEED_HOPPER || !StorageRules.accepts(dst.whitelist, dst.filter, e.getItem().getType()))) e.setCancelled(true);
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
                case SPEED_HOPPER -> { if (b.getType() != Material.HOPPER) { remove(en.getKey()); continue; } hopper(b, p); if (counter % 25 == 0) hopperDisplay(en.getKey(), b, p); }
                case AUTO_CRAFTER -> { if (b.getType() != Material.CRAFTING_TABLE) { remove(en.getKey()); continue; } if (counter % 10 == 0) crafter(b, p); }
                case BEACON -> { if (b.getType() != Material.SEA_LANTERN) { remove(en.getKey()); continue; }
                    if (counter % 80 == 0) beaconPulse(b, p); if (counter % 25 == 0) beaconDisplay(en.getKey(), b); }
                case ENDER_CHEST -> { if (b.getType() != Material.ENDER_CHEST && b.getType() != Material.BARREL) { remove(en.getKey()); continue; } if (counter % 25 == 0) displays(en.getKey(), b, p); }
            }
        }
        if (counter % 300 == 0 && data.dirty) data.save();
    }

    private Inventory containerAt(Block b) {
        var p = data.at(b);
        if (p != null && p.kind == StorageData.Kind.ENDER_CHEST) return data.inventory(freq(p));
        if (p != null && p.kind == StorageData.Kind.AUTO_CRAFTER) return null;
        return b.getState(false) instanceof Container c ? c.getInventory() : null;
    }

    private void hopper(Block b, StorageData.Placed p) {
        p.cooldown -= 2; if (p.cooldown > 0) return;
        if (!(b.getBlockData() instanceof org.bukkit.block.data.type.Hopper hd) || !hd.isEnabled()) return;
        if (!(b.getState(false) instanceof org.bukkit.block.Hopper hs)) return;
        var tier = StorageRules.Tier.of(p.tier); Inventory own = hs.getInventory(); boolean moved = false;
        Block out = b.getRelative(hd.getFacing()); Inventory target = containerAt(out);
        if (target != null && StorageRules.transferable(target.getType().name()) && move(own, target, tier.amount, s -> true, hd.getFacing() == BlockFace.DOWN, false) > 0) moved = true;
        Block above = b.getRelative(BlockFace.UP); Inventory source = containerAt(above);
        Predicate<ItemStack> ok = s -> StorageRules.accepts(p.whitelist, p.filter, s.getType());
        if (source != null && StorageRules.transferable(source.getType().name())) { if (move(source, own, tier.amount, ok, true, true) > 0) moved = true; }
        else if (source == null) { if (suck(b, own, tier.amount, ok) > 0) moved = true; }
        if (moved && (data.at(out) != null || data.at(above) != null)) data.dirty = true;
        p.cooldown = tier.interval;
    }

    /** Vanilla pickup area: the hopper's bowl plus the block above it (x 0-1, y 11/16 to 2, z 0-1). */
    private int suck(Block hopper, Inventory own, int max, Predicate<ItemStack> ok) {
        int moved = 0;
        var area = new BoundingBox(hopper.getX(), hopper.getY() + 0.6875, hopper.getZ(), hopper.getX() + 1, hopper.getY() + 2, hopper.getZ() + 1);
        for (Entity en : hopper.getWorld().getNearbyEntities(area, x -> x instanceof Item it && it.isValid())) {
            Item item = (Item) en; ItemStack s = item.getItemStack(); if (!ok.test(s)) continue;
            int take = Math.min(max - moved, s.getAmount()); ItemStack part = s.clone(); part.setAmount(take);
            var left = own.addItem(part); int done = take - (left.isEmpty() ? 0 : left.values().iterator().next().getAmount());
            if (done > 0) { s.setAmount(s.getAmount() - done); if (s.getAmount() <= 0) item.remove(); else item.setItemStack(s); moved += done; }
            if (moved >= max) break;
        }
        return moved;
    }

    /** Moves up to max items; returns how many moved. Furnaces are handled slot-correctly. */
    private int move(Inventory src, Inventory dst, int max, Predicate<ItemStack> ok, boolean down, boolean pulling) {
        int moved = 0;
        for (int i = 0; i < src.getSize() && moved < max; i++) {
            ItemStack s = src.getItem(i); if (s == null || s.getType().isAir() || !ok.test(s)) continue;
            if (src instanceof FurnaceInventory && i != 2) continue;
            int take = Math.min(max - moved, s.getAmount()); ItemStack part = s.clone(); part.setAmount(take);
            int left = insert(dst, part, down);
            int done = take - left; if (done <= 0) continue;
            s.setAmount(s.getAmount() - done); src.setItem(i, s.getAmount() <= 0 ? null : s); moved += done;
        }
        return moved;
    }

    private int insert(Inventory dst, ItemStack part, boolean down) {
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
        Inventory src = containerAt(b.getRelative(BlockFace.UP)), dst = containerAt(b.getRelative(BlockFace.DOWN));
        if (src == null || dst == null || !StorageRules.transferable(src.getType().name()) || !StorageRules.transferable(dst.getType().name())) return;
        Recipe r = Bukkit.getCraftingRecipe(p.recipe.clone(), b.getWorld()); if (r == null) return;
        // Pick real stacks from the source for every template slot: exact matches (same item data) first, then same material.
        // The picked stacks are what gets validated against the recipe and what gets consumed, so a plain item can never stand in
        // for a custom one (e.g. a vanilla hopper for a Turbo Hopper tier I/II in the tier-upgrade recipes).
        ItemStack[] matrix = new ItemStack[9]; int[] picked = new int[9], used = new int[src.getSize()];
        for (int i = 0; i < 9; i++) {
            ItemStack t = p.recipe[i]; if (t == null) continue;
            int pick = -1;
            for (int pass = 0; pass < 2 && pick < 0; pass++)
                for (int j = 0; j < src.getSize(); j++) {
                    ItemStack st = src.getItem(j);
                    if (st == null || st.getAmount() - used[j] < 1) continue;
                    if (pass == 0 ? !st.isSimilar(t) : st.getType() != t.getType()) continue;
                    pick = j; break;
                }
            if (pick < 0) return;
            used[pick]++; picked[i] = pick; ItemStack one = src.getItem(pick).clone(); one.setAmount(1); matrix[i] = one;
        }
        Recipe actual = Bukkit.getCraftingRecipe(matrix, b.getWorld());
        if (actual == null || !(actual instanceof Keyed ak) || !(r instanceof Keyed rk) || !ak.getKey().equals(rk.getKey())) return;
        ItemStack result = actual.getResult().clone();
        Inventory probe = Bukkit.createInventory(null, Math.min(54, Math.max(9, (dst.getSize() + 8) / 9 * 9)));
        for (int i = 0; i < dst.getSize() && i < probe.getSize(); i++) probe.setItem(i, dst.getItem(i));
        if (!probe.addItem(result.clone()).isEmpty()) return;
        for (int i = 0; i < 9; i++) if (matrix[i] != null) {
            ItemStack st = src.getItem(picked[i]); if (st == null) continue;
            if (st.getAmount() <= 1) src.setItem(picked[i], null); else { st.setAmount(st.getAmount() - 1); src.setItem(picked[i], st); }
        }
        dst.addItem(result); data.dirty = true;
    }


    // ---------- Stasis Beacon: vanilla beacon rules without the beam or the sky requirement ----------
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
                if (!Tag.BEACON_BASE_BLOCKS.isTagged(b.getWorld().getBlockAt(b.getX() + x, y, b.getZ() + z).getType())) { full = false; break; }
            if (!full) break; level = layer;
        }
        return level;
    }
    private void beaconPulse(Block b, StorageData.Placed p) {
        if (p.primary == null) return;
        int level = beaconLevel(b); if (!BeaconRules.validChoice(level, p.primary, p.secondary)) return;
        int range = BeaconRules.range(level), dur = BeaconRules.durationTicks(level) + 80;
        var primary = effect(p.primary); if (primary == null) return;
        int amp = BeaconRules.primaryAmplifier(level, p.primary, p.secondary); boolean regen = BeaconRules.regeneration(level, p.primary, p.secondary);
        double cx = b.getX() + 0.5, cz = b.getZ() + 0.5;
        for (Player pl : b.getWorld().getPlayers()) {
            Location l = pl.getLocation(); if (Math.abs(l.getX() - cx) > range + 0.5 || Math.abs(l.getZ() - cz) > range + 0.5) continue;
            pl.addPotionEffect(new PotionEffect(primary, dur, amp, true, true, true));
            if (regen) pl.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, dur, 0, true, true, true));
        }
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
        Block b = locate(key, p).getBlock(); int level = beaconLevel(b);
        Inventory model = Bukkit.createInventory(null, 27); Map<Integer, Runnable> actions = new HashMap<>();
        String now = p.primary == null ? "No effect set" : pretty(p.primary) + (p.secondary == null ? "" : " + " + (p.secondary.equals(p.primary) ? "power II" : pretty(p.secondary)));
        model.setItem(4, legacyIcon(Material.SEA_LANTERN, "Stasis Beacon", level == 0 ? "No pyramid below - build iron, gold, emerald, diamond or netherite blocks" : "Level " + level + " - range " + BeaconRules.range(level) + " blocks", now));
        var options = BeaconRules.primaries(level); int[] cols = MenuBridge.centred(options.size()); int idx = 0;
        for (String name : options) { final String choice = name; int sl = 9 + cols[idx++];
            model.setItem(sl, legacyIcon(effectIcon(name), pretty(name), level >= 4 ? "Choose, then pick a secondary" : "Click to set", level >= 4 ? "" : payText()));
            actions.put(sl, () -> { if (level >= 4) beaconSecondary(pl, key, choice, level); else beaconConfirm(pl, key, choice, null); });
        }
        MenuBridge.open(plugin, pl, "Stasis Beacon", model, actions);
    }
    private void beaconSecondary(Player pl, String key, String primary, int level) {
        Inventory model = Bukkit.createInventory(null, 27); Map<Integer, Runnable> actions = new HashMap<>();
        model.setItem(4, legacyIcon(effectIcon(primary), pretty(primary), "Pick the secondary effect", payText()));
        var secs = BeaconRules.secondaries(level, primary); int[] cols = MenuBridge.centred(secs.size() + 1); int idx = 0;
        for (String sec : secs) { final String choice = sec; int sl = 9 + cols[idx++];
            model.setItem(sl, legacyIcon(effectIcon(sec), sec.equals(primary) ? pretty(primary) + " II" : pretty(sec), "Click to set"));
            actions.put(sl, () -> beaconConfirm(pl, key, primary, choice)); }
        int none = 9 + cols[idx]; model.setItem(none, legacyIcon(Material.BARRIER, "No secondary", "Primary only"));
        actions.put(none, () -> beaconConfirm(pl, key, primary, null));
        MenuBridge.open(plugin, pl, "Stasis Beacon", model, actions);
    }
    private void beaconConfirm(Player pl, String key, String primary, String secondary) {
        var p = data.blocks.get(key); if (p == null || p.kind != StorageData.Kind.BEACON) return;
        int level = beaconLevel(locate(key, p).getBlock());
        if (!BeaconRules.validChoice(level, primary, secondary)) { say(pl, "That effect is not available at this beacon's level."); return; }
        if (pl.getGameMode() != GameMode.CREATIVE) {
            ItemStack pay = null; for (ItemStack st : pl.getInventory().getContents()) if (st != null && PAYMENT.contains(st.getType()) && !st.hasItemMeta()) { pay = st; break; }
            if (pay == null) { say(pl, payText() + "."); return; }
            pay.setAmount(pay.getAmount() - 1);
        }
        p.primary = primary; p.secondary = secondary; data.dirty = true;
        say(pl, "Beacon set: " + pretty(primary) + (secondary == null ? "" : " + " + (secondary.equals(primary) ? "power II" : pretty(secondary))) + ".");
        beaconPulse(locate(key, p).getBlock(), p);
    }

    // ---------- display entities (pads on top, most common item on the front) ----------
    /** Custom-model overlay (scaled 1.01) over the vanilla hopper so Turbo Hoppers look distinct; spout follows the hopper's facing. */
    private void hopperDisplay(String key, Block b, StorageData.Placed p) {
        BlockFace face = b.getBlockData() instanceof org.bukkit.block.data.type.Hopper h ? h.getFacing() : BlockFace.DOWN;
        String sig = face + "|" + p.tier;
        var ids = displays.get(key);
        if (sig.equals(signatures.get(key)) && ids != null && ids.stream().allMatch(id -> { Entity en = Bukkit.getEntity(id); return en != null && en.isValid(); })) return;
        if (ids != null) ids.forEach(this::kill);
        boolean side = face != BlockFace.DOWN;
        Location centre = b.getLocation().add(0.5, 0.5, 0.5);
        centre.setYaw(switch (face) { case WEST -> 90f; case NORTH -> 180f; case EAST -> -90f; default -> 0f; });
        var body = b.getWorld().spawn(centre, ItemDisplay.class, id -> {
            id.setItemStack(items.hopperDisplayItem(p.tier, side)); id.setPersistent(false); id.setBrightness(new Display.Brightness(15, 15)); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.01f, 1.01f, 1.01f), new AxisAngle4f()));
        });
        displays.put(key, new ArrayList<>(List.of(body.getUniqueId()))); signatures.put(key, sig);
    }

    private void displays(String key, Block b, StorageData.Placed p) {
        BlockFace f = front(b); Material common = StorageRules.mostCommon(Arrays.asList(data.inventory(freq(p)).getContents()));
        String sig = f + "|" + StorageRules.colorsToString(p.colors) + "|" + common;
        var ids = displays.get(key);
        if (sig.equals(signatures.get(key)) && ids != null && ids.stream().allMatch(id -> { Entity en = Bukkit.getEntity(id); return en != null && en.isValid(); })) return;
        if (ids != null) ids.forEach(this::kill);
        List<UUID> made = new ArrayList<>(); World w = b.getWorld();
        Location centre = b.getLocation().add(0.5, 0.5, 0.5);
        centre.setYaw(switch (f) { case WEST -> 90f; case NORTH -> 180f; case EAST -> -90f; default -> 0f; });
        var body = w.spawn(centre, ItemDisplay.class, id -> {
            id.setItemStack(items.create(StorageItems.ENDER, 1)); id.setPersistent(false); id.setBrightness(new Display.Brightness(15, 15)); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.01f, 1.01f, 1.01f), new AxisAngle4f()));
        });
        made.add(body.getUniqueId());
        for (int i = 0; i < 3; i++) {
            double[] c = StorageRules.padCentre(f, i); final int idx = i;
            var d = w.spawn(b.getLocation(), BlockDisplay.class, bd -> {
                bd.setBlock(wool(p.colors[idx]).createBlockData()); bd.setPersistent(false); bd.setBrightness(new Display.Brightness(15, 15));
                bd.setTransformation(new Transformation(new Vector3f((float) (c[0] - 0.1), 0.879f, (float) (c[1] - 0.1)), new AxisAngle4f(), new Vector3f(0.2f, 0.035f, 0.2f), new AxisAngle4f()));
            });
            made.add(d.getUniqueId());
        }
        if (common != null) {
            Location at = b.getLocation().add(0.5 + f.getModX() * 0.45, 0.30, 0.5 + f.getModZ() * 0.45);
            at.setYaw(switch (f) { case WEST -> 90f; case NORTH -> 180f; case EAST -> -90f; default -> 0f; });
            var d = w.spawn(at, ItemDisplay.class, id -> {
                id.setItemStack(new ItemStack(common)); id.setPersistent(false); id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                id.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.32f, 0.32f, 0.32f), new AxisAngle4f()));
            });
            made.add(d.getUniqueId());
        }
        displays.put(key, made); signatures.put(key, sig);
    }

    /** Click-free way in for clients that cannot sneak-click: opens the settings of the storage block being looked at (within 5 blocks). */
    private void settingsAtCrosshair(Player pl) {
        Block b = pl.getTargetBlockExact(5); var p = b == null ? null : data.at(b);
        if (p == null) { say(pl, "Look at a Quantum Chest or Turbo Hopper (within 5 blocks), or left-click it with a Calibrator."); return; }
        panel(pl, b, p);
    }
    // ---------- /nexus give ----------
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("panel") && s instanceof Player pl) { if (pl.hasPermission("nexusstorage.panel")) settingsAtCrosshair(pl); else say(pl, "No permission."); return true; }
        if (!s.hasPermission("nexusstorage.admin")) { s.sendMessage("Look at a Quantum Chest or Turbo Hopper and use a Calibrator or /nexus panel."); return true; }
        if (a.length < 2 || !a[0].equalsIgnoreCase("give")) { s.sendMessage("/nexus give <player> <ender|hopper1|hopper2|hopper3|crafter|wrench> [amount]"); return true; }
        Player t = Bukkit.getPlayerExact(a[1]); if (t == null || a.length < 3) { s.sendMessage("Player offline or missing item."); return true; }
        ItemStack item = switch (a[2].toLowerCase(Locale.ROOT)) { case "ender" -> items.create(StorageItems.ENDER, 1); case "hopper1" -> items.create(StorageItems.HOPPER, 1);
            case "hopper2" -> items.create(StorageItems.HOPPER, 2); case "hopper3" -> items.create(StorageItems.HOPPER, 3); case "crafter" -> items.create(StorageItems.CRAFTER, 1); case "calibrator" -> items.create(StorageItems.WRENCH, 1); case "beacon" -> items.create(StorageItems.BEACON, 1); default -> null; };
        if (item == null) { s.sendMessage("Unknown item."); return true; }
        int n = 1; try { if (a.length > 3) n = Math.max(1, Math.min(64, Integer.parseInt(a[3]))); } catch (NumberFormatException ignored) { }
        item.setAmount(n); t.getInventory().addItem(item).values().forEach(r -> t.getWorld().dropItemNaturally(t.getLocation(), r)); s.sendMessage("Gave " + n + " " + a[2] + " to " + t.getName()); return true;
    }
}
