package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class HazelnutPods implements Listener {
    private final String podPrefix;
    private final String product;
    private final String worldName;
    private final Material supportLog;
    private static final NamespacedKey DISPLAY = new NamespacedKey("dunerealms", "hazelnut_pod_display");
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<Block, ItemDisplay> displays = new HashMap<>();
    private final java.util.Set<BlockPlaceEvent> customPlacements = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private HazelnutPods(Plugin plugin, RegionalCooking cooking, String product,
                         String worldName, Material supportLog, String podPrefix) {
        this.plugin = plugin;
        this.cooking = cooking;
        this.product = product;
        this.worldName = worldName;
        this.supportLog = supportLog;
        this.podPrefix = podPrefix;
    }

    static void start(Plugin plugin, RegionalCooking cooking, String server) {
        if (server.equals("caladan"))
            new HazelnutPods(plugin, cooking, "hazelnuts", server, Material.OAK_LOG, "hazelnut_pod/").register();
        if (CoffeeBrewing.WORLDS.contains(server) && cooking.product("coffee_beans") != null)
            new HazelnutPods(plugin, cooking, "coffee_beans", server, Material.CHERRY_LOG, "coffee_pod/").register();
    }

    private void register() {
        var support = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft("supports_cocoa"), Material.class);
        if (support == null || !support.isTagged(supportLog)) {
            plugin.getLogger().warning(worldName + " " + product + " pods require the native cocoa support datapack");
            return;
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        World world = Bukkit.getWorld(worldName);
        if (world != null) for (Chunk chunk : world.getLoadedChunks()) restore(chunk);
        plugin.getLogger().info(product.equals("hazelnuts") ? "Caladan hazelnut pods ready" : worldName + " coffee pods ready");
    }

    private boolean local(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && world.getName().equals(worldName);
    }

    private NamespacedKey key(Block block) {
        return key(block, podPrefix);
    }

    private static NamespacedKey key(Block block, String prefix) {
        return new NamespacedKey("dunerealms", prefix + (block.getX() & 15) + "/" + block.getY() + "/" + (block.getZ() & 15));
    }

    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    private boolean marked(Block block) {
        return local(block.getWorld()) && loaded(block)
            && block.getChunk().getPersistentDataContainer().has(key(block), PersistentDataType.BYTE);
    }

    static ItemStack orchardYield(JarvisTranslator plugin, Block block) {
        if (!loaded(block) || block.getType() != Material.COCOA
            || !(block.getBlockData() instanceof org.bukkit.block.data.type.Cocoa pod)
            || pod.getAge() != pod.getMaximumAge()) return null;
        Block log = block.getRelative(pod.getFacing());
        if (!loaded(log)) return null;
        var support = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft("supports_cocoa"), Material.class);
        if (support == null || !support.isTagged(log.getType())) return null;
        var tags = block.getChunk().getPersistentDataContainer();
        boolean hazelnut = tags.has(key(block, "hazelnut_pod/"), PersistentDataType.BYTE);
        boolean coffee = tags.has(key(block, "coffee_pod/"), PersistentDataType.BYTE);
        if (!hazelnut && !coffee) {
            var cocoa = new ItemStack(Material.COCOA_BEANS, 3);
            plugin.markCreatedItem(cocoa, block.getWorld());
            return cocoa;
        }
        if (hazelnut && coffee) return null;
        String product = hazelnut ? "hazelnuts" : "coffee_beans";
        for (var registered : org.bukkit.event.HandlerList.getRegisteredListeners(plugin)) {
            if (registered.getListener() instanceof HazelnutPods pods && pods.product.equals(product)
                && pods.marked(block) && pods.support(log)) {
                var result = pods.cooking.item(product, pods.worldName);
                result.setAmount(3);
                return result;
            }
        }
        return null;
    }

    private boolean support(Block block) {
        return block.getType() == supportLog;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrictVanillaOakPlacement(BlockPlaceEvent event) {
        if (customPlacements.contains(event)) return;
        Block block = event.getBlockPlaced();
        if (block.getType() == Material.COCOA && seed(event.getItemInHand())) { event.setCancelled(true); return; }
        if (local(block.getWorld()) && block.getType() == Material.COCOA
            && event.getItemInHand().getType() == Material.COCOA_BEANS
            && block.getBlockData() instanceof Directional cocoa
            && support(block.getRelative(cocoa.getFacing()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void plant(PlayerInteractEvent event) {
        Block log = event.getClickedBlock();
        ItemStack seed = event.getItem();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null || log == null
            || !local(log.getWorld()) || !support(log) || !event.getBlockFace().isCartesian()
            || event.getBlockFace().getModY() != 0 || !seed(seed)
            || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY
            || event.useItemInHand() == org.bukkit.event.Event.Result.DENY) return;
        var player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        Block at = log.getRelative(event.getBlockFace());
        if (!loaded(at) || !at.getType().isAir()) return;

        var before = at.getState();
        var cocoa = (Directional) Material.COCOA.createBlockData();
        cocoa.setFacing(event.getBlockFace().getOppositeFace());
        at.setBlockData(cocoa, false);
        var place = new BlockPlaceEvent(at, before, log, seed.clone(), player, true, event.getHand());
        customPlacements.add(place);
        try { Bukkit.getPluginManager().callEvent(place); }
        finally { customPlacements.remove(place); }
        ItemStack current = player.getInventory().getItem(event.getHand());
        if (place.isCancelled() || !place.canBuild() || !seed(current)
            || at.getType() != Material.COCOA || !support(log)) {
            if (at.getBlockData().equals(cocoa)) before.update(true, false);
            return;
        }
        at.getChunk().getPersistentDataContainer().set(key(at), PersistentDataType.BYTE, (byte) 1);
        if (player.getGameMode() == GameMode.SURVIVAL) {
            ItemStack remaining = current.clone();
            remaining.setAmount(remaining.getAmount() - 1);
            player.getInventory().setItem(event.getHand(), remaining.getAmount() == 0 ? null : remaining);
        }
        event.setCancelled(true);
        player.swingHand(event.getHand());
        render(at);
        at.getWorld().playSound(at.getLocation(), Sound.BLOCK_WOOD_PLACE, 0.8f, 1.2f);
    }

    private boolean seed(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return false;
        var data = stack.getItemMeta().getPersistentDataContainer();
        return product.equals(data.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))
            && product.equals(data.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING))
            && (product.equals("hazelnuts") ? "caladan".equals(data.get(ItemOrigin.WORLD, PersistentDataType.STRING))
                : CoffeeBrewing.WORLDS.contains(data.getOrDefault(ItemOrigin.WORLD, PersistentDataType.STRING, "")));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void grow(BlockGrowEvent event) {
        if (marked(event.getBlock())) Bukkit.getScheduler().runTask(plugin, () -> render(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (marked(block)) Bukkit.getScheduler().runTask(plugin, () -> render(block));
        if (!local(block.getWorld()) || !support(block)) return;
        for (BlockFace side : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block pod = block.getRelative(side);
            if (marked(pod)) Bukkit.getScheduler().runTask(plugin, () -> render(pod));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void harvest(BlockDropItemEvent event) {
        Block at = event.getBlock();
        if (!marked(at) || event.getBlockState().getType() != Material.COCOA) return;
        for (Item drop : event.getItems()) convert(drop);
        Bukkit.getScheduler().runTask(plugin, () -> render(at));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void detached(ItemSpawnEvent event) {
        Item drop = event.getEntity();
        if (drop.getItemStack().getType() != Material.COCOA_BEANS) return;
        Block at = drop.getLocation().getBlock();
        if (!marked(at)) return;
        // Shape updates spawn the original loot before replacing the pod with air.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (event.isCancelled() || !drop.isValid() || !loaded(at) || at.getType() == Material.COCOA) return;
            convert(drop);
            render(at);
        });
    }

    private void convert(Item drop) {
        ItemStack original = drop.getItemStack();
        if (original.getType() != Material.COCOA_BEANS || seed(original)) return;
        ItemStack replacement = cooking.item(product, worldName);
        replacement.setAmount(original.getAmount());
        drop.setItemStack(replacement);
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (local(event.getWorld())) restore(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        if (!local(event.getWorld())) return;
        int x = event.getChunk().getX(), z = event.getChunk().getZ();
        displays.entrySet().removeIf(entry -> {
            Block block = entry.getKey();
            if ((block.getX() >> 4) != x || (block.getZ() >> 4) != z) return false;
            HazelnutPodVisuals.removeLater(plugin,entry.getValue());
            return true;
        });
    }

    private void restore(Chunk chunk) {
        for (var entry : chunk.getPersistentDataContainer().getKeys()) {
            if (!entry.getNamespace().equals("dunerealms") || !entry.getKey().startsWith(podPrefix)) continue;
            try {
                String[] parts = entry.getKey().substring(podPrefix.length()).split("/");
                if (parts.length != 3) continue;
                int x = Integer.parseInt(parts[0]), y = Integer.parseInt(parts[1]), z = Integer.parseInt(parts[2]);
                if (x >= 0 && x < 16 && z >= 0 && z < 16 && y >= chunk.getWorld().getMinHeight() && y < chunk.getWorld().getMaxHeight()) {
                    Block pod = chunk.getBlock(x, y, z);
                    Bukkit.getScheduler().runTask(plugin, () -> render(pod));
                }
            } catch (NumberFormatException ignored) {
                // A malformed saved coordinate has no physical block to recover.
            }
        }
    }

    private void render(Block block) {
        if (!marked(block)) return;
        ItemDisplay previous = displays.remove(block);
        if (previous != null) previous.remove();
        if (block.getType() != Material.COCOA || !(block.getBlockData() instanceof Ageable age)
            || !(block.getBlockData() instanceof Directional facing)) {
            block.getChunk().getPersistentDataContainer().remove(key(block));
            return;
        }
        var side = facing.getFacing();
        var at = HazelnutPodVisuals.position(block,side,age.getAge());
        ItemStack model = new ItemStack(Material.COCOA_BEANS);
        var meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("dunerealms", (product.equals("hazelnuts") ? "hazelnut/pod_" : "coffee/pod_") + age.getAge()));
        model.setItemMeta(meta);
        displays.put(block, block.getWorld().spawn(at, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            display.setItemStack(model);
            HazelnutPodVisuals.configure(display,age.getAge());
            display.getPersistentDataContainer().set(DISPLAY, PersistentDataType.BYTE, (byte) 1);
        }));
    }
}
