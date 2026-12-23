package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class LavaHarvester implements Listener {
    private static final String WORLD = "giedi_prime";
    private static final String PRODUCT = "fuel_rod";
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "lava_harvester");
    private static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "lava_harvester_owner");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "tekkit/lava_harvester");
    private static final BlockFace[] ADJACENT = {
        BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    };
    private static final int CYCLE_TICKS = 20;
    private static final int MACHINES_PER_CYCLE = 16;

    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final LinkedHashSet<Block> machines = new LinkedHashSet<>();
    private final Map<Block, ItemDisplay> faces = new HashMap<>();
    private RaidWorldGuard guards;

    private LavaHarvester(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
    }

    static void start(Plugin plugin, RegionalCooking cooking) {
        if (!WORLD.equals(FoodWorkshops.server(plugin)) || cooking.product(PRODUCT) == null) return;
        var recipe = new ShapedRecipe(ID, item());
        recipe.shape("CIC", "FBF", "CMC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('I', Material.IRON_BLOCK);
        recipe.setIngredient('F', Material.FURNACE);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('M', Material.MAGMA_BLOCK);
        Bukkit.addRecipe(recipe);
        var harvester = new LavaHarvester(plugin, cooking);
        Bukkit.getPluginManager().registerEvents(harvester, plugin);
        for (var world : Bukkit.getWorlds()) {
            if (allowed(world)) for (var chunk : world.getLoadedChunks()) harvester.track(chunk);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, harvester::tick, CYCLE_TICKS, CYCLE_TICKS);
    }

    private static ItemStack item() {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Lava Harvester"));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private static boolean allowed(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && WORLD.equals(world.getName());
    }

    private static boolean tagged(ItemStack item) {
        return item.getType() == Material.BARREL && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(ID, PersistentDataType.BYTE);
    }

    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    private static boolean source(Block block) {
        return loaded(block) && block.getType() == Material.LAVA
            && block.getBlockData() instanceof Levelled level && level.getLevel() == 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrict(BlockPlaceEvent event) {
        if (!tagged(event.getItemInHand()) || allowed(event.getBlock().getWorld())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage("The Lava Harvester can only operate on Giedi Prime.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (!event.canBuild() || !tagged(event.getItemInHand()) || !allowed(event.getBlock().getWorld())
            || !(event.getBlock().getState(false) instanceof Barrel barrel)) return;
        var face = event.getPlayer().getFacing().getOppositeFace();
        var data = (Directional) barrel.getBlockData();
        data.setFacing(face);
        barrel.setBlockData(data);
        barrel.customName(Component.text("Lava Harvester"));
        barrel.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        if (barrel.update(false, false)) track(barrel);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void forget(BlockBreakEvent event) { forget(event.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel barrel)
            || !barrel.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING)) return;
        for (var entity : event.getItems()) {
            if (entity.getItemStack().getType() != Material.BARREL) continue;
            entity.setItemStack(item());
            break;
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) { track(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        machines.stream().filter(block -> block.getWorld().equals(chunk.getWorld())
            && block.getX() >> 4 == chunk.getX() && block.getZ() >> 4 == chunk.getZ())
            .toList().forEach(this::forget);
    }

    @EventHandler
    public void disable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (var block : new ArrayList<>(machines)) forget(block);
        Bukkit.removeRecipe(ID);
    }

    private void track(Chunk chunk) {
        if (!allowed(chunk.getWorld())) return;
        for (var tile : chunk.getTileEntities(false)) {
            if (tile instanceof Barrel barrel
                && barrel.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING)) track(barrel);
        }
    }

    private void track(Barrel barrel) {
        var block = barrel.getBlock();
        machines.add(block);
        if (faces.containsKey(block)) return;
        var face = ((Directional) barrel.getBlockData()).getFacing();
        float yaw = switch (face) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        var display = block.getWorld().spawn(block.getLocation().add(.5, .5, .5), ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setViewRange(.7f);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setItemStack(item());
            entity.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotateY((float) Math.toRadians(yaw)), new Vector3f(1.008f), new Quaternionf()));
        });
        faces.put(block, display);
    }

    private void forget(Block block) {
        machines.remove(block);
        var face = faces.remove(block);
        if (face != null) face.remove();
    }

    private void tick() {
        if (machines.isEmpty()) return;
        if (guards == null) {
            try {
                guards = new RaidWorldGuard();
            } catch (ReflectiveOperationException | IllegalStateException unavailable) {
                return;
            }
        }
        for (int step = 0, max = Math.min(MACHINES_PER_CYCLE, machines.size()); step < max; step++) {
            var next = machines.getFirst();
            machines.removeFirst();
            if (!loaded(next) || !allowed(next.getWorld()) || !(next.getState(false) instanceof Barrel barrel)) {
                forget(next);
                continue;
            }
            String ownerId = barrel.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
            if (ownerId == null) {
                forget(next);
                continue;
            }
            UUID ownerUuid;
            try {
                ownerUuid = UUID.fromString(ownerId);
            } catch (IllegalArgumentException malformed) {
                forget(next);
                continue;
            }
            var owner = Bukkit.getPlayer(ownerUuid);
            machines.addLast(next);
            if (owner == null || owner.isDead() || owner.getWorld() != next.getWorld()
                || owner.getGameMode() != GameMode.SURVIVAL || !guards.harvest(owner, next)) continue;
            var rod = cooking.item(PRODUCT, WORLD);
            rod.setAmount(1);
            var inventory = barrel.getInventory();
            int slot = outputSlot(inventory, rod);
            if (slot < 0) continue;
            for (var face : ADJACENT) {
                var lava = next.getRelative(face);
                if (!source(lava) || !lava.getWorld().getWorldBorder().isInside(lava.getLocation())
                    || !guards.harvest(owner, lava)) continue;
                // Give other native protection handlers a chance to refuse the operation.
                var permission = new BlockBreakEvent(lava, owner);
                permission.setDropItems(false);
                permission.setExpToDrop(0);
                Bukkit.getPluginManager().callEvent(permission);
                if (permission.isCancelled() || !source(lava)) continue;
                if (!(next.getState(false) instanceof Barrel current)
                    || !ownerId.equals(current.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING))) break;
                // Listeners may have changed output after the first room check.
                slot = outputSlot(inventory, rod);
                if (slot < 0) break;
                harvest(lava, inventory, slot, rod);
                break;
            }
        }
    }

    private static int outputSlot(Inventory inventory, ItemStack rod) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var existing = inventory.getItem(slot);
            if (existing != null && existing.isSimilar(rod)
                && existing.getAmount() < Math.min(existing.getMaxStackSize(), inventory.getMaxStackSize())) return slot;
        }
        return inventory.firstEmpty();
    }

    private static void harvest(Block lava, Inventory inventory, int slot, ItemStack rod) {
        var previous = inventory.getItem(slot);
        var before = previous == null || previous.isEmpty() ? null : previous.clone();
        var source = lava.getBlockData();
        inventory.setItem(slot, before == null ? rod : before.asQuantity(before.getAmount() + 1));
        try {
            lava.setType(Material.AIR, true);
            // A neighbouring update can put flowing lava back immediately. Only an unconsumed source rolls back.
            if (source(lava)) inventory.setItem(slot, before);
        } catch (RuntimeException failure) {
            inventory.setItem(slot, before);
            lava.setBlockData(source, false);
            throw failure;
        }
    }
}
