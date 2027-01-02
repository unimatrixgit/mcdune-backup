package com.example.dunechest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionType;

final class WaterMachines implements Listener {
    private static final NamespacedKey DEVICE = new NamespacedKey("dunetekkit", "water_machine");
    private static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "water_machine_owner");
    private static final Set<String> ICE_WORLDS = Set.of("arrakis", "kaitain", "caladan");
    private static final int RADIUS = 50;
    private static final int COLUMNS = (RADIUS * 2 + 1) * (RADIUS * 2 + 1);
    private static final int SCANS_PER_TICK = 192;
    private static final int MACHINES_PER_TICK = 16;

    private enum Machine {
        DEHUMIDIFIER("dehumidifier", "Dehumidifier", Material.REDSTONE_BLOCK),
        ICE_MAKER("ice_maker", "Ice Maker", Material.PACKED_ICE);

        final NamespacedKey recipe;
        final String label;
        final Material core;
        Machine(String id, String label, Material core) {
            recipe = new NamespacedKey("dunetekkit", id);
            this.label = label;
            this.core = core;
        }

        boolean allowed(World world) {
            return world.getEnvironment() == World.Environment.NORMAL
                && (this == ICE_MAKER ? ICE_WORLDS.contains(world.getName()) : world.getName().equals("sigma_draconis_iv"));
        }

        NamespacedKey model() { return new NamespacedKey("dunerealms", "tekkit/" + recipe.getKey()); }

        ItemStack item() {
            var stack = new ItemStack(Material.BARREL);
            stack.editMeta(meta -> {
                meta.displayName(Component.text(label));
                meta.setItemModel(model());
                meta.getPersistentDataContainer().set(DEVICE, PersistentDataType.STRING, recipe.getKey());
            });
            return stack;
        }

        static Machine from(String id) {
            for (var machine : values()) if (machine.recipe.getKey().equals(id)) return machine;
            return null;
        }
    }

    private final TekkitPower power = new TekkitPower();
    private final MachineFaces faces = new MachineFaces();
    private final LinkedHashMap<Block,Integer> scanCursors = new LinkedHashMap<>();

    static WaterMachines start(Plugin plugin) {
        var devices = new WaterMachines();
        for (var machine : Machine.values()) {
            var recipe = new ShapedRecipe(machine.recipe, machine.item());
            recipe.shape("CGC", "TBT", "CGC");
            recipe.setIngredient('C', Material.COPPER_INGOT);
            recipe.setIngredient('G', Material.GLASS);
            recipe.setIngredient('T', machine.core);
            recipe.setIngredient('B', Material.BARREL);
            Bukkit.addRecipe(recipe);
        }
        Bukkit.getPluginManager().registerEvents(devices, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) devices.load(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, devices::tick, 20L, 10L);
        return devices;
    }

    void stop() { faces.clear(); for (var machine : Machine.values()) Bukkit.removeRecipe(machine.recipe); }

    private static Machine held(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        return item.hasItemMeta()
            ? Machine.from(item.getItemMeta().getPersistentDataContainer().get(DEVICE, PersistentDataType.STRING)) : null;
    }

    private static Machine machine(Barrel barrel) {
        return Machine.from(barrel.getPersistentDataContainer().get(DEVICE, PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrict(BlockPlaceEvent event) {
        var machine = held(event);
        if (machine == null || machine.allowed(event.getBlock().getWorld())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(machine.label + " cannot operate on this world.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var machine = held(event);
        if (machine == null || !machine.allowed(event.getBlock().getWorld())
            || !(event.getBlock().getState(false) instanceof Barrel barrel)) return;
        var tags = barrel.getPersistentDataContainer();
        tags.set(DEVICE, PersistentDataType.STRING, machine.recipe.getKey());
        tags.set(OWNER, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        barrel.customName(Component.text(machine.label));
        var facing = (org.bukkit.block.data.Directional) barrel.getBlockData();
        facing.setFacing(event.getPlayer().getFacing().getOppositeFace());
        barrel.setBlockData(facing);
        if (barrel.update(false, false)) track(barrel, machine);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel barrel)) return;
        var machine = machine(barrel);
        if (machine == null) return;
        scanCursors.remove(event.getBlock());
        faces.remove(event.getBlock());
        for (var entity : event.getItems()) {
            if (entity.getItemStack().getType() != Material.BARREL) continue;
            entity.setItemStack(machine.item());
            break;
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) { load(event.getChunk()); }

    private void load(org.bukkit.Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) {
            if (tile instanceof Barrel barrel) {
                var type = machine(barrel);
                if (type != null) track(barrel, type);
            }
        }
    }

    private void track(Barrel barrel, Machine type) {
        scanCursors.putIfAbsent(barrel.getBlock(), 0);
        faces.show(barrel.getBlock(), ((org.bukkit.block.data.Directional) barrel.getBlockData()).getFacing(), type.model());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.remove(chunk);
        scanCursors.keySet().removeIf(block -> block.getWorld().equals(chunk.getWorld())
            && block.getX() >> 4 == chunk.getX() && block.getZ() >> 4 == chunk.getZ());
    }

    private void tick() {
        var queue = new ArrayList<>(scanCursors.keySet());
        for (var block : queue.subList(0, Math.min(MACHINES_PER_TICK, queue.size()))) {
            int cursor = scanCursors.remove(block);
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                || !(block.getState(false) instanceof Barrel barrel)) { faces.remove(block); continue; }
            var machine = machine(barrel);
            if (machine == null || !machine.allowed(block.getWorld())) continue;
            if (machine == Machine.ICE_MAKER) freeze(barrel);
            else cursor = collectSnow(barrel, cursor);
            scanCursors.put(block, cursor);
        }
    }

    private void freeze(Barrel barrel) {
        var inv = barrel.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            var input = inv.getItem(slot);
            if (input == null || input.getType() != Material.POTION || !(input.getItemMeta() instanceof PotionMeta potion)
                || potion.getBasePotionType() != PotionType.WATER || potion.hasCustomEffects() || potion.hasItemModel()) continue;
            var mirror = Bukkit.createInventory(null, inv.getSize());
            mirror.setContents(java.util.Arrays.stream(inv.getContents())
                .map(stack -> stack == null ? null : stack.clone()).toArray(ItemStack[]::new));
            mirror.setItem(slot, input.getAmount() == 1 ? null : input.asQuantity(input.getAmount() - 1));
            var ice = new ItemStack(Material.ICE);
            var bottle = new ItemStack(Material.GLASS_BOTTLE);
            if (!MachineOutput.mark(ice, barrel.getWorld()) || !MachineOutput.mark(bottle, barrel.getWorld())) return;
            if (!mirror.addItem(ice, bottle).isEmpty()) return;
            if (!power.draw(barrel.getBlock(), 20)) return;
            inv.setContents(mirror.getContents());
            return;
        }
    }

    private int collectSnow(Barrel barrel, int cursor) {
        var inv = barrel.getInventory();
        int output = inv.firstEmpty();
        String ownerId = barrel.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
        if (output < 0 || ownerId == null) return cursor;
        var player = Bukkit.getPlayer(UUID.fromString(ownerId));
        var world = barrel.getWorld();
        if (player == null || player.getWorld() != world || player.isDead()) return cursor;
        for (int step = 0; step < SCANS_PER_TICK; step++) {
            int x = cursor / (2 * RADIUS + 1) - RADIUS;
            int z = cursor % (2 * RADIUS + 1) - RADIUS;
            cursor = (cursor + 1) % COLUMNS;
            if (x * x + z * z > RADIUS * RADIUS) continue;
            int wx = barrel.getX() + x;
            int wz = barrel.getZ() + z;
            if (!world.isChunkLoaded(wx >> 4, wz >> 4)) continue;
            int y = world.getHighestBlockYAt(wx, wz);
            var snow = world.getBlockAt(wx, y, wz);
            if (snow.getType() != Material.SNOW && y < world.getMaxHeight() - 1) snow = snow.getRelative(0, 1, 0);
            if (snow.getType() != Material.SNOW || !canCollect(player, snow)) continue;
            var water = new ItemStack(Material.POTION);
            water.editMeta(PotionMeta.class, meta -> meta.setBasePotionType(PotionType.WATER));
            if (!MachineOutput.mark(water, barrel.getWorld())) return cursor;
            if (!power.draw(barrel.getBlock(), 20)) return cursor;
            snow.setType(Material.AIR, false);
            inv.setItem(output, water);
            return cursor;
        }
        return cursor;
    }

    private static boolean canCollect(Player player, Block snow) {
        var permission = new BlockBreakEvent(snow, player);
        permission.setDropItems(false);
        permission.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(permission);
        return !permission.isCancelled();
    }
}
