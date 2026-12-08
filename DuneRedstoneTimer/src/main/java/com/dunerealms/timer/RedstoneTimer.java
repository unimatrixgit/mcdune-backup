package com.dunerealms.timer;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Lectern;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class RedstoneTimer extends JavaPlugin implements Listener {
    private static final int TICKS_PER_SECOND = 20;
    private static final int PULSE_TICKS = 4;
    private static final int MIN_SECONDS = 1;
    private static final int MAX_SECONDS = 3600;
    private static final int DEFAULT_SECONDS = 5;
    private static final int MAX_EDGES_PER_TICK = 256;
    private static final Set<String> WORLDS = Set.of("arrakis", "caladan", "kaitain", "giedi_prime",
        "sigma_draconis_iv", "salusa_secundus");
    private static final NamespacedKey TIMER = new NamespacedKey("dunerealms", "redstone_timer");
    private static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "redstone_timer_owner");
    private static final NamespacedKey RUNNING = new NamespacedKey("dunerealms", "redstone_timer_enabled");
    private static final NamespacedKey SKIN = new NamespacedKey("dunerealms", "redstone_timer_skin");
    private static final NamespacedKey ACTIVE_MODEL = new NamespacedKey("dunerealms", "redstone_timer_active");

    private record Position(UUID world, int x, int y, int z) {
        static Position of(Block block) {
            return new Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
        Block loadedBlock() {
            World level = Bukkit.getWorld(world);
            return level != null && level.isChunkLoaded(x >> 4, z >> 4) ? level.getBlockAt(x, y, z) : null;
        }
    }

    private record Settings(String owner, int seconds, boolean enabled) {}

    private record Edge(Position position, long tick, long sequence, boolean rising) implements Comparable<Edge> {
        @Override public int compareTo(Edge other) {
            int order = Long.compare(tick, other.tick);
            return order == 0 ? Long.compare(sequence, other.sequence) : order;
        }
    }

    private final Map<Position, Edge> scheduled = new HashMap<>();
    private final TreeSet<Edge> due = new TreeSet<>();
    private final Map<Position, ItemDisplay> displays = new HashMap<>();
    private long tick;
    private long sequence;

    @Override public void onEnable() {
        ShapedRecipe recipe = new ShapedRecipe(TIMER, item(false));
        recipe.shape("CRC", "QKQ", "SSS");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('R', Material.REPEATER);
        recipe.setIngredient('Q', Material.QUARTZ);
        recipe.setIngredient('K', Material.CLOCK);
        recipe.setIngredient('S', Material.SMOOTH_STONE);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::advance, 1, 1);
        for (World world : Bukkit.getWorlds()) {
            if (supports(world)) for (Chunk chunk : world.getLoadedChunks()) restore(chunk);
        }
        for (Player player : Bukkit.getOnlinePlayers()) player.discoverRecipe(TIMER);
        getLogger().info("Redstone Timer ready; native signal, 1-3600 second intervals");
    }

    @Override public void onDisable() {
        Bukkit.removeRecipe(TIMER);
        for (Position position : List.copyOf(displays.keySet())) stopViewing(position);
        due.clear();
        scheduled.clear();
    }

    private static boolean supports(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && WORLDS.contains(world.getName());
    }

    private static ItemStack item(boolean pulse) {
        ItemStack result = new ItemStack(Material.LECTERN);
        result.editMeta(meta -> {
            meta.displayName(Component.text("Redstone Timer", NamedTextColor.GOLD));
            meta.lore(List.of(Component.text("Right-click to set the pulse interval.", NamedTextColor.GRAY)));
            meta.setItemModel(pulse ? ACTIVE_MODEL : TIMER);
            meta.getPersistentDataContainer().set(TIMER, PersistentDataType.BYTE, (byte) 1);
        });
        return result;
    }

    private static boolean timerItem(ItemStack stack) {
        return stack != null && stack.getType() == Material.LECTERN && stack.hasItemMeta()
            && Byte.valueOf((byte) 1).equals(stack.getItemMeta().getPersistentDataContainer()
                .get(TIMER, PersistentDataType.BYTE));
    }

    private static Settings settings(BlockState state) {
        if (!(state instanceof Lectern lectern) || !supports(lectern.getWorld())) return null;
        var data = lectern.getPersistentDataContainer();
        String owner = data.get(OWNER, PersistentDataType.STRING);
        Integer seconds = data.get(TIMER, PersistentDataType.INTEGER);
        if (owner == null || seconds == null || seconds < MIN_SECONDS || seconds > MAX_SECONDS) return null;
        boolean enabled = Byte.valueOf((byte) 1).equals(data.get(RUNNING, PersistentDataType.BYTE));
        return new Settings(owner, seconds, enabled);
    }

    private static boolean save(Lectern lectern, Settings settings) {
        var data = lectern.getPersistentDataContainer();
        data.set(OWNER, PersistentDataType.STRING, settings.owner());
        data.set(TIMER, PersistentDataType.INTEGER, settings.seconds());
        data.set(RUNNING, PersistentDataType.BYTE, settings.enabled() ? (byte) 1 : (byte) 0);
        return lectern.update(false, false);
    }

    private void schedule(Position position, long target, boolean rising) {
        Edge edge = new Edge(position, target, ++sequence, rising);
        Edge previous = scheduled.put(position, edge);
        if (previous != null) due.remove(previous);
        due.add(edge);
    }

    private void unschedule(Position position) {
        Edge previous = scheduled.remove(position);
        if (previous != null) due.remove(previous);
    }

    private void advance() {
        tick++;
        for (int i = 0; i < MAX_EDGES_PER_TICK && !due.isEmpty() && due.first().tick() <= tick; i++) {
            Edge edge = due.pollFirst();
            scheduled.remove(edge.position(), edge);
            Block block = edge.position().loadedBlock();
            Settings settings = block == null ? null : settings(block.getState());
            if (settings == null) {
                removeVisual(edge.position());
                continue;
            }
            if (!settings.enabled()) {
                power(block, false);
                continue;
            }
            if (edge.rising() && power(block, true)) {
                schedule(edge.position(), tick + PULSE_TICKS, false);
            } else {
                power(block, false);
                long elapsedPulse = edge.rising() ? 0 : PULSE_TICKS;
                schedule(edge.position(), tick + settings.seconds() * TICKS_PER_SECOND - elapsedPulse, true);
            }
        }
    }

    private boolean power(Block block, boolean on) {
        if (!(block.getBlockData() instanceof Powerable power) || block.getType() != Material.LECTERN) return false;
        if (power.isPowered() == on) return on;
        var change = new BlockRedstoneEvent(block, on ? 0 : 15, on ? 15 : 0);
        Bukkit.getPluginManager().callEvent(change);
        if (on && change.getNewCurrent() != 15) return false;
        if (block.getType() != Material.LECTERN || settings(block.getState()) == null) return false;
        power = (Powerable) block.getBlockData();
        power.setPowered(on);
        block.setBlockData(power, true);
        ItemDisplay display = displays.get(Position.of(block));
        if (display != null && display.isValid()) display.setItemStack(item(on));
        return on;
    }

    private void mount(Block block, Settings settings) {
        Position position = Position.of(block);
        if (!displays.containsKey(position) || !displays.get(position).isValid()) {
            var location = block.getLocation().add(.5, .5, .5);
            var facing = ((Directional) block.getBlockData()).getFacing();
            float angle = switch (facing) {
                case EAST -> -90;
                case SOUTH -> 180;
                case WEST -> 90;
                default -> 0;
            };
            displays.put(position, block.getWorld().spawn(location, ItemDisplay.class, display -> {
                display.getPersistentDataContainer().set(SKIN, PersistentDataType.BYTE, (byte) 1);
                display.setItemStack(item(false));
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                display.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateY((float) Math.toRadians(angle)), new Vector3f(1.004f), new Quaternionf()));
                display.setBrightness(new org.bukkit.entity.Display.Brightness(11, 0));
                display.setPersistent(false);
                display.setViewRange(.6f);
            }));
        }
        power(block, false);
        if (settings.enabled()) schedule(position, tick + settings.seconds() * TICKS_PER_SECOND, true);
    }

    private void removeVisual(Position position) {
        ItemDisplay display = displays.remove(position);
        if (display != null) display.remove();
    }

    private void stopViewing(Position position) {
        unschedule(position);
        Block block = position.loadedBlock();
        if (block != null && settings(block.getState()) != null) power(block, false);
        removeVisual(position);
    }

    private void restore(Chunk chunk) {
        for (BlockState tile : chunk.getTileEntities()) {
            Settings settings = settings(tile);
            if (settings != null) mount(tile.getBlock(), settings);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void track(PlayerTrackEntityEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(SKIN, PersistentDataType.BYTE)
                && FloodgateViewer.bedrock(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler public void join(PlayerJoinEvent event) {
        event.getPlayer().discoverRecipe(TIMER);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void rejectUnsupportedPlacement(BlockPlaceEvent event) {
        if (timerItem(event.getItemInHand()) && (!supports(event.getBlock().getWorld())
                || event.getPlayer().getGameMode() == GameMode.SPECTATOR)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Place the timer in a survival overworld.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (!event.canBuild() || !timerItem(event.getItemInHand()) || !supports(block.getWorld())
                || !(block.getState() instanceof Lectern lectern)) return;
        var settings = new Settings(event.getPlayer().getUniqueId().toString(), DEFAULT_SECONDS, false);
        if (save(lectern, settings)) mount(block, settings);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void use(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null || event.useInteractedBlock() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        Settings settings = settings(block.getState());
        if (settings == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!owns(player, settings)) {
            player.sendMessage(Component.text("Only the timer’s owner can change its settings.", NamedTextColor.RED));
            return;
        }
        var menu = new TimerMenu(Position.of(block));
        menu.draw(settings);
        player.openInventory(menu.inventory);
    }

    private static boolean owns(Player player, Settings settings) {
        return player.getGameMode() != GameMode.SPECTATOR && player.getUniqueId().toString().equals(settings.owner());
    }

    @EventHandler(ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof TimerMenu menu)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= menu.inventory.getSize()
                || !(event.getWhoClicked() instanceof Player player)) return;
        Block block = menu.position.loadedBlock();
        if (block == null || !block.getWorld().equals(player.getWorld())
                || block.getLocation().distanceSquared(player.getLocation()) > 64
                || !(block.getState() instanceof Lectern lectern)) return;
        Settings current = settings(lectern);
        if (current == null || !owns(player, current)) return;
        int delta = switch (event.getRawSlot()) {
            case 10 -> -60;
            case 11 -> -10;
            case 12 -> -1;
            case 14 -> 1;
            case 15 -> 10;
            case 16 -> 60;
            default -> 0;
        };
        boolean toggled = event.getRawSlot() == 22;
        if (delta == 0 && !toggled) return;
        int seconds = Math.clamp(current.seconds() + delta, MIN_SECONDS, MAX_SECONDS);
        Settings changed = new Settings(current.owner(), seconds, toggled ? !current.enabled() : current.enabled());
        if (changed.equals(current) || !save(lectern, changed)) return;
        unschedule(menu.position);
        power(block, false);
        if (changed.enabled()) schedule(menu.position, tick + seconds * TICKS_PER_SECOND, true);
        menu.draw(changed);
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof TimerMenu) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void collect(BlockDropItemEvent event) {
        if (settings(event.getBlockState()) == null) return;
        for (Item drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.LECTERN) {
                drop.setItemStack(item(false));
                break;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breakBlock(org.bukkit.event.block.BlockBreakEvent event) {
        if (settings(event.getBlock().getState()) == null) return;
        Position position = Position.of(event.getBlock());
        Bukkit.getScheduler().runTask(this, () -> {
            Block block = position.loadedBlock();
            if (block == null || settings(block.getState()) == null) stopViewing(position);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void blast(BlockExplodeEvent event) { cleanBlast(event.blockList()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void blast(EntityExplodeEvent event) { cleanBlast(event.blockList()); }

    private void cleanBlast(List<Block> targets) {
        var timers = targets.stream().map(Position::of).filter(displays::containsKey).toList();
        if (timers.isEmpty()) return;
        Bukkit.getScheduler().runTask(this, () -> {
            for (Position position : timers) {
                Block block = position.loadedBlock();
                if (block == null || settings(block.getState()) == null) stopViewing(position);
            }
        });
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (supports(event.getWorld())) restore(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        for (BlockState tile : chunk.getTileEntities()) {
            Position position = Position.of(tile.getBlock());
            if (displays.containsKey(position)) stopViewing(position);
        }
    }

    private static final class TimerMenu implements InventoryHolder {
        private final Position position;
        private final Inventory inventory = Bukkit.createInventory(this, 27, Component.text("Redstone Timer"));

        TimerMenu(Position position) { this.position = position; }
        @Override public Inventory getInventory() { return inventory; }

        void draw(Settings settings) {
            inventory.setItem(10, button(Material.REDSTONE, "−60 seconds"));
            inventory.setItem(11, button(Material.REDSTONE, "−10 seconds"));
            inventory.setItem(12, button(Material.REDSTONE, "−1 second"));
            inventory.setItem(13, button(Material.CLOCK, "Interval: " + settings.seconds() + " seconds"));
            inventory.setItem(14, button(Material.GLOWSTONE_DUST, "+1 second"));
            inventory.setItem(15, button(Material.GLOWSTONE_DUST, "+10 seconds"));
            inventory.setItem(16, button(Material.GLOWSTONE_DUST, "+60 seconds"));
            inventory.setItem(22, button(settings.enabled() ? Material.LIME_DYE : Material.GRAY_DYE,
                settings.enabled() ? "Running · Click to stop" : "Stopped · Click to start"));
        }

        private static ItemStack button(Material material, String label) {
            ItemStack item = new ItemStack(material);
            item.editMeta(meta -> meta.displayName(Component.text(label)));
            return item;
        }
    }
}
