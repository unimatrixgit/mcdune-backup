package com.dunerealms.jarvis;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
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
import org.bukkit.block.data.Bisected;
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
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Regional crops as real crop blocks. Each crop is planted as a vanilla crop block (see CropCatalog.carrier) that the
 * resource pack re-skins, so growth speed, light and farmland rules, bone meal, sounds and breaking are all vanilla.
 * Which regional crop stands at a position is a record in the chunk's persistent data (the block alone cannot say).
 * Grapes and tomatoes are picked by hand like sweet berries and keep growing; the others are harvested by breaking them.
 */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "custom_crop_";
    private static final String LEGACY_PREFIX = "regional_crop_";
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Map<String, Set<String>> WORLDS = Map.of(
        "tomato", Set.of("caladan","kaitain"),
        "lettuce", Set.of("caladan","kaitain","sigma_draconis_iv","giedi_prime"),
        "cabbage", Set.of("sigma_draconis_iv"),
        "white_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "red_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "witloof", Set.of("caladan"),
        "brussels_sprouts", Set.of("caladan","kaitain"));
    static Set<String> origins(String id) { return WORLDS.getOrDefault(id, Set.of()); }
    private static final Map<String, Material> CARRIERS = Map.of(
        "tomato", Material.BEETROOT, "lettuce", Material.KELP, "cabbage", Material.DRIED_KELP,
        "white_grapes", Material.GLOW_BERRIES, "red_grapes", Material.SWEET_BERRIES,
        "witloof", Material.CARROT, "brussels_sprouts", Material.MELON_SLICE);

    private final Plugin plugin;
    private final RegionalCooking cooking;
    private RaidWorldGuard guards;
    private final ArrayDeque<Chunk> queued = new ArrayDeque<>();

    static void start(Plugin plugin, RegionalCooking cooking) {
        if (WORLDS.keySet().stream().allMatch(id -> cooking.product(id) != null && cooking.product(id + "_seeds") != null))
            active = new RegionalCrops(plugin, cooking);
    }

    private RegionalCrops(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (World world : Bukkit.getWorlds()) if (world(world)) queued.addAll(List.of(world.getLoadedChunks()));
        Bukkit.getScheduler().runTaskTimer(plugin, this::drainQueue, 1, 1);
    }

    /** Harvest for the Ixian farm harvester. {@code target} is the block the crop stands in (above its farmland). */
    static ItemStack ixianHarvest(Plugin caller, Block target, ItemStack seed, boolean replant) {
        var module = active;
        if (module == null || module.plugin != caller || !Bukkit.isPrimaryThread() || !loaded(target)) return null;
        String id = module.recorded(target);
        if (id == null || CropCatalog.grape(id) || !module.ripe(target)) return null;
        if (seed == null || !seed.hasItemMeta() || !(id + "_seeds").equals(seed.getItemMeta()
            .getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))) return null;
        if (!id.equals(crop(seed, target.getWorld())) || !hydrated(target.getRelative(BlockFace.DOWN))) return null;
        var result = module.cooking.item(id, target.getWorld().getName()).asQuantity(3);
        if (replant) module.age(target, 0);
        else module.forget(target, true);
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

    private static boolean hydrated(Block soil) {
        return soil.getBlockData() instanceof Farmland farmland && farmland.getMoisture() > 0;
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

    /** Regional crop id recorded for this block, or null if it is not (or no longer) one of ours. */
    private String recorded(Block at) {
        if (!loaded(at)) return null;
        var base = root(at);
        String value = base.getChunk().getPersistentDataContainer().get(key(base), PersistentDataType.STRING);
        if (value == null || value.indexOf('|') >= 0 || !CropCatalog.known(value)) return null;
        return CropCatalog.carrier(value) == base.getType() ? value : null;
    }

    private boolean ripe(Block at) {
        var base = root(at);
        return base.getBlockData() instanceof Ageable crop && crop.getAge() >= crop.getMaximumAge();
    }

    private org.bukkit.block.data.BlockData age(Block at, int age) {
        var base = root(at);
        var data = (Ageable) base.getBlockData();
        data.setAge(Math.max(0, Math.min(data.getMaximumAge(), age)));
        base.setBlockData(data, false);
        return data;
    }

    private void forget(Block at, boolean clear) {
        var base = root(at);
        base.getChunk().getPersistentDataContainer().remove(key(base));
        if (!clear) return;
        if (base.getBlockData() instanceof Bisected && base.getRelative(BlockFace.UP).getType() == Material.PITCHER_CROP)
            base.getRelative(BlockFace.UP).setType(Material.AIR, false);
        base.setType(Material.AIR, false);
    }

    private ItemStack drop(String id, Block base) {
        return ripe(base) ? cooking.item(id, base.getWorld().getName()).asQuantity(3)
            : cooking.item(id + "_seeds", base.getWorld().getName()).asOne();
    }

    // ---- identity of seeds and products (unchanged trust rules) ----

    // ---- identity of seeds and products (unchanged trust rules) ----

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

    // ---- planting: ordinary seed placement, then the placed seedling becomes this crop's own block ----

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void plant(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        if (item.getType() != Material.WHEAT_SEEDS || !item.hasItemMeta()) return;
        String identity = item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
        if (identity == null || !identity.endsWith("_seeds") || !WORLDS.containsKey(identity.substring(0, identity.length() - 6))) return;
        var placed = event.getBlockPlaced();
        String id = crop(item, placed.getWorld());
        if (id == null || placed.getType() != Material.WHEAT || event.getBlockAgainst().getType() != Material.FARMLAND
            || event.getBlockAgainst().getY() != placed.getY() - 1) {
            event.setCancelled(true);
            return;
        }
        placed.setBlockData(CropCatalog.carrier(id).createBlockData(), false);
        placed.getChunk().getPersistentDataContainer().set(key(placed), PersistentDataType.STRING, id);
    }

    // ---- breaking: the recorded crop drops its own seeds or produce, never the vanilla carrier's items ----

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void broken(BlockBreakEvent event) {
        var base = root(event.getBlock());
        String id = recorded(base);
        if (id == null) return;
        event.setDropItems(false);
        boolean survival = event.getPlayer().getGameMode() == GameMode.SURVIVAL;
        var item = drop(id, base);
        forget(base, false);
        if (survival) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void destroyed(BlockDestroyEvent event) {
        var base = root(event.getBlock());
        String id = recorded(base);
        if (id == null) return;
        event.setWillDrop(false);
        var item = drop(id, base);
        forget(base, false);
        base.getWorld().dropItemNaturally(base.getLocation().add(.5, .3, .5), item);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(EntityExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blast(BlockExplodeEvent event) { event.blockList().removeIf(block -> recorded(block) != null); }

    // ---- stems must not grow melons or pumpkins; sweet berry thorns must not hurt on our grapes ----

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void fruit(BlockGrowEvent event) {
        var grown = event.getNewState().getType();
        if (grown != Material.MELON && grown != Material.PUMPKIN) return;
        for (var face : new BlockFace[] {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            var side = event.getBlock().getRelative(face);
            if ((side.getType() == Material.MELON_STEM || side.getType() == Material.PUMPKIN_STEM) && recorded(side) != null) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void thorns(EntityDamageByBlockEvent event) {
        var source = event.getDamager();
        if (event.getCause() == EntityDamageEvent.DamageCause.CONTACT && source != null && recorded(source) != null)
            event.setCancelled(true);
    }

    // ---- picking: ripe grapes and tomatoes are taken by hand and the plant keeps growing, like sweet berries ----

    @EventHandler(priority=EventPriority.HIGHEST)
    public void pick(PlayerInteractEvent event) {
        var clicked = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND || clicked == null) return;
        String id = recorded(clicked);
        if (id == null || !CropCatalog.picked(id)) return;
        var player = event.getPlayer();
        var held = player.getInventory().getItemInMainHand();
        if (held.getType() == Material.BONE_MEAL) return;
        event.setCancelled(true);
        if (player.getGameMode() != GameMode.SURVIVAL || !ripe(clicked)) return;
        var base = root(clicked);
        if (guards == null) {
            try { guards = new RaidWorldGuard(); }
            catch (Exception unavailable) { return; }
        }
        if (!guards.harvest(player, base)) return;
        var items = new ArrayList<ItemStack>();
        items.add(cooking.item(id, base.getWorld().getName()).asQuantity(3));
        var picked = new PlayerHarvestBlockEvent(player, base, event.getHand(), items);
        Bukkit.getPluginManager().callEvent(picked);
        if (picked.isCancelled() || picked.getItemsHarvested().isEmpty() || recorded(base) == null || !ripe(base)) return;
        int back = CropCatalog.regrowAge(id, ((Ageable) base.getBlockData()).getMaximumAge());
        if (base.getBlockData() instanceof Bisected && base.getRelative(BlockFace.UP).getType() == Material.PITCHER_CROP)
            base.getRelative(BlockFace.UP).setType(Material.AIR, false);
        age(base, back);
        for (var item : picked.getItemsHarvested()) base.getWorld().dropItemNaturally(base.getLocation().add(.5, .4, .5), item);
        base.getWorld().playSound(base.getLocation().add(.5, .5, .5), "block.sweet_berry_bush.pick_berries", SoundCategory.BLOCKS, 1, 1);
        player.swingHand(event.getHand());
    }

    // ---- saved crops: records written by the entity version carry over their stage ----

    @EventHandler public void load(ChunkLoadEvent event) {
        if (world(event.getWorld())) queued.add(event.getChunk());
    }

    private void drainQueue() {
        for (int i = 0; i < 2 && !queued.isEmpty(); i++) {
            var chunk = queued.poll();
            if (chunk.isLoaded()) loadChunk(chunk);
        }
    }

    private void loadChunk(Chunk chunk) {
        migrateLegacy(chunk);
        var tags = chunk.getPersistentDataContainer();
        for (NamespacedKey key : new ArrayList<>(tags.getKeys())) {
            if (!key.getNamespace().equals("dunerealms") || !key.getKey().startsWith(PREFIX)) continue;
            String[] where = key.getKey().substring(PREFIX.length()).split("_");
            String[] data = String.valueOf(tags.get(key, PersistentDataType.STRING)).split("\\|");
            if (where.length != 3 || data.length != 4) continue;
            try {
                int x = Integer.parseInt(where[0]), y = Integer.parseInt(where[1]), z = Integer.parseInt(where[2]);
                var at = chunk.getBlock(x, y, z);
                String id = data[0];
                if (!allowed(id, chunk.getWorld()) || !CropCatalog.known(id)) continue;
                if (!at.getType().isAir() && at.getType() != CropCatalog.carrier(id)) { tags.remove(key); continue; }
                int stage = Math.max(0, Math.min(CropCatalog.RIPE, Integer.parseInt(data[1])));
                long ripeAt = Long.parseLong(data[3]);
                boolean fruiting = chunk.getWorld().getFullTime() >= ripeAt;
                var carrier = CropCatalog.carrier(id);
                var block = (Ageable) carrier.createBlockData();
                int age = CropCatalog.migratedAge(id, block.getMaximumAge(), stage, fruiting);
                var above = at.getRelative(BlockFace.UP);
                boolean tall = carrier == Material.PITCHER_CROP && age >= 3;
                if (tall && !above.getType().isAir() && above.getType() != Material.PITCHER_CROP) age = 2;
                block.setAge(age);
                at.setBlockData(block, false);
                if (carrier == Material.PITCHER_CROP && age >= 3) {
                    var upper = (Bisected) carrier.createBlockData();
                    upper.setHalf(Bisected.Half.TOP);
                    ((Ageable) upper).setAge(age);
                    above.setBlockData(upper, false);
                }
                tags.set(key, PersistentDataType.STRING, id);
            } catch (RuntimeException invalid) { /* leave unreadable records untouched */ }
        }
    }

    /** One-time conversion of crops planted by the old carrier-block system into plain crop records. */
    private void migrateLegacy(Chunk chunk) {
        var tags = chunk.getPersistentDataContainer();
        for (NamespacedKey key : new ArrayList<>(tags.getKeys())) {
            if (!key.getNamespace().equals("dunerealms") || !key.getKey().startsWith(LEGACY_PREFIX)) continue;
            String[] where = key.getKey().substring(LEGACY_PREFIX.length()).split("_");
            String id = tags.get(key, PersistentDataType.STRING);
            if (where.length != 3 || id == null || !CropCatalog.known(id) || !allowed(id, chunk.getWorld())) continue;
            try {
                int x = Integer.parseInt(where[0]), y = Integer.parseInt(where[1]), z = Integer.parseInt(where[2]);
                if (x < 0 || x >= 16 || z < 0 || z >= 16 || y < chunk.getWorld().getMinHeight()
                    || y >= chunk.getWorld().getMaxHeight()) continue;
                var at = chunk.getBlock(x, y, z);
                var carrier = at.getType();
                if (!legacyCarrier(id, carrier) || tags.has(key(at), PersistentDataType.STRING)) continue;
                var fruitKey = new NamespacedKey("dunerealms", "grape_ripe_" + x + "_" + y + "_" + z);
                long ripeAt = tags.getOrDefault(fruitKey, PersistentDataType.LONG, 0L);
                int stage = at.getBlockData() instanceof Ageable age ? age.getAge() * CropCatalog.RIPE / age.getMaximumAge() : CropCatalog.RIPE;
                var upper = y + 1 < chunk.getWorld().getMaxHeight() ? at.getRelative(BlockFace.UP) : null;
                boolean upperHalf = upper != null && CropCatalog.tall(id) && upper.getType() == carrier
                    && (carrier == Material.SUGAR_CANE && !tags.has(new NamespacedKey("dunerealms",
                            LEGACY_PREFIX + x + "_" + (y + 1) + "_" + z), PersistentDataType.STRING)
                        || at.getBlockData() instanceof org.bukkit.block.data.Bisected base
                            && base.getHalf() == org.bukkit.block.data.Bisected.Half.BOTTOM
                            && upper.getBlockData() instanceof org.bukkit.block.data.Bisected top
                            && top.getHalf() == org.bukkit.block.data.Bisected.Half.TOP);
                var oldLower = at.getBlockData();
                var oldUpper = upperHalf ? upper.getBlockData() : null;
                var record = id + "|" + stage + "|0|" + ripeAt;
                try {
                    tags.set(key(at), PersistentDataType.STRING, record);
                    at.setType(Material.AIR, false);
                    if (upperHalf) upper.setType(Material.AIR, false);
                } catch (RuntimeException failed) {
                    at.setBlockData(oldLower, false);
                    if (upperHalf) upper.setBlockData(oldUpper, false);
                    tags.remove(key(at));
                    throw failed;
                }
                tags.remove(fruitKey);
                tags.remove(key);
            } catch (IllegalArgumentException invalid) {
                // Keep legacy records that could not be converted.
            }
        }
    }

    private static boolean legacyCarrier(String id, Material material) {
        if (material == Material.BEETROOTS) return true;
        return switch (id) {
            case "tomato" -> material == Material.WHEAT || material == Material.SUGAR_CANE || material == Material.ROSE_BUSH;
            case "white_grapes" -> material == Material.WHEAT || material == Material.SUGAR_CANE || material == Material.PEONY;
            case "red_grapes" -> material == Material.WHEAT || material == Material.SUGAR_CANE || material == Material.LILAC;
            case "lettuce" -> material == Material.POTATOES;
            case "witloof", "cabbage" -> material == Material.CARROTS;
            default -> false;
        };
    }
}
