package com.dunerealms.jarvis;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Regional crops as real server-owned plants: no carrier blocks and no block-state tricks.
 * A crop is a record in the chunk's persistent data, drawn by item-display entities and clicked through an
 * invisible interaction hitbox. Growth, harvest, regrowth and support checks are all handled here.
 */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "custom_crop_";
    private static final String LEGACY_PREFIX = "regional_crop_";
    private static final long GRAPE_REGROWTH = 9600;
    private static final long TICK_PERIOD = 40;
    private static final double DISPLAY_CENTER = 0.5; // item displays are centred on their position
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final NamespacedKey ENTITY_TAG = new NamespacedKey("dunerealms", "custom_crop_entity");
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

    private record Pos(UUID world, int x, int y, int z) {
        static Pos at(Block b) { return new Pos(b.getWorld().getUID(), b.getX(), b.getY(), b.getZ()); }
    }

    private static final class Crop {
        final Pos pos;
        final String id;
        int stage;
        long nextAt;
        long ripeAt;
        ItemDisplay lower;
        ItemDisplay upper;
        Interaction hitbox;
        Crop(Pos pos, String id, int stage, long nextAt, long ripeAt) {
            this.pos = pos; this.id = id; this.stage = stage; this.nextAt = nextAt; this.ripeAt = ripeAt;
        }
    }

    private final Plugin plugin;
    private final RegionalCooking cooking;
    private RaidWorldGuard guards;
    private final Map<Pos, Crop> crops = new HashMap<>();
    private final Map<UUID, Crop> byHitbox = new HashMap<>();
    private final Set<BlockPlaceEvent> customPlaces = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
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
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickCrops, TICK_PERIOD, TICK_PERIOD);
    }

    /** Harvest for the Ixian farm harvester. {@code target} is the block the crop stands in (above its farmland). */
    static ItemStack ixianHarvest(Plugin caller, Block target, ItemStack seed, boolean replant) {
        var module = active;
        if (module == null || module.plugin != caller || !Bukkit.isPrimaryThread() || !loaded(target)) return null;
        var crop = module.crops.get(Pos.at(target));
        if (crop == null || crop.stage != CropCatalog.RIPE || CropCatalog.grape(crop.id)) return null;
        if (seed == null || !seed.hasItemMeta() || !(crop.id + "_seeds").equals(seed.getItemMeta()
            .getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING))) return null;
        if (!crop.id.equals(crop(seed, target.getWorld())) || !hydrated(target.getRelative(BlockFace.DOWN))) return null;
        var result = module.cooking.item(crop.id, target.getWorld().getName()).asQuantity(3);
        if (replant) module.reset(crop, 0);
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

    private Block block(Pos pos) {
        var world = Bukkit.getWorld(pos.world());
        return world == null ? null : world.getBlockAt(pos.x(), pos.y(), pos.z());
    }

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


    @EventHandler(priority=EventPriority.HIGHEST)
    public void plant(PlayerInteractEvent event) {
        var soil = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null || soil == null
            || event.getBlockFace() != BlockFace.UP || soil.getType() != Material.FARMLAND
            || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        var seed = event.getItem();
        String id = crop(seed, soil.getWorld());
        if (id == null) return;
        var actor = event.getPlayer();
        if (actor.getGameMode() != GameMode.SURVIVAL && actor.getGameMode() != GameMode.CREATIVE) return;
        var at = soil.getRelative(BlockFace.UP);
        if (!loaded(at) || !at.getType().isAir() || crops.containsKey(Pos.at(at))) return;
        event.setCancelled(true);
        boolean tall = CropCatalog.tall(id);
        if (tall && (!hasUpperSpace(at) || !at.getRelative(BlockFace.UP).getType().isAir())) return;
        if (tall && !hydrated(soil)) {
            actor.sendMessage("Plant this crop on hydrated farmland.");
            return;
        }
        var place = new BlockPlaceEvent(at, at.getState(), soil, seed.clone(), actor, true, event.getHand());
        customPlaces.add(place);
        try { Bukkit.getPluginManager().callEvent(place); }
        finally { customPlaces.remove(place); }
        var held = actor.getInventory().getItem(event.getHand());
        if (place.isCancelled() || !place.canBuild() || !id.equals(crop(held, soil.getWorld()))
            || !at.getType().isAir() || soil.getType() != Material.FARMLAND) return;
        if (actor.getGameMode() == GameMode.SURVIVAL)
            actor.getInventory().setItem(event.getHand(), held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
        actor.swingHand(event.getHand());
        var planted = new Crop(Pos.at(at), id, 0, 0, 0);
        planted.nextAt = at.getWorld().getFullTime() + growthDelay(id);
        register(planted);
        at.getWorld().playSound(at.getLocation().add(.5, .5, .5), Sound.ITEM_CROP_PLANT, SoundCategory.BLOCKS, 1, .95f);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void blockNativeSeeds(BlockPlaceEvent event) {
        if (customPlaces.contains(event)) return;
        var item = event.getItemInHand();
        if (item.getType() != Material.WHEAT_SEEDS || !item.hasItemMeta()) return;
        String identity = item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
        if (identity != null && identity.endsWith("_seeds") && WORLDS.containsKey(identity.substring(0, identity.length() - 6)))
            event.setCancelled(true);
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

    // ---- interaction ----

    @EventHandler(priority=EventPriority.HIGHEST)
    public void use(PlayerInteractEntityEvent event) {
        var crop = byHitbox.get(event.getRightClicked().getUniqueId());
        if (crop == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        var player = event.getPlayer();
        var held = player.getInventory().getItemInMainHand();
        if (held.getType() == Material.BONE_MEAL) {
            if (crop.stage >= CropCatalog.RIPE) return;
            if (player.getGameMode() == GameMode.SURVIVAL) held.setAmount(held.getAmount() - 1);
            advance(crop);
            var at = block(crop.pos);
            if (at != null) at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at.getLocation().add(.5, .5, .5), 8, .3, .3, .3);
            return;
        }
        harvest(player, crop, event.getHand());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void attack(PrePlayerAttackEntityEvent event) {
        var crop = byHitbox.get(event.getAttacked().getUniqueId());
        if (crop == null) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (player.getGameMode() == GameMode.ADVENTURE || player.getGameMode() == GameMode.SPECTATOR) return;
        var root = block(crop.pos);
        if (root == null) return;
        var broken = new BlockBreakEvent(root, player);
        broken.setDropItems(false);
        Bukkit.getPluginManager().callEvent(broken);
        if (broken.isCancelled()) return;
        remove(crop, true, player.getGameMode() == GameMode.SURVIVAL);
    }

    private void harvest(Player player, Crop crop, EquipmentSlot hand) {
        if (player.getGameMode() != GameMode.SURVIVAL || crop.stage != CropCatalog.RIPE || !fruiting(crop)) return;
        var root = block(crop.pos);
        if (root == null || !loaded(root)) return;
        if (guards == null) {
            try { guards = new RaidWorldGuard(); }
            catch (Exception unavailable) { return; }
        }
        var upper = root.getRelative(BlockFace.UP);
        if (!guards.harvest(player, root) || (CropCatalog.tall(crop.id) && !guards.harvest(player, upper))) return;
        var items = new ArrayList<ItemStack>();
        items.add(cooking.item(crop.id, root.getWorld().getName()).asQuantity(3));
        var picked = new PlayerHarvestBlockEvent(player, root, hand, items);
        Bukkit.getPluginManager().callEvent(picked);
        if (picked.isCancelled() || picked.getItemsHarvested().isEmpty() || crops.get(crop.pos) != crop || !fruiting(crop)) return;
        long now = root.getWorld().getFullTime();
        if (CropCatalog.grape(crop.id)) {
            crop.ripeAt = now + GRAPE_REGROWTH;
            crop.nextAt = crop.ripeAt;
            save(crop);
            render(crop);
        } else if ("tomato".equals(crop.id)) reset(crop, 2);
        else reset(crop, 0);
        for (var item : picked.getItemsHarvested()) root.getWorld().dropItemNaturally(root.getLocation().add(.5, .4, .5), item);
        root.getWorld().playSound(root.getLocation().add(.5, .5, .5), "block.sweet_berry_bush.pick_berries", SoundCategory.BLOCKS, 1, 1);
        player.swingHand(hand);
    }

    private boolean fruiting(Crop crop) {
        var at = block(crop.pos);
        return at != null && at.getWorld().getFullTime() >= crop.ripeAt;
    }

    // ---- life cycle ----

    private long growthDelay(String id) {
        return (long) (CropCatalog.stageTicks(id) * (0.75 + ThreadLocalRandom.current().nextDouble() * 0.5));
    }

    private void advance(Crop crop) {
        if (crop.stage >= CropCatalog.RIPE) return;
        var at = block(crop.pos);
        if (at == null) return;
        crop.stage++;
        crop.nextAt = at.getWorld().getFullTime() + growthDelay(crop.id);
        save(crop);
        render(crop);
    }

    private void reset(Crop crop, int stage) {
        var at = block(crop.pos);
        if (at == null) return;
        crop.stage = stage;
        crop.ripeAt = 0;
        crop.nextAt = at.getWorld().getFullTime() + growthDelay(crop.id);
        save(crop);
        render(crop);
    }

    private void tickCrops() {
        for (var crop : new ArrayList<>(crops.values())) {
            var at = block(crop.pos);
            if (at == null || !loaded(at)) continue;
            var soil = at.getRelative(BlockFace.DOWN);
            boolean tallNow = CropCatalog.upper(crop.id, crop.stage, fruiting(crop)) != null;
            boolean blocked = !at.getType().isAir()
                || tallNow && !at.getRelative(BlockFace.UP).getType().isAir();
            if (soil.getType() != Material.FARMLAND || blocked) {
                remove(crop, true, true);
                continue;
            }
            if (crop.stage < CropCatalog.RIPE && at.getWorld().getFullTime() >= crop.nextAt
                && hydrated(soil) && at.getLightLevel() >= 9) advance(crop);
            else if (crop.stage == CropCatalog.RIPE && crop.ripeAt != 0 && fruiting(crop)) {
                crop.ripeAt = 0;
                save(crop);
                render(crop);
            }
        }
    }

    private void remove(Crop crop, boolean drop, boolean survivalDrops) {
        var at = block(crop.pos);
        if (crops.remove(crop.pos) == null) return;
        if (crop.hitbox != null) byHitbox.remove(crop.hitbox.getUniqueId());
        discard(crop);
        if (at == null) return;
        if (loaded(at)) at.getChunk().getPersistentDataContainer().remove(key(at));
        if (!drop || !survivalDrops) return;
        boolean mature = crop.stage == CropCatalog.RIPE && fruiting(crop);
        var item = mature ? cooking.item(crop.id, at.getWorld().getName()).asQuantity(3)
            : cooking.item(crop.id + "_seeds", at.getWorld().getName()).asOne();
        at.getWorld().dropItemNaturally(at.getLocation().add(.5, .3, .5), item);
        at.getWorld().playSound(at.getLocation().add(.5, .5, .5), Sound.BLOCK_CROP_BREAK, SoundCategory.BLOCKS, .8f, 1);
        restoreBedrock(at);
    }

    // ---- persistence ----

    private void save(Crop crop) {
        var at = block(crop.pos);
        if (at == null || !loaded(at)) return;
        at.getChunk().getPersistentDataContainer().set(key(at), PersistentDataType.STRING,
            crop.id + "|" + crop.stage + "|" + crop.nextAt + "|" + crop.ripeAt);
    }

    private void register(Crop crop) {
        crops.put(crop.pos, crop);
        save(crop);
        spawn(crop);
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (world(event.getWorld())) queued.addLast(event.getChunk());
    }

    @EventHandler public void unload(ChunkUnloadEvent event) {
        queued.remove(event.getChunk());
        var chunk = event.getChunk();
        var leaving = new ArrayList<Crop>();
        for (var crop : crops.values())
            if (crop.pos.world().equals(chunk.getWorld().getUID()) && crop.pos.x() >> 4 == chunk.getX() && crop.pos.z() >> 4 == chunk.getZ())
                leaving.add(crop);
        for (var crop : leaving) {
            crops.remove(crop.pos);
            if (crop.hitbox != null) byHitbox.remove(crop.hitbox.getUniqueId());
            discard(crop);
        }
    }

    private void drainQueue() {
        for (int i = 0; i < 2 && !queued.isEmpty(); i++) {
            var chunk = queued.removeFirst();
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
                var pos = Pos.at(at);
                if (crops.containsKey(pos) || !allowed(data[0], chunk.getWorld()) || !CropCatalog.known(data[0])) continue;
                var crop = new Crop(pos, data[0], Math.max(0, Math.min(CropCatalog.RIPE, Integer.parseInt(data[1]))),
                    Long.parseLong(data[2]), Long.parseLong(data[3]));
                crops.put(pos, crop);
                spawn(crop);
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
                var crop = new Crop(Pos.at(at), id, stage, chunk.getWorld().getFullTime() + growthDelay(id), ripeAt);
                try {
                    save(crop);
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


    // ---- drawing ----

    private ItemStack modelItem(String name) {
        var item = new ItemStack(Material.PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey(CropCatalog.MODEL_NAMESPACE, CropCatalog.MODEL_FOLDER + name));
        item.setItemMeta(meta);
        return item;
    }

    private ItemDisplay display(Location where, String name) {
        return where.getWorld().spawn(where, ItemDisplay.class, shown -> {
            shown.setPersistent(false);
            shown.setItemStack(modelItem(name));
            shown.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            shown.setViewRange(0.8f);
            shown.getPersistentDataContainer().set(ENTITY_TAG, PersistentDataType.STRING, "1");
        });
    }

    private void spawn(Crop crop) {
        var at = block(crop.pos);
        if (at == null || !loaded(at)) return;
        var feet = at.getLocation().add(.5, 0, .5);
        crop.hitbox = at.getWorld().spawn(feet, Interaction.class, box -> {
            box.setPersistent(false);
            box.setInteractionWidth(.8f);
            box.setInteractionHeight(.9f);
            box.setResponsive(true);
            box.getPersistentDataContainer().set(ENTITY_TAG, PersistentDataType.STRING, "1");
        });
        byHitbox.put(crop.hitbox.getUniqueId(), crop);
        render(crop);
    }

    private void render(Crop crop) {
        var at = block(crop.pos);
        if (at == null || !loaded(at) || crop.hitbox == null) return;
        boolean fruit = fruiting(crop);
        String low = CropCatalog.lower(crop.id, crop.stage, fruit);
        String top = CropCatalog.upper(crop.id, crop.stage, fruit);
        var base = at.getLocation().add(.5, DISPLAY_CENTER, .5);
        if (crop.lower == null || !crop.lower.isValid()) {
            crop.lower = display(base, low);
            hideFromBedrock(crop.lower);
        } else crop.lower.setItemStack(modelItem(low));
        if (top == null) {
            if (crop.upper != null) { crop.upper.remove(); crop.upper = null; }
        } else if (crop.upper == null || !crop.upper.isValid()) {
            crop.upper = display(base.clone().add(0, 1, 0), top);
            hideFromBedrock(crop.upper);
        } else crop.upper.setItemStack(modelItem(top));
        crop.hitbox.setInteractionHeight(top == null ? .9f : 1.9f);
        paintBedrock(crop, at);
    }

    private void discard(Crop crop) {
        if (crop.lower != null) crop.lower.remove();
        if (crop.upper != null) crop.upper.remove();
        if (crop.hitbox != null) crop.hitbox.remove();
        crop.lower = null; crop.upper = null; crop.hitbox = null;
    }

    // ---- Bedrock keeps a native plant look: Geyser cannot show item-model displays reliably ----

    private void hideFromBedrock(Entity shown) {
        for (var player : Bukkit.getOnlinePlayers()) if (FloodgateViewer.bedrock(player)) player.hideEntity(plugin, shown);
    }

    private static Ageable nativePlant(Crop crop) {
        Material material = switch (crop.id) {
            case "tomato" -> Material.BEETROOTS;
            case "lettuce" -> Material.POTATOES;
            case "cabbage", "witloof", "brussels_sprouts" -> Material.CARROTS;
            default -> Material.WHEAT;
        };
        var data = (Ageable) material.createBlockData();
        data.setAge(Math.min(data.getMaximumAge(), crop.stage * data.getMaximumAge() / CropCatalog.RIPE));
        return data;
    }

    private void paintBedrock(Crop crop, Block at) {
        for (var player : at.getWorld().getPlayersSeeingChunk(at.getChunk()))
            if (FloodgateViewer.bedrock(player)) player.sendBlockChange(at.getLocation(), nativePlant(crop));
    }

    private void restoreBedrock(Block at) {
        for (var player : at.getWorld().getPlayersSeeingChunk(at.getChunk()))
            if (FloodgateViewer.bedrock(player)) player.sendBlockChange(at.getLocation(), at.getBlockData());
    }

    @EventHandler
    public void bedrockChunk(PlayerChunkLoadEvent event) {
        var player = event.getPlayer();
        var chunk = event.getChunk();
        if (!world(chunk.getWorld()) || !FloodgateViewer.bedrock(player)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (var crop : crops.values()) {
                var at = block(crop.pos);
                if (at != null && player.isOnline() && at.getChunk().equals(chunk)) {
                    player.sendBlockChange(at.getLocation(), nativePlant(crop));
                    if (crop.lower != null) player.hideEntity(plugin, crop.lower);
                    if (crop.upper != null) player.hideEntity(plugin, crop.upper);
                }
            }
        });
    }

    @EventHandler
    public void joined(PlayerJoinEvent event) {
        var player = event.getPlayer();
        if (!FloodgateViewer.bedrock(player)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (var crop : crops.values()) {
                if (crop.lower != null) player.hideEntity(plugin, crop.lower);
                if (crop.upper != null) player.hideEntity(plugin, crop.upper);
            }
        }, 40L);
    }

    private static boolean hasUpperSpace(Block root) {
        return root.getY() + 1 < root.getWorld().getMaxHeight();
    }
}
