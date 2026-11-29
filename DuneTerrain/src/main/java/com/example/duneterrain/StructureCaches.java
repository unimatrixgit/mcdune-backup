package com.example.duneterrain;

import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Loot for structure chests, rolled the first time a chest is opened (no datapack needed). The vault always holds one
 * Harkonnen stillsuit piece plus a few random valuables. Entries come from config ({@code harkonnen-fortress.loot} and
 * {@code abandoned-villages.loot}); defaults are built in. A chest is filled exactly once.
 */
final class StructureCaches implements Listener {
    static NamespacedKey KEY, SEED, FILLED;
    static final String VAULT = "harkonnen_vault", RUIN = "ruin_cache";
    private final DuneTerrain plugin;

    StructureCaches(DuneTerrain plugin) {
        this.plugin = plugin;
        KEY = new NamespacedKey(plugin, "structure_cache"); SEED = new NamespacedKey(plugin, "structure_cache_seed"); FILLED = new NamespacedKey(plugin, "structure_cache_filled");
    }

    static List<CacheLoot.Entry> defaults(String kind) {
        List<CacheLoot.Entry> l = new ArrayList<>();
        if (kind.equals(VAULT)) {
            l.add(new CacheLoot.Entry("tooth", "maker_tooth", 12, 1, 1));
            l.add(new CacheLoot.Entry("ei", "refined_spice", 30, 2, 5));
            l.add(new CacheLoot.Entry("ei", "spice_block", 10, 1, 2));
            l.add(new CacheLoot.Entry("ei", "refined_smuggled_spice", 14, 1, 3));
            l.add(new CacheLoot.Entry("ei", "dr_smuggler_shovel", 12, 1, 1));
            l.add(new CacheLoot.Entry("kit-shovel", "shovel", 10, 1, 1));
            l.add(new CacheLoot.Entry("vanilla", "GOLD_INGOT", 20, 8, 24));
            l.add(new CacheLoot.Entry("vanilla", "DIAMOND", 10, 1, 3));
            l.add(new CacheLoot.Entry("vanilla", "ENCHANTED_GOLDEN_APPLE", 3, 1, 1));
        } else {
            l.add(new CacheLoot.Entry("vanilla", "DRIED_KELP", 20, 4, 12));
            l.add(new CacheLoot.Entry("vanilla", "RAW_IRON", 12, 2, 6));
            l.add(new CacheLoot.Entry("vanilla", "LEATHER", 12, 2, 6));
            l.add(new CacheLoot.Entry("vanilla", "GOLD_NUGGET", 14, 4, 16));
            l.add(new CacheLoot.Entry("ei", "jerboa_water_vial", 14, 1, 2));
            l.add(new CacheLoot.Entry("ei", "dunesponge", 10, 1, 2));
            l.add(new CacheLoot.Entry("ei", "jerboa_hide", 10, 1, 3));
            l.add(new CacheLoot.Entry("ei", "smuggled_spice", 6, 1, 2));
        }
        return l;
    }

    static List<CacheLoot.Entry> entries(FileConfiguration c, String kind) {
        String path = kind.equals(VAULT) ? "harkonnen-fortress.loot" : "abandoned-villages.loot";
        List<CacheLoot.Entry> l = new ArrayList<>();
        for (Map<?, ?> m : c.getMapList(path)) try { l.add(CacheLoot.parse(m)); } catch (RuntimeException ignored) { }
        return l.isEmpty() ? defaults(kind) : l;
    }

    /** All pieces of the faction kit from DuneCore, empty when DuneCore is unavailable. */
    @SuppressWarnings("unchecked") static List<ItemStack> coreKit(String faction) {
        var core = Bukkit.getPluginManager().getPlugin("DuneCore");
        if (core != null && core.isEnabled()) try { return (List<ItemStack>) core.getClass().getMethod("createFactionKit", String.class).invoke(core, faction); }
        catch (ReflectiveOperationException ex) { Bukkit.getLogger().warning("Harkonnen kit unavailable: " + ex.getMessage()); }
        return List.of();
    }
    static boolean isStillsuit(ItemStack i) {
        return i != null && i.hasItemMeta() && "stillsuit".equals(i.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("dunerealms", "item"), PersistentDataType.STRING));
    }

    ItemStack build(CacheLoot.Pick p) {
        var e = p.entry();
        try {
            switch (e.source()) {
                case "ei": { ItemStack i = ArrakisEcology.item(e.id()); i.setAmount(Math.min(i.getMaxStackSize(), p.amount())); return i; }
                case "tooth": {
                    var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
                    if (jarvis == null || !jarvis.isEnabled()) return null;
                    ItemStack i = (ItemStack) jarvis.getClass().getMethod("issueMakerTooth").invoke(jarvis);
                    if (i != null) i.setAmount(Math.min(i.getMaxStackSize(), p.amount()));
                    return i;
                }
                case "kit-shovel": for (ItemStack i : coreKit("Harkonnen")) if (i.getType() == Material.NETHERITE_SHOVEL) return i; return null;
                default: { Material m = Material.matchMaterial(e.id()); return m == null ? null : new ItemStack(m, Math.min(m.getMaxStackSize(), p.amount())); }
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Cache item '" + e.id() + "' skipped: " + ex.getMessage());
            return null;
        }
    }

    @EventHandler(ignoreCancelled = true) public void open(InventoryOpenEvent event) {
        if (!(event.getInventory().getHolder() instanceof Chest chest)) return;
        var pdc = chest.getPersistentDataContainer();
        String kind = pdc.get(KEY, PersistentDataType.STRING);
        if (kind == null || pdc.has(FILLED, PersistentDataType.BYTE)) return;
        pdc.set(FILLED, PersistentDataType.BYTE, (byte) 1); chest.update(true, false);
        Random rnd = new Random(Objects.requireNonNullElse(pdc.get(SEED, PersistentDataType.LONG), 0L));
        List<ItemStack> items = new ArrayList<>();
        if (kind.equals(VAULT)) {
            List<ItemStack> suits = new ArrayList<>();
            for (ItemStack i : coreKit("Harkonnen")) if (isStillsuit(i)) suits.add(i);
            if (!suits.isEmpty()) items.add(suits.get(rnd.nextInt(suits.size())));
            items.add(new ItemStack(Material.CROSSBOW));
            items.add(new ItemStack(Material.ARROW, 16 + rnd.nextInt(33)));
        }
        int rolls = kind.equals(VAULT) ? plugin.getConfig().getInt("harkonnen-fortress.loot-rolls", 3) : plugin.getConfig().getInt("abandoned-villages.loot-rolls", 3);
        for (var pick : CacheLoot.roll(rnd, entries(plugin.getConfig(), kind), rolls)) { ItemStack i = build(pick); if (i != null) items.add(i); }
        var inv = chest.getBlockInventory();
        List<Integer> slots = new ArrayList<>(); for (int s = 0; s < inv.getSize(); s++) slots.add(s);
        Collections.shuffle(slots, rnd);
        for (int k = 0; k < items.size() && k < slots.size(); k++) inv.setItem(slots.get(k), items.get(k));
    }
}
