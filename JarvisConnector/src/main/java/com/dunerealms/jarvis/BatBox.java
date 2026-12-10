package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlastFurnace;
import org.bukkit.block.Furnace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Display;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class BatBox implements Listener {
    static final int TICKS_PER_CRAFT = 200;
    private static final NamespacedKey BOX = new NamespacedKey("dunerealms", "batbox");
    private static final int ELECTRIC_FURNACE_TICKS = 130;
    private static final NamespacedKey RESERVE = new NamespacedKey("dunerealms", "batbox_renewable_reserve");
    private static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "batbox_charge");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "workshop/batbox");
    private static final NamespacedKey CONVERTED = new NamespacedKey("dunerealms", "batbox_power_only");
    private static final Map<Block, Block> ACTIVE_SUPPLIES = new HashMap<>();

    private final FoodWorkshops workshops;
    private final Map<Block, ItemDisplay> boxes = new HashMap<>();
    private final Map<Block, ItemDisplay> electricFaces = new HashMap<>();
    private final java.util.Set<Block> poweredDisplays = new java.util.HashSet<>();
    private final List<org.bukkit.inventory.CookingRecipe<?>> blasting = new ArrayList<>();

    BatBox(Plugin plugin, FoodWorkshops workshops, RegionalCooking catalogue) {
        this.workshops = workshops;
        new RenewablePower(plugin, catalogue);
        var recipe = new ShapedRecipe(BOX, item(0));
        recipe.shape("CRC", "RFR", "CRC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('F', Material.FURNACE);
        Bukkit.addRecipe(recipe);
        for (var cooker : ElectricCooker.values()) cooker.registerRecipe();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(new NativePowerSlots(workshops), plugin);
        Bukkit.getPluginManager().registerEvents(new ElectricFurnaceDisplay(workshops, poweredDisplays), plugin);
        Bukkit.getPluginManager().registerEvents(new MachineWrench(), plugin);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Bukkit.recipeIterator().forEachRemaining(registered -> {
                if (registered instanceof org.bukkit.inventory.CookingRecipe<?> cooking
                    && !(registered instanceof org.bukkit.inventory.CampfireRecipe)) blasting.add(cooking);
            });
            Bukkit.getWorlds().forEach(world -> {
                for (var chunk : world.getLoadedChunks()) track(chunk);
            });
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, POWER_INTERVAL, POWER_INTERVAL);
    }

    private static ItemStack item(int charge) {
        var item = new ItemStack(Material.FURNACE);
        item.editMeta(meta -> {
            meta.displayName(Component.text("BatBox"));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(BOX, PersistentDataType.BYTE, (byte) 1);
            if (charge > 0) {
                meta.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER, charge);
                meta.lore(List.of(Component.text("Stored power: " + charge / TICKS_PER_CRAFT + " cycles")));
            }
        });
        return item;
    }

    private enum ElectricCooker {
        FURNACE(Material.FURNACE, "electric_furnace", "Electric Furnace"),
        BLAST_FURNACE(Material.BLAST_FURNACE, "electric_blast_furnace", "Electric Blast Furnace"),
        SMOKER(Material.SMOKER, "electric_smoker", "Electric Smoker");

        final Material material;
        final NamespacedKey key;
        final Component name;
        final NamespacedKey model;
        final NamespacedKey litModel;

        ElectricCooker(Material material, String id, String label) {
            this.material = material;
            key = new NamespacedKey("dunerealms", id);
            name = Component.text(label);
            model = new NamespacedKey("dunerealms", "tekkit/" + id);
            litModel = new NamespacedKey("dunerealms", "tekkit/" + id + "_lit");
        }

        void registerRecipe() {
            var recipe = new ShapedRecipe(key, item());
            recipe.shape("IRI", "CFC", "IRI");
            recipe.setIngredient('I', Material.IRON_INGOT);
            recipe.setIngredient('R', Material.REDSTONE);
            recipe.setIngredient('C', Material.COPPER_INGOT);
            recipe.setIngredient('F', material);
            Bukkit.addRecipe(recipe);
        }

        ItemStack item() {
            var item = new ItemStack(material);
            item.editMeta(meta -> {
                meta.displayName(name);
                meta.setEnchantmentGlintOverride(true);
                meta.setItemModel(model);
                meta.lore(List.of(Component.text("Runs on BatBox power.")));
                meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            });
            return item;
        }

        ItemStack displayItem(NamespacedKey model) {
            var item = new ItemStack(material);
            item.editMeta(meta -> meta.setItemModel(model));
            return item;
        }

        static ElectricCooker of(Material material) {
            return switch (material) {
                case FURNACE -> FURNACE;
                case BLAST_FURNACE -> BLAST_FURNACE;
                case SMOKER -> SMOKER;
                default -> null;
            };
        }
    }

    private static boolean electric(Furnace furnace) {
        var type = ElectricCooker.of(furnace.getType());
        return type != null && furnace.getPersistentDataContainer().has(type.key, PersistentDataType.BYTE);
    }

    private static boolean marked(Furnace furnace) {
        return furnace.getPersistentDataContainer().has(BOX, PersistentDataType.BYTE);
    }

    private static int stored(Furnace furnace) {
        return Math.max(0, furnace.getPersistentDataContainer().getOrDefault(CHARGE, PersistentDataType.INTEGER, 0));
    }

    private static boolean fuel(ItemStack item) {
        return item != null && !item.isEmpty() && item.getType() == Material.COAL && item.hasItemMeta()
            && ExtraFuels.ALCHEMICAL_ID.equals(item.getItemMeta().getPersistentDataContainer()
                .get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING))
            && !item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("dunerealms", "preview_only"));
    }

    private static Furnace battery(Block at) {
        return at.getWorld().isChunkLoaded(at.getX() >> 4, at.getZ() >> 4)
            && at.getState(false) instanceof Furnace furnace && marked(furnace) ? furnace : null;
    }

    private static int renewable(Furnace box) {
        return box.getPersistentDataContainer().getOrDefault(RESERVE, PersistentDataType.INTEGER, 0);
    }

    private static boolean canSupply(Furnace box, int ticks) {
        int ready = renewable(box) + storagePower(box) + stored(box);
        if (ready >= ticks) return true;
        return ticks - ready <= ExtraFuels.ALCHEMICAL_TICKS
            && (fuel(box.getInventory().getFuel()) || fuel(box.getInventory().getSmelting()));
    }

    private static java.util.Set<Block> storageBoxes(Furnace box) {
        return PowerCables.endpoints(box.getBlock(), BlockFace.UP, RenewablePower::transformer, PowerStorage::isStorage);
    }

    private static int storagePower(Furnace box) {
        return storageBoxes(box).stream().mapToInt(PowerStorage::available).sum();
    }

    private static void parkRenewablePower(Furnace box) {
        int initial = renewable(box);
        int remaining = initial;
        if (remaining > 0) for (var storage : storageBoxes(box)) {
            remaining -= PowerStorage.deposit(storage, remaining);
            if (remaining == 0) break;
        }
        remaining = Math.min(remaining, POWER_INTERVAL);
        if (remaining != initial) {
            box.getPersistentDataContainer().set(RESERVE, PersistentDataType.INTEGER, remaining);
            box.update(false,false);
        }
    }

    private static Furnace supply(Block machine, int ticks) {
        var assigned = ACTIVE_SUPPLIES.get(machine);
        if (assigned != null) {
            var box = battery(assigned);
            return box != null && canSupply(box, ticks) ? box : null;
        }
        var nearby = PowerCables.endpoints(machine, BlockFace.DOWN, RenewablePower::transformer,
            block -> block.getType() == Material.FURNACE && battery(block) != null);
        return preferred(nearby, ticks);
    }

    private static Furnace preferred(Iterable<Block> blocks, int ticks) {
        Furnace fallback = null;
        for (var block : blocks) {
            var box = battery(block);
            if (box == null || !canSupply(box, ticks)) continue;
            if (renewable(box) + storagePower(box) >= ticks) return box;
            if (fallback == null) fallback = box;
        }
        return fallback;
    }

    static boolean available(Block machine, int ticks) {
        return supply(machine, ticks) != null;
    }

    static boolean draw(Block machine, int ticks) {
        return pay(supply(machine, ticks), ticks);
    }

    static boolean drawAttached(Block box, int ticks) { return pay(battery(box), ticks); }

    private static boolean pay(Furnace box, int ticks) {
        if (box == null || !canSupply(box, ticks)) return false;
        int fromReserve = Math.min(renewable(box), ticks);
        int remainder = ticks - fromReserve;
        var withdrawn = new java.util.LinkedHashMap<Block,Integer>();
        if (remainder > 0) for (var storage : storageBoxes(box)) {
            int drained = PowerStorage.withdraw(storage, remainder);
            if (drained > 0) withdrawn.put(storage, drained);
            remainder -= drained;
            if (remainder == 0) break;
        }
        int coal = stored(box);
        if (coal < remainder) {
            if (!loadCoal(box)) { withdrawn.forEach(PowerStorage::deposit); return false; }
            coal += ExtraFuels.ALCHEMICAL_TICKS;
        }
        var data = box.getPersistentDataContainer();
        data.set(RESERVE, PersistentDataType.INTEGER, renewable(box) - fromReserve);
        data.set(CHARGE, PersistentDataType.INTEGER, coal - remainder);
        if (box.update(false, false)) return true;
        withdrawn.forEach(PowerStorage::deposit);
        return false;
    }

    static boolean lit(Block machine) {
        var box = supply(machine, 1);
        if (box == null) return false;
        if (renewable(box) + storagePower(box) + stored(box) > 0) return true;
        if (!loadCoal(box)) return false;
        box.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER, stored(box) + ExtraFuels.ALCHEMICAL_TICKS);
        return box.update(false, false);
    }

    private static boolean loadCoal(Furnace box) {
        var inv = box.getInventory();
        var coal = inv.getFuel();
        if (fuel(coal)) {
            inv.setFuel(coal.getAmount() == 1 ? null : coal.asQuantity(coal.getAmount() - 1));
            return true;
        }
        var fed = inv.getSmelting(); // a hopper above the BatBox drops items into the input slot
        if (!fuel(fed)) return false;
        inv.setSmelting(fed.getAmount() == 1 ? null : fed.asQuantity(fed.getAmount() - 1));
        return true;
    }

    /** Hoppers may only feed a BatBox alchemical coal. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(org.bukkit.event.inventory.InventoryMoveItemEvent event) {
        if (event.getDestination() instanceof FurnaceInventory inventory
            && inventory.getHolder() != null && marked(inventory.getHolder()) && !fuel(event.getItem()))
            event.setCancelled(true);
    }

    private static Component chargeStatus(Furnace box) {
        int percent = (int) Math.round(100.0 * stored(box) / ExtraFuels.ALCHEMICAL_TICKS);
        return Component.text("BatBox charge: " + percent + "%");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void opened(InventoryOpenEvent event) {
        if (event.getInventory() instanceof FurnaceInventory inventory
            && inventory.getHolder() != null && marked(inventory.getHolder()))
            event.getPlayer().sendActionBar(chargeStatus(inventory.getHolder()));
    }

    static void externalOnly(Furnace furnace) {
        var tags = furnace.getPersistentDataContainer();
        if (tags.has(CONVERTED, PersistentDataType.BYTE)) return;
        furnace.setBurnTime((short) 0);
        tags.set(CONVERTED, PersistentDataType.BYTE, (byte) 1);
        furnace.update(false, false);
    }

    static void pulse(Furnace furnace, ItemStack result, int cookTicks) {
        var output = furnace.getInventory().getResult();
        if (output != null && !output.isEmpty()
            && (!output.isSimilar(result) || output.getAmount() + result.getAmount() > output.getMaxStackSize())) return;
        int remaining = Math.min(POWER_INTERVAL + 1, Math.max(1, cookTicks - furnace.getCookTime() + 1));
        if (!lit(furnace.getBlock())) return;
        furnace.setCookTimeTotal(cookTicks);
        furnace.setBurnTime((short) remaining);
    }

    static final int POWER_INTERVAL = 5;

    private void tick() {
        updateElectricFaces();
        poweredDisplays.clear();
        var connected = new java.util.LinkedHashMap<Block, List<Block>>();
        var generators = new java.util.LinkedHashMap<Block, List<Block>>();
        for (var it = boxes.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var origin = entry.getKey();
            if (battery(origin) == null) {
                entry.getValue().remove();
                it.remove();
                continue;
            }
            for (var device : PowerCables.endpoints(origin, BlockFace.UP, RenewablePower::transformer,
                block -> RenewablePower.source(block) || cooker(block) != null)) {
                if (RenewablePower.source(device)) {
                    generators.computeIfAbsent(device, key -> new ArrayList<>()).add(origin);
                } else {
                    connected.computeIfAbsent(device, key -> new ArrayList<>()).add(origin);
                }
            }
        }
        var expectedDemand = new HashMap<Block,Integer>();
        connected.forEach((machine, supplies) -> {
            var cooker = cooker(machine);
            if (cooker == null || cooker.getInventory().getSmelting() == null
                || cooker.getInventory().getSmelting().isEmpty()) return;
            for (var supply : supplies) expectedDemand.merge(supply,POWER_INTERVAL,Integer::sum);
        });
        // Generator credits only affect BatBox reserves. The storage blocks change later in this update.
        var freeStorageByBox = new HashMap<Block, Integer>();
        generators.forEach((source, supplies) -> creditGenerator(source, supplies, expectedDemand, freeStorageByBox));
        var working = new HashMap<Block, Integer>();
        var displaySupplies = new HashMap<Block, Block>();
        try {
            for (var connection : connected.entrySet()) {
                var cooker = cooker(connection.getKey());
                if (cooker == null) continue;
                int demand = workshops.poweredWorkshop(cooker) && !FoodWorkshops.heavyPower(cooker)
                    ? ((cooker.getWorld().getFullTime() / POWER_INTERVAL & 1) == 0 ? 2 : 3)
                    : POWER_INTERVAL;
                var box = budgeted(connection.getValue(), working, demand);
                if (box == null) continue;
                ACTIVE_SUPPLIES.put(connection.getKey(), box.getBlock());
                if (cooker instanceof BlastFurnace blast) powerBlast(blast);
                else if (workshops.poweredWorkshop(cooker)) workshops.power(cooker);
                else if (!FoodWorkshops.doughMaker(cooker)) powerCooker(cooker);
                var fuel = cooker.getInventory().getFuel();
                if (cooker.getBurnTime() > 0 && (fuel == null || fuel.isEmpty())) {
                    working.merge(box.getBlock(), demand, Integer::sum);
                    if (externalConsumer(cooker)) displaySupplies.put(connection.getKey(), box.getBlock());
                }
            }
        } finally {
            ACTIVE_SUPPLIES.clear();
        }
        for (var entry : boxes.entrySet()) {
            var box = battery(entry.getKey());
            if (box == null) continue;
            int draw = working.getOrDefault(entry.getKey(), 0);
            boolean burning = draw > 0;
            if (burning && pay(box,draw)) {
                displaySupplies.forEach((machine, supply) -> {
                    if (supply.equals(entry.getKey())) poweredDisplays.add(machine);
                });
                box.setBurnTime((short) 40);
                box.update(false,false);
            }
            parkRenewablePower(box);
            if (!burning) continue;
            for (var viewer : box.getInventory().getViewers()) viewer.sendActionBar(chargeStatus(box));
        }
    }

    private static Furnace budgeted(List<Block> destinations, Map<Block, Integer> demand, int requested) {
        Furnace fallback = null;
        for (var destination : destinations) {
            var box = battery(destination);
            if (box == null) continue;
            int total = demand.getOrDefault(destination, 0) + requested;
            int reserve = renewable(box) + storagePower(box);
            if (reserve >= total) return box;
            if (fallback == null && canSupply(box, total)) fallback = box;
        }
        return fallback;
    }

    private static Furnace cooker(Block block) {
        if (block.getType() != Material.FURNACE && block.getType() != Material.BLAST_FURNACE
            && block.getType() != Material.SMOKER) return null;
        return block.getState(false) instanceof Furnace furnace && !marked(furnace) ? furnace : null;
    }

    private static void creditGenerator(Block source, List<Block> destinations, Map<Block, Integer> demand,
                                        Map<Block, Integer> freeStorageByBox) {
        boolean destructive = RenewablePower.destructiveSource(source);
        int capacity = 0;
        for (var destination : destinations) {
            var box = battery(destination);
            if (box != null) capacity += generationRoom(box, demand, freeStorageByBox, destructive);
        }
        int charge = RenewablePower.generatedCharge(source, POWER_INTERVAL, capacity);
        for (var destination : destinations) {
            if (charge <= 0) return;
            var box = battery(destination);
            if (box == null) continue;
            int current = renewable(box);
            int added = Math.min(charge, generationRoom(box, demand, freeStorageByBox, destructive));
            if (added <= 0) continue;
            box.getPersistentDataContainer().set(RESERVE, PersistentDataType.INTEGER, current + added);
            if (box.update(false, false)) charge -= added;
        }
    }

    private static int generationRoom(Furnace box, Map<Block, Integer> demand,
                                      Map<Block, Integer> freeStorageByBox, boolean destructive) {
        if (destructive) return Math.max(0,POWER_INTERVAL-renewable(box));
        int freeStorage = freeStorageByBox.computeIfAbsent(box.getBlock(),
            ignored -> storageBoxes(box).stream().mapToInt(PowerStorage::freeSpace).sum());
        return Math.max(0,Math.min(RenewablePower.RESERVE_TICKS,
            POWER_INTERVAL + freeStorage + demand.getOrDefault(box.getBlock(),0)) - renewable(box));
    }

    private void powerCooker(Furnace furnace) {
        var input = furnace.getInventory().getSmelting();
        var fuel = furnace.getInventory().getFuel();
        if (input == null || input.isEmpty() || (fuel != null && !fuel.isEmpty())) return;
        for (var recipe : blasting) {
            boolean kind = furnace instanceof org.bukkit.block.Smoker ? recipe instanceof org.bukkit.inventory.SmokingRecipe
                : recipe instanceof org.bukkit.inventory.FurnaceRecipe;
            if (kind && recipe.getInputChoice().test(input)) {
                int duration = furnace.getType() == Material.FURNACE && electric(furnace)
                    ? ELECTRIC_FURNACE_TICKS : recipe.getCookingTime();
                pulse(furnace, recipe.getResult(), duration);
                return;
            }
        }
    }

    private void powerBlast(BlastFurnace furnace) {
        externalOnly(furnace);
        var input = furnace.getInventory().getSmelting();
        if (input == null || input.isEmpty()) return;
        for (var recipe : blasting)
            if (recipe instanceof BlastingRecipe && recipe.getInputChoice().test(input)) {
                pulse(furnace, recipe.getResult(), recipe.getCookingTime());
                return;
            }
    }

    static boolean externalMachine(Furnace furnace) {
        return marked(furnace) || externalConsumer(furnace);
    }

    static boolean externalConsumer(Furnace furnace) {
        return !marked(furnace) && (furnace instanceof BlastFurnace || electric(furnace)
            || furnace.getPersistentDataContainer().has(new NamespacedKey("dunerealms", "food_workshop"), PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void burn(FurnaceBurnEvent event) {
        if (event.getBlock().getState(false) instanceof Furnace furnace
            && (marked(furnace) || furnace instanceof BlastFurnace || electric(furnace))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var stack = event.getItemInHand();
        var cooker = ElectricCooker.of(stack.getType());
        if (cooker == null || !stack.hasItemMeta()
            || !(event.getBlock().getState(false) instanceof Furnace furnace)) return;
        var tags = stack.getItemMeta().getPersistentDataContainer();
        if (tags.has(cooker.key, PersistentDataType.BYTE)) {
            furnace.getPersistentDataContainer().set(cooker.key, PersistentDataType.BYTE, (byte) 1);
            furnace.customName(cooker.name);
            externalOnly(furnace);
            showElectricFace(event.getBlock());
            return;
        }
        if (cooker != ElectricCooker.FURNACE || !tags.has(BOX, PersistentDataType.BYTE)) return;
        furnace.getPersistentDataContainer().set(BOX, PersistentDataType.BYTE, (byte) 1);
        furnace.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER,
            tags.getOrDefault(CHARGE, PersistentDataType.INTEGER, 0));
        furnace.customName(Component.text("BatBox"));
        furnace.update(false, false); // tile-entity tags are only written by update()
        render(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void dropped(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Furnace old) || (!marked(old) && !electric(old))) return;
        for (var entity : event.getItems()) {
            if (entity.getItemStack().getType() != old.getType()) continue;
            entity.setItemStack(electric(old) ? ElectricCooker.of(old.getType()).item() : item(stored(old)));
            break;
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) { track(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        for (var block : new ArrayList<>(boxes.keySet())) {
            if (block.getWorld() == event.getWorld() && block.getX() >> 4 == event.getChunk().getX()
                && block.getZ() >> 4 == event.getChunk().getZ()) boxes.remove(block).remove();
        }
        electricFaces.entrySet().removeIf(entry -> {
            var block = entry.getKey();
            if (block.getWorld() != event.getWorld() || block.getX() >> 4 != event.getChunk().getX()
                || block.getZ() >> 4 != event.getChunk().getZ()) return false;
            entry.getValue().remove();
            return true;
        });
    }

    private void track(org.bukkit.Chunk chunk) {
        if (!chunk.isLoaded()) return;
        for (var tile : chunk.getTileEntities(false)) {
            if (!(tile instanceof Furnace furnace)) continue;
            if (furnace instanceof BlastFurnace) externalOnly(furnace);
            if (electric(furnace)) showElectricFace(furnace.getBlock());
            else if (marked(furnace)) render(furnace.getBlock());
        }
    }

    private void showElectricFace(Block block) {
        electricFaces.computeIfAbsent(block, target -> target.getWorld().spawn(target.getLocation().add(.5, .5, .5), ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(1);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            renderElectricFace(target, display);
        }));
    }

    private void updateElectricFaces() {
        electricFaces.entrySet().removeIf(entry -> {
            var block = entry.getKey();
            var display = entry.getValue();
            if (!(block.getState(false) instanceof Furnace furnace) || !electric(furnace) || !display.isValid()) {
                display.remove();
                return true;
            }
            renderElectricFace(block, display);
            return false;
        });
    }

    private static void renderElectricFace(Block block, ItemDisplay display) {
        var type = ElectricCooker.of(block.getType());
        var data = block.getBlockData();
        var model = ((org.bukkit.block.data.Lightable) data).isLit() ? type.litModel : type.model;
        var item = display.getItemStack();
        if (item.hasItemMeta() && model.equals(item.getItemMeta().getItemModel())) return;
        display.setItemStack(type.displayItem(model));
        float yaw = switch (((org.bukkit.block.data.Directional) data).getFacing()) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
            new org.joml.Quaternionf().rotateY((float) Math.toRadians(yaw)), new org.joml.Vector3f(1.008f),
            new org.joml.Quaternionf()));
    }

    private void render(Block block) {
        if (boxes.containsKey(block)) return;
        var facing = ((org.bukkit.block.data.Directional) block.getBlockData()).getFacing();
        float yaw = switch (facing) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        var display = block.getWorld().spawn(block.getLocation().add(.5, .5, .5), ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setItemStack(item(0));
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setViewRange(1);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                new org.joml.Quaternionf().rotateY((float) Math.toRadians(yaw)), new org.joml.Vector3f(1.008f),
                new org.joml.Quaternionf()));
        });
        boxes.put(block, display);
    }
}
