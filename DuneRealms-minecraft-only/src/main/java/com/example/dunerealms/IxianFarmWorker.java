package com.example.dunerealms;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Loaded, owner-authorized single-crop work for Ixian farming docks. */
final class IxianFarmWorker implements Listener, AutoCloseable {
    private static final NamespacedKey DOCK = new NamespacedKey("dunerealms", "ixian_farm_dock");
    private static final NamespacedKey DOCK_FACES = new NamespacedKey("dunerealms", "ixian_farm_dock_faces");
    private final Map<Location, ItemDisplay> dockFaces = new HashMap<>();
    private static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "ixian_farm_owner");
    private static final NamespacedKey DETACHED_OUTPUT = new NamespacedKey("dunerealms", "ixian_detached_output");
    private static final NamespacedKey LINKED_OUTPUT = new NamespacedKey("dunerealms", "ixian_linked_output");
    private static final NamespacedKey CHEST_LINK = new NamespacedKey("dunerealms", "ixian_farm_chest_link");
    private static final NamespacedKey FACING = new NamespacedKey("dunerealms", "ixian_farm_facing");
    private static final NamespacedKey CROP = new NamespacedKey("dunerealms", "ixian_farm_crop");
    private static final NamespacedKey FUEL = new NamespacedKey("dunerealms", "ixian_farm_fuel_remainder");
    private static final NamespacedKey RUNNING = new NamespacedKey("dunerealms", "ixian_farm_running");
    private static final NamespacedKey BOUNDS = new NamespacedKey("dunerealms","ixian_farm_bounds");
    private static final NamespacedKey REGIONAL_FOOD = new NamespacedKey("dunerealms","regional_food");
    private static final NamespacedKey EI_ID = new NamespacedKey("executableitems","ei-id");
    private static final Map<DuneCore,IxianFarmWorker> ACTIVE = new HashMap<>();
    private static final BlockFace[] FACINGS = {BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST};
    private static final BlockFace[] RIGHT = {BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH};
    private static final int COLUMNS_PER_STEP = 12;
    private static final int WORK_PER_TICK = 5;
    private static final int WORK_PER_SCAN = 32;
    private int scanCredit = WORK_PER_SCAN - WORK_PER_TICK;
    private static final java.util.Set<String> BACKENDS=java.util.Set.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv","ordos");

    private record Crop(Material plant, Material seed, Material produce) {}
    private static final Map<Material,Crop> REGROWING = Map.of(
        Material.PUMPKIN_SEEDS, new Crop(Material.ATTACHED_PUMPKIN_STEM, Material.PUMPKIN_SEEDS, Material.PUMPKIN),
        Material.MELON_SEEDS, new Crop(Material.ATTACHED_MELON_STEM, Material.MELON_SEEDS, Material.MELON),
        Material.SUGAR_CANE, new Crop(Material.SUGAR_CANE, Material.SUGAR_CANE, Material.SUGAR_CANE),
        Material.BAMBOO, new Crop(Material.BAMBOO, Material.BAMBOO, Material.BAMBOO));
    private static final Map<Material,Crop> CROPS = Map.of(
        Material.WHEAT_SEEDS, new Crop(Material.WHEAT, Material.WHEAT_SEEDS, Material.WHEAT),
        Material.CARROT, new Crop(Material.CARROTS, Material.CARROT, Material.CARROT),
        Material.POTATO, new Crop(Material.POTATOES, Material.POTATO, Material.POTATO),
        Material.BEETROOT_SEEDS, new Crop(Material.BEETROOTS, Material.BEETROOT_SEEDS, Material.BEETROOT));

    private final MachineProtection protection;
    private final IxianFarmJournal journal;
    private final DuneCore core;
    private final boolean enabled;
    private boolean recoveryReported;
    private boolean harvestAttempted;
    private final HarvesterLandmarks landmarkTools = new HarvesterLandmarks();
    private final BukkitTask ticker;
    private final Map<Location,Integer> cursors = new HashMap<>();
    private final ArrayDeque<Location> queue = new ArrayDeque<>();
    private final Map<UUID,Landmarks> landmarks = new HashMap<>();
    private final Map<UUID,DockStatus> statusViews = new HashMap<>();

    private static final class DockStatus implements org.bukkit.inventory.InventoryHolder {
        private final Location dock;
        private final Inventory inventory;

        DockStatus(Location dock) {
            this.dock = dock;
            inventory = Bukkit.createInventory(this, 9, Component.text("Ixian Farm Dock"));
        }

        @Override public Inventory getInventory() { return inventory; }

        void icon(int slot, Material material, String title, NamedTextColor color, String... hints) {
            ItemStack item = new ItemStack(material);
            item.editMeta(meta -> {
                meta.displayName(Component.text(title, color));
                meta.lore(java.util.Arrays.stream(hints).map(text -> Component.text(text, NamedTextColor.GRAY)).toList());
            });
            inventory.setItem(slot, item);
        }
    }

    private record Landmarks(Location dock,Location first,Location second,boolean previewed) {}

    static void startDeferred(DuneCore core) {
        Bukkit.getScheduler().runTask(core,()->start(core));
    }

    private static void start(DuneCore core) {
        String backend=core.getConfig().getString("network.local-planet","").toLowerCase(java.util.Locale.ROOT).replace('-','_');
        if (!BACKENDS.contains(backend)) return;
        boolean enabled=core.getConfig().getBoolean("ixian-farm.enabled",false);
        var storage=core.getDataFolder().toPath().resolve("ixian-farm");
        if (!enabled && !java.nio.file.Files.exists(storage.resolve("harvest.pending"))) return;
        try {
            ACTIVE.put(core,new IxianFarmWorker(core,enabled,storage));
        } catch (ReflectiveOperationException | IOException | IllegalStateException failure) {
            core.getLogger().warning("Ixian farm docks unavailable: " + failure.getMessage());
        }
    }

    static void stop(DuneCore core) {
        var worker = ACTIVE.remove(core);
        if (worker != null) worker.close();
    }

    private IxianFarmWorker(DuneCore core,boolean enabled,java.nio.file.Path storage) throws ReflectiveOperationException,IOException {
        this.core=core;
        this.enabled=enabled;
        protection = new MachineProtection();
        journal=new IxianFarmJournal(storage);
        var recipe = new ShapedRecipe(DOCK, dockItem()).shape("CHC", "IBI", "CSC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('H', Material.IRON_HOE);
        recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('S', Material.COMPARATOR);
        if (enabled) {
            if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Farm dock recipe already registered");
            landmarkTools.registerRecipes();
        }
        Bukkit.getPluginManager().registerEvents(this, core);
        for (World world : Bukkit.getWorlds()) if (fieldWorld(world))
            for (var chunk : world.getLoadedChunks()) restore(chunk);
        ticker = Bukkit.getScheduler().runTaskTimer(core, () -> {
            if (!statusViews.isEmpty() && Bukkit.getCurrentTick() % 20 == 0) refreshStatus();
            scanCredit += WORK_PER_TICK;
            if (scanCredit < WORK_PER_SCAN) return;
            scanCredit -= WORK_PER_SCAN;
            tick();
        }, 20L, 1L);
    }

    private static ItemStack dockItem() {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(net.kyori.adventure.text.Component.text("Ixian Farm Harvester Dock"));
            meta.setItemModel(DOCK_FACES);
            meta.lore(java.util.List.of(net.kyori.adventure.text.Component.text("Powered by a Machine Connector against any open side.")));
            meta.getPersistentDataContainer().set(DOCK, PersistentDataType.BYTE, (byte)1);
        });
        return item;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dropDock(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel dock)
            || !dock.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING)) return;
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.BARREL && !drop.getItemStack().hasItemMeta()
                && drop.getItemStack().getAmount() == 1) {
                drop.setItemStack(dockItem());
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (!enabled) return;
        var item = event.getItemInHand();
        var player = event.getPlayer();
        Block at=event.getBlockPlaced();
        if (fieldWorld(at.getWorld()) && event.canBuild() && at.getType()==Material.REDSTONE_TORCH) {
            var data=at.getChunk().getPersistentDataContainer();
            var key=HarvesterLandmarks.key(at);
            if (landmarkTools.isLandmark(item)) data.set(key,PersistentDataType.STRING,player.getUniqueId().toString());
            else data.remove(key);
        }
        if (!event.canBuild() || player.getGameMode()!=GameMode.SURVIVAL
            || !(event.getBlockPlaced().getState() instanceof Barrel dock) || !fieldWorld(dock.getWorld())
            || !item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().has(DOCK,PersistentDataType.BYTE)) return;
        var tags = dock.getPersistentDataContainer();
        tags.set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
        int facing = Math.floorMod(Math.round(player.getLocation().getYaw()/90F),4);
        tags.set(FACING, PersistentDataType.INTEGER, facing);
        if (dock.update(false, false)) {
            deployChests(player, at, facing);
            showDockFaces(dock);
        }
    }

    private void deployChests(Player player, Block dock, int facing) {
        var right = RIGHT[facing];
        Block output = dock.getRelative(right.getOppositeFace());
        Block seeds = dock.getRelative(right);
        for (Block target : java.util.List.of(output, seeds)) {
            if (!protection.allowed(player, target, MachineProtection.Edit.PLACE) || !target.getType().isAir()) {
                player.sendMessage("The Ixian dock needs clear space on its left and right for storage.");
                return;
            }
        }
        try {
            var service = storageService();
            if (service == null) {
                player.sendMessage("Linked storage is unavailable. The dock has not created its chests.");
                return;
            }
            var input = (org.bukkit.block.data.type.Chest) Material.TRAPPED_CHEST.createBlockData();
            input.setFacing(FACINGS[facing]);
            var shell = (org.bukkit.block.data.Directional) Material.BARREL.createBlockData();
            shell.setFacing(FACINGS[facing]);
            output.setBlockData(shell, false);
            var barrel = (Barrel) output.getState(false);
            barrel.customName(net.kyori.adventure.text.Component.text("Ixian Linked Ender Chest"));
            String link = UUID.randomUUID().toString();
            barrel.getPersistentDataContainer().set(CHEST_LINK,PersistentDataType.STRING,link);
            barrel.getPersistentDataContainer().set(LINKED_OUTPUT,PersistentDataType.BYTE,(byte)1);
            if (!barrel.update(false,false) || !Boolean.TRUE.equals(service.getClass()
                .getMethod("bindHarvesterOutput",Block.class,Player.class).invoke(service,output,player))) {
                output.setType(Material.AIR,false);
                player.sendMessage("Linked storage could not be created for this dock.");
                return;
            }
            seeds.setBlockData(input, false);
            if (seeds.getState(false) instanceof Chest stock) {
                stock.getPersistentDataContainer().set(CHEST_LINK,PersistentDataType.STRING,link);
                stock.update(false,false);
            }
            if (dock.getState(false) instanceof Barrel binding) {
                binding.getPersistentDataContainer().set(CHEST_LINK,PersistentDataType.STRING,link);
                binding.update(false,false);
            }
            player.sendMessage("Linked output left, seeds right. Place a powered Machine Connector against any open side of the dock.");
        } catch (ReflectiveOperationException unavailable) {
            output.setType(Material.AIR,false);
            player.sendMessage("Linked storage could not be reached.");
        }
    }

    private static Object storageService() throws ReflectiveOperationException {
        var plugin = Bukkit.getPluginManager().getPlugin("DuneTekkit");
        return plugin == null || !plugin.isEnabled() ? null : plugin.getClass().getMethod("storage").invoke(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dismantle(PlayerInteractEvent event) {
        if (!enabled || event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.LEFT_CLICK_BLOCK
            || !event.getPlayer().isSneaking() || !landmarkTools.isWrench(event.getItem())
            || event.getClickedBlock() == null || !(event.getClickedBlock().getState(false) instanceof Barrel dock)) return;
        var player = event.getPlayer();
        var data = dock.getPersistentDataContainer();
        if (!player.getUniqueId().toString().equals(data.get(OWNER,PersistentDataType.STRING))) return;
        event.setCancelled(true);
        var block = dock.getBlock();
        int facing = data.getOrDefault(FACING,PersistentDataType.INTEGER,0);
        if (facing < 0 || facing >= FACINGS.length) return;
        var rear = block.getRelative(FACINGS[facing].getOppositeFace());
        var targets = java.util.List.of(rear,rear.getRelative(RIGHT[facing]),block.getRelative(RIGHT[facing]),
            block.getRelative(RIGHT[facing].getOppositeFace()));
        var chests = new java.util.ArrayList<Container>();
        String link = data.get(CHEST_LINK,PersistentDataType.STRING);
        if (link != null) {
            for (var target : targets) {
                if (!MachineProtection.loaded(target)) {
                    player.sendMessage("The connected chests must be loaded to dismantle this dock.");
                    return;
                }
                if (target.getState(false) instanceof Container chest
                    && link.equals(chest.getPersistentDataContainer().get(CHEST_LINK,PersistentDataType.STRING))) chests.add(chest);
            }
        }
        var blocks = new java.util.ArrayList<Block>();
        blocks.add(block);
        for (var chest : chests) blocks.add(chest.getBlock());
        for (var target : blocks) {
            if (journal.protects(target.getLocation()) || !protection.allowed(player,target,MachineProtection.Edit.BREAK)) {
                player.sendMessage("This dock or its storage is currently protected.");
                return;
            }
        }
        var returned = new java.util.ArrayList<ItemStack>();
        returned.add(dockItem());
        for (var stack : dock.getInventory().getContents()) if (stack != null && !stack.isEmpty()) returned.add(stack.clone());
        for (var chest : chests) {
            ItemStack returnedChest;
            if (chest.getPersistentDataContainer().has(LINKED_OUTPUT, PersistentDataType.BYTE)) {
                try {
                    var service = storageService();
                    returnedChest = service == null ? null : (ItemStack) service.getClass()
                        .getMethod("releaseHarvesterOutput",Block.class,UUID.class)
                        .invoke(service,chest.getBlock(),player.getUniqueId());
                } catch (ReflectiveOperationException unavailable) {
                    returnedChest = null;
                }
                if (returnedChest == null) {
                    player.sendMessage("The linked output could not be released; the dock is still in place.");
                    return;
                }
            } else {
                returnedChest = new ItemStack(chest.getType());
            }
            returned.add(returnedChest);
            var contents = ownInventory(chest);
            for (var viewer : java.util.List.copyOf(contents.getViewers())) viewer.closeInventory();
            for (var stack : contents.getContents()) if (stack != null && !stack.isEmpty()) returned.add(stack.clone());
        }
        dock.getInventory().clear();
        for (var chest : chests) ownInventory(chest).clear();
        for (var target : blocks) target.setType(Material.AIR,false);
        removeDockFaces(block.getLocation());
        for (var stack : returned) player.getInventory().addItem(stack).values()
            .forEach(extra -> player.getWorld().dropItemNaturally(player.getLocation(),extra));
        player.sendMessage("Ixian dock dismantled.");
    }

    private void showDockFaces(Barrel dock) {
        var location = dock.getLocation();
        var previous = dockFaces.get(location);
        if (previous != null && previous.isValid()) return;
        var model = new ItemStack(Material.PAPER);
        model.editMeta(meta -> meta.setItemModel(DOCK_FACES));
        var center = location.clone().add(.5, .5, .5);
        center.setYaw(90F * dock.getPersistentDataContainer().getOrDefault(FACING, PersistentDataType.INTEGER, 0));
        dockFaces.put(location, dock.getWorld().spawn(center, ItemDisplay.class, display -> {
            display.setItemStack(model);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setPersistent(false);
            display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                new org.joml.Quaternionf(), new org.joml.Vector3f(1.008f), new org.joml.Quaternionf()));
            display.setViewRange(.6F);
        }));
    }

    private void removeDockFaces(Location location) {
        var display = dockFaces.remove(location);
        if (display != null) display.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDockBreak(BlockBreakEvent event) {
        var block = event.getBlock();
        removeDockFaces(block.getLocation());
        if (!(block.getState(false) instanceof Barrel dock)) return;
        var tags = dock.getPersistentDataContainer();
        if (!tags.has(OWNER, PersistentDataType.STRING)) return;
        String link = tags.get(CHEST_LINK, PersistentDataType.STRING);
        int facing = tags.getOrDefault(FACING, PersistentDataType.INTEGER, -1);
        if (link == null || facing < 0 || facing >= RIGHT.length) return;
        var stock = block.getRelative(RIGHT[facing]);
        var output = block.getRelative(RIGHT[facing].getOppositeFace());
        Bukkit.getScheduler().runTask(core, () -> {
            if (!MachineProtection.loaded(block)) return;
            if (block.getState(false) instanceof Barrel remaining
                && link.equals(remaining.getPersistentDataContainer().get(CHEST_LINK, PersistentDataType.STRING))) return;
            if (MachineProtection.loaded(output) && output.getState() instanceof Barrel chest
                && link.equals(chest.getPersistentDataContainer().get(CHEST_LINK, PersistentDataType.STRING))
                && chest.getPersistentDataContainer().has(LINKED_OUTPUT, PersistentDataType.BYTE)) {
                chest.getPersistentDataContainer().set(DETACHED_OUTPUT, PersistentDataType.BYTE, (byte) 1);
                chest.update(false, false);
            }
            if (MachineProtection.loaded(stock) && stock.getType() == Material.TRAPPED_CHEST && stock.getState() instanceof Chest chest
                && link.equals(chest.getPersistentDataContainer().get(CHEST_LINK, PersistentDataType.STRING))) {
                chest.getPersistentDataContainer().remove(CHEST_LINK);
                chest.update(false, false);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breakLandmark(BlockBreakEvent event) {
        if (!enabled) return;
        Block at=event.getBlock();
        if (at.getType()==Material.REDSTONE_TORCH && fieldWorld(at.getWorld()))
            at.getChunk().getPersistentDataContainer().remove(HarvesterLandmarks.key(at));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void markField(PlayerInteractEvent event) {
        if (!enabled) return;
        if (event.getHand()!=EquipmentSlot.HAND || event.getAction()!=Action.RIGHT_CLICK_BLOCK || event.getClickedBlock()==null
            || !landmarkTools.isWrench(event.getItem())) return;
        Player player=event.getPlayer();
        UUID actor=player.getUniqueId();
        Block at=event.getClickedBlock();
        var old=landmarks.get(actor);
        if (at.getState() instanceof Barrel dock
            && actor.toString().equals(dock.getPersistentDataContainer().get(OWNER,PersistentDataType.STRING))) {
            if (!player.isSneaking()) return;
            event.setCancelled(true);
            if (!protection.allowed(player,at,MachineProtection.Edit.PLACE)) return;
            if (old==null || !old.dock().equals(at.getLocation())) {
                landmarks.put(actor,new Landmarks(at.getLocation(),null,null,false));
                player.sendMessage("Ixian dock selected. Use the wrench on two opposite Landmark Torches.");
                return;
            }
            confirmField(player,dock,old);
        } else if (old!=null && HarvesterLandmarks.ownedBy(at,actor)) {
            event.setCancelled(true);
            if (!old.dock().getWorld().equals(at.getWorld()) || !protection.allowed(player,at,MachineProtection.Edit.BREAK)) return;
            if (old.first()==null || old.second()!=null) {
                landmarks.put(actor,new Landmarks(old.dock(),at.getLocation(),null,false));
                player.sendMessage("First farm corner selected.");
            } else if (!old.first().equals(at.getLocation())) {
                landmarks.put(actor,new Landmarks(old.dock(),old.first(),at.getLocation(),false));
                player.sendMessage("Second farm corner selected. Use the wrench on the dock to preview.");
            }
        }
    }

    private void confirmField(Player player,Barrel dock,Landmarks selected) {
        if (!validCorner(player,selected.first()) || !validCorner(player,selected.second())) {
            player.sendMessage("Select two distinct, loaded Landmark Torches you own.");
            return;
        }
        HarvesterWorkArea bounds;
        try {
            bounds=HarvesterWorkArea.between(HarvesterWorkArea.Profile.FARM,selected.first().getBlockX(),selected.first().getBlockZ(),
                selected.second().getBlockX(),selected.second().getBlockZ());
        } catch (IllegalArgumentException tooLarge) {
            player.sendMessage(tooLarge.getMessage());
            return;
        }
        if (!nearDock(dock.getBlock(),bounds)) {
            player.sendMessage("Both corners must be within 32 blocks of the dock on each horizontal axis.");
            return;
        }
        UUID actor=player.getUniqueId();
        if (!selected.previewed()) {
            landmarks.put(actor,new Landmarks(selected.dock(),selected.first(),selected.second(),true));
            player.sendMessage("Farm field: "+bounds.width()+" × "+bounds.depth()+". Use the wrench on the dock again to save.");
            return;
        }
        dock.getPersistentDataContainer().set(BOUNDS,PersistentDataType.INTEGER_ARRAY,
            new int[]{bounds.minX(),bounds.minZ(),bounds.maxX(),bounds.maxZ()});
        if (dock.update(false,false)) {
            if (cursors.containsKey(dock.getLocation())) cursors.put(dock.getLocation(),0);
            landmarks.remove(actor);
            player.sendMessage("Ixian work area saved.");
        }
    }

    private boolean validCorner(Player player,Location corner) {
        return corner!=null && player.getWorld().equals(corner.getWorld()) && corner.isChunkLoaded()
            && HarvesterLandmarks.ownedBy(corner.getBlock(),player.getUniqueId())
            && protection.allowed(player,corner.getBlock(),MachineProtection.Edit.BREAK);
    }

    private static boolean nearDock(Block dock,HarvesterWorkArea bounds) {
        return Math.abs((long)bounds.minX()-dock.getX())<=32 && Math.abs((long)bounds.maxX()-dock.getX())<=32
            && Math.abs((long)bounds.minZ()-dock.getZ())<=32 && Math.abs((long)bounds.maxZ()-dock.getZ())<=32;
    }

    @EventHandler public void quit(PlayerQuitEvent event) { landmarks.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void configure(PlayerInteractEvent event) {
        if (!enabled) return;
        if (event.getHand()!=EquipmentSlot.HAND || event.getAction()!=Action.RIGHT_CLICK_BLOCK || event.getClickedBlock()==null
            || !(event.getClickedBlock().getState() instanceof Barrel dock)) return;
        var tags = dock.getPersistentDataContainer();
        String owner = tags.get(OWNER, PersistentDataType.STRING);
        if (owner==null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!owner.equals(player.getUniqueId().toString()) || !protection.allowed(player,dock.getBlock(),MachineProtection.Edit.PLACE)) return;
        if (player.isSneaking() && (event.getItem()==null || event.getItem().isEmpty())) {
            tags.remove(RUNNING);
            if (dock.update(false,false)) {
                var location = dock.getLocation();
                cursors.remove(location);
                queue.remove(location);
                player.sendMessage("Ixian dock paused.");
            }
            return;
        }
        if (event.getItem()==null || event.getItem().isEmpty()) {
            DockStatus view = new DockStatus(dock.getLocation());
            if (!renderStatus(player, view)) return;
            player.openInventory(view.inventory);
            if (player.getOpenInventory().getTopInventory().getHolder() == view)
                statusViews.put(player.getUniqueId(), view);
            return;
        }
        if (!tags.has(CHEST_LINK,PersistentDataType.STRING)) {
            player.sendMessage("This dock is retired. Place a new Ixian dock to harvest.");
            return;
        }
        var stack = event.getItem();
        String selection=selection(stack);
        if (selection!=null) {
            tags.set(CROP, PersistentDataType.STRING, selection);
            if (!dock.update(false,false)) return;
        }
        if (!tags.has(CROP, PersistentDataType.STRING)) {
            player.sendMessage("Use matching planting stock on the dock to select a crop.");
            return;
        }
        tags.set(RUNNING,PersistentDataType.BYTE,(byte)1);
        if (!dock.update(false,false)) return;
        if (selection != null) loadHeldSeeds(player, dock, stack);
        enqueue(dock.getLocation());
        player.sendMessage("Ixian dock active. Its front faces the field.");
    }

    @EventHandler public void closeStatus(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof DockStatus view)
            statusViews.remove(event.getPlayer().getUniqueId(), view);
    }

    private void refreshStatus() {
        for (var entry : Map.copyOf(statusViews).entrySet()) {
            var player = Bukkit.getPlayer(entry.getKey());
            DockStatus view = entry.getValue();
            if (player == null || player.getOpenInventory().getTopInventory().getHolder() != view) {
                statusViews.remove(entry.getKey(), view);
            } else if (!renderStatus(player, view)) player.closeInventory();
        }
    }

    // Read the same supply as drawTekkitPower, without drawing power just to open the view.
    private static int dockSupply(Block dock) {
        var translator = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (translator == null || !translator.isEnabled()) return -1;
        try {
            var grid = translator.getClass().getClassLoader().loadClass("com.dunerealms.jarvis.MachineGrid");
            var available = grid.getDeclaredMethod("availableAt", Block.class);
            if (available.trySetAccessible()) return (int) available.invoke(null, dock);
        } catch (ReflectiveOperationException | SecurityException unavailable) {
            // Older versions have no read-only probe.
        }
        return -1;
    }

    private boolean renderStatus(Player player, DockStatus view) {
        Location at = view.dock;
        if (player.getWorld()!=at.getWorld() || player.getLocation().distanceSquared(at)>64
            || !at.isChunkLoaded() || journal.protects(at)
            || !(at.getBlock().getState(false) instanceof Barrel dock)
            || !protection.allowed(player, dock.getBlock(), MachineProtection.Edit.PLACE)) return false;
        var tags = dock.getPersistentDataContainer();
        if (!player.getUniqueId().toString().equals(tags.get(OWNER, PersistentDataType.STRING))) return false;
        int facing = tags.getOrDefault(FACING, PersistentDataType.INTEGER, 0);
        if (facing < 0 || facing >= FACINGS.length) return false;
        String crop = tags.get(CROP, PersistentDataType.STRING);
        Block input = dock.getBlock().getRelative(RIGHT[facing]);
        Block left = dock.getBlock().getRelative(RIGHT[facing].getOppositeFace());
        int count = -1;
        if (!journal.protects(input.getLocation()) && MachineProtection.loaded(input)
            && input.getType()==Material.TRAPPED_CHEST && input.getState(false) instanceof Chest chest
            && linkedChest(dock, chest) && protection.allowed(player, input, MachineProtection.Edit.BREAK)
            && chest.getInventory().getSize()==27) {
            count = 0;
            if (crop!=null) for (ItemStack stack : chest.getBlockInventory().getStorageContents())
                if (crop.equals(selection(stack))) count += stack.getAmount();
        }
        var output = journal.protects(left.getLocation()) ? null : harvestOutput(dock, player, left);
        int empty = output==null ? -1 : (int)java.util.Arrays.stream(output.inventory().getStorageContents())
            .filter(stack -> stack==null || stack.isEmpty()).count();
        int power = dockSupply(dock.getBlock());
        boolean running = tags.has(RUNNING,PersistentDataType.BYTE);
        String state = !tags.has(CHEST_LINK,PersistentDataType.STRING) ? "Retired" : crop==null ? "Select crop"
            : !running ? "Paused" : count<0 || empty<0 ? "Check chests" : count==0 ? "Needs stock"
            : power<0 ? "Power unknown" : power<6 ? "Needs power" : "Scanning";
        view.icon(0, Material.BARREL, state, "Scanning".equals(state) ? NamedTextColor.GREEN : NamedTextColor.GOLD,
            "Field faces " + FACINGS[facing].name().toLowerCase(java.util.Locale.ROOT),
            tags.has(BOUNDS) ? "Landmark field" : "Default field 32 × 10");
        view.icon(2, Material.WHEAT_SEEDS, crop==null ? "No crop" : crop.toLowerCase(java.util.Locale.ROOT).replace('_',' '),
            NamedTextColor.YELLOW, "Right-click the dock with planting", "stock to select a crop and start.");
        view.icon(3, Material.TRAPPED_CHEST, count<0 ? "Seed chest unavailable" : "Seed chest linked",
            count>0 ? NamedTextColor.GREEN : NamedTextColor.GOLD,
            count<0 ? "Check the right side." : "Matching stock: " + count);
        view.icon(4, Material.ENDER_CHEST, empty<0 ? "Output unavailable" : "Output linked",
            empty>0 ? NamedTextColor.GREEN : NamedTextColor.GOLD,
            empty<0 ? "Check the left side." : "Empty slots: " + empty);
        view.icon(5, power>=6 ? Material.REDSTONE_TORCH : Material.REDSTONE,
            power<0 ? "Power unknown" : "Power available: " + power,
            power>=6 ? NamedTextColor.GREEN : NamedTextColor.GOLD,
            "6 power per harvest", "Attach a powered Machine Connector", "to any free side of the dock.");
        view.icon(8, Material.BOOK, "Controls", NamedTextColor.AQUA,
            "Sneak + empty right-click to pause.", "Right-click with planting stock to resume.",
            "Sneak + left-click with a wrench", "to dismantle the dock.");
        return true;
    }

    private void loadHeldSeeds(Player player, Barrel dock, ItemStack stack) {
        int facing = dock.getPersistentDataContainer().getOrDefault(FACING, PersistentDataType.INTEGER, 0);
        Block input = dock.getBlock().getRelative(RIGHT[facing]);
        if (!protection.allowed(player, input, MachineProtection.Edit.PLACE) || journal.protects(input.getLocation())
            || input.getType() != Material.TRAPPED_CHEST || !(input.getState() instanceof Chest chest)
            || chest.getInventory().getSize() != 27 || !linkedChest(dock,chest)) return;
        var leftovers = chest.getInventory().addItem(stack.clone());
        player.getInventory().setItemInMainHand(leftovers.get(0));
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (enabled && fieldWorld(event.getWorld())) restore(event.getChunk());
    }

    private void restore(org.bukkit.Chunk chunk) {
        if (!enabled) return;
        for (var state : chunk.getTileEntities()) {
            if (!(state instanceof Barrel dock) || !dock.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING)) continue;
            showDockFaces(dock);
            if (dock.getPersistentDataContainer().has(CHEST_LINK,PersistentDataType.STRING)
                && dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) enqueue(dock.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloadDockFaces(org.bukkit.event.world.ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        dockFaces.keySet().stream().filter(location -> location.getWorld().equals(chunk.getWorld())
            && location.getBlockX() >> 4 == chunk.getX() && location.getBlockZ() >> 4 == chunk.getZ())
            .toList().forEach(this::removeDockFaces);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void removeExplodedDockFaces(BlockExplodeEvent event) {
        event.blockList().forEach(block -> removeDockFaces(block.getLocation()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void removeExplodedDockFaces(EntityExplodeEvent event) {
        event.blockList().forEach(block -> removeDockFaces(block.getLocation()));
    }

    private void enqueue(Location key) {
        if (cursors.putIfAbsent(key,0)==null) queue.addLast(key);
    }

    private static boolean ordinary(ItemStack stack) {
        return (stack.getType()==Material.SWEET_BERRIES || CROPS.containsKey(stack.getType()) || REGROWING.containsKey(stack.getType()))
            && (!stack.hasItemMeta() || stack.getItemMeta().getPersistentDataContainer().getKeys().stream()
                .noneMatch(key -> key.getNamespace().equals("executableitems") || key.getKey().equals("regional_food")));
    }

    private static String selection(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return null;
        if (ordinary(stack)) return stack.getType().name();
        if (!stack.hasItemMeta()) return null;
        var metadata=stack.getItemMeta().getPersistentDataContainer();
        String id=metadata.get(REGIONAL_FOOD,PersistentDataType.STRING);
        if (id==null || !id.equals(metadata.get(EI_ID,PersistentDataType.STRING))
            || metadata.has(new NamespacedKey("dunerealms","preview_only"))) return null;
        if ("truffle".equals(id) && stack.getType()==Material.BROWN_MUSHROOM) return id;
        if (stack.getType()!=Material.WHEAT_SEEDS) return null;
        return switch (id) {
            case "strawberries_seeds", "lettuce_seeds", "cabbage_seeds", "tomato_seeds", "witloof_seeds", "brussels_sprouts_seeds",
                 "white_grapes_seeds", "red_grapes_seeds", "corrupted_wheat_seeds", "scottish_turnip_seeds",
                 "sootroot_seeds", "slag_pepper_seeds", "ashcap_mushroom_seeds" -> id;
            default -> null;
        };
    }

    private void tick() {
        if(journal.pending()){
            try{
                if(!journal.recover()) return;
                recoveryReported=false;
            }catch(ReflectiveOperationException|IOException|RuntimeException failure){
                if(!recoveryReported){
                    recoveryReported=true;
                    core.getLogger().warning("Ixian farm recovery held: "+failure.getMessage());
                }
                return;
            }
        }
        if(!enabled) return;
        harvestAttempted=false;
        for (int i=0, size=Math.min(queue.size(),4); i<size; i++) {
            var key = queue.removeFirst();
            if (!key.isChunkLoaded() || !(key.getBlock().getState() instanceof Barrel dock)
                || !dock.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING)
                || !dock.getPersistentDataContainer().has(CHEST_LINK,PersistentDataType.STRING)
                || !dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) {
                cursors.remove(key);
                continue;
            }
            try {
                scan(key,dock);
            } catch(ReflectiveOperationException|IOException|RuntimeException failure) {
                core.getLogger().warning("Ixian harvest stopped: "+failure.getMessage());
            }
            queue.addLast(key);
            if(journal.pending() || harvestAttempted) return;
        }
    }

    private void scan(Location key, Barrel dock) throws IOException,ReflectiveOperationException {
        var tags = dock.getPersistentDataContainer();
        var player = MachineProtection.owner(UUID.fromString(tags.get(OWNER,PersistentDataType.STRING)),dock.getWorld());
        if (player==null) return;
        String selection = tags.get(CROP,PersistentDataType.STRING);
        if (selection==null) return;
        var crop = CROPS.values().stream().filter(c -> c.seed().name().equals(selection))
            .findFirst().orElse(null);
        var regrowing = REGROWING.values().stream().filter(c -> c.seed().name().equals(selection))
            .findFirst().orElse(null);
        int facing = tags.getOrDefault(FACING,PersistentDataType.INTEGER,0);
        Block front = dock.getBlock();
        Block left = front.getRelative(RIGHT[facing].getOppositeFace());
        Block input = front.getRelative(RIGHT[facing]);
        if (!MachineProtection.loaded(input) || input.getType() != Material.TRAPPED_CHEST
            || !(input.getState(false) instanceof Chest seeds) || seeds.getInventory().getSize() != 27 || !linkedChest(dock,seeds)
            || !protection.allowed(player,input,MachineProtection.Edit.BREAK)) return;
        var contents = harvestOutput(dock, player, left);
        if (contents == null) return;
        var stock=seeds.getInventory();
        int slot=0;
        while (slot<stock.getSize() && !selection.equals(selection(stock.getItem(slot)))) slot++;
        if (slot==stock.getSize()) return;
        final int seedSlot=slot;
        var seed=stock.getItem(slot);
        int cursor = cursors.get(key);
        var storedBounds=tags.get(BOUNDS,PersistentDataType.INTEGER_ARRAY);
        HarvesterWorkArea bounds=null;
        if (storedBounds!=null) {
            if (storedBounds.length!=4) return;
            try {
                bounds=HarvesterWorkArea.between(HarvesterWorkArea.Profile.FARM,storedBounds[0],storedBounds[1],storedBounds[2],storedBounds[3]);
            } catch (IllegalArgumentException invalid) {
                return;
            }
            if (!nearDock(front,bounds)) return;
        }
        int columns = bounds == null ? 320 : bounds.columns();
        int levels = HarvesterWorkArea.FARM_SCAN_LEVELS;
        int positions = columns * levels;
        cursor = Math.floorMod(cursor, positions);
        for (int scanned = 0; scanned < COLUMNS_PER_STEP * levels; scanned++) {
            int column = cursor / levels;
            int y = front.getY() + HarvesterWorkArea.farmYOffset(cursor % levels);
            cursor = (cursor + 1) % positions;
            cursors.put(key, cursor);
            if (y < front.getWorld().getMinHeight() || y >= front.getWorld().getMaxHeight()) continue;
            int forward = column / 10 + 1;
            int lateral = column % 10 - 4;
            Block target = bounds == null
                ? front.getRelative(FACINGS[facing], forward).getRelative(RIGHT[facing], lateral).getRelative(0, y - front.getY(), 0)
                : front.getWorld().getBlockAt(bounds.xAt(column), y, bounds.zAt(column));
            if (!MachineProtection.loaded(target)) continue;
            if ("SWEET_BERRIES".equals(selection)) {
                if (target.getType()!=Material.SWEET_BERRY_BUSH || regionalCrop(target)!=null
                    || !(target.getBlockData() instanceof Ageable bush) || bush.getAge()!=bush.getMaximumAge()
                    || !protection.allowed(player,target,MachineProtection.Edit.BREAK)
                    || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
                harvestAttempted=true;
                var berries=markHarvestOrigin(target,java.util.List.of(new ItemStack(Material.SWEET_BERRIES, 3)));
                storeHarvest(dock,target,berries,Material.SWEET_BERRIES,contents,seeds,seedSlot,seed,true,null,null,()->{
                    bush.setAge(0);
                    target.setBlockData(bush,false);
                    return true;
                },journal);
                return;
            }
            if (regrowing!=null) {
                if (target.getType()!=regrowing.plant() || regionalCrop(target)!=null) continue;
                Block produce = regrowingTarget(target);
                if (produce==null || !protection.allowed(player,produce,MachineProtection.Edit.BREAK)
                    || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
                harvestAttempted=true;
                var reset = regrowingStem(target);
                var drops = markHarvestOrigin(produce,java.util.List.of(new ItemStack(regrowing.produce())));
                storeHarvest(dock,produce,drops,regrowing.produce(),contents,seeds,seedSlot,seed,
                    false,reset==null?null:target,reset,()->{
                        produce.setType(Material.AIR,false);
                        if (reset!=null) target.setBlockData(reset,false);
                        return true;
                    },journal);
                return;
            }
            Material soil = target.getRelative(BlockFace.DOWN).getType();
            boolean supportedSoil = selection.equals("truffle") || selection.equals("strawberries_seeds")
                ? regionalCrop(target)!=null : selection.equals("ashcap_mushroom_seeds")
                ? soil == Material.MYCELIUM || soil == Material.COARSE_DIRT : soil == Material.FARMLAND;
            if (!supportedSoil
                || !protection.allowed(player,target,MachineProtection.Edit.BREAK)
                || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
            if (crop==null) {
                if (!selection.equals(regionalCrop(target)+("truffle".equals(selection) ? "" : "_seeds"))) continue;
                if (verticalCrop(target)
                    && !protection.allowed(player,target.getRelative(BlockFace.UP),MachineProtection.Edit.BREAK)) continue;
                var drops=regionalHarvest(target,seed,false);
                if (drops==null || drops.isEmpty()) continue;
                harvestAttempted=true;
                storeHarvest(dock,target,drops,drops.getFirst().getType(),
                    contents,seeds,seedSlot,seed,true,null,null,()->regionalHarvest(target,seed,true)!=null,journal);
                return;
            } else if (target.getType()==crop.plant() && regionalCrop(target)==null
                && target.getBlockData() instanceof Ageable age && age.getAge()==age.getMaximumAge()) {
                harvestAttempted=true;
                harvest(dock,target,age,crop,contents,seeds,seedSlot,seed,journal);
                return;
            }
        }
    }

    private static String regionalCrop(Block block) {
        var tags = block.getChunk().getPersistentDataContainer();
        String position = (block.getX() & 15) + "_" + block.getY() + "_" + (block.getZ() & 15);
        String current = tags.get(new NamespacedKey("dunerealms", "custom_crop_" + position), PersistentDataType.STRING);
        return current != null ? current
            : tags.get(new NamespacedKey("dunerealms", "regional_crop_" + position), PersistentDataType.STRING);
    }

    private static java.util.List<ItemStack> regionalHarvest(Block target, ItemStack seed, boolean replant) {
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis == null || !jarvis.isEnabled()) return null;
        try {
            var method = jarvis.getClass().getMethod("ixianCropDrops", Block.class, ItemStack.class, boolean.class);
            if (!(method.invoke(jarvis, target, seed, replant) instanceof java.util.List<?> drops)) return null;
            return drops.stream().map(ItemStack.class::cast).toList();
        } catch (NoSuchMethodException olderJarvis) {
            try {
                var oldMethod = jarvis.getClass().getMethod("ixianCropHarvest", Block.class, ItemStack.class, boolean.class);
                return oldMethod.invoke(jarvis, target, seed, replant) instanceof ItemStack produce
                    ? java.util.List.of(produce) : null;
            } catch (ReflectiveOperationException inconsistent) {
                return null;
            }
        } catch (ReflectiveOperationException inconsistent) {
            return null;
        }
    }

    private static boolean verticalCrop(Block base) {
        if (base.getType() == Material.SUGAR_CANE || base.getBlockData() instanceof org.bukkit.block.data.Bisected)
            return true;
        var upper = base.getRelative(BlockFace.UP);
        return base.getType() == Material.MANGROVE_PROPAGULE && upper.getType() == Material.PITCHER_CROP
            && upper.getBlockData() instanceof org.bukkit.block.data.Bisected half
            && half.getHalf() == org.bukkit.block.data.Bisected.Half.TOP;
    }

    private record HarvestOutput(Inventory inventory, Container first) {}

    static boolean matchingStorageLink(String dock, String chest) {
        return dock != null && !dock.isBlank() && dock.equals(chest);
    }

    private static boolean linkedChest(Barrel dock, Container chest) {
        return matchingStorageLink(dock.getPersistentDataContainer().get(CHEST_LINK,PersistentDataType.STRING),
            chest.getPersistentDataContainer().get(CHEST_LINK,PersistentDataType.STRING));
    }

    private HarvestOutput harvestOutput(Barrel dock, Player owner, Block left) {
        if (!MachineProtection.loaded(left)
            || !(left.getState(false) instanceof Barrel output)
            || !output.getPersistentDataContainer().has(LINKED_OUTPUT,PersistentDataType.BYTE)
            || !linkedChest(dock,output) || !protection.allowed(owner,left,MachineProtection.Edit.PLACE)) return null;
        return new HarvestOutput(output.getInventory(),output);
    }

    private static Inventory ownInventory(Container container) {
        return container instanceof Chest chest ? chest.getBlockInventory() : container.getInventory();
    }

    private static boolean drawDockPower(Block at) throws ReflectiveOperationException {
        var translator = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (translator == null || !translator.isEnabled()) return false;
        try {
            return Boolean.TRUE.equals(translator.getClass().getMethod("drawTekkitPower",Block.class,int.class)
                .invoke(translator,at,6));
        } catch (NoSuchMethodException absent) { return false; }
    }

    private static Block regrowingTarget(Block plant) {
        Material species=plant.getType();
        if (species==Material.SUGAR_CANE || species==Material.BAMBOO) {
            if (plant.getRelative(BlockFace.DOWN).getType()==species) return null;
            var top=plant.getRelative(BlockFace.UP);
            if (top.getType()!=species) return null;
            while (top.getRelative(BlockFace.UP).getType()==species) top=top.getRelative(BlockFace.UP);
            return top;
        }
        var facing=((org.bukkit.block.data.Directional)plant.getBlockData()).getFacing();
        var fruit=plant.getRelative(facing);
        var expected=plant.getType()==Material.ATTACHED_PUMPKIN_STEM?Material.PUMPKIN:Material.MELON;
        return MachineProtection.loaded(fruit) && fruit.getType()==expected?fruit:null;
    }

    private static Ageable regrowingStem(Block plant) {
        if (plant.getType()==Material.SUGAR_CANE || plant.getType()==Material.BAMBOO) return null;
        Material stem=plant.getType()==Material.ATTACHED_PUMPKIN_STEM?Material.PUMPKIN_STEM:Material.MELON_STEM;
        var grown=(Ageable)stem.createBlockData();
        grown.setAge(grown.getMaximumAge());
        return grown;
    }

    private static boolean harvest(Barrel dock, Block target, Ageable age, Crop crop,
                                   HarvestOutput output, Chest seeds, int slot, ItemStack seed,
                                   IxianFarmJournal journal) throws IOException,ReflectiveOperationException {
        var drops = target.getDrops(new ItemStack(Material.IRON_HOE)).stream().map(ItemStack::clone).toList();
        return storeHarvest(dock,target,markHarvestOrigin(target,drops),crop.produce(),output,seeds,slot,seed,true,null,null,()->{
            age.setAge(0);
            target.setBlockData(age,false);
            return true;
        },journal);
    }

    private static java.util.List<ItemStack> markHarvestOrigin(Block target, java.util.List<ItemStack> drops)
            throws ReflectiveOperationException {
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis != null && jarvis.isEnabled()) {
            try {
                var markCreated = jarvis.getClass().getMethod("markCreatedItem", ItemStack.class, World.class);
                for (var drop : drops) markCreated.invoke(jarvis, drop, target.getWorld());
            } catch (NoSuchMethodException olderJarvis) {
                // Older backends have no world-aware creation hook.
            }
        }
        return drops;
    }

    // Only operate on transaction previews. Full cargo still blocks valuable produce.
    static boolean routeDrop(Inventory stock, Inventory cargo, ItemStack drop, String cropSeed, Material produce) {
        var type = drop.getType();
        if (type == Material.POISONOUS_POTATO || type == Material.STICK) return true;
        boolean dedicated = type.name().endsWith("_SEEDS") || type.name().endsWith("_SAPLING")
            || type == Material.MANGROVE_PROPAGULE;
        if (cropSeed.equals(selection(drop))) {
            var excess = stock.addItem(drop.clone()).get(0);
            if (excess == null || dedicated || type != produce) return true;
            return cargo.addItem(excess).isEmpty();
        }
        return dedicated || cargo.addItem(drop.clone()).isEmpty();
    }

    private static boolean storeHarvest(Barrel dock,Block target,java.util.List<ItemStack> drops,Material produce,
        HarvestOutput station,Chest seeds,int slot,ItemStack seed,boolean useSeed,Block retainedPlant,
        Ageable afterPlant,java.util.function.BooleanSupplier replant,
        IxianFarmJournal journal) throws IOException,ReflectiveOperationException {
        int count = drops.stream().filter(drop -> drop.getType()==produce).mapToInt(ItemStack::getAmount).sum();
        if (count==0) return false;
        int previousFuel = dock.getPersistentDataContainer().getOrDefault(FUEL,PersistentDataType.INTEGER,0);
        var output = station.inventory();
        var beforeOutput = copyContents(output.getStorageContents());
        var trial = Bukkit.createInventory(null,output.getSize());
        trial.setStorageContents(copyContents(beforeOutput));
        var seedInventory = seeds.getBlockInventory();
        var beforeSeeds = copyContents(seedInventory.getStorageContents());
        var seedTrial = Bukkit.createInventory(null,27);
        seedTrial.setStorageContents(copyContents(beforeSeeds));
        if (useSeed && !java.util.Set.of("truffle","strawberries_seeds","SWEET_BERRIES").contains(selection(seed))) seedTrial.setItem(slot,seed.getAmount()==1?null:seed.asQuantity(seed.getAmount()-1));
        String cropSeed = selection(seed);
        for (var drop : drops) {
            if (drop.getAmount()<=0) continue;
            if (!routeDrop(seedTrial, trial, drop, cropSeed, produce)) return false;
        }
        var beforeCrop = target.getState();
        boolean vertical=useSeed && verticalCrop(target);
        var beforeUpper=vertical?target.getRelative(BlockFace.UP).getState():null;
        var beforePlant=retainedPlant==null?null:retainedPlant.getState();
        var afterSeeds=seedTrial.getStorageContents();
        var afterOutput=trial.getStorageContents();
        journal.begin(dock,target,seeds,station.first(),null,afterSeeds,afterOutput,previousFuel,useSeed,retainedPlant,afterPlant);
        boolean committed=false;
        try {
            seedInventory.setStorageContents(afterSeeds);
            output.setStorageContents(afterOutput);
            committed=replant.getAsBoolean() && drawDockPower(dock.getBlock());
        } finally {
            if (!committed) {
                beforeCrop.update(true,false);
                IxianFarmJournal.restoreCompactAge(target);
                if (beforeUpper!=null) beforeUpper.update(true,false);
                if (beforePlant!=null) beforePlant.update(true,false);
                seedInventory.setStorageContents(beforeSeeds);
                output.setStorageContents(beforeOutput);
            }
        }
        journal.finish();
        if (!committed) return false;
        target.getWorld().playSound(target.getLocation(),"block.crop.break",0.7f,1f);
        if (useSeed) target.getWorld().playSound(target.getLocation(),"item.crop.plant",0.7f,1f);
        return true;
    }

    private static ItemStack[] copyContents(ItemStack[] input) {
        return java.util.Arrays.stream(input).map(stack->stack==null?null:stack.clone()).toArray(ItemStack[]::new);
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedInteract(PlayerInteractEvent event){
        if(event.getClickedBlock()!=null && journal.protects(event.getClickedBlock().getLocation())) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedBreak(BlockBreakEvent event){if(journal.protects(event.getBlock().getLocation()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedPlace(BlockPlaceEvent event){if(journal.protects(event.getBlockPlaced().getLocation()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedGrow(BlockGrowEvent event){if(journal.protects(event.getBlock().getLocation()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedPhysics(BlockPhysicsEvent event){if(journal.protects(event.getBlock().getLocation()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedExplosion(BlockExplodeEvent event){event.blockList().removeIf(b->journal.protects(b.getLocation()));}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedEntityExplosion(EntityExplodeEvent event){event.blockList().removeIf(b->journal.protects(b.getLocation()));}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedPiston(BlockPistonExtendEvent event){
        if(event.getBlocks().stream().anyMatch(b->journal.protects(b.getLocation())||journal.protects(b.getRelative(event.getDirection()).getLocation())))
            event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedRetract(BlockPistonRetractEvent event){
        if(event.getBlocks().stream().anyMatch(b->journal.protects(b.getLocation())||journal.protects(b.getRelative(event.getDirection()).getLocation())))
            event.setCancelled(true);
    }

    private boolean protectedInventory(org.bukkit.inventory.Inventory inventory) {
        if(inventory instanceof DoubleChestInventory both)
            return journal.protects(both.getLeftSide().getLocation())||journal.protects(both.getRightSide().getLocation());
        return journal.protects(inventory.getLocation());
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedOpen(InventoryOpenEvent event){if(protectedInventory(event.getInventory()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedClick(InventoryClickEvent event){
        var top = event.getView().getTopInventory();
        if (top.getHolder() instanceof DockStatus || protectedInventory(top)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedDrag(InventoryDragEvent event){
        var top = event.getView().getTopInventory();
        if (top.getHolder() instanceof DockStatus || protectedInventory(top)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedHopper(InventoryMoveItemEvent event){
        if(protectedInventory(event.getSource())||protectedInventory(event.getDestination()))event.setCancelled(true);
    }

    private static boolean fieldWorld(World world) {
        return world.getEnvironment()==World.Environment.NORMAL
            && (BACKENDS.contains(world.getName())||world.getName().equals("salusa_secundus"));
    }

    @Override public void close() {
        ticker.cancel();
        for (DockStatus view : java.util.List.copyOf(statusViews.values()))
            for (var viewer : java.util.List.copyOf(view.inventory.getViewers())) viewer.closeInventory();
        statusViews.clear();
        HandlerList.unregisterAll(this);
        if(enabled) Bukkit.removeRecipe(DOCK);
        landmarkTools.close();
        dockFaces.values().forEach(ItemDisplay::remove);
        dockFaces.clear();
        cursors.clear();
        queue.clear();
        landmarks.clear();
    }
}
