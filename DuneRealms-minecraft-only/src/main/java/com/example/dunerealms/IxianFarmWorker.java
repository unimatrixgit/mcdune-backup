package com.example.dunerealms;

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
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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
    private static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "ixian_farm_owner");
    private static final NamespacedKey FACING = new NamespacedKey("dunerealms", "ixian_farm_facing");
    private static final NamespacedKey CROP = new NamespacedKey("dunerealms", "ixian_farm_crop");
    private static final NamespacedKey FUEL = new NamespacedKey("dunerealms", "ixian_farm_fuel_remainder");
    private static final NamespacedKey RUNNING = new NamespacedKey("dunerealms", "ixian_farm_running");
    private static final NamespacedKey REGIONAL_FOOD = new NamespacedKey("dunerealms","regional_food");
    private static final NamespacedKey EI_ID = new NamespacedKey("executableitems","ei-id");
    private static final Map<DuneCore,IxianFarmWorker> ACTIVE = new HashMap<>();
    private static final BlockFace[] FACINGS = {BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST};
    private static final BlockFace[] RIGHT = {BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH};
    private static final int COLUMNS_PER_STEP = 12;

    record Fuel(int burned, int remainder) {
        static Fuel from(int harvest, int remainder) {
            long total = (long)harvest * 15 + remainder;
            return new Fuel((int)(total / 100), (int)(total % 100));
        }
    }

    private record Crop(Material plant, Material seed, Material produce) {}
    private static final Map<Material,Crop> CROPS = Map.of(
        Material.WHEAT_SEEDS, new Crop(Material.WHEAT, Material.WHEAT_SEEDS, Material.WHEAT),
        Material.CARROT, new Crop(Material.CARROTS, Material.CARROT, Material.CARROT),
        Material.POTATO, new Crop(Material.POTATOES, Material.POTATO, Material.POTATO),
        Material.BEETROOT_SEEDS, new Crop(Material.BEETROOTS, Material.BEETROOT_SEEDS, Material.BEETROOT));

    private final MachineProtection protection;
    private final BukkitTask ticker;
    private final Map<Location,Integer> cursors = new HashMap<>();
    private final ArrayDeque<Location> queue = new ArrayDeque<>();

    static void start(DuneCore core) {
        if (!core.getConfig().getBoolean("ixian-farm.enabled", false)) return;
        try {
            ACTIVE.put(core, new IxianFarmWorker(core));
        } catch (ReflectiveOperationException | IllegalStateException failure) {
            core.getLogger().warning("Ixian farm docks unavailable: " + failure.getMessage());
        }
    }

    static void stop(DuneCore core) {
        var worker = ACTIVE.remove(core);
        if (worker != null) worker.close();
    }

    private IxianFarmWorker(DuneCore core) throws ReflectiveOperationException {
        protection = new MachineProtection();
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(net.kyori.adventure.text.Component.text("Ixian Farm Harvester Dock"));
            meta.lore(java.util.List.of(net.kyori.adventure.text.Component.text("Converts 15% of each harvest"),
                net.kyori.adventure.text.Component.text("into biofuel for the turtle.")));
            meta.getPersistentDataContainer().set(DOCK, PersistentDataType.BYTE, (byte)1);
        });
        var recipe = new ShapedRecipe(DOCK, item).shape("CHC", "IBI", "CSC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('H', Material.IRON_HOE);
        recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('B', Material.BARREL);
        recipe.setIngredient('S', Material.COMPARATOR);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Farm dock recipe already registered");
        Bukkit.getPluginManager().registerEvents(this, core);
        for (World world : Bukkit.getWorlds()) if (fieldWorld(world))
            for (var chunk : world.getLoadedChunks()) restore(chunk);
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 20L, 10L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        var player = event.getPlayer();
        if (!event.canBuild() || player.getGameMode()!=GameMode.SURVIVAL
            || !(event.getBlockPlaced().getState() instanceof Barrel dock) || !fieldWorld(dock.getWorld())
            || !item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().has(DOCK,PersistentDataType.BYTE)) return;
        var tags = dock.getPersistentDataContainer();
        tags.set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
        tags.set(FACING, PersistentDataType.INTEGER, Math.floorMod(Math.round(player.getLocation().getYaw()/90F),4));
        dock.update(false, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void configure(PlayerInteractEvent event) {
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
        enqueue(dock.getLocation());
        player.sendMessage("Ixian dock active. Place a double chest behind it and a trapped seed chest to its right.");
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (fieldWorld(event.getWorld())) restore(event.getChunk());
    }

    private void restore(org.bukkit.Chunk chunk) {
        for (var state : chunk.getTileEntities())
            if (state instanceof Barrel dock && dock.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING)
                && dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) enqueue(dock.getLocation());
    }

    private void enqueue(Location key) {
        if (cursors.putIfAbsent(key,0)==null) queue.addLast(key);
    }

    private static boolean ordinary(ItemStack stack) {
        return CROPS.containsKey(stack.getType())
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
            case "lettuce_seeds","cabbage_seeds","tomato_seeds","white_grapes_seeds","red_grapes_seeds" -> id;
            default -> null;
        };
    }

    private void tick() {
        for (int i=0, size=Math.min(queue.size(),4); i<size; i++) {
            var key = queue.removeFirst();
            if (!key.isChunkLoaded() || !(key.getBlock().getState() instanceof Barrel dock)
                || !dock.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING)
                || !dock.getPersistentDataContainer().has(RUNNING,PersistentDataType.BYTE)) {
                cursors.remove(key);
                continue;
            }
            scan(key,dock);
            queue.addLast(key);
        }
    }

    private void scan(Location key, Barrel dock) {
        var tags = dock.getPersistentDataContainer();
        var player = MachineProtection.owner(UUID.fromString(tags.get(OWNER,PersistentDataType.STRING)),dock.getWorld());
        if (player==null) return;
        String selection = tags.get(CROP,PersistentDataType.STRING);
        if (selection==null) return;
        var crop = CROPS.values().stream().filter(c -> c.seed().name().equals(selection))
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
        int seedSlot=0;
        while (seedSlot<stock.getSize() && !selection.equals(selection(stock.getItem(seedSlot)))) seedSlot++;
        if (seedSlot==stock.getSize()) return;
        var seed=stock.getItem(seedSlot);
        int cursor = cursors.get(key);
        for (int scanned=0; scanned<COLUMNS_PER_STEP; scanned++) {
            int forward = cursor/10 + 1;
            int lateral = cursor%10 - 4;
            cursor = (cursor+1)%320;
            cursors.put(key,cursor);
            Block target = front.getRelative(FACINGS[facing],forward).getRelative(RIGHT[facing],lateral);
            if (!MachineProtection.loaded(target) || target.getRelative(BlockFace.DOWN).getType()!=Material.FARMLAND
                || !protection.allowed(player,target,MachineProtection.Edit.BREAK)
                || !protection.allowed(player,target,MachineProtection.Edit.PLACE)) continue;
            if (crop==null) {
                if (!selection.equals(regionalCrop(target)+"_seeds")) continue;
                if (target.getType()==Material.SUGAR_CANE
                    && !protection.allowed(player,target.getRelative(BlockFace.UP),MachineProtection.Edit.BREAK)) continue;
                var produce=regionalHarvest(target,seed,false);
                if (produce!=null && storeHarvest(dock,target,java.util.List.of(produce),produce.getType(),
                    contents,seeds,seedSlot,seed,()->regionalHarvest(target,seed,true)!=null)) return;
            } else if (target.getType()==crop.plant() && regionalCrop(target)==null
                && target.getBlockData() instanceof Ageable age && age.getAge()==age.getMaximumAge()
                && harvest(dock,target,age,crop,contents,seeds,seedSlot,seed)) return;
        }
    }

    private static String regionalCrop(Block block) {
        return block.getChunk().getPersistentDataContainer().get(new NamespacedKey("dunerealms",
            "regional_crop_"+(block.getX()&15)+"_"+block.getY()+"_"+(block.getZ()&15)),PersistentDataType.STRING);
    }

    private static ItemStack regionalHarvest(Block target,ItemStack seed,boolean replant) {
        var jarvis=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis==null || !jarvis.isEnabled()) return null;
        try {
            return (ItemStack)jarvis.getClass().getMethod("ixianCropHarvest",Block.class,ItemStack.class,boolean.class)
                .invoke(jarvis,target,seed,replant);
        } catch (ReflectiveOperationException inconsistent) {
            return null;
        }
    }

    private boolean allowedStorage(Player player, DoubleChestInventory output, Chest input) {
        return output.getLeftSide().getHolder() instanceof Chest left && output.getRightSide().getHolder() instanceof Chest right
            && protection.allowed(player,left.getBlock(),MachineProtection.Edit.PLACE)
            && protection.allowed(player,right.getBlock(),MachineProtection.Edit.PLACE)
            && protection.allowed(player,input.getBlock(),MachineProtection.Edit.BREAK);
    }

    private static boolean harvest(Barrel dock, Block target, Ageable age, Crop crop,
                                   DoubleChestInventory output, Chest seeds, int slot, ItemStack seed) {
        var drops = target.getDrops(new ItemStack(Material.IRON_HOE)).stream().map(ItemStack::clone).toList();
        return storeHarvest(dock,target,drops,crop.produce(),output,seeds,slot,seed,()->{
            age.setAge(0);
            target.setBlockData(age,false);
            return true;
        });
    }

    private static boolean storeHarvest(Barrel dock,Block target,java.util.List<ItemStack> drops,Material produce,
        DoubleChestInventory output,Chest seeds,int slot,ItemStack seed,java.util.function.BooleanSupplier replant) {
        int count = drops.stream().filter(drop -> drop.getType()==produce).mapToInt(ItemStack::getAmount).sum();
        if (count==0) return false;
        var tags = dock.getPersistentDataContainer();
        var fuel = Fuel.from(count,tags.getOrDefault(FUEL,PersistentDataType.INTEGER,0));
        var trial = Bukkit.createInventory(null,54);
        trial.setStorageContents(java.util.Arrays.stream(output.getStorageContents())
            .map(stack -> stack==null?null:stack.clone()).toArray(ItemStack[]::new));
        int fuelLeft = fuel.burned();
        for (var drop : drops) {
            if (drop.getType()==produce) {
                int used = Math.min(fuelLeft,drop.getAmount());
                drop.setAmount(drop.getAmount()-used);
                fuelLeft -= used;
            }
            if (drop.getAmount()>0 && !trial.addItem(drop).isEmpty()) return false;
        }
        tags.set(FUEL,PersistentDataType.INTEGER,fuel.remainder());
        if (!dock.update(false,false)) return false;
        if (!replant.getAsBoolean()) {
            tags.set(FUEL,PersistentDataType.INTEGER,Math.floorMod(fuel.remainder()-count*15,100));
            dock.update(false,false);
            return false;
        }
        seeds.getInventory().setItem(slot,seed.getAmount()==1?null:seed.asQuantity(seed.getAmount()-1));
        output.setStorageContents(trial.getStorageContents());
        target.getWorld().playSound(target.getLocation(),"block.crop.break",0.7f,1f);
        target.getWorld().playSound(target.getLocation(),"item.crop.plant",0.7f,1f);
        return true;
    }

    private static boolean fieldWorld(World world) {
        return world.getEnvironment()==World.Environment.NORMAL && !world.getName().equals("lobby");
    }

    @Override public void close() {
        ticker.cancel();
        HandlerList.unregisterAll(this);
        Bukkit.removeRecipe(DOCK);
        cursors.clear();
        queue.clear();
    }
}
