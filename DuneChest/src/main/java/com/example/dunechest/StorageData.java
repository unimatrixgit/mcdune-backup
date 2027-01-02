package com.example.dunechest;

import java.io.File;
import java.io.IOException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Persistent state of the custom storage blocks on this planet: placed blocks and colour-frequency inventories. */
final class StorageData {
    enum Kind { ENDER_CHEST, SPEED_HOPPER, AUTO_CRAFTER, BEACON }

    static final class Placed {
        Kind kind; boolean harvesterOutput, voidRingChest, awaitingCode; int[] colors = new int[3]; UUID owner; int tier = 1; boolean whitelist = false;
        Set<UUID> guests = new HashSet<>();
        List<String> filter = new ArrayList<>(); ItemStack[] recipe = new ItemStack[9]; boolean splitter; int left = 1, right = 1, phase, facing; int cooldown; Location loc; String primary, secondary;
    }

    /** Holder of a frequency inventory so listeners recognise it. */
    static final class FreqHolder implements InventoryHolder {
        final String key; Inventory inventory;
        FreqHolder(String key) { this.key = key; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final Plugin plugin; private final File storageFolder, blocksFile, invFile;
    final Map<String, Placed> blocks = new LinkedHashMap<>();
    final Map<String, FreqHolder> inventories = new HashMap<>();
    final Set<String> voidRingOwners = new HashSet<>();
    boolean dirty;

    StorageData(Plugin plugin) {
        this.plugin = plugin;
        var legacyFolder = new File(plugin.getDataFolder().getParentFile(), "DuneChest");
        var oldBlocks = new File(legacyFolder, "storage-blocks.yml");
        var oldInventories = new File(legacyFolder, "storage-inventories.yml");
        storageFolder = oldBlocks.isFile() || oldInventories.isFile() ? legacyFolder : plugin.getDataFolder();
        blocksFile = new File(storageFolder, "storage-blocks.yml");
        invFile = new File(storageFolder, "storage-inventories.yml");
    }

    static String key(Location l) { return l.getWorld().getName() + ";" + l.getBlockX() + ";" + l.getBlockY() + ";" + l.getBlockZ(); }
    static String key(org.bukkit.block.Block b) { return key(b.getLocation()); }

    Placed at(org.bukkit.block.Block b) { return blocks.get(key(b)); }
    Placed at(Location l) { return l == null || l.getWorld() == null ? null : blocks.get(key(l)); }

    static String worldOf(String position) { return position.substring(0, position.indexOf(';')); }

    static String scoped(String world, String frequency) {
        return "world-" + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(world.getBytes(java.nio.charset.StandardCharsets.UTF_8)) + ":" + frequency;
    }

    static String channel(Placed p) {
        if (p.voidRingChest) return "voidring:" + p.owner;
        return StorageRules.frequency(p.colors, p.owner);
    }

    // Keep existing owner keys. Earlier invite-only channels used a second prefix.
    static String canonical(String key) {
        if (key.startsWith("shared:")) return "p:" + key.substring(7);
        return key.replace(":shared:", ":p:");
    }

    private String legacyScope(String frequency) {
        String primary = Bukkit.getWorlds().getFirst().getName();
        var worlds = blocks.entrySet().stream().filter(e -> e.getValue().kind == Kind.ENDER_CHEST
            && !e.getValue().awaitingCode && channel(e.getValue()).equals(frequency)).map(e -> worldOf(e.getKey())).distinct().sorted().toList();
        if (worlds.size() > 1) plugin.getLogger().warning("Legacy DuneChest channel shared by worlds " + worlds
            + "; retaining its contents in one world.");
        return scoped(worlds.isEmpty() || worlds.contains(primary) ? primary : worlds.getFirst(), frequency);
    }

    Inventory inventory(String frequency) {
        for (var entry : blocks.entrySet()) {
            var placed = entry.getValue();
            if (!placed.harvesterOutput || !scoped(worldOf(entry.getKey()), channel(placed)).equals(frequency)) continue;
            var at = placed.loc;
            if (at == null) {
                var parts = entry.getKey().split(";");
                var world = Bukkit.getWorld(parts[0]);
                if (world == null) return null;
                at = new Location(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                placed.loc = at;
            }
            if (!at.isChunkLoaded()) return null;
            if (at.getBlock().getState(false) instanceof org.bukkit.block.Barrel barrel
                && barrel.getPersistentDataContainer().has(new NamespacedKey("dunerealms", "ixian_linked_output"))) return barrel.getInventory();
            return null;
        }
        return virtualInventory(frequency);
    }

    private Inventory virtualInventory(String frequency) {
        var holder = inventories.computeIfAbsent(frequency, k -> new FreqHolder(k));
        if (holder.inventory == null) holder.inventory = Bukkit.createInventory(holder, 27, net.kyori.adventure.text.Component.text(frequency.contains(":voidring:") ? "Voidring Ender Chest" : "Ender Chest"));
        return holder.inventory;
    }

    // ---------- persistence ----------
    void load() {
        blocks.clear(); inventories.clear(); voidRingOwners.clear();
        if (blocksFile.exists()) {
            var y = YamlConfiguration.loadConfiguration(blocksFile); var sec = y.getConfigurationSection("blocks");
            if (sec != null) for (String k : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(k); if (s == null) continue;
                try {
                    Placed p = new Placed(); p.kind = Kind.valueOf(s.getString("kind", "ENDER_CHEST"));
                    p.colors = StorageRules.parseColors(s.getString("colors")); String o = s.getString("owner"); p.owner = o == null ? null : UUID.fromString(o);
                    p.harvesterOutput = s.getBoolean("harvesterOutput");
                    for (String guest : s.getStringList("guests")) {
                        try { p.guests.add(UUID.fromString(guest)); }
                        catch (IllegalArgumentException ignored) { /* Stale entry does not invalidate the chest. */ }
                    }
                    p.awaitingCode = s.getBoolean("awaitingCode");
                    p.voidRingChest = s.getBoolean("voidRingChest");
                    p.primary = s.getString("primary"); p.secondary = s.getString("secondary"); p.tier = s.getInt("tier", 1);
                    p.splitter = p.tier == 3 && s.getBoolean("splitter");
                    p.left = Math.clamp(s.getInt("left", 1), 1, 64);
                    p.right = Math.clamp(s.getInt("right", 1), 1, 64);
                    p.phase = Math.floorMod(s.getInt("phase"), p.left+p.right);
                    p.facing = Math.floorMod(s.getInt("facing"),4); p.whitelist = s.getBoolean("whitelist");
                    for (String m : s.getStringList("filter")) { HopperFilter.restore(p.filter, m, p.tier); }
                    List<?> rec = s.getList("recipe");
                    if (rec != null) for (int i = 0; i < 9 && i < rec.size(); i++) p.recipe[i] = rec.get(i) instanceof ItemStack st ? st : null;
                    blocks.put(k, p);
                } catch (RuntimeException ex) { plugin.getLogger().warning("Skipped bad storage block " + k + ": " + ex.getMessage()); }
            }
        }
        if (invFile.exists()) {
            var y = YamlConfiguration.loadConfiguration(invFile); var sec = y.getConfigurationSection("inventories");
            for (var owner : y.getStringList("voidRingOwners")) {
                voidRingOwners.add(owner.startsWith("world-") ? owner : legacyScope("voidring:" + UUID.fromString(owner)));
            }
            if (sec != null) for (String k : sec.getKeys(false)) {
                String freq = canonical(k.replace('/', ':'));
                if (!freq.startsWith("world-") && !freq.startsWith("recovery:")) freq = legacyScope(freq);
                if (inventories.containsKey(freq)) {
                    // Preserve both inventories if an old backup contains conflicting channels.
                    String recovery = "recovery:" + k.replace('/', ':');
                    while (inventories.containsKey(recovery)) recovery = "recovery:" + recovery;
                    plugin.getLogger().warning("Conflicting storage preserved under " + recovery);
                    freq = recovery;
                }
                var inv = virtualInventory(freq);
                List<?> items = sec.getList(k);
                if (items != null) for (int i = 0; i < items.size() && i < inv.getSize(); i++) inv.setItem(i, items.get(i) instanceof ItemStack st ? st : null);
            }
        }
    }

    void save() {
        var yb = new YamlConfiguration();
        for (var e : blocks.entrySet()) {
            String b = "blocks." + e.getKey().replace('.', '_'); Placed p = e.getValue();
            yb.set(b + ".kind", p.kind.name()); yb.set(b + ".colors", StorageRules.colorsToString(p.colors)); yb.set(b + ".owner", p.owner == null ? null : p.owner.toString());
            if (p.harvesterOutput) yb.set(b + ".harvesterOutput", true);
            if (!p.guests.isEmpty()) yb.set(b + ".guests", p.guests.stream().map(UUID::toString).sorted().toList());
            if (p.awaitingCode) yb.set(b + ".awaitingCode", true);
            if (p.voidRingChest) yb.set(b + ".voidRingChest", true);
            yb.set(b + ".primary", p.primary); yb.set(b + ".secondary", p.secondary); yb.set(b + ".tier", p.tier); yb.set(b + ".whitelist", p.whitelist);
            if (p.splitter) {
                yb.set(b+".splitter",true); yb.set(b+".left",p.left); yb.set(b+".right",p.right);
                yb.set(b+".phase",p.phase); yb.set(b+".facing",p.facing);
            }
            yb.set(b + ".filter", p.filter); yb.set(b + ".recipe", Arrays.asList(p.recipe));
        }
        var yi = new YamlConfiguration();
        yi.set("voidRingOwners", voidRingOwners.stream().sorted().toList());
        for (var e : inventories.entrySet()) {
            if (e.getValue().inventory == null) continue;
            boolean any = false; for (ItemStack s : e.getValue().inventory.getContents()) if (s != null && !s.getType().isAir()) { any = true; break; }
            if (any) yi.set("inventories." + e.getKey().replace(':', '/'), Arrays.asList(e.getValue().inventory.getContents()));
        }
        try { storageFolder.mkdirs(); yb.save(blocksFile); yi.save(invFile); dirty = false; }
        catch (IOException ex) { plugin.getLogger().warning("Could not save storage data: " + ex.getMessage()); }
    }
}
