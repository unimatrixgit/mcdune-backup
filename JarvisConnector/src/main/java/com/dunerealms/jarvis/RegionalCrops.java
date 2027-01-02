package com.dunerealms.jarvis;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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
import org.bukkit.block.data.type.Tripwire;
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
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Regional crops as real plant blocks. Each crop is one reserved tripwire state (see CropCatalog) that the resource pack
 * re-skins with the crop's growth model, so no vanilla plant is re-skinned and the stems, saplings, propagules and
 * berry bushes of the game stay vanilla. Which regional crop stands at a position, and its age, are records in the
 * chunk's persistent data; the block only shows them. Players harvest regional crops by breaking the plant.
 */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "custom_crop_";
    private static final String AGE_PREFIX = "crop_age_";
    private static final String OLD_AGE_PREFIX = "compact_crop_age_";
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Map<String, Set<String>> WORLDS = Map.ofEntries(
        Map.entry("tomato", Set.of("caladan","kaitain")),
        Map.entry("lettuce", Set.of("caladan","kaitain","sigma_draconis_iv","giedi_prime")),
        Map.entry("cabbage", Set.of("sigma_draconis_iv","arrakis")),
        Map.entry("white_grapes", Set.of("caladan","kaitain","sigma_draconis_iv")),
        Map.entry("red_grapes", Set.of("caladan","kaitain","sigma_draconis_iv")),
        Map.entry("witloof", Set.of("caladan")),
        Map.entry("brussels_sprouts", Set.of("caladan","kaitain")), Map.entry("corrupted_wheat", Set.of("giedi_prime")),
        Map.entry("scottish_turnip", Set.of("sigma_draconis_iv")),
        Map.entry("sootroot", Set.of("giedi_prime")),
        Map.entry("slag_pepper", Set.of("giedi_prime")),
        Map.entry("strawberries", Set.copyOf(RegionalFoodAcquisition.STRAWBERRY_WORLDS)),
        Map.entry("truffle", Set.of("giedi_prime")),
        Map.entry("ashcap_mushroom", Set.of("giedi_prime")));
    static Set<String> origins(String id) { return WORLDS.getOrDefault(id, Set.of()); }
    private static final Map<String, Material> CARRIERS = Map.ofEntries(
        Map.entry("tomato", Material.BEETROOT), Map.entry("lettuce", Material.KELP), Map.entry("cabbage", Material.DRIED_KELP),
        Map.entry("white_grapes", Material.GLOW_BERRIES), Map.entry("red_grapes", Material.SWEET_BERRIES),
        Map.entry("witloof", Material.CARROT), Map.entry("brussels_sprouts", Material.MELON_SLICE), Map.entry("corrupted_wheat", Material.WHEAT),
        Map.entry("scottish_turnip", Material.BEETROOT),
        Map.entry("sootroot", Material.BEETROOT),
        Map.entry("slag_pepper", Material.BEETROOT),
        Map.entry("strawberries", Material.SWEET_BERRIES),
        Map.entry("truffle", Material.BROWN_MUSHROOM),
        Map.entry("ashcap_mushroom", Material.BROWN_MUSHROOM));

    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Set<Block> tracked = new HashSet<>();
    private RaidWorldGuard guards;

    static void start(Plugin plugin, RegionalCooking cooking) {
        if (WORLDS.keySet().stream().allMatch(id -> cooking.product(id) != null && cooking.product(CropCatalog.plantingStock(id)) != null))
            active = new RegionalCrops(plugin, cooking);
    }

    private RegionalCrops(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        checkTripwireSetting(plugin);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (World world : Bukkit.getWorlds()) {
                if (!world(world)) continue;
                for (var chunk : world.getLoadedChunks()) refreshCrops(chunk);
            }
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::growCrops, 20L, 20L);
    }

    /** Crops are shown through reserved tripwire states, which vanilla rewrites on every neighbour update unless Paper is told not to. */
    static boolean disablesTripwireUpdates(java.io.Reader paperGlobal) {
        return org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(paperGlobal)
            .getBoolean("block-updates.disable-tripwire-updates", false);
    }

    private static void checkTripwireSetting(Plugin plugin) {
        var file = new java.io.File(Bukkit.getWorldContainer(), "config/paper-global.yml");
        boolean disabled = false;
        try (var reader = java.nio.file.Files.newBufferedReader(file.toPath())) {
            disabled = disablesTripwireUpdates(reader);
        } catch (java.io.IOException unreadable) {
            // Reported below like a missing setting.
        }
        if (!disabled) plugin.getLogger().warning("Regional crops need block-updates.disable-tripwire-updates: true in "
            + "config/paper-global.yml; without it crops flicker back to a plain tripwire for up to a second after a neighbouring change.");
    }

    /** Harvest for the Ixian farm harvester. {@code target} is the block the crop stands in (above its farmland). */
    static java.util.List<ItemStack> ixianHarvest(Plugin caller, Block target, ItemStack seed, boolean replant) {
        var module = active;
        if (module == null || module.plugin != caller || !Bukkit.isPrimaryThread() || !loaded(target)) return null;
        String id = module.recorded(target);
        if (id == null || !module.settle(root(target), id) || !module.ripe(target)) return null;
        if (seed == null || !seed.hasItemMeta() || !CropCatalog.plantingStock(id).equals(seed.getItemMeta()
            .getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))) return null;
        if (!id.equals(crop(seed, target.getWorld())) || !farmableSoil(id, target.getRelative(BlockFace.DOWN))) return null;
        var result = module.drops(id, target);
        // Reserve one of the three harvested truffles for the in-place replant, including during preview.
        if ("truffle".equals(id)) result.getFirst().setAmount(2);
        if (replant) {
            Block base = root(target);
            module.setAge(base, id, 0);
            base.getChunk().getPersistentDataContainer().remove(cropKey(base, "wheat_step_"));
        }
        return result;
    }

    /** What a regional crop shows right after an Ixian replant (age 0), or null when none stands at the block. */
    static BlockData replantState(Block target) {
        var module = active;
        if (module == null || !Bukkit.isPrimaryThread() || !loaded(target)) return null;
        String id = module.recorded(target);
        return id == null ? null : wire(id, 0);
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

    private static boolean plantableSoil(String crop, Material soil) {
        if ("ashcap_mushroom".equals(crop)) return ashcapSoil(soil);
        if ("strawberries".equals(crop)) return switch (soil) {
            case GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, ROOTED_DIRT, MYCELIUM, MOSS_BLOCK, FARMLAND -> true;
            default -> false;
        };
        return soil == Material.FARMLAND;
    }

    private static boolean farmableSoil(String crop, Block soil) {
        if ("truffle".equals(crop)) return soil.getType() == Material.FARMLAND
            || soil.getType() == Material.DIRT || soil.getType() == Material.COARSE_DIRT;
        if ("strawberries".equals(crop)) return plantableSoil(crop, soil.getType());
        if ("ashcap_mushroom".equals(crop)) return ashcapSoil(soil.getType());
        return soil.getBlockData() instanceof Farmland farmland
            && (("cabbage".equals(crop) && soil.getWorld().getName().equals("arrakis"))
                || "corrupted_wheat".equals(crop) || CropCatalog.giediCrop(crop) || farmland.getMoisture() > 0);
    }

    /** Whether a standing crop may keep its place: any soil it can be planted on or grow on. */
    private static boolean rooted(String crop, Block soil) {
        return plantableSoil(crop, soil.getType()) || farmableSoil(crop, soil) || "truffle".equals(crop) && soil.getType() == Material.FARMLAND;
    }

    private static boolean ashcapSoil(Material soil) {
        return soil == Material.MYCELIUM || soil == Material.COARSE_DIRT;
    }

    // ---- which crop stands where, and how old it is ----

    private static NamespacedKey key(Block at) { return cropKey(at, PREFIX); }

    private static NamespacedKey ageKey(Block at) { return cropKey(at, AGE_PREFIX); }

    private static NamespacedKey cropKey(Block at, String prefix) {
        return new NamespacedKey("dunerealms", prefix + (at.getX() & 15) + "_" + at.getY() + "_" + (at.getZ() & 15));
    }

    /** The lower block of a crop: only a legacy red-grape vine has an upper half pointing at the block below it. */
    private static Block root(Block at) {
        return at.getType() == Material.PITCHER_CROP && at.getBlockData() instanceof Bisected half
            && half.getHalf() == Bisected.Half.TOP ? at.getRelative(BlockFace.DOWN) : at;
    }

    static boolean strawberryBush(Block block) {
        return active != null && "strawberries".equals(active.recorded(block));
    }

    static boolean managedCrop(Block block) {
        return active != null && active.recorded(block) != null;
    }

    /** Regional crop id recorded for this block, or null if it is not (or no longer) one of ours. */
    private String recorded(Block at) {
        if (!loaded(at)) return null;
        var base = root(at);
        String value = base.getChunk().getPersistentDataContainer().get(key(base), PersistentDataType.STRING);
        if (value == null || !CropCatalog.known(value)) return null;
        return base.getType() == Material.TRIPWIRE || CropCatalog.legacyCarrier(value, base.getType()) ? value : null;
    }

    private static BlockData wire(String id, int age) {
        int code = CropCatalog.code(id, age);
        var wire = (Tripwire) Material.TRIPWIRE.createBlockData();
        wire.setAttached(false);
        wire.setFace(BlockFace.NORTH, CropCatalog.north(code));
        wire.setFace(BlockFace.EAST, CropCatalog.east(code));
        wire.setFace(BlockFace.SOUTH, CropCatalog.south(code));
        wire.setFace(BlockFace.WEST, CropCatalog.west(code));
        wire.setPowered(CropCatalog.powered(code));
        wire.setDisarmed(CropCatalog.disarmed(code));
        return wire;
    }

    /** The crop code a tripwire shows, or 0 for anything that is not an unattached wire. */
    private static int shownCode(BlockData data) {
        if (!(data instanceof Tripwire wire) || wire.isAttached()) return 0;
        return CropCatalog.code(wire.hasFace(BlockFace.NORTH), wire.hasFace(BlockFace.EAST), wire.hasFace(BlockFace.SOUTH),
            wire.hasFace(BlockFace.WEST), wire.isPowered(), wire.isDisarmed());
    }

    /** The age recorded for a crop; crops without a record are read from what they show (or from an older carrier). */
    private int age(Block base, String id) {
        var tags = base.getChunk().getPersistentDataContainer();
        Integer stored = tags.get(ageKey(base), PersistentDataType.INTEGER);
        if (stored != null) return CropCatalog.clamp(id, stored);
        Integer old = tags.get(cropKey(base, OLD_AGE_PREFIX), PersistentDataType.INTEGER);
        if (old != null) return CropCatalog.scaleAge(id, old, 4);
        var data = base.getBlockData();
        int code = shownCode(data);
        if (id.equals(CropCatalog.idOf(code))) return CropCatalog.ageOf(code);
        if (data instanceof Tripwire wire) { // an older reserved state: north, east and south bits count the stage
            int bits = (wire.hasFace(BlockFace.NORTH) ? 1 : 0) | (wire.hasFace(BlockFace.EAST) ? 2 : 0)
                | (wire.hasFace(BlockFace.SOUTH) ? 4 : 0);
            return CropCatalog.scaleAge(id, Math.min(bits, 4), 4);
        }
        Material type = base.getType();
        if (!CropCatalog.legacyCarrier(id, type) || type == Material.DEAD_BUSH) return CropCatalog.ripe(id);
        int ripe = CropCatalog.legacyRipe(type);
        if (data instanceof Ageable crop) return CropCatalog.scaleAge(id, crop.getAge(), ripe);
        if (data instanceof Sapling sapling) return CropCatalog.scaleAge(id, sapling.getStage(), ripe);
        return CropCatalog.ripe(id);
    }

    private boolean ripe(Block at) {
        var base = root(at);
        String id = recorded(base);
        return id != null && age(base, id) >= CropCatalog.ripe(id);
    }

    /** Record an age and show it. Nothing is written when the crop already shows it. */
    private void setAge(Block base, String id, int age) {
        int clamped = CropCatalog.clamp(id, age);
        var tags = base.getChunk().getPersistentDataContainer();
        Integer stored = tags.get(ageKey(base), PersistentDataType.INTEGER);
        if (stored == null || stored != clamped) tags.set(ageKey(base), PersistentDataType.INTEGER, clamped);
        tags.remove(cropKey(base, OLD_AGE_PREFIX));
        var shown = wire(id, clamped);
        if (!base.getBlockData().equals(shown)) {
            base.setBlockData(shown, false);
            queueRefresh(base);
            refreshAround(base);
        }
        tracked.add(base);
    }

    /**
     * Bring one recorded crop to its reserved tripwire state, replacing a plant an earlier version used as the carrier.
     * Returns false (and drops the stale record) when nothing of the crop is left standing.
     */
    private boolean settle(Block base, String id) {
        Material type = base.getType();
        if (type != Material.TRIPWIRE && !CropCatalog.legacyCarrier(id, type)) {
            forget(base);
            return false;
        }
        int age = age(base, id);
        if (type != Material.TRIPWIRE) clearPitcherUpper(base);
        setAge(base, id, age);
        return true;
    }

    private void forget(Block at) {
        var base = root(at);
        var tags = base.getChunk().getPersistentDataContainer();
        tags.remove(key(base));
        tags.remove(ageKey(base));
        tags.remove(cropKey(base, "wheat_step_"));
        tags.remove(cropKey(base, OLD_AGE_PREFIX));
        tracked.remove(base);
        refreshAround(base);
    }

    private ArrayList<ItemStack> drops(String id, Block base) {
        var items = new ArrayList<ItemStack>();
        String world = base.getWorld().getName();
        boolean mature = ripe(base);
        items.add(cooking.item(id, world).asQuantity(mature ? 3 : 1));
        int seeds = CropCatalog.seedCount(id, mature);
        if (seeds > 0) items.add(cooking.item(CropCatalog.plantingStock(id), world).asQuantity(seeds));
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
        var options=WORLDS.keySet().stream().filter(id->!"truffle".equals(id) && allowed(id,world)).sorted().toList();
        if(options.isEmpty()) return;
        var roll=new java.util.Random(chest.getSeed()^world.getSeed()^(31L*chest.getX()+chest.getY())*31L^chest.getZ());
        if ("arrakis".equals(world.getName()) && key.getKey().equals("chests/village/village_desert_house")) {
            event.getLoot().add(new ItemStack(Material.WHEAT_SEEDS, 3));
            event.getLoot().add(cooking.item("cabbage_seeds","arrakis").asQuantity(3));
            event.getLoot().add(cooking.item("dates","arrakis").asQuantity(4));
            return;
        }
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
        var choices=WORLDS.keySet().stream().filter(id->!"truffle".equals(id) && allowed(id,world)).sorted().toList();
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
        if (item.getType() == Material.WHEAT_SEEDS && event.getBlockPlaced().getType() == Material.WHEAT) {
            var model = item.getItemMeta().getItemModel();
            if (CropCatalog.regionalSeedMarker(id)
                || CropCatalog.regionalSeedMarker(tags.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))
                || (model != null && model.getNamespace().equals("dunerealms") && model.getKey().startsWith("cooking/")
                    && CropCatalog.regionalSeedMarker(model.getKey().substring("cooking/".length()))))
                event.setCancelled(true);
            return;
        }
        if (id == null || item.getType() != CARRIERS.get(id)) return;
        // The planting event has already recorded the tripwire crop, never a vanilla mushroom.
        if ("truffle".equals(id) && event.getBlockPlaced().getType() == Material.TRIPWIRE
            && id.equals(recorded(event.getBlockPlaced()))) return;
        String regional = tags.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
        if (regional == null || regional.equals(id)) event.setCancelled(true);
    }

    private static String seedIdentity(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        if (data.has(PREVIEW)) return null;
        String engine = data.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING);
        if ("truffle".equals(engine) && item.getType() == Material.BROWN_MUSHROOM
            && engine.equals(data.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))) return engine;
        if (item.getType() != Material.WHEAT_SEEDS || engine == null || !engine.endsWith("_seeds")) return null;
        String id = engine.substring(0, engine.length() - 6);
        if (!WORLDS.containsKey(id) || !engine.equals(CropCatalog.plantingStock(id))) return null;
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
        // A rejected Ashcap must never fall through to vanilla wheat placement.
        if ("ashcap_mushroom".equals(id) && soil != null && soil.getType() == Material.FARMLAND
            && event.getBlockFace() == BlockFace.UP) {
            if (event.useInteractedBlock() != Event.Result.DENY && event.useItemInHand() != Event.Result.DENY
                && validSeed(seed, id, soil.getWorld())) {
                event.getPlayer().sendMessage("Plant Ashcap on coarse dirt or mycelium. It grows at light level 8 or lower.");
            }
            event.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (soil == null || id == null || !plantableSoil(id, soil.getType()) || event.getBlockFace() != BlockFace.UP
            || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        event.setUseItemInHand(Event.Result.DENY);
        var player = event.getPlayer();
        if (!validSeed(seed, id, soil.getWorld())
            || player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        var at = soil.getRelative(BlockFace.UP);
        if (!at.getType().isAir() && !(at.isReplaceable() && !at.isLiquid())) return;

        var before = at.getState();
        var data = wire(id, 0);
        var tags = at.getChunk().getPersistentDataContainer();
        String previous = tags.get(key(at), PersistentDataType.STRING);
        Integer previousAge = tags.get(ageKey(at), PersistentDataType.INTEGER);
        at.setBlockData(data, false);
        tags.set(key(at), PersistentDataType.STRING, id);
        tags.set(ageKey(at), PersistentDataType.INTEGER, 0);
        var place = new BlockPlaceEvent(at, before, soil, seed.clone(), player, true, event.getHand());
        boolean planted = false;
        try {
            Bukkit.getPluginManager().callEvent(place);
            var held = player.getInventory().getItem(event.getHand());
            if (place.isCancelled() || !place.canBuild() || !validSeed(held, id, at.getWorld())
                || !at.getBlockData().equals(data) || !plantableSoil(id, soil.getType())) return;
            if (player.getGameMode() == GameMode.SURVIVAL)
                player.getInventory().setItem(event.getHand(), held.subtract(1));
            planted = true;
        } finally {
            if (!planted) {
                if (at.getBlockData().equals(data)) before.update(true, false);
                if (previous == null) tags.remove(key(at));
                else tags.set(key(at), PersistentDataType.STRING, previous);
                if (previousAge == null) tags.remove(ageKey(at));
                else tags.set(ageKey(at), PersistentDataType.INTEGER, previousAge);
            }
        }
        tags.remove(cropKey(at, "wheat_step_"));
        tracked.add(at);
        // Resolve local placement prediction before the interaction acknowledgement.
        player.sendBlockChange(at.getLocation(), data);
        queueRefresh(at);
        refreshAround(at);
        player.swingHand(event.getHand());
        at.getWorld().playSound(at.getLocation(), "item.crop.plant", SoundCategory.BLOCKS, 1, 1);
    }

    /** A real tripwire cannot stand beside a crop state, so string never places one; the crops own those states. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noLooseTripwire(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.TRIPWIRE || recorded(event.getBlockPlaced()) != null) return;
        event.setCancelled(true);
        event.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("Tripwires are disabled on this server."));
    }

    // Client-side wire connections can change even when Paper preserves the server block.
    // Send the authoritative age after the placement/break packet, including for mature crops.
    private final Set<Block> pendingRefresh = new HashSet<>();
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private void queueRefresh(Block base) {
        pendingRefresh.add(base);
    }

    private void refreshAround(Block changed) {
        if (tracked.isEmpty()) return;
        for (var side : SIDES) {
            Block near = changed.getRelative(side);
            if (tracked.contains(near)) queueRefresh(near);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void neighbourPlaced(BlockPlaceEvent event) {
        refreshAround(event.getBlockPlaced());
        if (event instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi)
            for (var state : multi.getReplacedBlockStates()) refreshAround(state.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void neighbourBroken(BlockBreakEvent event) {
        refreshAround(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void finishCropChanges(com.destroystokyo.paper.event.server.ServerTickEndEvent event) {
        if (pendingRefresh.isEmpty()) return;
        Map<org.bukkit.entity.Player, Map<io.papermc.paper.math.Position, BlockData>> updates = new java.util.HashMap<>();
        var batch = List.copyOf(pendingRefresh);
        pendingRefresh.clear();
        for (Block base : batch) {
            if (!tracked.contains(base) || !loaded(base) || base.getType() != Material.TRIPWIRE) continue;
            String id = recorded(base);
            if (id == null) continue;
            Integer saved = base.getChunk().getPersistentDataContainer().get(ageKey(base), PersistentDataType.INTEGER);
            if (saved == null) continue; // Leave unmigrated crops to settle().
            var expected = wire(id, saved);
            if (!expected.equals(base.getBlockData())) base.setBlockData(expected, false);
            var pos = io.papermc.paper.math.Position.block(base.getX(),base.getY(),base.getZ());
            for (var viewer : base.getChunk().getPlayersSeeingChunk())
                updates.computeIfAbsent(viewer, k -> new java.util.LinkedHashMap<>()).put(pos, expected);
        }
        updates.forEach((viewer,states) -> viewer.sendMultiBlockChange(states));
    }

    // ---- growth ----

    private void growCrops() {
        var speeds = new java.util.IdentityHashMap<World,Integer>();
        var random = ThreadLocalRandom.current();
        for (var base : List.copyOf(tracked)) {
            if (!loaded(base)) {
                tracked.remove(base);
                continue;
            }
            String id = recorded(base);
            if (id == null) {
                tracked.remove(base);
                continue;
            }
            if (!rooted(id, base.getRelative(BlockFace.DOWN))) {
                uproot(base, id);
                continue;
            }
            if (!settle(base, id) || age(base,id) >= CropCatalog.ripe(id)) continue;
            Integer speed = speeds.computeIfAbsent(base.getWorld(), w -> w.getGameRuleValue(org.bukkit.GameRule.RANDOM_TICK_SPEED));
            if (speed == null || speed <= 0) continue;
            long attempts = 20L * speed;
            long selected = WheatGrowth.skip(random.nextDouble());
            if (selected >= attempts) continue;
            boolean rightLight = "ashcap_mushroom".equals(id) ? base.getLightLevel() < 9 : base.getLightLevel() >= 9;
            if (!"truffle".equals(id) && !rightLight) continue;
            if (!farmableSoil(id, base.getRelative(BlockFace.DOWN))) continue;
            int divisor = wheatDivisor(base,id);
            for (; selected < attempts; selected += 1 + WheatGrowth.skip(random.nextDouble())) {
                if (random.nextInt(divisor) == 0 && !wheatStep(base,id)) break;
            }
        }
    }

    /** The ground under a crop is gone: it falls apart and drops what it holds, like any other plant. */
    private void uproot(Block base, String id) {
        var items = drops(id, base);
        forget(base);
        base.setType(Material.AIR, false);
        for (var item : items) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    private int wheatDivisor(Block base, String id) {
        int points = 4;
        boolean xRow = false, zRow = false, diagonal = false;
        for (int x=-1; x<=1; x++) for (int z=-1; z<=1; z++) {
            Block near = base.getRelative(x,0,z);
            if (!loaded(near)) continue;
            boolean center = x == 0 && z == 0;
            Block soil = near.getRelative(BlockFace.DOWN);
            if (soil.getBlockData() instanceof Farmland farmland) {
                points += (farmland.getMoisture()>0 ? 3 : 1) * (center ? 4 : 1);
            } else if (plantableSoil(id,soil.getType())) {
                // Native non-farmland substrates stand in for hydrated soil.
                points += center ? 12 : 3;
            }
            if (!center && tracked.contains(near) && id.equals(recorded(near))) {
                if (x==0) zRow=true;
                else if (z==0) xRow=true;
                else diagonal=true;
            }
        }
        return WheatGrowth.divisor(points, diagonal || (xRow && zRow));
    }

    private boolean wheatStep(Block base, String id) {
        int age = age(base,id), ripe = CropCatalog.ripe(id);
        if (age >= ripe) return false;
        var tags = base.getChunk().getPersistentDataContainer();
        var key = cropKey(base, "wheat_step_");
        int first = WheatGrowth.firstStep(age,ripe);
        int step = tags.getOrDefault(key,PersistentDataType.INTEGER,first);
        if (step < first || step > 6 || WheatGrowth.stage(step,ripe) != age) step = first;
        if (WheatGrowth.stage(step+1,ripe) > age) return advance(base,id,1) && age+1 < ripe;
        tags.set(key,PersistentDataType.INTEGER,step+1);
        return true;
    }

    private boolean advance(Block base, String id, int steps) {
        int age = age(base, id);
        if (age >= CropCatalog.ripe(id) || !farmableSoil(id, base.getRelative(BlockFace.DOWN))) return false;
        int next = Math.min(CropCatalog.ripe(id), age + steps);
        var old = base.getBlockData();
        var proposal = base.getState();
        var requested = wire(id, next);
        proposal.setBlockData(requested);
        var event = new BlockGrowEvent(base, proposal);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !proposal.getBlockData().equals(requested) || !base.getBlockData().equals(old)
            || !id.equals(recorded(base))) return false;
        setAge(base, id, next);
        base.getChunk().getPersistentDataContainer().remove(cropKey(base, "wheat_step_"));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void boneMealCompactCrop(PlayerInteractEvent event) {
        var base = event.getClickedBlock();
        var meal = event.getItem();
        if (base == null || meal == null || meal.getType() != Material.BONE_MEAL || event.getHand() == null
            || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.useItemInHand() == Event.Result.DENY) return;
        String id = recorded(base);
        if (id == null) return;
        event.setUseItemInHand(Event.Result.DENY);
        var player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        if (!mayBreakBase(player, base) || !settle(base, id) || !advance(base, id, ThreadLocalRandom.current().nextInt(1, 4))) return;
        var held = player.getInventory().getItem(event.getHand());
        if (player.getGameMode() == GameMode.SURVIVAL && held.getType() == Material.BONE_MEAL)
            player.getInventory().setItem(event.getHand(), held.subtract(1));
        player.swingHand(event.getHand());
    }

    // ---- nothing but the player harvests a crop: walking, water, pistons and drying leave it standing ----

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preventCompactCropTrigger(EntityInteractEvent event) {
        if (event.getBlock().getType() == Material.TRIPWIRE && recorded(event.getBlock()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preventCompactCropTrigger(PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        if (event.getAction() != Action.PHYSICAL || block == null) return;
        if (block.getType() == Material.TRIPWIRE && recorded(block) != null) event.setCancelled(true);
        else if (block.getType() == Material.FARMLAND && recorded(block.getRelative(BlockFace.UP)) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void keepTrampledSoil(EntityChangeBlockEvent event) {
        if (event.getBlock().getType() == Material.FARMLAND && event.getTo() == Material.DIRT
            && recorded(event.getBlock().getRelative(BlockFace.UP)) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void retainDryCropFarmland(BlockFadeEvent event) {
        Block soil = event.getBlock();
        if (soil.getType() == Material.FARMLAND && event.getNewState().getType() == Material.DIRT
            && (recorded(soil.getRelative(BlockFace.UP)) != null
                || ("arrakis".equals(soil.getWorld().getName()) && soil.getRelative(BlockFace.UP).getType()==Material.WHEAT))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void keepCropsDry(BlockFromToEvent event) {
        if (recorded(event.getToBlock()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pistonsLeaveCrops(BlockPistonExtendEvent event) {
        var direction = event.getDirection();
        Block next = event.getBlocks().isEmpty() ? event.getBlock().getRelative(direction)
            : event.getBlocks().getLast().getRelative(direction);
        if (recorded(next) != null || event.getBlocks().stream().anyMatch(block -> recorded(block) != null)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pistonsLeaveCrops(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> recorded(block) != null)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void soilBroken(BlockBreakEvent event) {
        var crop = event.getBlock().getRelative(BlockFace.UP);
        if (recorded(crop) == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            String id = loaded(crop) ? recorded(crop) : null;
            if (id != null && !rooted(id, crop.getRelative(BlockFace.DOWN))) uproot(crop, id);
        });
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
        forget(base);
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
        forget(base);
        for (var item : items) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(EntityExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(BlockExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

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

    // ---- loading: show every recorded crop, and carry over crops an earlier version planted as other plants ----

    private void refreshCrops(org.bukkit.Chunk chunk) {
        var tags = chunk.getPersistentDataContainer();
        for (NamespacedKey key : tags.getKeys()) {
            if (!key.getNamespace().equals("dunerealms") || !key.getKey().startsWith(PREFIX)) continue;
            String id = tags.get(key, PersistentDataType.STRING);
            if (!CropCatalog.known(id)) continue;
            String[] position = key.getKey().substring(PREFIX.length()).split("_");
            if (position.length != 3) continue;
            try {
                Block base=chunk.getBlock(Integer.parseInt(position[0]), Integer.parseInt(position[1]), Integer.parseInt(position[2]));
                if (settle(base,id)) queueRefresh(base);
            } catch (IllegalArgumentException ignored) {
                // Older or malformed records have no position in this chunk.
            }
        }
    }

    @EventHandler
    public void loadCrops(ChunkLoadEvent event) {
        refreshLater(event.getChunk());
    }

    /** Wild truffles are written by terrain generation after the chunk loaded. */
    @EventHandler
    public void populatedCrops(ChunkPopulateEvent event) {
        refreshLater(event.getChunk());
    }

    private void refreshLater(org.bukkit.Chunk chunk) {
        if (!world(chunk.getWorld())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (chunk.isLoaded()) refreshCrops(chunk);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloadCompactCrops(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        tracked.removeIf(base -> base.getWorld().equals(event.getWorld())
            && base.getX() >> 4 == chunk.getX() && base.getZ() >> 4 == chunk.getZ());
    }
}
