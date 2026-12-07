package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * The Fremen thumper: a spiked clapper planted in the sand that beats a steady rhythm, calling Shai-Hulud. Place it
 * on open Arrakis sand; every two seconds it thuds, worms within range head for it, and if none is near one is
 * called from the deep desert. A worm that reaches it swallows it. It winds down on its own after a while.
 */
final class Thumper implements Listener, AutoCloseable {
    static void closeIfPresent(Thumper thumper) { if (thumper != null) thumper.close(); }
    private static final class Active { final Location at; final UUID owner; int thuds; long endsAt; Active(Location at, long endsAt, UUID owner) { this.at = at; this.endsAt = endsAt; this.owner = owner; } }
    private final DuneCore plugin;
    private final SandwormMobs worms;
    private final NamespacedKey itemKey, recipeKey;
    private final Map<Block, Active> active = new HashMap<>();
    private final org.bukkit.scheduler.BukkitTask task;

    Thumper(DuneCore plugin, SandwormMobs worms) {
        this.plugin = plugin; this.worms = worms;
        itemKey = new NamespacedKey(plugin, "thumper");
        recipeKey = new NamespacedKey(plugin, "thumper_recipe");
        Bukkit.removeRecipe(recipeKey);
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, item());
        recipe.shape(" L ", "INI", "RPR");
        recipe.setIngredient('L', Material.LIGHTNING_ROD); recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('N', Material.NOTE_BLOCK); recipe.setIngredient('R', Material.REDSTONE); recipe.setIngredient('P', Material.PISTON);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        World world = worms.profile().world();
        if (world != null) for (Chunk chunk : world.getLoadedChunks()) restore(chunk);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::thud, 40L, 40L);
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        task.cancel();
        Bukkit.removeRecipe(recipeKey);
        active.clear();
    }

    ItemStack item() {
        ItemStack stack = new ItemStack(Material.LIGHTNING_ROD);
        var meta = stack.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD + "Thumper");
        meta.setLore(List.of(ChatColor.GRAY + "Plant it in open sand. It beats a rhythm", ChatColor.GRAY + "that Shai-Hulud cannot ignore."));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    private boolean isThumper(ItemStack stack) {
        return stack != null && stack.hasItemMeta() && stack.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void validatePlace(BlockPlaceEvent event) {
        if (!isThumper(event.getItemInHand())) return;
        Block b = event.getBlockPlaced(); Player p = event.getPlayer();
        Material under = b.getRelative(0, -1, 0).getType();
        if (!worms.profile().contains(b.getWorld()) || (under != Material.SAND && under != Material.RED_SAND)) {
            event.setCancelled(true); p.sendMessage(ChatColor.RED + "A thumper only works planted in the open sand of " + (worms.profile() == WormWorldProfile.SALUSA ? "Salusa Secundus" : "Arrakis") + "."); return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!isThumper(event.getItemInHand())) {
            if (active.remove(block) != null) persist(block, null);
            return;
        }
        Player planter = event.getPlayer();
        long seconds = Math.max(1, Math.min(3600, plugin.getConfig().getLong("sandworms.thumper.seconds", 120)));
        Active planted = new Active(block.getLocation().add(.5, .5, .5), System.currentTimeMillis() + seconds * 1000, planter.getUniqueId());
        active.put(block, planted);
        persist(block, planted);
        planter.sendMessage(ChatColor.GOLD + "The thumper begins to beat. Get clear of the sand.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent event) {
        if (event.getBlockState().getType() != Material.LIGHTNING_ROD || active.remove(event.getBlock()) == null) return;
        persist(event.getBlock(), null);
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.LIGHTNING_ROD) drop.setItemStack(item());
        }
    }

    @EventHandler public void loadChunk(ChunkLoadEvent event) {
        if (worms.profile().contains(event.getWorld())) restore(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloadChunk(ChunkUnloadEvent event) {
        int x = event.getChunk().getX(), z = event.getChunk().getZ();
        active.keySet().removeIf(b -> b.getWorld() == event.getWorld() && b.getX() >> 4 == x && b.getZ() >> 4 == z);
    }

    private NamespacedKey plantedKey(Block block) {
        return new NamespacedKey(plugin, "planted_thumper/" + (block.getX() & 15) + "/" + block.getY() + "/" + (block.getZ() & 15));
    }

    private void persist(Block block, Active planted) {
        var data = block.getChunk().getPersistentDataContainer();
        if (planted == null) data.remove(plantedKey(block));
        else data.set(plantedKey(block), PersistentDataType.STRING, planted.owner + "," + planted.endsAt + "," + planted.thuds);
    }

    private void restore(Chunk chunk) {
        var data = chunk.getPersistentDataContainer();
        for (NamespacedKey key : data.getKeys()) {
            if (!key.getNamespace().equals(itemKey.getNamespace()) || !key.getKey().startsWith("planted_thumper/")) continue;
            try {
                String[] xyz = key.getKey().split("/");
                if (xyz.length != 4) continue;
                int x = Integer.parseInt(xyz[1]), y = Integer.parseInt(xyz[2]), z = Integer.parseInt(xyz[3]);
                if (x < 0 || x > 15 || z < 0 || z > 15 || y < chunk.getWorld().getMinHeight() || y >= chunk.getWorld().getMaxHeight()) continue;
                Block block = chunk.getBlock(x, y, z);
                if (block.getType() != Material.LIGHTNING_ROD) { data.remove(key); continue; }
                String value = data.get(key, PersistentDataType.STRING);
                if (value == null) continue;
                String[] values = value.split(",");
                if (values.length != 3) continue;
                Active planted = new Active(block.getLocation().add(.5, .5, .5), Long.parseLong(values[1]), UUID.fromString(values[0]));
                planted.thuds = Integer.parseInt(values[2]);
                active.putIfAbsent(block, planted);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Invalid planted thumper in chunk " + chunk.getX() + "," + chunk.getZ());
            }
        }
    }

    private void thud() {
        var cfg = plugin.getConfig();
        for (var it = new ArrayList<>(active.entrySet()).iterator(); it.hasNext();) {
            var entry = it.next(); Block b = entry.getKey(); Active a = entry.getValue();
            if (!b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) { active.remove(b); continue; }
            if (b.getType() != Material.LIGHTNING_ROD) { active.remove(b); persist(b, null); continue; }
            World w = b.getWorld();
            if (System.currentTimeMillis() >= a.endsAt) { end(b, a, false); continue; }
            a.thuds++;
            persist(b, a);
            w.playSound(a.at, Sound.BLOCK_ANVIL_LAND, 2.0f, 0.5f);
            w.spawnParticle(Particle.BLOCK, a.at.clone().add(0, -0.4, 0), 25, 0.8, 0.1, 0.8, Material.SAND.createBlockData());
            double range = cfg.getDouble("sandworms.thumper.lure-range", 160);
            if (worms.nearestWorm(a.at) <= 8) { worms.surfaceNear(a.at, 12); end(b, a, true); continue; }
            int coming = worms.lure(a.at, range);
            if (coming == 0 && a.thuds == Math.max(1, cfg.getInt("sandworms.thumper.summon-after-thuds", 5))) callWorm(a);
        }
    }

    private void callWorm(Active a) {
        Location thumper = a.at;
        World w = thumper.getWorld();
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = rng.nextDouble() * Math.PI * 2; int dist = 50 + rng.nextInt(21);
            int x = thumper.getBlockX() + (int) (Math.cos(angle) * dist), z = thumper.getBlockZ() + (int) (Math.sin(angle) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = w.getHighestBlockYAt(x, z); Material m = w.getBlockAt(x, y, z).getType();
            if (m != Material.SAND && m != Material.RED_SAND) continue;
            if (!WormHabitat.unclaimed(w, x, z, x, z)) continue;
            Location spot = new Location(w, x + 0.5, y + 1, z + 0.5);
            var worm = worms.profile() == WormWorldProfile.ARRAKIS ? plugin.spawnSandworm(spot, null, 0L) : worms.spawn(spot, null, 0L);
            if (worm == null) continue;
            // Half of the time the Maker answers the thumper's call tamed, ready to be ridden by whoever planted it.
            if (worm != null && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < plugin.getConfig().getDouble("sandworms.thumper.tame-chance", 0.5)
                && worms.tame(worm, a.owner) && Bukkit.getPlayer(a.owner) != null)
                Bukkit.getPlayer(a.owner).sendMessage(ChatColor.GOLD + "A Maker answers the thumper, and it is yours to ride.");
            return;
        }
    }

    private void end(Block b, Active a, boolean swallowed) {
        active.remove(b);
        persist(b, null);
        b.setType(Material.AIR);
        World w = b.getWorld();
        w.spawnParticle(Particle.BLOCK, a.at, 60, 1.2, 0.5, 1.2, Material.SAND.createBlockData());
        if (swallowed) w.playSound(a.at, Sound.ENTITY_GENERIC_EAT, 2f, 0.3f);
        else w.dropItemNaturally(a.at, item());
    }
}
