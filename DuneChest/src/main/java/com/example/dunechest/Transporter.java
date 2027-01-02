package com.example.dunechest;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.io.IOException;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Lectern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Transporter pads and control console (same-world only).
 *
 * <p>A player may register up to {@link #maxPads()} pads per world (default 16) and name each one. Stand on a pad, use a
 * console you own and pick another pad from the DuneGUI menu: after a short energising delay the player is beamed to that
 * pad. Pads are plain chiseled polished blackstone registered in {@code transporter.yml}; the console is a lectern whose tile
 * entity stores the owner. Visuals are vanilla block displays and particles, so no new resource pack is needed.
 */
final class Transporter implements Listener {
    static final NamespacedKey PAD_ID = new NamespacedKey("dunetekkit", "transporter_pad");
    static final NamespacedKey CONSOLE_ID = new NamespacedKey("dunetekkit", "transporter_console");
    private static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "transporter_owner");
    private static final NamespacedKey DISPLAY = new NamespacedKey("dunetekkit", "transporter_display");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final NamespacedKey ENGINE_ID = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey LEGACY_ID = new NamespacedKey("dunerealms", "item");
    static final String PERMISSION_USE = "dunetekkit.transport.use";
    static final String PERMISSION_ADMIN = "dunetekkit.transport.admin";
    static final int DEFAULT_MAX = 16;
    static final int NAME_MAX = 24;
    /** 16 pad buttons laid out 4x4 in the left half of a 5-row menu. */
    static final int[] PAD_SLOTS = {1, 2, 3, 4, 10, 11, 12, 13, 19, 20, 21, 22, 28, 29, 30, 31};
    private static final int RENAME_MODE = 6, INFO = 15, HELP = 24, STATUS = 33;

    record Pos(UUID world, int x, int y, int z) {
        static Pos of(Block b) { return new Pos(b.getWorld().getUID(), b.getX(), b.getY(), b.getZ()); }
    }
    record Ref(UUID owner, int slot) {}
    static final class Pad {
        final int slot; final int x, y, z; String name;
        Pad(int slot, int x, int y, int z, String name) { this.slot = slot; this.x = x; this.y = y; this.z = z; this.name = name; }
    }
    private static final class Beam {
        final Player player; final UUID owner; final Pos origin; final Pos target; final Location start; int ticks;
        BlockDisplay column;
        Beam(Player player, UUID owner, Pos origin, Pos target, Location start, int ticks) {
            this.player = player; this.owner = owner; this.origin = origin; this.target = target; this.start = start; this.ticks = ticks;
        }
    }
    private record PendingRename(UUID owner, UUID world, int slot, long expires) {}

    private final DuneChest plugin;
    private final File file;
    /** owner -> world -> slot -> pad */
    private final Map<UUID, Map<UUID, TreeMap<Integer, Pad>>> network = new HashMap<>();
    private final Map<Pos, Ref> index = new HashMap<>();
    private final Map<Pos, List<BlockDisplay>> plates = new HashMap<>();
    private final Map<UUID, Beam> beams = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, PendingRename> renames = new HashMap<>();
    private final Set<UUID> renameMode = new HashSet<>();
    private final Set<Pos> pendingDrop = new HashSet<>();
    private final List<NamespacedKey> recipes = new ArrayList<>();
    private int task = -1;

    private Transporter(DuneChest plugin) { this.plugin = plugin; this.file = new File(plugin.getDataFolder(), "transporter.yml"); }

    // ---- pure helpers (unit-tested) ------------------------------------------------------------------------------------
    static String cleanName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[^\\p{L}\\p{N} '_.\\-]", "").replaceAll("\\s+", " ").trim();
        return s.length() > NAME_MAX ? s.substring(0, NAME_MAX).trim() : s;
    }
    static int freeSlot(Collection<Integer> used, int max) {
        for (int i = 1; i <= max; i++) if (!used.contains(i)) return i;
        return -1;
    }
    static boolean nameTaken(Map<Integer, String> names, String name, int exceptSlot) {
        for (var e : names.entrySet()) if (e.getKey() != exceptSlot && e.getValue().equalsIgnoreCase(name)) return true;
        return false;
    }
    static String defaultName(int slot) { return "Pad " + slot; }

    // ---- items ---------------------------------------------------------------------------------------------------------
    static ItemStack padItem() {
        var item = new ItemStack(Material.CHISELED_POLISHED_BLACKSTONE);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Transporter Pad", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(gray("Place it, then beam between your pads"), gray("from a Transporter Console."),
                gray("Up to " + DEFAULT_MAX + " pads per world. Same world only.")));
            meta.getPersistentDataContainer().set(PAD_ID, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }
    static ItemStack consoleItem() {
        var item = new ItemStack(Material.LECTERN);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Transporter Console", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(gray("Stand on one of your pads,"), gray("right-click, choose a destination pad.")));
            meta.getPersistentDataContainer().set(CONSOLE_ID, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }
    private static Component gray(String text) { return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false); }
    private static boolean is(ItemStack item, NamespacedKey id, Material type) {
        return item != null && item.getType() == type && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(id, PersistentDataType.BYTE)
            && !item.getItemMeta().getPersistentDataContainer().has(PREVIEW);
    }

    // ---- lifecycle -----------------------------------------------------------------------------------------------------
    static Transporter start(DuneChest plugin) {
        var t = new Transporter(plugin);
        t.load();
        t.register();
        Bukkit.getPluginManager().registerEvents(t, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) t.showChunk(chunk);
        t.task = Bukkit.getScheduler().runTaskTimer(plugin, t::tick, 2L, 2L).getTaskId();
        return t;
    }
    void stop() {
        if (task != -1) Bukkit.getScheduler().cancelTask(task);
        for (var beam : beams.values()) if (beam.column != null) beam.column.remove();
        beams.clear();
        loading.clear();
        releaseIdleChunks();
        for (var plate : plates.values()) plate.forEach(BlockDisplay::remove);
        plates.clear();
        for (var key : recipes) Bukkit.removeRecipe(key);
        save();
    }
    int maxPads() { return Math.max(1, plugin.getConfig().getInt("transport.max-pads-per-world", DEFAULT_MAX)); }
    private int delayTicks() { return Math.max(20, plugin.getConfig().getInt("transport.delay-seconds", 3) * 20); }
    private long cooldownMs() { return Math.max(0, plugin.getConfig().getInt("transport.cooldown-seconds", 10)) * 1000L; }

    private void register() {
        if (Bukkit.getWorld("giedi_prime") != null) {
            var key = new NamespacedKey("dunetekkit","pale_moss_to_moss");
            var moss = new org.bukkit.inventory.FurnaceRecipe(key, new ItemStack(Material.MOSS_BLOCK),
                    Material.PALE_MOSS_BLOCK, .1f, 200);
            Bukkit.removeRecipe(key);
            if (Bukkit.addRecipe(moss)) recipes.add(key);
        }
        var padKey = new NamespacedKey("dunetekkit", "transporter_pad_recipe");
        var pad = new ShapedRecipe(padKey, padItem());
        pad.shape("ABA", "BEB", "ABA");
        pad.setIngredient('A', Material.AMETHYST_SHARD);
        pad.setIngredient('B', Material.POLISHED_BLACKSTONE);
        pad.setIngredient('E', Material.ENDER_PEARL);
        var consoleKey = new NamespacedKey("dunetekkit", "transporter_console_recipe");
        var console = new ShapedRecipe(consoleKey, consoleItem());
        console.shape(" E ", "DLD", "BBB");
        console.setIngredient('E', Material.ENDER_EYE);
        console.setIngredient('D', Material.DIAMOND);
        console.setIngredient('L', Material.LECTERN);
        console.setIngredient('B', Material.POLISHED_BLACKSTONE);
        for (var r : List.of(pad, console)) { Bukkit.removeRecipe(r.getKey()); Bukkit.addRecipe(r); recipes.add(r.getKey()); }
    }
    private static boolean ourRecipe(org.bukkit.inventory.Recipe recipe) {
        return recipe instanceof Keyed k && "dunetekkit".equals(k.getKey().getNamespace()) && k.getKey().getKey().startsWith("transporter_");
    }
    private static boolean plainMatrix(ItemStack[] matrix) {
        if (matrix == null) return false;
        for (var item : matrix) {
            if (item == null || item.isEmpty() || !item.hasItemMeta()) continue;
            var d = item.getItemMeta().getPersistentDataContainer();
            if (d.has(ENGINE_ID) || d.has(LEGACY_ID) || d.has(PREVIEW)) return false;
        }
        return true;
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(PrepareItemCraftEvent e) {
        if (ourRecipe(e.getRecipe()) && !plainMatrix(e.getInventory().getMatrix())) e.getInventory().setResult(null);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent e) {
        if (ourRecipe(e.getRecipe()) && !plainMatrix(e.getInventory().getMatrix())) e.setCancelled(true);
    }

    // ---- persistence ---------------------------------------------------------------------------------------------------
    private void load() {
        network.clear(); index.clear();
        if (!file.isFile()) return;
        var yaml = YamlConfiguration.loadConfiguration(file);
        var owners = yaml.getConfigurationSection("owners");
        if (owners == null) return;
        for (String o : owners.getKeys(false)) {
            UUID owner; try { owner = UUID.fromString(o); } catch (IllegalArgumentException bad) { continue; }
            var worlds = owners.getConfigurationSection(o);
            if (worlds == null) continue;
            for (String w : worlds.getKeys(false)) {
                UUID world; try { world = UUID.fromString(w); } catch (IllegalArgumentException bad) { continue; }
                ConfigurationSection slots = worlds.getConfigurationSection(w);
                if (slots == null) continue;
                for (String s : slots.getKeys(false)) {
                    ConfigurationSection c = slots.getConfigurationSection(s);
                    if (c == null) continue;
                    int slot; try { slot = Integer.parseInt(s); } catch (NumberFormatException bad) { continue; }
                    var pad = new Pad(slot, c.getInt("x"), c.getInt("y"), c.getInt("z"), cleanName(c.getString("name", defaultName(slot))));
                    if (pad.name.isEmpty()) pad.name = defaultName(slot);
                    put(owner, world, pad);
                }
            }
        }
    }
    private void put(UUID owner, UUID world, Pad pad) {
        network.computeIfAbsent(owner, k -> new HashMap<>()).computeIfAbsent(world, k -> new TreeMap<>()).put(pad.slot, pad);
        index.put(new Pos(world, pad.x, pad.y, pad.z), new Ref(owner, pad.slot));
    }
    private void save() {
        var yaml = new YamlConfiguration();
        for (var o : network.entrySet()) for (var w : o.getValue().entrySet()) for (var p : w.getValue().values()) {
            String base = "owners." + o.getKey() + "." + w.getKey() + "." + p.slot;
            yaml.set(base + ".x", p.x); yaml.set(base + ".y", p.y); yaml.set(base + ".z", p.z); yaml.set(base + ".name", p.name);
        }
        try { plugin.getDataFolder().mkdirs(); yaml.save(file); } catch (IOException e) { plugin.getLogger().warning("Could not save transporter.yml: " + e.getMessage()); }
    }
    private TreeMap<Integer, Pad> pads(UUID owner, UUID world) {
        var byWorld = network.get(owner);
        return byWorld == null ? new TreeMap<>() : byWorld.getOrDefault(world, new TreeMap<>());
    }
    private void unregister(Pos pos) {
        var ref = index.remove(pos);
        if (ref == null) return;
        var byWorld = network.get(ref.owner());
        if (byWorld != null) {
            var map = byWorld.get(pos.world());
            if (map != null) { map.remove(ref.slot()); if (map.isEmpty()) byWorld.remove(pos.world()); }
            if (byWorld.isEmpty()) network.remove(ref.owner());
        }
        clearModel(pos);
        save();
    }
    private boolean stillPad(Pos pos) {
        var world = Bukkit.getWorld(pos.world());
        return world != null && world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)
            && world.getBlockAt(pos.x(), pos.y(), pos.z()).getType() == Material.CHISELED_POLISHED_BLACKSTONE;
    }

    // ---- placing and breaking ------------------------------------------------------------------------------------------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) {
        var held = e.getItemInHand();
        var block = e.getBlockPlaced();
        var player = e.getPlayer();
        if (is(held, PAD_ID, Material.CHISELED_POLISHED_BLACKSTONE)) {
            if (!e.canBuild()) { e.setCancelled(true); return; }
            if (!player.hasPermission(PERMISSION_USE)) { e.setCancelled(true); say(player, "You may not use transporters."); return; }
            var up1 = block.getRelative(BlockFace.UP); var up2 = up1.getRelative(BlockFace.UP);
            if (!up1.isPassable() || !up2.isPassable()) { e.setCancelled(true); say(player, "A pad needs two free blocks above it."); return; }
            var world = block.getWorld().getUID();
            var mine = pads(player.getUniqueId(), world);
            int slot = freeSlot(mine.keySet(), maxPads());
            if (slot < 0) { e.setCancelled(true); say(player, "Your network in this world is full (" + maxPads() + "/" + maxPads() + "). Break a pad first."); return; }
            put(player.getUniqueId(), world, new Pad(slot, block.getX(), block.getY(), block.getZ(), defaultName(slot)));
            save();
            ensurePlate(Pos.of(block));
            flash(block.getLocation().add(.5, 1, .5));
            say(player, "Pad registered as \"" + defaultName(slot) + "\" (" + slot + "/" + maxPads() + "). Rename it at a console.");
        } else if (is(held, CONSOLE_ID, Material.LECTERN)) {
            if (!e.canBuild() || !player.hasPermission(PERMISSION_USE) || !(block.getState() instanceof Lectern lectern)) { e.setCancelled(true); return; }
            lectern.getPersistentDataContainer().set(CONSOLE_ID, PersistentDataType.BYTE, (byte) 1);
            lectern.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
            lectern.update();
            consoleModel(lectern);
            say(player, "Console bound to you. Stand on a pad and right-click it.");
        } else if (index.containsKey(Pos.of(block))) {
            unregister(Pos.of(block)); // something else was placed over a stale registry entry
        }
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent e) {
        clearModel(Pos.of(e.getBlock()));
        var pos = Pos.of(e.getBlock());
        if (index.containsKey(pos)) { if (e.isDropItems() && pendingDrop.add(pos)) {
                org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> pendingDrop.remove(pos));
            }
            unregister(pos); }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drops(BlockDropItemEvent e) {
        var pos = Pos.of(e.getBlock());
        if (pendingDrop.remove(pos)) {
            for (var drop : e.getItems()) if (drop.getItemStack().getType() == Material.CHISELED_POLISHED_BLACKSTONE) { drop.setItemStack(padItem()); break; }
        } else if (e.getBlockState() instanceof Lectern l && l.getPersistentDataContainer().has(CONSOLE_ID, PersistentDataType.BYTE)) {
            for (var drop : e.getItems()) if (drop.getItemStack().getType() == Material.LECTERN) { drop.setItemStack(consoleItem()); break; }
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(EntityExplodeEvent e) { e.blockList().removeIf(b -> index.containsKey(Pos.of(b))); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(BlockExplodeEvent e) { e.blockList().removeIf(b -> index.containsKey(Pos.of(b))); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void piston(BlockPistonExtendEvent e) { if (e.getBlocks().stream().anyMatch(b -> index.containsKey(Pos.of(b)))) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void piston(BlockPistonRetractEvent e) { if (e.getBlocks().stream().anyMatch(b -> index.containsKey(Pos.of(b)))) e.setCancelled(true); }

    // ---- visuals -------------------------------------------------------------------------------------------------------
    private void part(Pos pos, Material material, float x, float y, float z, float w, float h, float depth, float yaw, float pitch, boolean glow) {
        var world = Bukkit.getWorld(pos.world());
        var rotation = new Quaternionf().rotateY(yaw).rotateX(pitch);
        var offset = new Vector3f(x-w/2, y-h/2, z-depth/2).rotate(rotation).add(.5f,0,.5f);
        var entity = world.spawn(new Location(world,pos.x(),pos.y(),pos.z()),BlockDisplay.class,d -> {
            d.setPersistent(false);
            d.getPersistentDataContainer().set(DISPLAY, PersistentDataType.BYTE, (byte)1);
            d.setBlock(material.createBlockData());
            if (glow) d.setBrightness(new Display.Brightness(15,15));
            d.setViewRange(.45f);
            d.setTransformation(new Transformation(offset,rotation,new Vector3f(w,h,depth),new Quaternionf()));
        });
        plates.computeIfAbsent(pos,k -> new java.util.ArrayList<>()).add(entity);
    }
    private void clearModel(Pos pos) {
        var group = plates.remove(pos);
        if (group != null) group.forEach(BlockDisplay::remove);
    }
    private void ensurePlate(Pos pos) {
        if (plates.containsKey(pos) || !stillPad(pos)) return;
        // Two overlapping squares per layer form a stepped circular landing target.
        for(int i=0;i<2;i++){
            float a=i*.7853982f;
            part(pos,Material.GOLD_BLOCK,0,1.012f,0,.70f,.024f,.70f,a,0,false);
            part(pos,Material.LIGHT_BLUE_CONCRETE,0,1.027f,0,.63f,.018f,.63f,a,0,true);
            part(pos,Material.POLISHED_BLACKSTONE,0,1.039f,0,.51f,.012f,.51f,a,0,false);
        }
        part(pos,Material.SEA_LANTERN,0,1.05f,0,.22f,.01f,.22f,.7853982f,0,true);
    }
    private void consoleModel(Lectern lectern) {
        if (!lectern.getPersistentDataContainer().has(CONSOLE_ID,PersistentDataType.BYTE)) return;
        var pos=Pos.of(lectern.getBlock());
        if (plates.containsKey(pos)) return;
        var face=((org.bukkit.block.data.Directional)lectern.getBlockData()).getFacing();
        float a=(float)Math.atan2(face.getModX(),face.getModZ());
        part(pos,Material.POLISHED_BLACKSTONE,0,.067f,0,1.012f,.134f,1.012f,a,0,false);
        part(pos,Material.GOLD_BLOCK,0,.136f,0,.94f,.025f,.94f,a,0,false);
        part(pos,Material.POLISHED_BLACKSTONE,0,.158f,0,.88f,.03f,.88f,a,0,false);
        part(pos,Material.CYAN_CONCRETE,0,.085f,.509f,.38f,.04f,.012f,a,0,true);
        part(pos,Material.POLISHED_BLACKSTONE,0,.45f,0,.57f,.80f,.57f,a,0,false);
        part(pos,Material.GOLD_BLOCK,0,.212f,0,.62f,.07f,.62f,a,0,false);
        // The panel slopes towards the reader. Offsets are in panel coordinates.
        float tilt = (float) Math.toRadians(22.5);
        // part() rotates about the block origin. Convert the panel pivot into its local frame first.
        float y = .86f * (float) Math.cos(tilt);
        float z = -.86f * (float) Math.sin(tilt);
        part(pos,Material.POLISHED_BLACKSTONE,0,y,z,1.02f,.30f,1.04f,a,tilt,false);
        part(pos,Material.GOLD_BLOCK,0,y+.16f,z,.94f,.03f,.87f,a,tilt,false);
        part(pos,Material.BLACK_CONCRETE,0,y+.18f,z,.86f,.025f,.79f,a,tilt,false);
        part(pos,Material.CYAN_CONCRETE,-.12f,y+.20f,z-.14f,.5f,.02f,.35f,a,tilt,true);
        part(pos,Material.OCHRE_FROGLIGHT,.27f,y+.20f,z-.14f,.17f,.02f,.35f,a,tilt,true);
        for(int i=0;i<3;i++) part(pos,i==1?Material.LIGHT_BLUE_CONCRETE:Material.ORANGE_CONCRETE,(i-1)*.25f,y+.20f,z+.22f,.21f,.02f,.12f,a,tilt,true);
    }
    private void showChunk(Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) if (tile instanceof Lectern lectern) consoleModel(lectern);
        for (var pos : List.copyOf(index.keySet())) if (pos.world().equals(chunk.getWorld().getUID()) && pos.x() >> 4 == chunk.getX() && pos.z() >> 4 == chunk.getZ()) ensurePlate(pos);
    }
    @EventHandler public void chunkLoad(ChunkLoadEvent e) { showChunk(e.getChunk()); }
    @EventHandler public void chunkUnload(ChunkUnloadEvent e) {
        for (var it = plates.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (en.getKey().world().equals(e.getWorld().getUID()) && en.getKey().x() >> 4 == e.getChunk().getX() && en.getKey().z() >> 4 == e.getChunk().getZ()) { en.getValue().forEach(BlockDisplay::remove); it.remove(); }
        }
    }
    private static void flash(Location at) {
        var w = at.getWorld();
        w.spawnParticle(Particle.END_ROD, at, 24, .35, .8, .35, .02);
        w.playSound(at, "minecraft:block.beacon.activate", 0.7f, 1.6f);
    }

    // ---- console and menu ----------------------------------------------------------------------------------------------
    private static void say(Player p, String text) { p.sendMessage(Component.text("[Transporter] ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.GRAY))); }
    private static Component label(String text, NamedTextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void use(PlayerInteractEvent e) {
        if (e.useInteractedBlock() == Event.Result.DENY) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        if (!(e.getClickedBlock().getState(false) instanceof Lectern lectern)) return;
        var data = lectern.getPersistentDataContainer();
        if (!data.has(CONSOLE_ID, PersistentDataType.BYTE)) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        var player = e.getPlayer();
        if (player.isSneaking() && !player.getInventory().getItemInMainHand().isEmpty()) return;
        String raw = data.get(OWNER, PersistentDataType.STRING);
        UUID owner; try { owner = UUID.fromString(raw); } catch (RuntimeException bad) { say(player, "This console is not bound to anyone. Break and place it again."); return; }
        if (!player.hasPermission(PERMISSION_USE)) { say(player, "You may not use transporters."); return; }
        if (!player.getUniqueId().equals(owner) && !player.hasPermission(PERMISSION_ADMIN)) { say(player, "This console belongs to someone else."); return; }
        renameMode.remove(player.getUniqueId());
        openMenu(player, owner);
    }

    private Pad standingOn(Player player, UUID owner) {
        var below = player.getLocation().clone().subtract(0, .05, 0).getBlock();
        var ref = index.get(Pos.of(below));
        if (ref == null || !ref.owner().equals(owner)) return null;
        return pads(owner, below.getWorld().getUID()).get(ref.slot());
    }

    void openMenu(Player player, UUID owner) {
        var world = player.getWorld();
        var mine = pads(owner, world.getUID());
        var here = standingOn(player, owner);
        boolean rename = renameMode.contains(player.getUniqueId());
        Inventory model = Bukkit.createInventory(null, 45);
        Map<Integer, Runnable> actions = new HashMap<>();
        for (int i = 0; i < PAD_SLOTS.length; i++) {
            int slot = i + 1, gui = PAD_SLOTS[i];
            var pad = mine.get(slot);
            if (pad == null) {
                var empty = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
                empty.editMeta(m -> { m.displayName(label("Empty slot " + slot, NamedTextColor.DARK_GRAY)); m.lore(List.of(gray("Place a Transporter Pad to fill it."))); });
                model.setItem(gui, empty);
                continue;
            }
            boolean current = here != null && here.slot == slot;
            var icon = new ItemStack(current ? Material.LIGHT_BLUE_STAINED_GLASS : Material.CHISELED_POLISHED_BLACKSTONE);
            var lore = new ArrayList<Component>();
            lore.add(gray("Pad " + slot + " · " + pad.x + ", " + pad.y + ", " + pad.z));
            if (current) lore.add(label("You are standing here", NamedTextColor.GREEN));
            else lore.add(gray(Math.round(Math.sqrt(sq(pad.x + .5 - player.getX()) + sq(pad.y - player.getY()) + sq(pad.z + .5 - player.getZ()))) + " blocks away"));
            lore.add(label(rename ? "Click to rename" : current ? "Origin pad" : "Click to beam here", rename ? NamedTextColor.YELLOW : NamedTextColor.AQUA));
            icon.editMeta(m -> { m.displayName(label(pad.name, NamedTextColor.AQUA)); m.lore(lore); if (current) m.setEnchantmentGlintOverride(true); });
            model.setItem(gui, icon);
            actions.put(gui, () -> { if (rename) askName(player, owner, world.getUID(), slot); else beginBeam(player, owner, slot); });
        }
        var toggle = new ItemStack(rename ? Material.WRITABLE_BOOK : Material.NAME_TAG);
        toggle.editMeta(m -> { m.displayName(label(rename ? "Rename mode: ON" : "Rename mode: off", rename ? NamedTextColor.YELLOW : NamedTextColor.WHITE));
            m.lore(List.of(gray(rename ? "Click a pad to give it a new name." : "Turn on, then click a pad to name it."), label("Click to switch", NamedTextColor.AQUA))); });
        model.setItem(RENAME_MODE, toggle);
        actions.put(RENAME_MODE, () -> { if (!renameMode.remove(player.getUniqueId())) renameMode.add(player.getUniqueId()); openMenu(player, owner); });
        var info = new ItemStack(Material.COMPASS);
        info.editMeta(m -> { m.displayName(label("Network · " + world.getName(), NamedTextColor.GOLD));
            m.lore(List.of(gray(mine.size() + " of " + maxPads() + " pads registered in this world"), gray("Transport works inside one world only."))); });
        model.setItem(INFO, info);
        var help = new ItemStack(Material.ENDER_EYE);
        help.editMeta(m -> { m.displayName(label("How it works", NamedTextColor.GOLD));
            m.lore(List.of(gray("1. Stand on one of your pads."), gray("2. Pick a destination pad."), gray("3. Hold still while it energises."))); });
        model.setItem(HELP, help);
        var status = new ItemStack(here != null ? Material.LIME_DYE : Material.RED_DYE);
        status.editMeta(m -> { m.displayName(label(here != null ? "Ready: on " + here.name : "Not on a pad", here != null ? NamedTextColor.GREEN : NamedTextColor.RED));
            m.lore(List.of(gray(here != null ? "Choose a destination." : "Step onto one of your pads first."))); });
        model.setItem(STATUS, status);
        com.example.dunegui.NativeMenus.inventory(plugin, player, "Transporter Console", model, actions);
    }
    private static double sq(double v) { return v * v; }

    // ---- rename --------------------------------------------------------------------------------------------------------
    private void askName(Player player, UUID owner, UUID world, int slot) {
        player.closeInventory();
        renames.put(player.getUniqueId(), new PendingRename(owner, world, slot, System.currentTimeMillis() + 60_000L));
        say(player, "Type the new name in chat (max " + NAME_MAX + " characters), or type cancel.");
    }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void chat(AsyncChatEvent e) {
        var pending = renames.get(e.getPlayer().getUniqueId());
        if (pending == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        var player = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            renames.remove(player.getUniqueId());
            if (System.currentTimeMillis() > pending.expires()) { say(player, "Rename timed out."); return; }
            if (text.trim().equalsIgnoreCase("cancel")) { say(player, "Rename cancelled."); return; }
            String name = cleanName(text);
            if (name.isEmpty()) { say(player, "That name has no usable characters."); return; }
            var mine = pads(pending.owner(), pending.world());
            var pad = mine.get(pending.slot());
            if (pad == null) { say(player, "That pad no longer exists."); return; }
            var names = new HashMap<Integer, String>();
            mine.forEach((s, p) -> names.put(s, p.name));
            if (nameTaken(names, name, pending.slot())) { say(player, "Another pad in this world already uses that name."); return; }
            pad.name = name;
            save();
            say(player, "Pad " + pad.slot + " is now \"" + name + "\".");
            if (player.getWorld().getUID().equals(pending.world())) openMenu(player, pending.owner());
        });
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        loading.remove(e.getPlayer().getUniqueId());
        var id = e.getPlayer().getUniqueId();
        renames.remove(id); renameMode.remove(id); cooldown.remove(id);
        cancel(id, null);
    }

    // ---- beaming -------------------------------------------------------------------------------------------------------
    private final Map<UUID, Object> loading = new HashMap<>();
    private final Set<org.bukkit.Chunk> tickets = new HashSet<>();

    private void releaseIdleChunks() {
        tickets.removeIf(chunk -> {
            for (var beam : beams.values()) {
                Pos pos = beam.target;
                if (pos.world().equals(chunk.getWorld().getUID()) && (pos.x() >> 4) == chunk.getX()
                        && (pos.z() >> 4) == chunk.getZ()) return false;
            }
            chunk.removePluginChunkTicket(plugin);
            return true;
        });
    }

    private void beginBeam(Player player, UUID owner, int slot) {
        var id = player.getUniqueId();
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) return;
        if (beams.containsKey(id)) { say(player, "Already energising."); return; }
        var world = player.getWorld();
        var here = standingOn(player, owner);
        if (here == null) { say(player, "Step onto one of your pads first."); player.closeInventory(); return; }
        var target = pads(owner, world.getUID()).get(slot);
        if (target == null) { say(player, "That pad is gone."); return; }
        if (target.slot == here.slot) { say(player, "You are already on that pad."); return; }
        long wait = cooldown.getOrDefault(id, 0L) + cooldownMs() - System.currentTimeMillis();
        if (wait > 0 && !player.hasPermission(PERMISSION_ADMIN)) { say(player, "Transporter recharging: " + (wait / 1000 + 1) + " s."); return; }
        var targetPos = new Pos(world.getUID(), target.x, target.y, target.z);
        Object request = new Object();
        if (loading.putIfAbsent(id, request) != null) { say(player, "Loading destination..."); return; }
        player.closeInventory();
        var start = player.getLocation();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (loading.remove(id, request)) say(player, "Destination load timed out. Try again.");
        }, 300L);
        world.getChunkAtAsync(target.x >> 4, target.z >> 4, false).whenComplete((chunk, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!loading.remove(id, request) || !player.isOnline()) return;
                if (error != null || chunk == null || !chunk.isLoaded()) {
                    say(player, "Unable to load destination. Try again."); return;
                }
                if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || player.getWorld() != world
                        || player.getLocation().distanceSquared(start) > .64 || standingOn(player, owner) != here
                        || pads(owner, world.getUID()).get(slot) != target || !stillPad(targetPos)) {
                    say(player, "Transport cancelled: you moved or a pad changed."); return;
                }
                if (chunk.addPluginChunkTicket(plugin)) tickets.add(chunk);
                try { energise(player, owner, here, target, targetPos); }
                finally { releaseIdleChunks(); }
            });
        });
    }

    private void energise(Player player, UUID owner, Pad here, Pad target, Pos targetPos) {
        var world = player.getWorld();
        var id = player.getUniqueId();
        if (!clearAbove(world.getBlockAt(target.x, target.y, target.z))) { say(player, "Destination is obstructed."); return; }
        player.closeInventory();
        var origin = new Pos(world.getUID(), here.x, here.y, here.z);
        var beam = new Beam(player, owner, origin, targetPos, player.getLocation().clone(), delayTicks());
        beam.column = world.spawn(new Location(world, here.x + .5, here.y + 1, here.z + .5), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.getPersistentDataContainer().set(DISPLAY, PersistentDataType.BYTE, (byte) 1);
            d.setBlock(Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.8f);
            d.setTransformation(new Transformation(new Vector3f(-.45f, 0, -.45f), new Quaternionf(), new Vector3f(.9f, 2.2f, .9f), new Quaternionf()));
        });
        beams.put(id, beam);
        world.playSound(player.getLocation(), "minecraft:block.beacon.power_select", 1f, 1.4f);
        say(player, "Energising to \"" + target.name + "\". Hold still.");
    }
    private static boolean clearAbove(Block pad) {
        var a = pad.getRelative(BlockFace.UP); var b = a.getRelative(BlockFace.UP);
        return a.isPassable() && !a.isLiquid() && b.isPassable() && !b.isLiquid();
    }
    private void cancel(UUID id, String reason) {
        var beam = beams.remove(id);
        if (beam == null) return;
        Bukkit.getScheduler().runTask(plugin, this::releaseIdleChunks);
        if (beam.column != null) beam.column.remove();
        if (reason != null && beam.player.isOnline()) say(beam.player, reason);
    }
    private void tick() {
        for (var it = renames.entrySet().iterator(); it.hasNext(); ) if (it.next().getValue().expires() < System.currentTimeMillis()) it.remove();
        for (var beam : List.copyOf(beams.values())) {
            var p = beam.player;
            var id = p.getUniqueId();
            if (!p.isOnline() || p.isDead()) { cancel(id, null); continue; }
            if (!p.getWorld().getUID().equals(beam.origin.world())) { cancel(id, "Transport cancelled: you left the world."); continue; }
            var now = p.getLocation();
            if (now.distanceSquared(beam.start) > .64) { cancel(id, "Transport cancelled: you moved."); continue; }
            if (!stillPad(beam.origin) || !stillPad(beam.target)) { cancel(id, "Transport cancelled: a pad went offline."); continue; }
            beam.ticks -= 2;
            int done = delayTicks() - beam.ticks;
            double angle = done * .45, rise = (done % 30) / 30.0 * 2.2;
            var w = p.getWorld();
            for (int k = 0; k < 3; k++) {
                double a = angle + k * Math.PI * 2 / 3;
                w.spawnParticle(Particle.END_ROD, beam.start.getX() + Math.cos(a) * .8, beam.start.getY() + rise, beam.start.getZ() + Math.sin(a) * .8, 1, 0, 0, 0, 0);
            }
            w.spawnParticle(Particle.ELECTRIC_SPARK, beam.start.getX(), beam.start.getY() + 1, beam.start.getZ(), 3, .3, .6, .3, .05);
            if (done % 20 == 0) w.playSound(beam.start, "minecraft:block.beacon.ambient", .8f, 1.2f + done / 100f);
            if (beam.ticks <= 0) finish(beam);
        }
    }
    private void finish(Beam beam) {
        var p = beam.player;
        cancel(p.getUniqueId(), null);
        var world = Bukkit.getWorld(beam.target.world());
        if (world == null || world != p.getWorld()) { say(p, "Transport failed: different world."); return; }
        var pad = world.getBlockAt(beam.target.x(), beam.target.y(), beam.target.z());
        if (!clearAbove(pad)) { say(p, "Transport aborted: destination obstructed."); return; }
        var dest = new Location(world, pad.getX() + .5, pad.getY() + 1, pad.getZ() + .5, p.getLocation().getYaw(), p.getLocation().getPitch());
        var from = p.getLocation().clone();
        if (p.isInsideVehicle()) p.leaveVehicle();
        cooldown.put(p.getUniqueId(), System.currentTimeMillis());
        p.teleportAsync(dest, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!ok) { say(p, "Transport failed."); return; }
            p.setFallDistance(0);
            p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            from.getWorld().spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 40, .3, .8, .3, .1);
            from.getWorld().playSound(from, "minecraft:entity.enderman.teleport", .8f, 1.7f);
            flash(dest);
            world.spawnParticle(Particle.REVERSE_PORTAL, dest.clone().add(0, 1, 0), 40, .3, .8, .3, .1);
            say(p, "Transport complete.");
        }));
    }
}
