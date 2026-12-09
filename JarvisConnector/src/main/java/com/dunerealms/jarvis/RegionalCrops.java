package com.dunerealms.jarvis;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Sapling;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Regional crops as real plant blocks. Each crop is planted as its own vanilla plant (see CropCatalog.carrier) that the
 * resource pack can re-skin. Corrupted wheat uses the native wheat appearance and growth on Giedi Prime.
 * Which regional crop stands at a position is a record in the chunk's persistent data (the block alone cannot say).
 * Players harvest regional crops by breaking the plant.
 */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "custom_crop_";
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Map<String, Set<String>> WORLDS = Map.of(
        "tomato", Set.of("caladan","kaitain"),
        "lettuce", Set.of("caladan","kaitain","sigma_draconis_iv","giedi_prime"),
        "cabbage", Set.of("sigma_draconis_iv"),
        "white_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "red_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "witloof", Set.of("caladan"),
        "brussels_sprouts", Set.of("caladan","kaitain"), "corrupted_wheat", Set.of("giedi_prime"));
    static Set<String> origins(String id) { return WORLDS.getOrDefault(id, Set.of()); }
    private static final Map<String, Material> CARRIERS = Map.of(
        "tomato", Material.BEETROOT, "lettuce", Material.KELP, "cabbage", Material.DRIED_KELP,
        "white_grapes", Material.GLOW_BERRIES, "red_grapes", Material.SWEET_BERRIES,
        "witloof", Material.CARROT, "brussels_sprouts", Material.MELON_SLICE, "corrupted_wheat", Material.WHEAT);

    private final Plugin plugin;
    private final RegionalCooking cooking;
    private RaidWorldGuard guards;

    static void start(Plugin plugin, RegionalCooking cooking) {
        if (WORLDS.keySet().stream().allMatch(id -> cooking.product(id) != null && cooking.product(id + "_seeds") != null))
            active = new RegionalCrops(plugin, cooking);
    }

    private RegionalCrops(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (World world : Bukkit.getWorlds()) {
                if (!allowed("white_grapes", world)) continue;
                for (var chunk : world.getLoadedChunks()) refreshCrops(chunk);
            }
        });
    }

    /** Harvest for the Ixian farm harvester. {@code target} is the block the crop stands in (above its farmland). */
    static java.util.List<ItemStack> ixianHarvest(Plugin caller, Block target, ItemStack seed, boolean replant) {
        var module = active;
        if (module == null || module.plugin != caller || !Bukkit.isPrimaryThread() || !loaded(target)) return null;
        String id = module.recorded(target);
        if (id == null || !module.ripe(target)) return null;
        if (seed == null || !seed.hasItemMeta() || !(id + "_seeds").equals(seed.getItemMeta()
            .getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))) return null;
        if (!id.equals(crop(seed, target.getWorld())) || !farmableSoil(id, target.getRelative(BlockFace.DOWN))) return null;
        var result = module.drops(id, target);
        if (replant) {
            var base = root(target);
            clearPitcherUpper(base);
            module.age(base, 0);
        }
        return result;
    }

    private static boolean world(World world) {
        return world.getEnvironment() == World.Environment.NORMAL
            && WORLDS.values().stream().anyMatch(worlds -> worlds.contains(world.getName()));
    }

    private static boolean allowed(String id, World world) {
        return id != null && world.getEnvironment() == World.Environment.NORMAL
            && WORLDS.getOrDefault(id, Set.of()).contains(world.getName());
    }

    private static boolean loaded(Block at) {
        return at.getWorld().isChunkLoaded(at.getX() >> 4, at.getZ() >> 4);
    }

    private static boolean farmableSoil(String crop, Block soil) {
        return soil.getBlockData() instanceof Farmland farmland && ("corrupted_wheat".equals(crop) || farmland.getMoisture() > 0);
    }

    private static NamespacedKey key(Block at) {
        return new NamespacedKey("dunerealms", PREFIX + (at.getX() & 15) + "_" + at.getY() + "_" + (at.getZ() & 15));
    }

    // ---- which crop stands where ----

    /** The lower block of a crop: the upper half of a tall crop points at the block below it. */
    private static Block root(Block at) {
        return at.getType() == Material.PITCHER_CROP && at.getBlockData() instanceof Bisected half
            && half.getHalf() == Bisected.Half.TOP ? at.getRelative(BlockFace.DOWN) : at;
    }

    static boolean managedCrop(Block block) {
        return active != null && active.recorded(block) != null;
    }

    /** Regional crop id recorded for this block, or null if it is not (or no longer) one of ours. */
    private String recorded(Block at) {
        if (!loaded(at)) return null;
        var base = root(at);
        String value = base.getChunk().getPersistentDataContainer().get(key(base), PersistentDataType.STRING);
        if (value == null || value.indexOf('|') >= 0 || !CropCatalog.known(value)) return null;
        boolean currentCarrier = CropCatalog.carrier(value) == base.getType();
        boolean previousWhiteVine = "white_grapes".equals(value) && base.getType() == Material.SWEET_BERRY_BUSH;
        return currentCarrier || previousWhiteVine ? value : null;
    }

    /** Growth value of a plant block: its age, or the stage of a sapling. */
    private static int growth(BlockData data) {
        return data instanceof Ageable crop ? crop.getAge() : data instanceof Sapling sapling ? sapling.getStage() : 0;
    }

    private static void grow(BlockData data, int value) {
        int clamped = Math.max(0, Math.min(CropCatalog.ripeAge(data.getMaterial()), value));
        if (data instanceof Ageable crop) crop.setAge(clamped);
        else if (data instanceof Sapling sapling) sapling.setStage(clamped);
    }

    private boolean ripe(Block at) {
        var data = root(at).getBlockData();
        return growth(data) >= CropCatalog.ripeAge(data.getMaterial());
    }

    private BlockData age(Block at, int age) {
        var base = root(at);
        var data = base.getBlockData();
        grow(data, age);
        base.setBlockData(data, false);
        return data;
    }

    private void forget(Block at, boolean clear) {
        var base = root(at);
        base.getChunk().getPersistentDataContainer().remove(key(base));
        if (!clear) return;
        clearPitcherUpper(base);
        base.setType(Material.AIR, false);
    }

    private ArrayList<ItemStack> drops(String id, Block base) {
        var items = new ArrayList<ItemStack>();
        String world = base.getWorld().getName();
        items.add(cooking.item(id, world).asQuantity(ripe(base) ? 3 : 1));
        items.add(cooking.item(id + "_seeds", world).asQuantity(2));
        return items;
    }

    private static String crop(ItemStack item, World world) {
        if (item==null || item.isEmpty() || !item.hasItemMeta()) return null;
        var data=item.getItemMeta().getPersistentDataContainer();
        if (data.has(PREVIEW)) return null;
        String identity=data.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
        if(identity==null||!identity.equals(data.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING))) return null;
        boolean seed=identity.endsWith("_seeds");
        String id=seed?identity.substring(0,identity.length()-6):identity;
        String origin=data.get(ItemOrigin.WORLD,PersistentDataType.STRING);
        return allowed(id,world) && (seed?Material.WHEAT_SEEDS:CARRIERS.get(id))==item.getType()
            && WORLDS.get(id).contains(origin==null?"":origin)?id:null;
    }


    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void loot(LootGenerateEvent event) {
        if(event.isPlugin()||!(event.getInventoryHolder() instanceof Chest chest)||!chest.isPlaced()) return;
        var key=event.getLootTable().getKey();
        if(!Set.of("minecraft","dunerealms").contains(key.getNamespace())||!key.getKey().startsWith("chests/")) return;
        var world=chest.getWorld();
        if(!world(world)) return;
        var options=WORLDS.keySet().stream().filter(id->allowed(id,world)).sorted().toList();
        if(options.isEmpty()) return;
        var roll=new java.util.Random(chest.getSeed()^world.getSeed()^(31L*chest.getX()+chest.getY())*31L^chest.getZ());
        if(roll.nextInt(3)==0){
            String seed=options.get(roll.nextInt(options.size()))+"_seeds";
            event.getLoot().add(cooking.item(seed,world.getName()).asQuantity(1+roll.nextInt(3)));
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void forage(BlockDropItemEvent event) {
        World world=event.getBlock().getWorld();
        if (!world(world) || !Set.of(Material.SHORT_GRASS,Material.TALL_GRASS).contains(event.getBlockState().getType())
            || ThreadLocalRandom.current().nextInt(8)!=0) return;
        var choices=WORLDS.keySet().stream().filter(id->allowed(id,world)).sorted().toList();
        boolean ordos=world.getName().equals("sigma_draconis_iv");
        if (choices.isEmpty()) return;
        for (Item drop : event.getItems()) if (drop.getItemStack().getType()==Material.WHEAT_SEEDS) {
            var random=ThreadLocalRandom.current();
            if (ordos && random.nextBoolean()) {
                drop.setItemStack(new ItemStack(random.nextBoolean() ? Material.POTATO : Material.SWEET_BERRIES));
            }
            else drop.setItemStack(cooking.item(choices.get(random.nextInt(choices.size()))+"_seeds",world.getName()).asOne());
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preventProducePlacement(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        if (!item.hasItemMeta()) return;
        var tags = item.getItemMeta().getPersistentDataContainer();
        String id = tags.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING);
        if (id == null || item.getType() != CARRIERS.get(id)) return;
        String regional = tags.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
        if (regional == null || regional.equals(id)) event.setCancelled(true);
    }

    private static String seedIdentity(ItemStack item) {
        if (item == null || item.getType() != Material.WHEAT_SEEDS || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        if (data.has(PREVIEW)) return null;
        String engine = data.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING);
        if (engine == null || !engine.endsWith("_seeds")) return null;
        String id = engine.substring(0, engine.length() - 6);
        if (!WORLDS.containsKey(id)) return null;
        String regional = data.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
        return regional == null || regional.equals(engine) ? id : null;
    }

    private static boolean validSeed(ItemStack item, String id, World world) {
        if (!id.equals(seedIdentity(item)) || !allowed(id, world)) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        String origin = data.get(ItemOrigin.WORLD, PersistentDataType.STRING);
        return origin == null ? !data.has(RegionalFoodItem.FOOD_ID) : WORLDS.get(id).contains(origin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void plant(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null) return;
        var soil = event.getClickedBlock();
        var seed = event.getItem();
        String id = seedIdentity(seed);
        if (soil == null || id == null || soil.getType() != Material.FARMLAND || event.getBlockFace() != BlockFace.UP
            || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        event.setUseItemInHand(Event.Result.DENY);
        var player = event.getPlayer();
        if (!validSeed(seed, id, soil.getWorld()) ||
            player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        var at = soil.getRelative(BlockFace.UP);
        if (!at.getType().isAir()) return;

        var before = at.getState();
        var data = plantData(id);
        var tags = at.getChunk().getPersistentDataContainer();
        var key = key(at);
        String previous = tags.get(key, PersistentDataType.STRING);
        at.setBlockData(data, false);
        tags.set(key, PersistentDataType.STRING, id);
        var place = new BlockPlaceEvent(at, before, soil, seed.clone(), player, true, event.getHand());
        boolean planted = false;
        try {
            Bukkit.getPluginManager().callEvent(place);
            var held = player.getInventory().getItem(event.getHand());
            if (place.isCancelled() || !place.canBuild() || !validSeed(held, id, at.getWorld())
                || !at.getBlockData().equals(data) || soil.getType() != Material.FARMLAND) return;
            if (player.getGameMode() == GameMode.SURVIVAL)
                player.getInventory().setItem(event.getHand(), held.subtract(1));
            planted = true;
        } finally {
            if (!planted) {
                if (at.getBlockData().equals(data)) before.update(true, false);
                if (previous == null) tags.remove(key);
                else tags.set(key, PersistentDataType.STRING, previous);
            }
        }
        player.swingHand(event.getHand());
        at.getWorld().playSound(at.getLocation(), "item.crop.plant", SoundCategory.BLOCKS, 1, 1);
    }

    private static BlockData plantData(String id) {
        BlockData data = CropCatalog.carrier(id).createBlockData();
        if (data instanceof org.bukkit.block.data.type.MangrovePropagule propagule) {
            propagule.setHanging(true);
            propagule.setStage("white_grapes".equals(id) ? 1 : 0);
        }
        return data;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void maintainFarmlandSupport(BlockPhysicsEvent event) {
        Block at = event.getBlock();
        Block base = root(at);
        String id = recorded(base);
        if (id == null || base.getRelative(BlockFace.DOWN).getType() != Material.FARMLAND) return;
        switch (base.getType()) {
            case MANGROVE_PROPAGULE, ACACIA_SAPLING, SWEET_BERRY_BUSH -> event.setCancelled(true);
            default -> { }
        }
    }

    // ---- breaking: the recorded crop drops its own seeds or produce, never the vanilla carrier's items ----

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void broken(BlockBreakEvent event) {
        var base = root(event.getBlock());
        String id = recorded(base);
        if (id == null) return;
        if (!event.getBlock().equals(base) && !mayBreakBase(event.getPlayer(), base)) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        boolean survival = event.getPlayer().getGameMode() == GameMode.SURVIVAL;
        var items = drops(id, base);
        clearOtherHalf(event.getBlock(), base);
        forget(base, false);
        if (survival) for (var item : items) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void destroyed(BlockDestroyEvent event) {
        var base = root(event.getBlock());
        String id = recorded(base);
        if (id == null) return;
        event.setWillDrop(false);
        var items = drops(id, base);
        clearOtherHalf(event.getBlock(), base);
        forget(base, false);
        for (var item : items) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(EntityExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(BlockExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

    // ---- only native stems can reach the age at which Minecraft makes fruit ----

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void fruit(BlockGrowEvent event) {
        var state = event.getNewState();
        if (state.getType() == Material.TORCHFLOWER && recorded(event.getBlock()) != null) {
            event.setCancelled(true); // a grown torchflower crop would turn into the flower
            return;
        }
        Material carrier = state.getType();
        if ((carrier == Material.PUMPKIN_STEM || carrier == Material.MELON_STEM)
            && recorded(event.getBlock()) != null && state.getBlockData() instanceof Ageable stem
            && stem.getAge() > CropCatalog.ripeAge(carrier)) {
            grow(stem, stem.getAge());
            state.setBlockData(stem);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void fertilizeStem(BlockFertilizeEvent event) {
        Block source = event.getBlock();
        if (!loaded(source)) return;
        String id = source.getChunk().getPersistentDataContainer().get(key(source), PersistentDataType.STRING);
        Material carrier = CropCatalog.carrier(id == null ? "" : id);
        if (carrier != Material.PUMPKIN_STEM && carrier != Material.MELON_STEM) return;
        Material attached = carrier == Material.PUMPKIN_STEM ? Material.ATTACHED_PUMPKIN_STEM : Material.ATTACHED_MELON_STEM;
        if (source.getType() != carrier && source.getType() != attached) return;
        Material fruit = carrier == Material.PUMPKIN_STEM ? Material.PUMPKIN : Material.MELON;
        event.getBlocks().removeIf(state -> state.getType() == fruit);
        for (var state : event.getBlocks()) {
            if (!state.getBlock().equals(source)) continue;
            var stem = (Ageable) carrier.createBlockData();
            grow(stem, state.getBlockData() instanceof Ageable grown ? grown.getAge() : CropCatalog.ripeAge(carrier));
            state.setBlockData(stem);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void notATree(StructureGrowEvent event) {
        if (recorded(event.getLocation().getBlock()) != null) event.setCancelled(true); // saplings and propagules must not become trees
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void thorns(EntityDamageByBlockEvent event) {
        var source = event.getDamager();
        if (event.getCause() == EntityDamageEvent.DamageCause.CONTACT && source != null && recorded(source) != null)
            event.setCancelled(true);
    }

    private boolean mayBreakBase(org.bukkit.entity.Player player, Block base) {
        if (guards == null) {
            try {
                guards = new RaidWorldGuard();
            } catch (ReflectiveOperationException | IllegalStateException unavailable) {
                return false;
            }
        }
        return guards.harvest(player, base);
    }

    private static void clearPitcherUpper(Block base) {
        Block top = base.getRelative(BlockFace.UP);
        if (top.getType() == Material.PITCHER_CROP && top.getBlockData() instanceof Bisected half
            && half.getHalf() == Bisected.Half.TOP)
            top.setType(Material.AIR, false);
    }

    private static void clearOtherHalf(Block hit, Block base) {
        if (!hit.equals(base)) base.setType(Material.AIR, false);
        else clearPitcherUpper(base);
    }

    private void extendWhiteVine(Block base) {
        if (!"white_grapes".equals(recorded(base)) || base.getType() != Material.MANGROVE_PROPAGULE
            || growth(base.getBlockData()) < 2) return;
        var top = base.getRelative(BlockFace.UP);
        if (!top.getType().isAir()) return;
        var data = Material.PITCHER_CROP.createBlockData();
        ((Bisected) data).setHalf(Bisected.Half.TOP);
        ((Ageable) data).setAge(CropCatalog.maxAge(Material.PITCHER_CROP));
        // The pack already renders pitcher uppers as empty. This upper gives the visible vine a block to target.
        top.setBlockData(data, false);
    }

    private void refreshCrops(org.bukkit.Chunk chunk) {
        var tags = chunk.getPersistentDataContainer();
        for (NamespacedKey key : tags.getKeys()) {
            if (!key.getNamespace().equals("dunerealms") || !key.getKey().startsWith(PREFIX)) continue;
            String id = tags.get(key, PersistentDataType.STRING);
            if (!"white_grapes".equals(id) && !"tomato".equals(id) && !"brussels_sprouts".equals(id)) continue;
            String[] position = key.getKey().substring(PREFIX.length()).split("_");
            if (position.length != 3) continue;
            try {
                var block = chunk.getBlock(Integer.parseInt(position[0]), Integer.parseInt(position[1]), Integer.parseInt(position[2]));
                if ("white_grapes".equals(id)) extendWhiteVine(block);
                else if (block.getType() == CropCatalog.carrier(id) && growth(block.getBlockData()) > CropCatalog.ripeAge(block.getType()))
                    age(block, CropCatalog.ripeAge(block.getType()));
            } catch (IllegalArgumentException ignored) {
                // Older or malformed records have no position in this chunk.
            }
        }
    }

    @EventHandler
    public void loadCrops(ChunkLoadEvent event) {
        if (!allowed("white_grapes", event.getWorld())) return;
        var chunk = event.getChunk();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (chunk.isLoaded()) refreshCrops(chunk);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extendGrowingWhiteVine(BlockGrowEvent event) {
        refreshGrowingVine(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extendFertilizedWhiteVine(BlockFertilizeEvent event) {
        refreshGrowingVine(event.getBlock());
    }

    private void refreshGrowingVine(Block base) {
        if (base.getType() != Material.MANGROVE_PROPAGULE || !"white_grapes".equals(recorded(base))) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (loaded(base)) extendWhiteVine(base);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void suppressBerryPicking(PlayerInteractEvent event) {
        var bush = event.getClickedBlock();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && bush != null
            && bush.getType() == Material.SWEET_BERRY_BUSH && "white_grapes".equals(recorded(bush))
            && (event.getItem() == null || event.getItem().getType() != Material.BONE_MEAL))
            event.setUseInteractedBlock(Event.Result.DENY);
    }
}
