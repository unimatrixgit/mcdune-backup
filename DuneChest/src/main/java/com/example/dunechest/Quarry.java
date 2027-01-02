package com.example.dunechest;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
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
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class Quarry implements Listener {
    private static final NamespacedKey ID = key("quarry");
    private static final NamespacedKey PUMP = key("fluid_pump");
    private static final NamespacedKey PUMP_BODY = key("is_fluid_pump");
    private static final NamespacedKey OWNER = key("quarry_owner");
    private static final NamespacedKey CURSOR = key("quarry_cursor");
    private static final NamespacedKey TIER = key("quarry_tier");
    private static final NamespacedKey PUMP_MODEL = new NamespacedKey("dunerealms", "tekkit/fluid_pump");
    private static final int EMPTY_SCAN_BUDGET = 128;
    private static final int QUARRIES_PER_PULSE = 8;
    private static final int POWER_TICKS = 20;
    private static final int WATER_POWER_TICKS = POWER_TICKS * 5 / 4;
    private static final ItemStack PICK = new ItemStack(Material.DIAMOND_PICKAXE);
    private final ArrayDeque<Block> queue = new ArrayDeque<>();
    private final MachineFaces faces = new MachineFaces();
    private final TekkitPower power = new TekkitPower();

    private final Plugin plugin;
    private Quarry(Plugin plugin) { this.plugin = plugin; }

    static Quarry start(Plugin plugin) {
        var recipe = new ShapedRecipe(ID, item(false));
        recipe.shape("IPI", "RBR", "ICI");
        recipe.setIngredient('I', Material.IRON_BLOCK);
        recipe.setIngredient('P', Material.DIAMOND_PICKAXE);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('C', Material.COPPER_BLOCK);
        Bukkit.addRecipe(recipe);
        upgrade(QuarryTier.BASIC, QuarryTier.GOLD, Material.GOLD_BLOCK);
        upgrade(QuarryTier.GOLD, QuarryTier.DIAMOND, Material.DIAMOND_BLOCK);
        BucketStation.register();
        var pump = new ShapedRecipe(PUMP, item(true));
        pump.shape("CPC", "GBG", "CRC");
        pump.setIngredient('C', Material.COPPER_INGOT);
        pump.setIngredient('P', Material.PISTON);
        pump.setIngredient('G', Material.GLASS);
        pump.setIngredient('B', Material.BARREL);
        pump.setIngredient('R', Material.REDSTONE);
        Bukkit.addRecipe(pump);
        var quarry = new Quarry(plugin);
        Bukkit.getPluginManager().registerEvents(quarry, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) quarry.track(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, quarry::tick, 20, 5);
        return quarry;
    }

    void stop() { BucketStation.stop(); Bukkit.removeRecipe(ID); Bukkit.removeRecipe(key("gold_quarry")); Bukkit.removeRecipe(key("diamond_quarry")); Bukkit.removeRecipe(PUMP); faces.clear(); }

    private static NamespacedKey key(String value) { return new NamespacedKey("dunetekkit", value); }

    private static void upgrade(QuarryTier base, QuarryTier next, Material metal) {
        var recipe = new ShapedRecipe(key(next.key), item(false, next));
        recipe.shape("MMM", "MQM", "MMM");
        recipe.setIngredient('M', metal);
        recipe.setIngredient('Q', new org.bukkit.inventory.RecipeChoice.ExactChoice(item(false, base)));
        Bukkit.addRecipe(recipe);
    }

    static QuarryTier tier(org.bukkit.persistence.PersistentDataContainer tags) {
        return QuarryTier.from(tags.getOrDefault(TIER, PersistentDataType.BYTE, (byte) 1));
    }

    private static NamespacedKey model(QuarryTier tier) {
        return new NamespacedKey("dunerealms", "tekkit/" + tier.key);
    }

    private static ItemStack item(boolean pump) { return item(pump, QuarryTier.BASIC); }

    private static ItemStack item(boolean pump, QuarryTier tier) {
        var result = new ItemStack(Material.BARREL);
        result.editMeta(meta -> {
            meta.displayName(Component.text(pump ? "Fluid Pump" : tier.name));
            meta.setItemModel(pump ? PUMP_MODEL : model(tier));
            meta.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
            if (!pump && tier != QuarryTier.BASIC) {
                meta.getPersistentDataContainer().set(TIER, PersistentDataType.BYTE, (byte) tier.tier);
                meta.lore(List.of(Component.text(tier.chunks + " chunks: 2 wide, " + tier.chunks/2 + " forward"),
                        Component.text("Starts directly ahead and extends right.")));
            }
            if (pump) meta.getPersistentDataContainer().set(PUMP_BODY, PersistentDataType.BYTE, (byte) 1);
        });
        return result;
    }

    private static Barrel quarry(Block block) {
        return block.getType() == Material.BARREL && block.getState(false) instanceof Barrel barrel
            && barrel.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING) ? barrel : null;
    }

    static void tag(ItemStack stack) { stack.editMeta(m -> m.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte)1)); }

    private static boolean tagged(ItemStack item) {
        return item.getType() == Material.BARREL && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(ID, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrict(BlockPlaceEvent event) {
        if (!tagged(event.getItemInHand())) return;
        if (BucketStation.kind(event.getItemInHand().getItemMeta().getPersistentDataContainer()) != null) return;
        var block = event.getBlock();
        var target = block.getRelative(event.getPlayer().getFacing());
        if (block.getX() >> 4 != target.getX() >> 4 || block.getZ() >> 4 != target.getZ() >> 4) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage("Place this machine at a chunk edge facing into the target chunk.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (!tagged(event.getItemInHand()) || !(event.getBlock().getState(false) instanceof Barrel barrel)) return;
        var facing = (Directional) barrel.getBlockData();
        facing.setFacing(event.getPlayer().getFacing());
        barrel.setBlockData(facing);
        boolean pump = event.getItemInHand().getItemMeta().getPersistentDataContainer().has(PUMP_BODY);
        var tier = tier(event.getItemInHand().getItemMeta().getPersistentDataContainer());
        if (!pump && tier != QuarryTier.BASIC)
            barrel.getPersistentDataContainer().set(TIER, PersistentDataType.BYTE, (byte) tier.tier);
        var station = BucketStation.kind(event.getItemInHand().getItemMeta().getPersistentDataContainer());
        if (station != null) station.mark(barrel.getPersistentDataContainer());
        barrel.customName(Component.text(station != null ? station.title : pump ? "Fluid Pump" : tier.name));
        if (pump) barrel.getPersistentDataContainer().set(PUMP_BODY, PersistentDataType.BYTE, (byte) 1);
        barrel.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        if (barrel.update(false, false)) { track(barrel); Bukkit.getScheduler().runTask(plugin, () -> MachineDock.attach((DuneChest)plugin,event.getBlock(),event.getPlayer())); }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel barrel) || !barrel.getPersistentDataContainer().has(OWNER)) return;
        faces.remove(event.getBlock());
        BucketStation.forget(event.getBlock());
        queue.remove(event.getBlock());
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() != Material.BARREL) continue;
            var station = BucketStation.kind(barrel.getPersistentDataContainer());
            drop.setItemStack(station != null ? station.item() : item(barrel.getPersistentDataContainer().has(PUMP_BODY), tier(barrel.getPersistentDataContainer())));
            break;
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) { track(event.getChunk()); }

    private void track(org.bukkit.Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) {
            if (tile instanceof Barrel barrel && barrel.getPersistentDataContainer().has(OWNER)) track(barrel);
        }
    }

    private void track(Barrel barrel) {
        var block = barrel.getBlock();
        if (!queue.contains(block)) queue.addLast(block);
        var station = BucketStation.kind(barrel.getPersistentDataContainer());
        faces.show(block, ((Directional) barrel.getBlockData()).getFacing(),
            station != null ? station.model() : barrel.getPersistentDataContainer().has(PUMP_BODY) ? PUMP_MODEL : model(tier(barrel.getPersistentDataContainer())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.remove(chunk);
        queue.removeIf(b -> {
            boolean unload = b.getWorld() == chunk.getWorld() && b.getX() >> 4 == chunk.getX() && b.getZ() >> 4 == chunk.getZ();
            if (unload) BucketStation.forget(b);
            return unload;
        });
    }

    private void tick() {
        for (int step = 0, limit = Math.min(QUARRIES_PER_PULSE, queue.size()); step < limit; step++) {
            var block = queue.removeFirst();
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) continue;
            var quarry = quarry(block);
            if (quarry == null) { BucketStation.forget(block); faces.remove(block); continue; }
            queue.addLast(block);
            var owner = Bukkit.getPlayer(UUID.fromString(quarry.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING)));
            if (owner == null || owner.isDead() || owner.getWorld() != block.getWorld() || owner.getGameMode() != GameMode.SURVIVAL) continue;
            if (!MachineDock.paused(quarry)) excavate(quarry, owner);
        }
    }

    private void excavate(Barrel quarry, Player owner) {
        var data = quarry.getPersistentDataContainer();
        var world = quarry.getWorld();
        var station = BucketStation.kind(data);
        if (station != null) {
            station.work(quarry, owner, power);
            return;
        }
        var facing = ((Directional) quarry.getBlockData()).getFacing();
        var front = quarry.getBlock().getRelative(facing);
        var tier = data.has(PUMP_BODY) ? QuarryTier.BASIC : tier(data);
        boolean pump = data.has(PUMP_BODY);
        int cursor = data.getOrDefault(CURSOR, PersistentDataType.INTEGER, 0);
        int startingCursor = cursor;
        int limit = Math.max(0, quarry.getY() - world.getMinHeight() - 1) * 256 * tier.chunks;
        for (int scanned = 0; scanned < EMPTY_SCAN_BUDGET && cursor < limit; scanned++) {
            int ahead = tier.forward(cursor), right = tier.right(cursor);
            int chunkX = (front.getX() >> 4) + ahead * facing.getModX() - right * facing.getModZ();
            int chunkZ = (front.getZ() >> 4) + ahead * facing.getModZ() + right * facing.getModX();
            if (!world.isChunkLoaded(chunkX, chunkZ)) break;
            int x = (chunkX << 4) + (cursor & 15);
            int y = quarry.getY() - 1 - tier.layer(cursor);
            int z = (chunkZ << 4) + (cursor >> 4 & 15);
            var target = world.getBlockAt(x, y, z);
            var type = target.getType();
            if ((pump ? type != Material.WATER : type == Material.WATER) || type.isAir() || type == Material.BEDROCK
                || target.getBlockData() instanceof Levelled level && (type == Material.WATER || type == Material.LAVA)
                    && level.getLevel() != 0) {
                cursor++;
                continue;
            }
            if (!mine(quarry, target, owner)) break;
            cursor++;
            break;
        }
        if (startingCursor != cursor) {
            data.set(CURSOR, PersistentDataType.INTEGER, cursor);
            quarry.update(false, false);
        }
    }

    private boolean mine(Barrel quarry, Block target, Player owner) {
        var type = target.getType();
        if (target.getState(false) instanceof TileState || type.getHardness() < 0
            || !target.getWorld().getWorldBorder().isInside(target.getLocation())) return false;
        var storage = MachineDock.inventory(quarry,false);
        if (storage == null) return false;
        var trial = Bukkit.createInventory(null, storage.getSize());
        trial.setContents(Arrays.stream(storage.getContents()).map(i -> i == null ? null : i.clone()).toArray(ItemStack[]::new));
        List<ItemStack> drops;
        if (type == Material.WATER) {
            drops = List.of(new ItemStack(Material.WATER_BUCKET));
        } else if (type == Material.LAVA) {
            drops = List.of(new ItemStack(Material.OBSIDIAN));
        } else {
            drops = List.copyOf(target.getDrops(PICK, owner));
        }
        for (var drop : drops) if (!MachineOutput.mark(drop, target.getWorld())) return false;
        if (!trial.addItem(drops.toArray(ItemStack[]::new)).isEmpty()) return false;
        var permit = new BlockBreakEvent(target, owner);
        permit.setDropItems(false);
        permit.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(permit);
        if (permit.isCancelled() || !power.draw(quarry.getBlock(), type == Material.WATER ? WATER_POWER_TICKS : POWER_TICKS)) return false;
        target.setType(Material.AIR, true);
        storage.setContents(trial.getContents());
        return true;
    }
}
