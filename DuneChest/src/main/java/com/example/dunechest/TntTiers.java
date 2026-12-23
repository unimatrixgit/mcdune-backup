package com.example.dunechest;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Crafter;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class TntTiers implements Listener {
    private static final NamespacedKey TIER = key("tnt_tier");
    private static final NamespacedKey SPICE = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");

    private enum Tier {
        SURVEY("survey_tnt", "Survey TNT", 2f, Material.COPPER_INGOT),
        MINING("mining_tnt", "Mining TNT", 4f, Material.IRON_INGOT),
        QUARRY("quarry_tnt", "Quarry TNT", 5f, Material.REDSTONE_BLOCK),
        DEEP("deep_quarry_tnt", "Deep Quarry TNT", 6f, Material.DIAMOND),
        SPICE_INFUSED("spice_infused_tnt", "Spice-Infused TNT", 8f, Material.ORANGE_DYE);

        final NamespacedKey recipe;
        final NamespacedKey model;
        final String label;
        final float strength;
        final Material upgrade;

        Tier(String id, String label, float strength, Material upgrade) {
            recipe = key(id);
            model = new NamespacedKey("dunerealms", "tekkit/" + id);
            this.label = label;
            this.strength = strength * 10f; // Scale custom TNT only. Terrain resistance determines the actual crater.
            this.upgrade = upgrade;
        }

        static Tier of(int ordinal) { return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : null; }

        ItemStack item() {
            var item = new ItemStack(Material.TNT);
            item.editMeta(meta -> {
                meta.displayName(Component.text(label));
                meta.setItemModel(model);
                meta.getPersistentDataContainer().set(TIER, PersistentDataType.INTEGER, ordinal());
            });
            return item;
        }
    }

    private final Plugin plugin;
    private final MachineFaces faces = new MachineFaces();

    private TntTiers(Plugin plugin) { this.plugin = plugin; }

    static TntTiers start(Plugin plugin) {
        Tier previous = null;
        for (var tier : Tier.values()) {
            var recipe = new ShapelessRecipe(tier.recipe, tier.item());
            if (previous == null) recipe.addIngredient(new RecipeChoice.ExactChoice(new ItemStack(Material.TNT)));
            else recipe.addIngredient(new RecipeChoice.ExactChoice(previous.item()));
            recipe.addIngredient(tier.upgrade);
            Bukkit.addRecipe(recipe);
            previous = tier;
        }
        var listener = new TntTiers(plugin);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) listener.load(chunk);
        return listener;
    }

    void stop() {
        faces.clear();
        for (var tier : Tier.values()) Bukkit.removeRecipe(tier.recipe);
    }

    private static NamespacedKey key(String id) { return new NamespacedKey("dunetekkit", id); }

    private static NamespacedKey locationKey(Block block) {
        return key("blast_" + (block.getX() & 15) + "_" + block.getY() + "_" + (block.getZ() & 15));
    }

    private static Tier placed(Block block) {
        var encoded = block.getChunk().getPersistentDataContainer().get(locationKey(block), PersistentDataType.STRING);
        return encoded == null ? null : Tier.of(encoded.charAt(0) - '0');
    }

    private static boolean lastUpgrade(Recipe recipe) {
        return recipe instanceof org.bukkit.Keyed keyed && Tier.SPICE_INFUSED.recipe.equals(keyed.getKey());
    }

    private static boolean authenticSpice(ItemStack[] ingredients) {
        for (var item : ingredients) {
            if (item == null || item.getType() != Material.ORANGE_DYE || !item.hasItemMeta()) continue;
            var data = item.getItemMeta().getPersistentDataContainer();
            if (!data.has(PREVIEW) && "spice".equals(data.get(SPICE, PersistentDataType.STRING))) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent event) {
        if (lastUpgrade(event.getRecipe()) && !authenticSpice(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (lastUpgrade(event.getRecipe()) && !authenticSpice(event.getInventory().getMatrix())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void automate(CrafterCraftEvent event) {
        if (lastUpgrade(event.getRecipe()) && (!(event.getBlock().getState() instanceof Crafter crafter)
            || !authenticSpice(crafter.getInventory().getContents()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (event.getBlock().getType() != Material.TNT) return;
        var block = event.getBlock();
        var data = block.getChunk().getPersistentDataContainer();
        var item = event.getItemInHand();
        var tier = item.hasItemMeta() ? Tier.of(item.getItemMeta().getPersistentDataContainer()
            .getOrDefault(TIER, PersistentDataType.INTEGER, -1)) : null;
        if (tier == null) {
            data.remove(locationKey(block));
            faces.remove(block);
            return;
        }
        data.set(locationKey(block), PersistentDataType.STRING, tier.ordinal() + ":" + UUID.randomUUID());
        faces.show(block, BlockFace.NORTH, tier.model);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (event.getBlockState().getType() != Material.TNT) return;
        var block = event.getBlock();
        var tier = placed(block);
        if (tier == null) return;
        clear(block);
        for (var item : event.getItems()) {
            if (item.getItemStack().getType() != Material.TNT) continue;
            item.setItemStack(tier.item());
            break;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void prime(TNTPrimeEvent event) {
        var block = event.getBlock();
        var tier = placed(block);
        if (tier == null) return;
        event.setCancelled(true);
        var data = block.getChunk().getPersistentDataContainer();
        var marker = data.get(locationKey(block), PersistentDataType.STRING);
        var source = event.getPrimingEntity();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                || block.getType() != Material.TNT
                || !marker.equals(block.getChunk().getPersistentDataContainer().get(locationKey(block), PersistentDataType.STRING))) return;
            var tnt = block.getWorld().spawn(block.getLocation().add(.5, 0, .5), TNTPrimed.class, entity -> {
                entity.setYield(tier.strength);
                entity.setSource(source);
            });
            if (!tnt.isValid()) return;
            block.setType(Material.AIR, false);
            clear(block);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void push(org.bukkit.event.block.BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(TntTiers::custom)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pull(org.bukkit.event.block.BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(TntTiers::custom)) event.setCancelled(true);
    }

    private static boolean custom(Block block) { return block.getType() == Material.TNT && placed(block) != null; }

    @EventHandler public void load(ChunkLoadEvent event) { load(event.getChunk()); }

    private void load(org.bukkit.Chunk chunk) {
        for (var id : chunk.getPersistentDataContainer().getKeys()) {
            if (!id.getNamespace().equals("dunetekkit") || !id.getKey().startsWith("blast_")) continue;
            var parts = id.getKey().split("_");
            if (parts.length != 4) continue;
            var block = chunk.getBlock(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            if (block.getType() != Material.TNT) clear(block);
            else {
                var tier = placed(block);
                if (tier != null) faces.show(block, BlockFace.NORTH, tier.model);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) { faces.remove(event.getChunk()); }

    private void clear(Block block) {
        block.getChunk().getPersistentDataContainer().remove(locationKey(block));
        faces.remove(block);
    }
}
