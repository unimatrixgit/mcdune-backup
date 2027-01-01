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
import org.bukkit.event.inventory.FurnaceSmeltEvent;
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

    private static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "batbox_charge");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "tekkit/generator");
    private static final NamespacedKey CONVERTED = new NamespacedKey("dunerealms", "batbox_power_only");

    private final FoodWorkshops workshops;
    private final RenewablePower renewablePower;
    private final Map<Block, ItemDisplay> boxes = new HashMap<>();
    private final Map<Block, ItemDisplay> electricFaces = new HashMap<>();
    private final java.util.Set<Block> poweredDisplays = new java.util.HashSet<>();
    private final List<org.bukkit.inventory.CookingRecipe<?>> blasting = new ArrayList<>();

    BatBox(Plugin plugin, FoodWorkshops workshops, RegionalCooking catalogue) {
        this.workshops = workshops;
        this.renewablePower = new RenewablePower(plugin, catalogue);
        var recipe = new ShapedRecipe(BOX, item(0));
        recipe.shape("CRC", "RFR", "CRC");
        var tin = RenewablePower.tinChoice(catalogue);
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('R', tin);
        recipe.setIngredient('F', Material.FURNACE);
        Bukkit.addRecipe(recipe);
        new IndustrialUpgrade(plugin);
        PowerCells.registerRecipe(catalogue);
        GuildRecipes.register(catalogue);
        for (var cooker : ElectricCooker.values()) cooker.registerRecipe(tin);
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
            meta.displayName(Component.text("Generator"));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(BOX, PersistentDataType.BYTE, (byte) 1);
            meta.lore(charge > 0
                ? List.of(Component.text("Stored power: " + (long) charge * RenewablePower.COAL_POWER_PER_TICK), RenewablePower.SIDES)
                : List.of(RenewablePower.SIDES));
            if (charge > 0) meta.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER, charge);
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

        void registerRecipe(org.bukkit.inventory.RecipeChoice tin) {
            var recipe = new ShapedRecipe(key, item());
            recipe.shape("IRI", "CFC", "IRI");
            recipe.setIngredient('I', tin);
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

    static boolean electric(Furnace furnace) {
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

    static boolean isBatBox(Block at) { return battery(at) != null; }

    static boolean isCooker(Block at) { return cooker(at) != null; }

    private static Furnace battery(Block at) {
        return at.getWorld().isChunkLoaded(at.getX() >> 4, at.getZ() >> 4)
            && at.getState(false) instanceof Furnace furnace && marked(furnace) ? furnace : null;
    }

    static int generatorAvailable(Block source) {
        var box = battery(source);
        if (box == null) return 0;
        var inv = box.getInventory();
        return stored(box) + (fuel(inv.getFuel()) || fuel(inv.getSmelting()) ? ExtraFuels.ALCHEMICAL_TICKS : 0);
    }

    static int drawGenerator(Block source, int requested) {
        var box = battery(source);
        if (box == null || requested <= 0) return 0;
        var inv = box.getInventory();
        int stored = stored(box);
        ItemStack fuel = inv.getFuel();
        ItemStack input = inv.getSmelting();
        int available = stored;
        if (available < requested && fuel(fuel)) {
            inv.setFuel(fuel.getAmount() == 1 ? null : fuel.asQuantity(fuel.getAmount() - 1));
            available += ExtraFuels.ALCHEMICAL_TICKS;
        } else if (available < requested && fuel(input)) {
            inv.setSmelting(input.getAmount() == 1 ? null : input.asQuantity(input.getAmount() - 1));
            available += ExtraFuels.ALCHEMICAL_TICKS;
        }
        int drawn = Math.min(requested, available);
        if (drawn == 0) return 0;
        var data = box.getPersistentDataContainer();
        data.set(CHARGE, PersistentDataType.INTEGER, available - drawn);
        box.setBurnTime((short) 40);
        if (box.update(false, false)) return drawn;
        inv.setFuel(fuel);
        inv.setSmelting(input);
        return 0;
    }

    static boolean available(Block machine, int ticks) { return MachineGrid.availableAt(machine) >= ticks; }
    static boolean draw(Block machine, int ticks) { return MachineGrid.drawAt(machine, ticks); }
    static boolean drawAttached(Block connector, int ticks) {
        if (!MachineGrid.isConnector(connector)) return false;
        for (var side : MachineGrid.SIDES) {
            var dock = connector.getRelative(side);
            if (PowerGrid.now().loaded(dock) && dock.getState(false) instanceof org.bukkit.block.Barrel barrel
                && barrel.getPersistentDataContainer().has(new NamespacedKey("dunerealms", "ixian_farm_owner")))
                return MachineGrid.draw(connector, ticks);
        }
        return false;
    }
    static boolean lit(Block machine) { return available(machine, 1); }

    // Paper fires this before recipe placement returns the current stacks to the player.
    // Browsing the book does not fire this event.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recipePlacement(com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent event) {
        var player = event.getPlayer();
        if (!(player.getOpenInventory().getTopInventory() instanceof FurnaceInventory inventory)
                || !protectContents(inventory)) return;
        event.setCancelled(true);
        player.updateInventory();
        player.sendActionBar(Component.text("Empty the electric cooker before loading another recipe."));
    }

    static boolean protectContents(FurnaceInventory inventory) {
        Furnace holder = inventory.getHolder();
        if (holder == null || !electric(holder)) return false;
        for (var stack : inventory.getContents()) {
            if (stack != null && !stack.isEmpty()) return true;
        }
        return false;
    }

    /** A Power Cell in the top slot takes power from the box's store, a little on every visit. */
    private static void chargeCell(Furnace box) {
        var inv = box.getInventory();
        var cell = inv.getSmelting();
        if (!PowerCells.isCell(cell) || cell.getAmount() != 1) return;
        int moved = PowerCells.transfer(stored(box), PowerCells.charge(cell));
        if (moved <= 0) return;
        var charged = cell.clone();
        PowerCells.setCharge(charged, PowerCells.charge(cell) + moved);
        inv.setSmelting(charged);
        box.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER, stored(box) - moved);
        if (!box.update(false, false)) inv.setSmelting(cell);
    }

    /** Hoppers may only feed a BatBox alchemical coal. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(org.bukkit.event.inventory.InventoryMoveItemEvent event) {
        if (event.getDestination() instanceof FurnaceInventory inventory
            && inventory.getHolder() != null && marked(inventory.getHolder()) && !fuel(event.getItem()))
            event.setCancelled(true);
    }

    private static Component chargeStatus(Furnace box) {
        return Component.text("Generator stored power: " + (long) stored(box) * RenewablePower.COAL_POWER_PER_TICK);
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

    static int boostedDuration(int ticks) { return Math.max(1, (ticks + 3) / 4); }

    static void pulse(Furnace furnace, ItemStack result, int cookTicks) {
        var output = furnace.getInventory().getResult();
        if (output != null && !output.isEmpty()
            && (!output.isSimilar(result) || output.getAmount() + result.getAmount() > output.getMaxStackSize())) return;
        cookTicks = IndustrialUpgrade.duration(furnace,cookTicks);
        int remaining = Math.min(POWER_INTERVAL + 1, Math.max(1, cookTicks - furnace.getCookTime() + 1));
        if (!lit(furnace.getBlock())) return;
        furnace.setCookTimeTotal(cookTicks);
        furnace.setBurnTime((short) remaining);
    }

    static final int POWER_INTERVAL = 5;

    private void tick() {
        updateElectricFaces();
        poweredDisplays.clear();
        var grid = PowerGrid.now();
        var sources = new java.util.LinkedHashSet<Block>();
        renewablePower.collectLoadedSources(grid, sources);
        for (var entry : List.copyOf(boxes.entrySet())) {
            var box = battery(entry.getKey());
            if (box == null) {
                entry.getValue().remove();
                boxes.remove(entry.getKey());
                continue;
            }
            sources.add(entry.getKey());
            chargeCell(box);
            var viewers = box.getInventory().getViewers();
            if (!viewers.isEmpty()) viewers.forEach(viewer -> viewer.sendActionBar(chargeStatus(box)));
        }
        renewablePower.burnIncinerators(sources);
        var processed = new java.util.HashSet<Block>();
        for (var connector : renewablePower.connectors()) {
            for (var side : MachineGrid.SIDES) {
                var machine = connector.getRelative(side);
                if (!grid.loaded(machine) || processed.contains(machine)) continue;
                var furnace = cooker(machine);
                if (furnace == null || furnace.getInventory().getSmelting() == null
                    || furnace.getInventory().getSmelting().isEmpty()) continue;
                int demand = workshops.poweredWorkshop(furnace) && !FoodWorkshops.heavyPower(furnace)
                    ? ((furnace.getWorld().getFullTime() / POWER_INTERVAL & 1) == 0 ? 2 : 3)
                    : POWER_INTERVAL;
                if (MachineGrid.available(connector) < demand) continue;
                if (workshops.poweredWorkshop(furnace)) workshops.power(furnace);
                else if (furnace instanceof BlastFurnace blast) powerBlast(blast);
                else powerCooker(furnace);
                var fuel = furnace.getInventory().getFuel();
                if (furnace.getBurnTime() > 0 && (fuel == null || fuel.isEmpty()) && MachineGrid.draw(connector, demand)) {
                    poweredDisplays.add(machine);
                    processed.add(machine);
                }
            }
        }
        MachineGrid.chargeBatteries(sources);
        renewablePower.updateConnectors();
        renewablePower.tendFaces();
    }

    private static Furnace cooker(Block block) {
        if (block.getType() != Material.FURNACE && block.getType() != Material.BLAST_FURNACE
            && block.getType() != Material.SMOKER) return null;
        return block.getState(false) instanceof Furnace furnace && !marked(furnace) ? furnace : null;
    }

    private void powerCooker(Furnace furnace) {
        var input = furnace.getInventory().getSmelting();
        var fuel = furnace.getInventory().getFuel();
        if (input == null || input.isEmpty() || (fuel != null && !fuel.isEmpty())) return;
        for (var recipe : blasting) {
            boolean kind = furnace instanceof org.bukkit.block.Smoker ? recipe instanceof org.bukkit.inventory.SmokingRecipe
                : recipe instanceof org.bukkit.inventory.FurnaceRecipe;
            if (kind && recipe.getInputChoice().test(input)) {
                int duration = recipe.getCookingTime();
                if (electric(furnace)) duration = boostedDuration(duration);
                pulse(furnace, recipe.getResult(), duration);
                return;
            }
        }
    }

    private void powerBlast(BlastFurnace furnace) {
        var input = furnace.getInventory().getSmelting();
        if (input == null || input.isEmpty()) return;
        for (var recipe : blasting)
            if (recipe instanceof BlastingRecipe && recipe.getInputChoice().test(input)) {
                var result = recipe.getResult();
                int duration = recipe.getCookingTime();
                if (electric(furnace)) {
                    result = blastYield(result);
                    if (result == null) return;
                    duration = boostedDuration(duration);
                }
                pulse(furnace, result, duration);
                return;
            }
    }

    private static ItemStack blastYield(ItemStack result) {
        int amount = result.getAmount() * 4;
        return amount <= result.getMaxStackSize() ? result.asQuantity(amount) : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void electricBlastOutput(FurnaceSmeltEvent event) {
        if (!(event.getBlock().getState(false) instanceof BlastFurnace furnace) || !electric(furnace)) return;
        var result = blastYield(event.getResult());
        var output = furnace.getInventory().getResult();
        if (result == null || (output != null && !output.isEmpty()
            && (!output.isSimilar(result) || output.getAmount() + result.getAmount() > output.getMaxStackSize()))) {
            event.setCancelled(true);
            return;
        }
        event.setResult(result);
    }

    static boolean externalMachine(Furnace furnace) {
        return marked(furnace) || externalConsumer(furnace);
    }

    static boolean externalConsumer(Furnace furnace) {
        return !marked(furnace) && (electric(furnace)
            || furnace.getPersistentDataContainer().has(new NamespacedKey("dunerealms", "food_workshop"), PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void burn(FurnaceBurnEvent event) {
        if (event.getBlock().getState(false) instanceof Furnace furnace
            && (marked(furnace) || electric(furnace))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void networkPlaced(BlockPlaceEvent event) { PowerGrid.invalidate(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void networkBroken(org.bukkit.event.block.BlockBreakEvent event) { PowerGrid.invalidate(); }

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
        furnace.customName(Component.text("Generator"));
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
