package com.example.dunerealms;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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
    private static final java.util.Set<String> BACKENDS=java.util.Set.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv","ordos");

    record Fuel(int burned, int remainder) {
        static Fuel from(int harvest, int remainder) {
            long total = (long)harvest * 15 + remainder;
            return new Fuel((int)(total / 100), (int)(total % 100));
        }
    }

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
    private final Map<Location,IxianTurtle> turtles = new HashMap<>();
    private final ArrayDeque<Location> queue = new ArrayDeque<>();
    private final Map<UUID,Landmarks> landmarks = new HashMap<>();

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
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 20L, 10L);
    }

    private static ItemStack dockItem() {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(net.kyori.adventure.text.Component.text("Ixian Farm Harvester Dock"));
            meta.lore(java.util.List.of(net.kyori.adventure.text.Component.text("Converts 15% of each harvest"),
                net.kyori.adventure.text.Component.text("into biofuel for the turtle.")));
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
        Block output = dock.getRelative(FACINGS[facing].getOppositeFace());
        Block secondHalf = output.getRelative(RIGHT[facing]);
        Block seeds = dock.getRelative(RIGHT[facing]);
        for (Block target : java.util.List.of(output, secondHalf, seeds)) {
            if (!protection.allowed(player, target, MachineProtection.Edit.PLACE) || !target.getType().isAir()) {
                player.sendMessage("Ixian dock placed. Its automatic chest setup needs clear space behind and to the right.");
                return;
            }
        }
        var left = (org.bukkit.block.data.type.Chest) Material.CHEST.createBlockData();
        left.setFacing(FACINGS[facing]);
        left.setType(org.bukkit.block.data.type.Chest.Type.LEFT);
        var right = (org.bukkit.block.data.type.Chest) left.clone();
        right.setType(org.bukkit.block.data.type.Chest.Type.RIGHT);
        var input = (org.bukkit.block.data.type.Chest) Material.TRAPPED_CHEST.createBlockData();
        input.setFacing(FACINGS[facing]);
        output.setBlockData(left, false);
        secondHalf.setBlockData(right, false);
        seeds.setBlockData(input, false);
        player.sendMessage("Ixian chests placed. Right-click the dock with seeds to load and start it.");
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
            display.setViewRange(.6F);
        }));
    }

    private void removeDockFaces(Location location) {
        var display = dockFaces.remove(location);
        if (display != null) display.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDockBreak(BlockBreakEvent event) {
        removeDockFaces(event.getBlock().getLocation());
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
            event.setCancelled(true);
            if (!protection.allowed(player,at,MachineProtection.Edit.PLACE)) return;
            if (player.isSneaking() || old==null || !old.dock().equals(at.getLocation())) {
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
                removeTurtle(location);
                player.sendMessage("Ixian dock paused.");
            }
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

    private void loadHeldSeeds(Player player, Barrel dock, ItemStack stack) {
        int facing = dock.getPersistentDataContainer().getOrDefault(FACING, PersistentDataType.INTEGER, 0);
        Block input = dock.getBlock().getRelative(RIGHT[facing]);
        if (!protection.allowed(player, input, MachineProtection.Edit.PLACE) || journal.protects(input.getLocation())
            || input.getType() != Material.TRAPPED_CHEST || !(input.getState() instanceof Chest chest)
            || chest.getInventory().getSize() != 27) return;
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
            if (dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) enqueue(dock.getLocation());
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
        return (CROPS.containsKey(stack.getType()) || REGROWING.containsKey(stack.getType()))
            && (!stack.hasItemMeta() || stack.getItemMeta().getPersistentDataContainer().getKeys().stream()
                .noneMatch(key -> key.getNamespace().equals("executableitems") || key.getKey().equals("regional_food")));
    }

    private static String selection(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return null;
        if (ordinary(stack)) return stack.getType().name();
        if (stack.getType()!=Material.WHEAT_SEEDS || !stack.hasItemMeta()) return null;
        var metadata=stack.getItemMeta().getPersistentDataContainer();
        String id=metadata.get(REGIONAL_FOOD,PersistentDataType.STRING);
        if (id==null || !id.equals(metadata.get(EI_ID,PersistentDataType.STRING))
            || metadata.has(new NamespacedKey("dunerealms","preview_only"))) return null;
        return switch (id) {
            case "lettuce_seeds", "cabbage_seeds", "tomato_seeds", "witloof_seeds", "brussels_sprouts_seeds",
                 "white_grapes_seeds", "red_grapes_seeds" -> id;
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
                || !dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) {
                cursors.remove(key);
                removeTurtle(key);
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
        if (player==null) {
            removeTurtle(key);
            return;
        }
        String selection = tags.get(CROP,PersistentDataType.STRING);
        if (selection==null) return;
        var crop = CROPS.values().stream().filter(c -> c.seed().name().equals(selection))
            .findFirst().orElse(null);
        var regrowing = REGROWING.values().stream().filter(c -> c.seed().name().equals(selection))
            .findFirst().orElse(null);
        int facing = tags.getOrDefault(FACING,PersistentDataType.INTEGER,0);
        Block front = dock.getBlock();
        Block output = front.getRelative(FACINGS[facing].getOppositeFace());
        Block input = front.getRelative(RIGHT[facing]);
        if (!MachineProtection.loaded(output) || !MachineProtection.loaded(input)
            || output.getType()!=Material.CHEST || input.getType()!=Material.TRAPPED_CHEST
            || !(output.getState() instanceof Chest chest) || !(input.getState() instanceof Chest seeds)
            || !(chest.getInventory() instanceof DoubleChestInventory contents)
            || seeds.getInventory().getSize()!=27 || !allowedStorage(player,contents,seeds)) return;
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
        int columns=bounds==null?320:bounds.columns();
        cursor=Math.floorMod(cursor,columns);
        for (int scanned=0; scanned<COLUMNS_PER_STEP; scanned++) {
            int current=cursor;
            int forward = cursor/10 + 1;
            int lateral = cursor%10 - 4;
            Block target = bounds==null?front.getRelative(FACINGS[facing],forward).getRelative(RIGHT[facing],lateral)
                : front.getWorld().getBlockAt(bounds.xAt(cursor),front.getY(),bounds.zAt(cursor));
            cursor = (cursor+1)%columns;
            cursors.put(key,cursor);
            if (!MachineProtection.loaded(target)) continue;
            if (regrowing!=null) {
                if (target.getType()!=regrowing.plant() || regionalCrop(target)!=null) continue;
                Block produce = regrowingTarget(target);
                if (produce==null || !protection.allowed(player,produce,MachineProtection.Edit.BREAK)
                    || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
                // Bamboo can block the turtle's straight-line path through a dense stand.
                if (target.getType()==Material.BAMBOO) {
                    removeTurtle(key);
                } else if (!approach(key,target,current,FACINGS[facing])) return;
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
            if (target.getRelative(BlockFace.DOWN).getType()!=Material.FARMLAND
                || !protection.allowed(player,target,MachineProtection.Edit.BREAK)
                || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
            if (crop==null) {
                if (!selection.equals(regionalCrop(target)+"_seeds")) continue;
                if (verticalCrop(target)
                    && !protection.allowed(player,target.getRelative(BlockFace.UP),MachineProtection.Edit.BREAK)) continue;
                var drops=regionalHarvest(target,seed,false);
                if (drops==null || drops.isEmpty()) continue;
                if (!approach(key,target,current,FACINGS[facing])) return;
                harvestAttempted=true;
                storeHarvest(dock,target,drops,drops.getFirst().getType(),
                    contents,seeds,seedSlot,seed,true,null,null,()->regionalHarvest(target,seed,true)!=null,journal);
                return;
            } else if (target.getType()==crop.plant() && regionalCrop(target)==null
                && target.getBlockData() instanceof Ageable age && age.getAge()==age.getMaximumAge()) {
                if (!approach(key,target,current,FACINGS[facing])) return;
                harvestAttempted=true;
                harvest(dock,target,age,crop,contents,seeds,seedSlot,seed,journal);
                return;
            }
        }
    }

    private boolean approach(Location home,Block target,int column,BlockFace facing) {
        var turtle=turtles.get(home);
        if (turtle==null || !turtle.valid()) {
            removeTurtle(home);
            Block exit = home.getBlock().getRelative(facing);
            if (!MachineProtection.loaded(exit) || exit.getType().isSolid()) return false;
            turtle=new IxianTurtle(exit.getLocation().add(.5,.8,.5));
            turtles.put(home,turtle);
        }
        return switch (turtle.approach(target.getLocation())) {
            case ARRIVED -> true;
            case MOVING -> {
                cursors.put(home,column);
                yield false;
            }
            case BLOCKED -> {
                removeTurtle(home);
                yield false;
            }
        };
    }

    private void removeTurtle(Location key) {
        var turtle=turtles.remove(key);
        if (turtle!=null) turtle.close();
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

    private boolean allowedStorage(Player player, DoubleChestInventory output, Chest input) {
        return output.getLeftSide().getHolder() instanceof Chest left && output.getRightSide().getHolder() instanceof Chest right
            && protection.allowed(player,left.getBlock(),MachineProtection.Edit.PLACE)
            && protection.allowed(player,right.getBlock(),MachineProtection.Edit.PLACE)
            && protection.allowed(player,input.getBlock(),MachineProtection.Edit.BREAK);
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
                                   DoubleChestInventory output, Chest seeds, int slot, ItemStack seed,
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

    private static boolean storeHarvest(Barrel dock,Block target,java.util.List<ItemStack> drops,Material produce,
        DoubleChestInventory output,Chest seeds,int slot,ItemStack seed,boolean useSeed,Block retainedPlant,
        Ageable afterPlant,java.util.function.BooleanSupplier replant,
        IxianFarmJournal journal) throws IOException,ReflectiveOperationException {
        int count = drops.stream().filter(drop -> drop.getType()==produce).mapToInt(ItemStack::getAmount).sum();
        if (count==0) return false;
        var tags = dock.getPersistentDataContainer();
        int previousFuel = tags.getOrDefault(FUEL,PersistentDataType.INTEGER,0);
        var fuel = Fuel.from(count,previousFuel);
        var beforeOutput = copyContents(output.getStorageContents());
        var trial = Bukkit.createInventory(null,54);
        trial.setStorageContents(copyContents(beforeOutput));
        var seedInventory = seeds.getBlockInventory();
        var beforeSeeds = copyContents(seedInventory.getStorageContents());
        var seedTrial = Bukkit.createInventory(null,27);
        seedTrial.setStorageContents(copyContents(beforeSeeds));
        if (useSeed) seedTrial.setItem(slot,seed.getAmount()==1?null:seed.asQuantity(seed.getAmount()-1));
        String cropSeed = selection(seed);
        int fuelLeft = fuel.burned();
        for (var drop : drops) {
            if (drop.getType()==produce) {
                int used = Math.min(fuelLeft,drop.getAmount());
                drop.setAmount(drop.getAmount()-used);
                fuelLeft -= used;
            }
            if (drop.getAmount()<=0) continue;
            ItemStack remainder = drop;
            if (drop.getType()!=produce && cropSeed.equals(selection(drop))) {
                remainder = seedTrial.addItem(drop).get(0);
            }
            if (remainder!=null && !trial.addItem(remainder).isEmpty()) return false;
        }
        var beforeCrop = target.getState();
        boolean vertical=useSeed && verticalCrop(target);
        var beforeUpper=vertical?target.getRelative(BlockFace.UP).getState():null;
        var beforePlant=retainedPlant==null?null:retainedPlant.getState();
        if(!(output.getLeftSide().getHolder() instanceof Chest left)
            || !(output.getRightSide().getHolder() instanceof Chest right)) return false;
        var afterSeeds=seedTrial.getStorageContents();
        var afterOutput=trial.getStorageContents();
        journal.begin(dock,target,seeds,left,right,afterSeeds,afterOutput,fuel.remainder(),useSeed,retainedPlant,afterPlant);
        tags.set(FUEL,PersistentDataType.INTEGER,fuel.remainder());
        if (!dock.update(false,false)) return false;
        boolean committed=false;
        try {
            seedInventory.setStorageContents(afterSeeds);
            output.setStorageContents(afterOutput);
            committed=replant.getAsBoolean();
        } finally {
            if (!committed) {
                beforeCrop.update(true,false);
                if (beforeUpper!=null) beforeUpper.update(true,false);
                if (beforePlant!=null) beforePlant.update(true,false);
                seedInventory.setStorageContents(beforeSeeds);
                output.setStorageContents(beforeOutput);
                if (dock.getBlock().getState() instanceof Barrel binding) {
                    binding.getPersistentDataContainer().set(FUEL,PersistentDataType.INTEGER,previousFuel);
                    binding.update(false,false);
                }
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
    public void protectedClick(InventoryClickEvent event){if(protectedInventory(event.getView().getTopInventory()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void protectedDrag(InventoryDragEvent event){if(protectedInventory(event.getView().getTopInventory()))event.setCancelled(true);}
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
        HandlerList.unregisterAll(this);
        if(enabled) Bukkit.removeRecipe(DOCK);
        landmarkTools.close();
        dockFaces.values().forEach(ItemDisplay::remove);
        dockFaces.clear();
        turtles.values().forEach(IxianTurtle::close);
        turtles.clear();
        cursors.clear();
        queue.clear();
        landmarks.clear();
    }
}
