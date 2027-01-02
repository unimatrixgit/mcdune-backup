package com.dunerealms.jarvis;

import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class RenewablePower implements Listener {
    static final int COAL_POWER_PER_TICK = 500;
    static final int WIND_POWER_PER_TICK = 2000;
    static final int SOLAR_POWER_PER_TICK = 2500;
    static final int RESERVE_TICKS = 2400;
    private static final NamespacedKey BATTERY_CHARGE = new NamespacedKey("dunerealms", "battery_box_charge");
    private static final NamespacedKey DEVICE = new NamespacedKey("dunerealms", "power_device");
    private static final Set<String> SOLAR_WORLDS = Set.of("caladan", "kaitain", "salusa_secundus");

    private final java.util.Map<Block,org.bukkit.entity.ItemDisplay> faces = new java.util.HashMap<>();
    private static final NamespacedKey FRONT = new NamespacedKey("dunerealms", "power_device_front");

    private enum Device {
        WINDTRAP("windtrap", "Windtrap", Material.DAYLIGHT_DETECTOR),
        SOLAR("solar_panel", "Solar Panel", Material.DAYLIGHT_DETECTOR),
        CONNECTOR("machine_connector", "Machine Connector", Material.BARREL),
        INSULATED("insulated_cable", "Insulated Copper Cable", Material.JUKEBOX),
        FUSION("fusion_reactor", "Fusion Reactor", Material.BARREL),
        COLD_FUSION("cold_fusion_reactor", "Cold Fusion Reactor", Material.BARREL),
        REACTOR("reactor_core", "Reactor Core", Material.BARREL),
        STORAGE("battery_box", "Lithium Battery", Material.BARREL),
        INCINERATOR("industrial_incinerator", "Industrial Incinerator", Material.BARREL);

        final String id, label;
        final Material material;

        Device(String id, String label, Material material) {
            this.id = id;
            this.label = label;
            this.material = material;
        }

        static Device of(String id) {
            for (var device : values()) if (device.id.equals(id)) return device;
            return null;
        }

        ItemStack item() { return item(0); }

        int storageCapacity() {
            return switch (this) {
                case STORAGE -> PowerStorage.CAPACITY;
                default -> 0;
            };
        }

        ItemStack item(int charge) {
            var stack = new ItemStack(material);
            stack.editMeta(meta -> {
                meta.displayName(Component.text(reactor() ? REACTOR.label : label));
                meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/" + (reactor() ? REACTOR.id : this == STORAGE ? "lithium_battery" : id)));
                if (this == CONNECTOR) meta.lore(java.util.List.of(Component.text("Place against the machine it powers.")));
                if (reactor()) meta.lore(java.util.List.of(Component.text(
                    "Up to " + FusionFuel.POWER_PER_TICK + " power per tick. Fuel depends on the world.")));
                var data = meta.getPersistentDataContainer();
                data.set(DEVICE, PersistentDataType.STRING, id);
                int capacity = storageCapacity();
                if (capacity > 0) {
                    int units = Math.clamp(charge, 0, capacity);
                    if (units > 0) {
                        meta.setMaxStackSize(1);
                        data.set(BATTERY_CHARGE, PersistentDataType.INTEGER, units);
                    }
                    meta.lore(java.util.List.of(chargeText(units, capacity), SIDES));
                }
            });
            return stack;
        }

        boolean reactor() { return this == REACTOR || this == FUSION || this == COLD_FUSION; }

        boolean allowed(World world) {
            if (world.getEnvironment() != World.Environment.NORMAL) return false;
            return switch (this) {
                case WINDTRAP -> world.getName().equals("arrakis");
                case SOLAR -> SOLAR_WORLDS.contains(world.getName());
                case CONNECTOR, INSULATED, STORAGE, INCINERATOR -> FoodWorkshops.WORLDS.contains(world.getName());
                case FUSION, COLD_FUSION, REACTOR -> FusionFuel.forWorld(world) != null;
            };
        }
    }

    RenewablePower(Plugin plugin, RegionalCooking cooking) {
        // Tin replaces iron in the power machines, and the solar panel takes tin in place of its copper.
        var tin = tinChoice(cooking);
        var windtrap = generatorRecipe(Device.WINDTRAP, new String[]{"ICI", "CDC", "ICI"});
        windtrap.setIngredient('I', tin);
        Bukkit.addRecipe(windtrap);
        var solar = generatorRecipe(Device.SOLAR, new String[]{"GAG", "TDT", "GRG"});
        solar.setIngredient('G', Material.GLASS); solar.setIngredient('A', Material.DIAMOND);
        solar.setIngredient('R', Material.REDSTONE_BLOCK); solar.setIngredient('T', tin);
        Bukkit.addRecipe(solar);
        Material copperBars = Material.getMaterial("COPPER_BARS");
        if (copperBars != null) {
            var transformer = new ShapedRecipe(new NamespacedKey("dunerealms", Device.CONNECTOR.id), Device.CONNECTOR.item());
            transformer.shape(" C ", "RBR", " C ");
            transformer.setIngredient('C', copperBars);
            transformer.setIngredient('R', tin);
            transformer.setIngredient('B', Material.BARREL);
            Bukkit.addRecipe(transformer);
        }
        if (cooking.product("rubber") != null) {
            var cable = new ShapedRecipe(new NamespacedKey("dunerealms", Device.INSULATED.id),
                Device.INSULATED.item().asQuantity(2));
            cable.shape(" R ", "C C", " R ");
            cable.setIngredient('R', new org.bukkit.inventory.RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "rubber")));
            cable.setIngredient('C', Material.COPPER_INGOT);
            Bukkit.addRecipe(cable);
        }
        FusionFuel.register(plugin, cooking);
        registerReactor(Device.REACTOR, Material.IRON_BLOCK, tin);
        var storage = new ShapedRecipe(new NamespacedKey("dunerealms", Device.STORAGE.id), Device.STORAGE.item());
        storage.shape("CRC", "ABA", "CRC");
        storage.setIngredient('C', Material.COPPER_INGOT);
        storage.setIngredient('R', tin);
        storage.setIngredient('A', Material.AMETHYST_SHARD);
        storage.setIngredient('B', Material.BARREL);
        Bukkit.addRecipe(storage);
        var incinerator = new ShapedRecipe(new NamespacedKey("dunerealms", Device.INCINERATOR.id), Device.INCINERATOR.item());
        incinerator.shape("IBI", "MFM", "IBI");
        incinerator.setIngredient('I', tin);
        incinerator.setIngredient('B', Material.BRICKS);
        incinerator.setIngredient('M', Material.MAGMA_BLOCK);
        incinerator.setIngredient('F', Material.FURNACE);
        Bukkit.addRecipe(incinerator);
        IncineratorEmc.start(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) track(chunk);
    }

    /** Tin ingots where they exist; iron keeps the recipes working if the tin items are not loaded. */
    static org.bukkit.inventory.RecipeChoice tinChoice(RegionalCooking cooking) {
        return cooking.product("tin_ingot") != null
            ? new org.bukkit.inventory.RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "tin_ingot"))
            : new org.bukkit.inventory.RecipeChoice.MaterialChoice(Material.IRON_INGOT);
    }

    private static void registerReactor(Device device, Material jacket, org.bukkit.inventory.RecipeChoice conductor) {
        var recipe = new ShapedRecipe(new NamespacedKey("dunerealms", device.id), device.item());
        recipe.shape("CRC", "JBJ", "CRC");
        recipe.setIngredient('C', Material.COPPER_BLOCK);
        recipe.setIngredient('R', conductor);
        recipe.setIngredient('J', jacket);
        recipe.setIngredient('B', Material.BARREL);
        Bukkit.addRecipe(recipe);
    }

    private static void register(Device device, String[] shape, char ingredient, Material material) {
        var recipe = generatorRecipe(device, shape);
        recipe.setIngredient(ingredient, material);
        Bukkit.addRecipe(recipe);
    }

    private static void register(Device device, String[] shape, char glass, Material glassMaterial,
                                 char gem, Material gemMaterial, char redstone, Material redstoneMaterial) {
        var recipe = generatorRecipe(device, shape);
        recipe.setIngredient(glass, glassMaterial);
        recipe.setIngredient(gem, gemMaterial);
        recipe.setIngredient(redstone, redstoneMaterial);
        Bukkit.addRecipe(recipe);
    }

    private static ShapedRecipe generatorRecipe(Device device, String[] shape) {
        var recipe = new ShapedRecipe(new NamespacedKey("dunerealms", device.id), device.item());
        recipe.shape(shape);
        String joined = String.join("", shape);
        if (joined.indexOf('C') >= 0) recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('D', Material.DAYLIGHT_DETECTOR);
        return recipe;
    }

    private static Device device(Block block) {
        if (block.getType() != Material.DAYLIGHT_DETECTOR && block.getType() != Material.JUKEBOX && block.getType() != Material.BARREL) return null;
        return block.getState(false) instanceof TileState tile
            ? Device.of(tile.getPersistentDataContainer().get(DEVICE, PersistentDataType.STRING)) : null;
    }

    /** How the power network sees a barrel or daylight-detector device. */
    static PowerGrid.Role role(Block block) {
        var device = device(block);
        if (device == null) return PowerGrid.Role.NONE;
        return switch (device) {
            case INSULATED -> PowerGrid.Role.CABLE;
            case CONNECTOR -> PowerGrid.Role.CONNECTOR;
            case STORAGE -> PowerGrid.Role.STORAGE;
            case WINDTRAP, SOLAR, FUSION, COLD_FUSION, REACTOR, INCINERATOR -> PowerGrid.Role.SOURCE;
        };
    }

    /** A machine touching a reactor core burns that core's fuel directly; partial supply counts as none. */
    static boolean drawAdjacentCore(Block machine, int ticks) {
        for (var side : new org.bukkit.block.BlockFace[] {org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
                org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN}) {
            var core = machine.getRelative(side);
            if (!PowerGrid.now().loaded(core)) continue;
            var device = device(core);
            if (device == null || !device.reactor() || !device.allowed(core.getWorld())) continue;
            var fuel = FusionFuel.forWorld(core.getWorld());
            if (fuel == null || !(core.getState(false) instanceof org.bukkit.block.Barrel barrel)) continue;
            int cost = ticks * fuel.chargePerTick();
            if (FusionFuel.available(barrel, fuel, cost) < cost) continue;
            if (FusionFuel.generate(barrel, fuel, ticks, cost) >= cost) return true;
        }
        return false;
    }

    static boolean insulated(Block block) { return device(block) == Device.INSULATED; }

    static boolean source(Block block) {
        return role(block) == PowerGrid.Role.SOURCE;
    }

    /** Include networks that have storage and generators but no BatBox. */
    void collectLoadedSources(PowerGrid grid, Set<Block> sources) {
        for (var block : faces.keySet()) {
            if (grid.loaded(block) && grid.role(block) == PowerGrid.Role.SOURCE) sources.add(block);
        }
    }

    static boolean destructiveSource(Block block) { return device(block) == Device.INCINERATOR; }

    static int generatedCharge(Block source, int ticks, int capacity) {
        var device = device(source);
        if (capacity <= 0 || device == null || !device.allowed(source.getWorld())) return 0;
        if (device.reactor() && source.getState(false) instanceof org.bukkit.block.Barrel barrel) {
            var fuel = FusionFuel.forWorld(source.getWorld());
            return fuel == null ? 0 : FusionFuel.generate(barrel, fuel, ticks, capacity);
        }
        if (device == Device.INCINERATOR && source.getState(false) instanceof org.bukkit.block.Barrel barrel)
            return takeIncinerator(barrel,Math.min(ticks, capacity));
        if (device == Device.WINDTRAP) return ticks * WIND_POWER_PER_TICK / COAL_POWER_PER_TICK;
        var world = source.getWorld();
        long time = world.getTime();
        if (device != Device.SOLAR || time >= 12000 || source.getLightFromSky() < 15) return 0;
        int percent = world.isThundering() ? 10 : world.hasStorm() ? 25 : 100;
        int rate = SOLAR_POWER_PER_TICK * percent / 100;
        // Quantize successive intervals without rounding the same fraction down every pulse.
        int phase = Math.floorMod(world.getFullTime(), COAL_POWER_PER_TICK);
        return (phase + ticks) * rate / COAL_POWER_PER_TICK - phase * rate / COAL_POWER_PER_TICK;
    }

    private static final NamespacedKey INCINERATOR_BUFFER = new NamespacedKey("dunerealms", "incinerator_burn_remaining");


    private static final int INCINERATOR_CAPACITY = 1_000_000;

    static int sourceLimit(Block source, int ticks) {
        var device = device(source);
        if (device == null || !device.allowed(source.getWorld())) return 0;
        if (device.reactor() && source.getState(false) instanceof org.bukkit.block.Barrel barrel) {
            var fuel = FusionFuel.forWorld(source.getWorld());
            return fuel == null ? 0 : FusionFuel.available(barrel, fuel, ticks * fuel.chargePerTick());
        }
        if (device == Device.INCINERATOR && source.getState(false) instanceof org.bukkit.block.Barrel barrel) {
            int reserve = barrel.getPersistentDataContainer().getOrDefault(INCINERATOR_BUFFER, PersistentDataType.INTEGER, 0);
            return Math.min(ticks, reserve / COAL_POWER_PER_TICK);
        }
        return generatedCharge(source, ticks, Integer.MAX_VALUE);
    }

    void burnIncinerators(java.util.Set<Block> sources) {
        for (var block : sources) {
            if (device(block) != Device.INCINERATOR || !(block.getState(false) instanceof org.bukkit.block.Barrel barrel)) continue;
            var inv = barrel.getInventory();
            for (int slot = 0; slot < inv.getSize(); slot++) {
                var item = inv.getItem(slot);
                if (item == null || item.isEmpty()) continue;
                var data = barrel.getPersistentDataContainer();
                int prior = data.getOrDefault(INCINERATOR_BUFFER, PersistentDataType.INTEGER, 0);
                int stored = (int) Math.clamp((long) prior + IncineratorEmc.value(item), 0, INCINERATOR_CAPACITY);
                data.set(INCINERATOR_BUFFER, PersistentDataType.INTEGER, stored);
                inv.setItem(slot, item.getAmount() == 1 ? null : item.asQuantity(item.getAmount() - 1));
                if (!barrel.update(false, false)) inv.setItem(slot, item);
                break;
            }
        }
    }

    private static int takeIncinerator(org.bukkit.block.Barrel barrel, int limit) {
        var data = barrel.getPersistentDataContainer();
        int remaining = data.getOrDefault(INCINERATOR_BUFFER, PersistentDataType.INTEGER, 0);
        int drawn = Math.min(limit, remaining / COAL_POWER_PER_TICK);
        if (drawn <= 0) return 0;
        data.set(INCINERATOR_BUFFER, PersistentDataType.INTEGER, remaining - drawn * COAL_POWER_PER_TICK);
        return barrel.update(false, false) ? drawn : 0;
    }

    java.util.List<Block> connectors() {
        return faces.keySet().stream().filter(at -> device(at) == Device.CONNECTOR).toList();
    }

    static Block connectorTarget(Block at) {
        if (!PowerGrid.now().loaded(at) || device(at) != Device.CONNECTOR) return null;
        var state = (TileState) at.getState(false);
        var facing = org.bukkit.block.BlockFace.valueOf(state.getPersistentDataContainer()
            .getOrDefault(FRONT, PersistentDataType.STRING, "NORTH"));
        return at.getRelative(facing);
    }

    private static String connectorStatus(Block at) {
        int available = MachineGrid.available(at);
        return "Machine Connector: " + (MachineGrid.isOn(at) ? "ON" : "OFF")
            + " | available: " + (long) available * COAL_POWER_PER_TICK + " power";
    }

    void updateConnectors() {
        for (var at : connectors()) {
            var display = faces.get(at);
            boolean powered = MachineGrid.isOn(at);
            var expected = new NamespacedKey("dunerealms", powered ? "tekkit/machine_connector_on" : "tekkit/machine_connector");
            var item = display.getItemStack();
            if (item.getItemMeta() != null && expected.equals(item.getItemMeta().getItemModel())) continue;
            item.editMeta(meta -> meta.setItemModel(expected));
            display.setItemStack(item);
        }
    }

    private static Device held(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        return item.hasItemMeta() ? Device.of(item.getItemMeta().getPersistentDataContainer()
            .get(DEVICE, PersistentDataType.STRING)) : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrict(BlockPlaceEvent event) {
        var device = held(event);
        if (device == null || device.allowed(event.getBlock().getWorld())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(device.label + " cannot operate on this world.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var device = held(event);
        if (device == null || !device.allowed(event.getBlock().getWorld())
            || !(event.getBlock().getState(false) instanceof TileState state)) return;
        state.getPersistentDataContainer().set(DEVICE, PersistentDataType.STRING, device.id);
        var facing = device == Device.CONNECTOR
            ? event.getBlock().getFace(event.getBlockAgainst()) : event.getPlayer().getFacing().getOppositeFace();
        if (facing == null) return;
        state.getPersistentDataContainer().set(FRONT, PersistentDataType.STRING, facing.name());
        if (state.getBlockData() instanceof org.bukkit.block.data.Directional directional) {
            directional.setFacing(facing);
            state.setBlockData(directional);
        }
        int capacity = device.storageCapacity();
        if (capacity > 0) {
            int charge = event.getItemInHand().getItemMeta().getPersistentDataContainer()
                .getOrDefault(BATTERY_CHARGE,PersistentDataType.INTEGER,0);
            state.getPersistentDataContainer().set(BATTERY_CHARGE,PersistentDataType.INTEGER,Math.clamp(charge,0,capacity));
        }
        if (state.update(false, false)) {
            PowerGrid.invalidate();
            show(state.getBlock(),device,facing);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof TileState tile)) return;
        var device = Device.of(tile.getPersistentDataContainer().get(DEVICE, PersistentDataType.STRING));
        if (device == null) return;
        removeFace(event.getBlock());
        for (var entity : event.getItems()) {
            if (entity.getItemStack().getType() != tile.getType()) continue;
            int charge = tile.getPersistentDataContainer().getOrDefault(BATTERY_CHARGE, PersistentDataType.INTEGER, 0);
            entity.setItemStack(device.item(charge));
            break;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recover(org.bukkit.event.block.BlockBreakEvent event) {
        if (!PowerStorage.isStorage(event.getBlock()) || PowerStorage.available(event.getBlock()) == 0) return;
        var tool = event.getPlayer().getInventory().getItemInMainHand();
        if (MachineWrench.isWrench(tool)) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage("Use a machine wrench to recover this block with its stored power.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void inspect(org.bukkit.event.player.PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || block == null
            || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        var device = device(block);
        if (device != null && device.reactor()) {
            var fuel = FusionFuel.forWorld(block.getWorld());
            if (fuel != null) event.getPlayer().sendActionBar(Component.text("Reactor Core fuel: " + fuel.label));
            return;
        }
        if (device == Device.CONNECTOR) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text(connectorStatus(block)));
            return;
        }
        if (!PowerStorage.isStorage(block)) return;
        event.setCancelled(true);
        event.getPlayer().sendActionBar(chargeText(PowerStorage.available(block), PowerStorage.capacity(block)));
    }

    // ---- carrier hardening: barrels and daylight detectors are only the body of a machine ----

    /** Devices that never use their barrel's slots: cables, connectors and storage boxes keep power in the block's data. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void preventDisc(org.bukkit.event.player.PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block != null && block.getType() == Material.JUKEBOX && insulated(block)
            && event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        }
    }

    private static boolean inertBarrel(Block block) {
        var device = device(block);
        return device == Device.INSULATED || device == Device.CONNECTOR || device == Device.STORAGE;
    }

    private static boolean inertHolder(org.bukkit.inventory.Inventory inventory) {
        return inventory.getHolder(false) instanceof TileState tile && inertBarrel(tile.getBlock());
    }

    /** Nobody opens, fills or empties a cable or battery as if it were a barrel. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noInertBarrelGui(org.bukkit.event.inventory.InventoryOpenEvent event) {
        if (inertHolder(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noInertBarrelHoppers(org.bukkit.event.inventory.InventoryMoveItemEvent event) {
        if (inertHolder(event.getSource()) || inertHolder(event.getDestination())) event.setCancelled(true);
    }

    /** A moved barrel would keep its power data but leave its machine face behind; machines stay where they were placed. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pistonsLeaveDevices(org.bukkit.event.block.BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> device(block) != null)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pistonsLeaveDevices(org.bukkit.event.block.BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> device(block) != null)) event.setCancelled(true);
    }

    /** Right-clicking a windtrap or solar panel would flip the detector's redstone mode, which the machine does not use. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noDetectorToggle(org.bukkit.event.player.PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && block != null
            && block.getType() == Material.DAYLIGHT_DETECTOR && device(block) != null)
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
    }

    /**
     * Keep every machine face in step with its block: a face whose device was blown up, burnt or replaced is removed,
     * and one that was killed or lost is put back.
     */
    void tendFaces() {
        var grid = PowerGrid.now();
        for (var entry : java.util.List.copyOf(faces.entrySet())) {
            var at = entry.getKey();
            if (!grid.loaded(at)) {
                removeFace(at);
                continue;
            }
            var device = device(at);
            if (device == null) {
                removeFace(at);
                continue;
            }
            if (entry.getValue().isValid() || !(at.getState(false) instanceof TileState tile)) continue;
            faces.remove(at);
            show(at, device, org.bukkit.block.BlockFace.valueOf(tile.getPersistentDataContainer()
                .getOrDefault(FRONT, PersistentDataType.STRING, "NORTH")));
        }
    }

    static final Component SIDES = Component.text("Power in and out: every side.");

    private static Component chargeText(int charge, int capacity) {
        return Component.text("Lithium Battery: " + charge * COAL_POWER_PER_TICK + " / " + capacity * COAL_POWER_PER_TICK + " power");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preserve(org.bukkit.event.entity.EntityExplodeEvent event) {
        event.blockList().removeIf(block -> PowerStorage.available(block) > 0);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preserve(org.bukkit.event.block.BlockExplodeEvent event) {
        event.blockList().removeIf(block -> PowerStorage.available(block) > 0);
    }

    @EventHandler public void load(org.bukkit.event.world.ChunkLoadEvent event) { track(event.getChunk()); }

    private void track(org.bukkit.Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) {
            if (!(tile instanceof TileState state)) continue;
            var tags = state.getPersistentDataContainer();
            var device = Device.of(tags.get(DEVICE,PersistentDataType.STRING));
            if (device == null) continue;
            var facing = org.bukkit.block.BlockFace.valueOf(tags.getOrDefault(FRONT,PersistentDataType.STRING,"NORTH"));
            show(tile.getBlock(),device,facing);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void forget(org.bukkit.event.world.ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.keySet().stream().filter(block -> block.getWorld() == chunk.getWorld()
            && block.getX() >> 4 == chunk.getX() && block.getZ() >> 4 == chunk.getZ()).toList().forEach(this::removeFace);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void forget(org.bukkit.event.block.BlockBreakEvent event) { removeFace(event.getBlock()); }

    private void removeFace(Block at) {
        var face = faces.remove(at);
        if (face != null) face.remove();
    }

    private void show(Block block, Device device, org.bukkit.block.BlockFace front) {
        if (faces.containsKey(block)) return;
        float yaw = switch (front) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        boolean low = device.material == Material.DAYLIGHT_DETECTOR;
        var origin = block.getLocation().add(.5, low ? .1885 : .5, .5);
        var item = device.item();
        var face = block.getWorld().spawn(origin,org.bukkit.entity.ItemDisplay.class,display -> {
            display.setPersistent(false);
            display.setViewRange(.7f);
            display.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            display.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
            display.setItemStack(item);
            display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                new org.joml.Quaternionf().rotateY((float) Math.toRadians(yaw)),
                new org.joml.Vector3f(1.008f,low ? .378f : 1.008f,1.008f),new org.joml.Quaternionf()));
        });
        faces.put(block,face);
    }
}
