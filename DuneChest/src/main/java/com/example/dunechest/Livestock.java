package com.example.dunechest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * Four livestock machines (Animal Breeder, Milk Station, Butcher Block, Sandtrout Breeder) as marked barrels.
 * Each looks at the 32x32 block area around itself (16 blocks each way, 16 up and down).
 * The breeder stops at {@link #BREED_CAP} animals of a species; the butcher never goes below {@link #BUTCHER_FLOOR}.
 */
final class Livestock implements Listener {
    enum Kind {
        BREEDER("animal_breeder", "Animal Breeder", 100, 100),
        MILK("milk_station", "Milk Station", 100, 40),
        BUTCHER("butcher_block", "Butcher Block", 100, 100),
        TROUT("sandtrout_breeder", "Sandtrout Breeder", 300, 200);

        final String id, label;
        final int interval, power;
        Kind(String id, String label, int interval, int power) { this.id = id; this.label = label; this.interval = interval; this.power = power; }
        NamespacedKey model() { return new NamespacedKey("dunerealms", "tekkit/" + id); }
        static Kind of(String id) { for (var kind : values()) if (kind.id.equals(id)) return kind; return null; }
    }

    static final int BREED_CAP = 54, BUTCHER_FLOOR = 20, ADULT_FLOOR = 16, RADIUS = 16, TROUT_CAP = 10, TROUT_FOOD = 8, MILK_PER_CYCLE = 4,
        MILK_COOLDOWN = 600;
    static final double CREAM_CHANCE = 0.25;
    static final Set<String> WORM_WORLDS = Set.of("arrakis");

    private static final NamespacedKey KIND = new NamespacedKey("dunetekkit", "livestock");
    static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "livestock_owner");
    private static final NamespacedKey MILKED = new NamespacedKey("dunetekkit", "milked_until");
    private static final NamespacedKey EI = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey DEER = new NamespacedKey("dunerealms", "ordos_deer");
    private static final NamespacedKey LION = new NamespacedKey("dunerealms", "desert_lion");
    private static final NamespacedKey JERBOA = new NamespacedKey("dunerealms", "jerboa");
    private static final NamespacedKey CHUKKA = new NamespacedKey("dunerealms", "chukka");
    private static final NamespacedKey TINY_WORM = new NamespacedKey("dunerealms", "tiny_worm_pet");
    private static final NamespacedKey MAKER = new NamespacedKey("dunerealms", "little_maker_birth");
    private static final NamespacedKey QUEST = new NamespacedKey("dunerealms", "quest_character");
    private static final NamespacedKey MILK_RECIPE = new NamespacedKey("dunetekkit", "milk_bottles_to_bucket");

    private final DuneChest plugin;
    private final TekkitPower power = new TekkitPower();
    private final MachineFaces faces = new MachineFaces();
    private final Set<Block> machines = new HashSet<>();
    private final Map<Block, Long> due = new HashMap<>();
    private UUID target;
    private List<ItemStack> captured = new ArrayList<>();

    private Livestock(DuneChest plugin) { this.plugin = plugin; }

    // ---- pure rules (unit tested) -------------------------------------------------------------------------------

    /** The breeder works only below the cap; pairs already in love count as the babies they are about to make. */
    static boolean breedAllowed(int count, int inLove) { return count + inLove / 2 < BREED_CAP; }

    /** Both reserves apply independently to each species before consuming power. */
    static boolean butcherAllowed(int total, int adults) {
        return total > BUTCHER_FLOOR && adults > ADULT_FLOOR;
    }

    static boolean wormPlanet(String world) { return WORM_WORLDS.contains(world); }

    /** Species key: custom animals are told apart from the vanilla animal they are built on. */
    static String species(Entity entity) {
        var tags = entity.getPersistentDataContainer();
        if (entity instanceof org.bukkit.entity.Cat && tags.has(LION, PersistentDataType.BYTE)) return "desert_lion";
        if (tags.has(DEER, PersistentDataType.BYTE)) return "ordos_deer";
        if (tags.has(JERBOA, PersistentDataType.BYTE)) return "jerboa";
        if (tags.has(CHUKKA, PersistentDataType.BYTE)) return "chukka";
        if (tags.has(TINY_WORM, PersistentDataType.BYTE)) return "tiny_worm";
        return entity.getType().name().toLowerCase(java.util.Locale.ROOT);
    }

    private static final Set<String> CUSTOM = Set.of("ordos_deer", "jerboa", "chukka", "tiny_worm");

    static String eiId(ItemStack stack) {
        return stack == null || !stack.hasItemMeta() ? null : stack.getItemMeta().getPersistentDataContainer().get(EI, PersistentDataType.STRING);
    }

    /** Whether this stack is food for that species. Custom animals take their own foods; vanilla ones plain vanilla food. */
    static boolean accepts(String species, Animals sample, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return acceptsFood(species, stack.getType(), eiId(stack), () -> sample.isBreedItem(stack));
    }

    static boolean acceptsFood(String species, Material material, String customId, java.util.function.BooleanSupplier vanilla) {
        return switch (species) {
            case "desert_lion" -> "jerboa_raw_meat".equals(customId);
            case "jerboa" -> "refined_spice".equals(customId);
            case "tiny_worm" -> "jerboa_stew".equals(customId);
            case "ordos_deer" -> material == Material.SWEET_BERRIES && customId == null;
            default -> customId == null && vanilla.getAsBoolean();
        };
    }

    // ---- items and recipes --------------------------------------------------------------------------------------

    static ItemStack item(Kind kind) {
        var item = new ItemStack(Material.BARREL);
        item.editMeta(meta -> {
            meta.displayName(Component.text(kind.label));
            meta.setItemModel(kind.model());
            meta.getPersistentDataContainer().set(KIND, PersistentDataType.STRING, kind.id);
        });
        return item;
    }

    static Livestock start(DuneChest plugin) {
        var machine = new Livestock(plugin);
        recipe(Kind.BREEDER, new String[] {"CGC", "HKH", "CRC"}, Map.of('C', Material.COPPER_INGOT, 'G', Material.GOLDEN_CARROT,
            'H', Material.HAY_BLOCK, 'K', Material.BARREL, 'R', Material.REDSTONE));
        recipe(Kind.MILK, new String[] {"CHC", "BKB", "CRC"}, Map.of('C', Material.COPPER_INGOT, 'H', Material.HOPPER,
            'B', Material.BUCKET, 'K', Material.BARREL, 'R', Material.REDSTONE));
        recipe(Kind.BUTCHER, new String[] {"CSC", "SKS", "CRC"}, Map.of('C', Material.COPPER_INGOT, 'S', Material.IRON_SWORD,
            'K', Material.BARREL, 'R', Material.REDSTONE));
        // Very expensive: the core that feeds it burns spice or its equivalent as well.
        var soil = new ShapelessRecipe(new NamespacedKey("dunetekkit","coarse_dirt"), new ItemStack(Material.COARSE_DIRT));
        soil.addIngredient(Material.BONE_MEAL);
        soil.addIngredient(Material.DIRT);
        Bukkit.addRecipe(soil);
        var gravel = new ShapedRecipe(GRAVEL_RECIPE, new ItemStack(Material.GRAVEL, 2));
        gravel.shape("FF", "FF");
        gravel.setIngredient('F', Material.FLINT);
        Bukkit.addRecipe(gravel);
        if (Bukkit.getWorld("arrakis") != null) recipe(Kind.TROUT, new String[] {"DND", "EKE", "NRN"}, Map.of('D', Material.DIAMOND_BLOCK, 'N', Material.NETHERITE_INGOT,
            'E', Material.ENDER_EYE, 'K', Material.BARREL, 'R', Material.REDSTONE_BLOCK));
        var bucket = new ShapelessRecipe(MILK_RECIPE, new ItemStack(Material.MILK_BUCKET));
        bucket.addIngredient(3, Material.HONEY_BOTTLE);
        bucket.addIngredient(Material.BUCKET);
        Bukkit.addRecipe(bucket);
        Bukkit.getPluginManager().registerEvents(machine, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) machine.load(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, machine::tick, 20L, 20L);
        return machine;
    }

    private static void recipe(Kind kind, String[] shape, Map<Character, Material> ingredients) {
        var recipe = new ShapedRecipe(new NamespacedKey("dunetekkit", kind.id), item(kind));
        recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        Bukkit.addRecipe(recipe);
    }

    void stop() {
        faces.clear();
        machines.clear();
        due.clear();
        for (var kind : Kind.values()) Bukkit.removeRecipe(new NamespacedKey("dunetekkit", kind.id));
        Bukkit.removeRecipe(MILK_RECIPE);
        Bukkit.removeRecipe(GRAVEL_RECIPE);
        Bukkit.removeRecipe(new NamespacedKey("dunetekkit","coarse_dirt"));
    }

    private static final NamespacedKey GRAVEL_RECIPE = new NamespacedKey("dunetekkit", "flint_to_gravel");

    static boolean gravelInputs(ItemStack[] matrix) {
        int occupied = 0;
        for (var item : matrix) {
            if (item == null || item.getType() == Material.AIR) continue;
            if (item.getType() != Material.FLINT || !ordinaryResource(item)) return false;
            occupied++;
        }
        return occupied == 4;
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void gravelCrafter(org.bukkit.event.block.CrafterCraftEvent event) {
        if (GRAVEL_RECIPE.equals(event.getRecipe().getKey())
                && (!(event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter)
                    || !gravelInputs(crafter.getInventory().getContents()))) event.setCancelled(true);
    }

    /** The bucket recipe takes only genuine Milk Bottles, not honey, cream or any other bottle. */
    @EventHandler
    public void prepare(PrepareItemCraftEvent event) {
        if (event.getRecipe() instanceof ShapedRecipe shaped && GRAVEL_RECIPE.equals(shaped.getKey())) {
            if (!gravelInputs(event.getInventory().getMatrix())) event.getInventory().setResult(null);
            return;
        }
        if (!(event.getRecipe() instanceof ShapelessRecipe recipe) || !MILK_RECIPE.equals(recipe.getKey())) return;
        for (var stack : event.getInventory().getMatrix()) {
            if (stack == null || stack.getType() != Material.HONEY_BOTTLE) continue;
            if (!"milk_bottle".equals(foodId(stack))) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    private static String foodId(ItemStack stack) {
        return stack.hasItemMeta() ? stack.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("dunerealms", "regional_food"), PersistentDataType.STRING) : null;
    }

    // ---- placement and tracking ---------------------------------------------------------------------------------

    static Kind kind(Barrel barrel) { return Kind.of(barrel.getPersistentDataContainer().get(KIND, PersistentDataType.STRING)); }

    private static boolean loaded(Block b) { return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var held = event.getItemInHand();
        if (held.getType() != Material.BARREL || !held.hasItemMeta()) return;
        var kind = Kind.of(held.getItemMeta().getPersistentDataContainer().get(KIND, PersistentDataType.STRING));
        if (kind == null) return;
        var block = event.getBlockPlaced();
        if (kind == Kind.TROUT && !wormPlanet(block.getWorld().getName())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("The Sandtrout Breeder works only on Arrakis.");
            return;
        }
        if (!event.canBuild() || !(block.getState(false) instanceof Barrel barrel)) { event.setCancelled(true); return; }
        var tags = barrel.getPersistentDataContainer();
        tags.set(KIND, PersistentDataType.STRING, kind.id);
        tags.set(OWNER, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        barrel.customName(Component.text(kind.label));
        var facing = (Directional) barrel.getBlockData();
        facing.setFacing(event.getPlayer().getFacing().getOppositeFace());
        barrel.setBlockData(facing);
        if (!barrel.update(false, false)) { event.setCancelled(true); return; }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (loaded(block) && block.getState(false) instanceof Barrel placed && kind(placed) == kind && event.getPlayer().getUniqueId().equals(owner(placed))) {
                track(placed);
                MachineDock.attach(plugin, block, event.getPlayer());
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel barrel) || kind(barrel) == null) return;
        var kind = kind(barrel);
        var block = event.getBlock();
        machines.remove(block);
        due.remove(block);
        faces.remove(block);
        for (var entity : event.getItems()) {
            var stack = entity.getItemStack();
            if (stack.getType() != Material.BARREL || stack.getAmount() != 1 || stack.hasItemMeta() && !stack.getItemMeta().getPersistentDataContainer().isEmpty()) continue;
            entity.setItemStack(item(kind));
            break;
        }
    }

    static boolean feedOnly(Kind k) { return k == Kind.BREEDER || k == Kind.TROUT; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void connect(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
            || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !e.getPlayer().isSneaking()
            || e.hasItem() || !(e.getClickedBlock().getState(false) instanceof Barrel b)
            || kind(b) == null || MachineDock.link(b) != null || !e.getPlayer().getUniqueId().equals(owner(b))) return;
        e.setCancelled(true);
        MachineDock.attach(plugin, b.getBlock(), e.getPlayer());
    }

    private void track(Barrel barrel) {
        var kind = kind(barrel);
        if (kind == null) return;
        var block = barrel.getBlock();
        machines.add(block);
        faces.show(block, ((Directional) barrel.getBlockData()).getFacing(), kind.model());
    }

    private void load(Chunk chunk) {
        for (var state : chunk.getTileEntities(b -> b.getType() == Material.BARREL, false))
            if (state instanceof Barrel barrel && kind(barrel) != null) track(barrel);
    }

    @EventHandler public void load(ChunkLoadEvent event) { load(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.remove(chunk);
        machines.removeIf(b -> b.getWorld().equals(chunk.getWorld()) && b.getX() >> 4 == chunk.getX() && b.getZ() >> 4 == chunk.getZ());
    }

    // ---- the work -----------------------------------------------------------------------------------------------

    private void tick() {
        long now = Bukkit.getWorlds().isEmpty() ? 0 : Bukkit.getWorlds().get(0).getFullTime();
        int budget = 24;
        for (var block : new ArrayList<>(machines)) {
            if (budget <= 0) break;
            if (!loaded(block) || !(block.getState(false) instanceof Barrel barrel) || kind(barrel) == null) {
                machines.remove(block);
                due.remove(block);
                faces.remove(block);
                continue;
            }
            var kind = kind(barrel);
            if (due.getOrDefault(block, 0L) > now) continue;
            due.put(block, now + kind.interval);
            budget--;
            switch (kind) {
                case BREEDER -> breed(barrel, area(barrel.getBlock()));
                case MILK -> milk(barrel);
                case BUTCHER -> butcher(barrel, area(barrel.getBlock()));
                case TROUT -> trout(barrel);
            }
        }
    }

    private UUID owner(Barrel barrel) {
        try { return UUID.fromString(barrel.getPersistentDataContainer().getOrDefault(OWNER, PersistentDataType.STRING, "")); }
        catch (IllegalArgumentException none) { return null; }
    }

    private static List<Entity> area(Block block) {
        var centre = block.getLocation().add(.5, .5, .5);
        return new ArrayList<>(block.getWorld().getNearbyEntities(centre, RADIUS, RADIUS, RADIUS));
    }

    private static boolean protectedMob(Entity entity) {
        return entity.hasMetadata("NPC") || entity.getPersistentDataContainer().has(QUEST, PersistentDataType.STRING)
            || entity.getPersistentDataContainer().has(MAKER, PersistentDataType.LONG) // sandtrout belong to the worm cycle
            || entity instanceof org.bukkit.entity.LivingEntity living && living.isLeashed();
    }

    /** Animals a machine may touch. Pets belong to their owner only; named animals are never farmed. */
    private static boolean farmable(Animals animal, UUID owner, boolean allowOwnPets) {
        if (protectedMob(animal) || animal instanceof org.bukkit.entity.Mule || animal instanceof org.bukkit.entity.SkeletonHorse
            || animal instanceof org.bukkit.entity.ZombieHorse) return false;
        String species = species(animal);
        if (animal instanceof AbstractHorse horse && !horse.isTamed() && !species.equals("ordos_deer")) return false;
        if (animal instanceof Tameable pet && pet.isTamed() && !species.equals("ordos_deer"))
            return allowOwnPets && owner != null && pet.getOwnerUniqueId() != null && owner.equals(pet.getOwnerUniqueId());
        if (species.equals("tiny_worm")) return false; // only a tamed pet of the owner, handled above
        if ("desert_lion".equals(species)) return animal.customName() == null || "Desert Lion".equals(animal.getCustomName());
        return CUSTOM.contains(species) || animal.customName() == null;
    }

    private static Map<String, List<Animals>> groups(List<Entity> entities) {
        var groups = new LinkedHashMap<String, List<Animals>>();
        for (var entity : entities)
            if (entity instanceof Animals animal && animal.isValid()) groups.computeIfAbsent(species(animal), k -> new ArrayList<>()).add(animal);
        return groups;
    }

    // Animal Breeder: food in the barrel, two adults of the same species per cycle.
    private static final NamespacedKey LAID = new NamespacedKey("dunetekkit", "laid_egg");

    static boolean egg(Material type, String id) {
        if (id != null && !"chukka_egg".equals(id)) return false;
        return type == Material.EGG || type == Material.BLUE_EGG || type == Material.BROWN_EGG;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void laid(org.bukkit.event.entity.EntityDropItemEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.Chicken bird) || protectedMob(bird)) return;
        var drop = event.getItemDrop();
        var stack = drop.getItemStack();
        if (egg(stack.getType(), eiId(stack)))
            drop.getPersistentDataContainer().set(LAID, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mergeEgg(org.bukkit.event.entity.ItemMergeEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(LAID)
            != event.getTarget().getPersistentDataContainer().has(LAID)) event.setCancelled(true);
    }

    private void collectEggs(Barrel barrel, List<Entity> nearby, Kind machine) {
        for (var entity : nearby) {
            if (!(entity instanceof org.bukkit.entity.Item drop) || !drop.isValid() || drop.isDead()
                || drop.getOwner() != null
                || !drop.getPersistentDataContainer().has(LAID, PersistentDataType.BYTE)) continue;
            var stack = drop.getItemStack().clone();
            if (!egg(stack.getType(), eiId(stack))) continue;
            var destination = machine == Kind.BREEDER ? MachineDock.inventory(barrel, true) : output(barrel);
            if (destination == null || !MachineOutput.mark(stack, barrel.getWorld())) return;
            var slots = new Chopblock.Slots(destination);
            if (slots.offer(stack, stack.getAmount()) != 0) continue;
            if (!power.draw(barrel.getBlock(), machine.power)) return;
            slots.commit();
            drop.remove();
            return;
        }
    }

    private void breed(Barrel barrel, List<Entity> nearby) {
        collectEggs(barrel, nearby, Kind.BREEDER);
        var inventory = MachineDock.inventory(barrel, true);
        if (inventory == null) return;
        var owner = owner(barrel);
        for (var group : groups(nearby).entrySet()) {
            var animals = group.getValue();
            String species = group.getKey();
            int inLove = (int) animals.stream().filter(a -> a.getLoveModeTicks() > 0).count();
            if (!breedAllowed(animals.size(), inLove)) continue;
            var ready = animals.stream().filter(a -> a.isAdult() && a.canBreed() && a.getLoveModeTicks() == 0 && farmable(a, owner, true))
                .limit(2).toList();
            if (ready.size() < 2) continue;
            int slot = foodSlot(inventory, species, ready.get(0));
            if (slot < 0 || inventory.getItem(slot).getAmount() < 2) continue;
            if (!power.draw(barrel.getBlock(), Kind.BREEDER.power)) return;
            var stack = inventory.getItem(slot);
            if (species.equals("desert_lion") && !breedLion(ready.get(0),ready.get(1))) continue;
            var leftover = containerAfter(stack);
            inventory.setItem(slot, stack.getAmount() == 2 ? null : stack.asQuantity(stack.getAmount() - 2));
            if (leftover != null) inventory.addItem(leftover.asQuantity(2)).values().forEach(rest -> barrel.getWorld().dropItem(barrel.getLocation().add(.5, 1, .5), rest));
            if (!species.equals("desert_lion")) pair(ready.get(0), ready.get(1), species);
            return;
        }
    }

    private static ItemStack containerAfter(ItemStack food) {
        return "jerboa_stew".equals(eiId(food)) ? new ItemStack(Material.BOWL) : null;
    }

    private static int foodSlot(Inventory inventory, String species, Animals sample) {
        for (int slot = 0; slot < inventory.getSize(); slot++) if (accepts(species, sample, inventory.getItem(slot))) return slot;
        return -1;
    }

    // Vanilla cats require two tame parents and inherit ownership, which would make all cubs pets.
    private boolean breedLion(Animals a, Animals b) {
        if (!"arrakis".equalsIgnoreCase(a.getWorld().getName())) return false;
        var cub = a.getWorld().spawn(a.getLocation(), org.bukkit.entity.Cat.class, cat -> {
            cat.getPersistentDataContainer().set(LION, PersistentDataType.BYTE, (byte)1);
            cat.setCatType(org.bukkit.entity.Cat.Type.RED);
            cat.getAttribute(org.bukkit.attribute.Attribute.SCALE).setBaseValue(1.85);
            cat.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(30);
            cat.setHealth(30);
            cat.setBaby();
            cat.setCustomName("Desert Lion");
            cat.setCustomNameVisible(true);
            cat.setPersistent(true);
            cat.setRemoveWhenFarAway(false);
        });
        if (!cub.isValid()) return false;
        for (var parent : java.util.List.of(a,b)) {
            parent.setAgeLock(false);
            parent.setAge(6000);
            parent.setPersistent(true);
            parent.setRemoveWhenFarAway(false);
        }
        return true;
    }

    private void pair(Animals a, Animals b, String species) {
        if (species.equals("ordos_deer") && a instanceof Horse x && b instanceof Horse y) {
            var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
            if (jarvis == null || !jarvis.isEnabled()) return;
            try { jarvis.getClass().getMethod("breedOrdosDeer", Horse.class, Horse.class).invoke(jarvis, x, y); }
            catch (ReflectiveOperationException unavailable) { plugin.getLogger().warning("Reindeer breeding hook unavailable: " + unavailable); }
            return;
        }
        a.setLoveModeTicks(600);
        b.setLoveModeTicks(600);
    }

    // Fill one container per cow. Buckets take priority over bottles.
    private void milk(Barrel barrel) {
        var inventory = barrel.getInventory();
        var world = barrel.getWorld();
        long now = world.getFullTime();
        var cows = new ArrayList<Cow>();
        for (var entity : area(barrel.getBlock()))
            if (entity instanceof Cow cow && cow.isAdult() && cow.customName() == null && !protectedMob(cow)
                && cow.getPersistentDataContainer().getOrDefault(MILKED, PersistentDataType.LONG, 0L) <= now) cows.add(cow);
        if (cows.isEmpty()) return;
        int buckets = 0, bottles = 0;
        for (var stack : inventory.getStorageContents()) {
            if (milkInput(stack, Material.BUCKET)) buckets += stack.getAmount();
            else if (milkInput(stack, Material.GLASS_BOTTLE)) bottles += stack.getAmount();
        }
        var input = milkContainer(buckets, bottles);
        if (input == null) return;
        var out = output(barrel);
        if (out == null) return;
        int free = 0;
        for (var stack : out.getStorageContents()) if (stack == null || stack.isEmpty()) free++;
        int made = milkBatch(cows.size(), buckets, bottles, free);
        if (made == 0) return;
        var output = new ArrayList<ItemStack>();
        for (int i = 0; i < made; i++) {
            if (input == Material.BUCKET) {
                var bucket = new ItemStack(Material.MILK_BUCKET);
                if (!MachineOutput.mark(bucket, world)) return;
                output.add(bucket);
            } else {
                var milk = regionalItem("milk_bottle", world);
                if (milk == null) return;
                output.add(milk);
            }
            if (ThreadLocalRandom.current().nextDouble() < CREAM_CHANCE) {
                var cream = regionalItem("cream", world);
                if (cream != null) output.add(cream);
            }
        }
        if (!power.draw(barrel.getBlock(), Kind.MILK.power)) return;
        removeContainers(inventory, input, made);
        for (int i = 0; i < made; i++) cows.get(i).getPersistentDataContainer().set(MILKED, PersistentDataType.LONG, now + MILK_COOLDOWN);
        deliver(barrel, output);
    }

    static Material milkContainer(int buckets, int bottles) {
        return buckets > 0 ? Material.BUCKET : bottles > 0 ? Material.GLASS_BOTTLE : null;
    }

    static int milkBatch(int cows, int buckets, int bottles, int free) {
        // Reserve one stack for bonus cream. Milk buckets need one slot each.
        if (free < 2) return 0;
        int capacity = buckets > 0 ? Math.min(buckets, free - 1) : bottles;
        return Math.min(Math.min(cows, capacity), MILK_PER_CYCLE);
    }

    static boolean milkInput(ItemStack stack, Material input) {
        if (stack == null || stack.getType() != input || (input != Material.BUCKET && input != Material.GLASS_BOTTLE)) return false;
        return ordinaryResource(stack);
    }

    private static boolean ordinaryResource(ItemStack stack) {
        if (!stack.hasItemMeta()) return true;
        var meta = stack.getItemMeta();
        if (meta.hasItemModel() || meta.hasCustomModelData() || meta.hasDisplayName() || meta.hasItemName()
                || meta.hasEnchants()) return false;
        var keys = meta.getPersistentDataContainer().getKeys().stream()
            .map(NamespacedKey::toString).collect(java.util.stream.Collectors.toSet());
        return keys.contains("dunerealms:metadata_policy") && BeaconRules.ordinaryPaymentMetadata(keys);
    }

    private static void removeContainers(Inventory inventory, Material input, int count) {
        for (int slot = 0; slot < inventory.getSize() && count > 0; slot++) {
            var stack = inventory.getItem(slot);
            if (!milkInput(stack, input)) continue;
            int take = Math.min(count, stack.getAmount());
            inventory.setItem(slot, take == stack.getAmount() ? null : stack.asQuantity(stack.getAmount() - take));
            count -= take;
        }
    }

    private ItemStack regionalItem(String id, World world) {
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis == null || !jarvis.isEnabled()) return null;
        try { return (ItemStack) jarvis.getClass().getMethod("regionalItem", String.class, World.class).invoke(jarvis, id, world); }
        catch (ReflectiveOperationException unavailable) { return null; }
    }

    // Butcher Block: kills adult animals while enough remain, and files the drops in a chest next to it.
    static final int BOTTLE_XP = 7;

    static boolean canBottleXp(boolean sneaking, ItemStack held) {
        return sneaking && held != null && held.getType() == Material.GLASS_BOTTLE && ordinaryResource(held);
    }

    static int bottleCount(int points) {
        return Math.min(64, Math.max(0, points) / BOTTLE_XP);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bottleAtTable(org.bukkit.event.player.PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
            || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.CRAFTING_TABLE
            || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
            || event.useItemInHand() == org.bukkit.event.Event.Result.DENY) return;
        var player = event.getPlayer();
        var inventory = player.getInventory();
        var held = inventory.getItemInMainHand();
        if (!canBottleXp(player.isSneaking(), held)) return;
        event.setCancelled(true);
        int points = player.calculateTotalExperiencePoints();
        if (points < BOTTLE_XP) {
            player.sendMessage("You need 7 XP points to fill a bottle.");
            return;
        }
        var filled = new ItemStack(Material.EXPERIENCE_BOTTLE);
        if (held.getAmount() == 1) inventory.setItemInMainHand(filled);
        else {
            if (!inventory.addItem(filled).isEmpty()) {
                player.sendMessage("Make room for a Bottle o' Enchanting.");
                return;
            }
            inventory.setItemInMainHand(held.asQuantity(held.getAmount() - 1));
        }
        player.setExperienceLevelAndProgress(points - BOTTLE_XP);
    }

    // Collect at birth, before XP can merge with mining or combat orbs.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bottleBirth(org.bukkit.event.entity.EntityBreedEvent event) {
        int count = bottleCount(event.getExperience());
        var at = event.getEntity().getLocation();
        if (count == 0 || !Boolean.TRUE.equals(at.getWorld().getGameRuleValue(org.bukkit.GameRule.DO_MOB_LOOT))) return;
        for (var block : machines) {
            if (!block.getWorld().equals(at.getWorld())
                || Math.abs(block.getX() + .5 - at.getX()) > RADIUS
                || Math.abs(block.getY() + .5 - at.getY()) > RADIUS
                || Math.abs(block.getZ() + .5 - at.getZ()) > RADIUS
                || !loaded(block) || !(block.getState(false) instanceof Barrel barrel)
                || kind(barrel) != Kind.BUTCHER) continue;
            var destination = output(barrel);
            if (destination == null) continue;
            var bottles = new ItemStack(Material.EXPERIENCE_BOTTLE, count);
            if (!MachineOutput.mark(bottles, barrel.getWorld())) return;
            var slots = new Chopblock.Slots(destination);
            if (slots.offer(bottles, count) != 0 || !power.draw(block, Kind.BUTCHER.power)) continue;
            slots.commit();
            event.setExperience(event.getExperience() - count * BOTTLE_XP);
            return;
        }
    }

    private void butcher(Barrel barrel, List<Entity> nearby) {
        collectEggs(barrel, nearby, Kind.BUTCHER);
        var owner = owner(barrel);
        for (var group : groups(nearby).entrySet()) {
            var animals = group.getValue();
            int live = 0, adults = 0;
            Animals victim = null;
            for (var animal : animals) {
                // A second butcher can see an earlier kill during its death animation.
                if (animal.isDead() || animal.getHealth() <= 0) continue;
                live++;
                if (!animal.isAdult() || (animal instanceof Tameable pet && pet.isTamed())
                    || animal instanceof Wolf || !farmable(animal, owner, false)) continue;
                adults++;
                if (victim == null && animal.getLoveModeTicks() == 0) victim = animal;
            }
            if (!butcherAllowed(live, adults)) continue;
            if (victim == null || !outputRoom(barrel, 3) || !power.draw(barrel.getBlock(), Kind.BUTCHER.power)) continue;
            target = victim.getUniqueId();
            captured = new ArrayList<>();
            try { victim.setHealth(0); }
            finally { target = null; }
            var drops = captured;
            captured = new ArrayList<>();
            if (!drops.isEmpty()) deliver(barrel, drops);
            return;
        }
    }

    // Run before the Butcher collects the finished loot at MONITOR.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void goatLoot(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.Goat goat) || !goat.isAdult()
            || goat.hasMetadata("NPC") || goat.getPersistentDataContainer().has(QUEST)
            || !Boolean.TRUE.equals(goat.getWorld().getGameRuleValue(org.bukkit.GameRule.DO_MOB_LOOT))) return;
        addGoatLoot(event.getDrops(), (type, count) -> {
            var item = new ItemStack(type, count);
            MachineOutput.mark(item, goat.getWorld());
            return item;
        });
    }

    static void addGoatLoot(List<ItemStack> drops, java.util.function.BiFunction<Material,Integer,ItemStack> factory) {
        drops.removeIf(i -> (i.getType() == Material.WHITE_WOOL || i.getType() == Material.MUTTON
            || i.getType() == Material.COOKED_MUTTON) && eiId(i) == null);
        drops.add(factory.apply(Material.WHITE_WOOL, 2));
        drops.add(factory.apply(Material.MUTTON, 1));
    }

    /** Collect the finished drops of the animal this machine is killing, so nothing lands on the ground or gives XP. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void death(EntityDeathEvent event) {
        if (target == null || !target.equals(event.getEntity().getUniqueId())) return;
        captured.addAll(event.getDrops());
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // Sandtrout Breeder: Arrakis only, touching a reactor core, eats spice and a lot of core fuel.
    private void trout(Barrel barrel) {
        var block = barrel.getBlock();
        if (!wormPlanet(block.getWorld().getName())) return;
        long young = area(block).stream().filter(e -> e instanceof Frog && e.getPersistentDataContainer().has(MAKER, PersistentDataType.LONG)).count();
        if (young >= TROUT_CAP) return;
        var inventory = MachineDock.inventory(barrel, true);
        if (inventory == null) return;
        int have = 0;
        for (var stack : inventory.getStorageContents()) if ("refined_spice".equals(eiId(stack))) have += stack.getAmount();
        if (have < TROUT_FOOD) return;
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        var core = Bukkit.getPluginManager().getPlugin("DuneCore");
        if (jarvis == null || !jarvis.isEnabled() || core == null || !core.isEnabled()) return;
        try {
            var rng = ThreadLocalRandom.current();
            int x = block.getX() + rng.nextInt(-5, 6), z = block.getZ() + rng.nextInt(-5, 6);
            if (!block.getWorld().isChunkLoaded(x >> 4, z >> 4)) return;
            var at = new org.bukkit.Location(block.getWorld(), x + .5, block.getWorld().getHighestBlockYAt(x, z) + 1, z + .5);
            if (!Boolean.TRUE.equals(jarvis.getClass().getMethod("drawAdjacentCore", Block.class, int.class).invoke(jarvis, block, Kind.TROUT.power))) return;
            if (!Boolean.TRUE.equals(core.getClass().getMethod("breedSandtrout", org.bukkit.Location.class).invoke(core, at))) return;
            int left = TROUT_FOOD;
            for (int slot = 0; slot < inventory.getSize() && left > 0; slot++) {
                var stack = inventory.getItem(slot);
                if (!"refined_spice".equals(eiId(stack))) continue;
                int take = Math.min(left, stack.getAmount());
                inventory.setItem(slot, take == stack.getAmount() ? null : stack.asQuantity(stack.getAmount() - take));
                left -= take;
            }
        } catch (ReflectiveOperationException unavailable) {
            plugin.getLogger().warning("Sandtrout Breeder hooks unavailable: " + unavailable);
        }
    }

    // ---- output -------------------------------------------------------------------------------------------------

    /** A plain chest, trapped chest or barrel touching the machine, else the machine's own barrel. */
    private static Inventory output(Barrel barrel) {
        if (MachineDock.link(barrel) != null) return MachineDock.inventory(barrel, false);
        for (var face : new BlockFace[] {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            var at = barrel.getBlock().getRelative(face);
            if (!loaded(at) || at.getType() != Material.CHEST && at.getType() != Material.TRAPPED_CHEST && at.getType() != Material.BARREL) continue;
            if (at.getState(false) instanceof Container container && container.getPersistentDataContainer().getKeys().isEmpty())
                return container.getInventory();
        }
        return barrel.getInventory();
    }

    private static boolean outputRoom(Barrel barrel, int emptySlots) {
        int free = 0;
        var out = output(barrel);
        if (out == null) return false;
        for (var stack : out.getStorageContents()) if (stack == null || stack.isEmpty()) free++;
        return free >= emptySlots;
    }

    private void deliver(Barrel barrel, List<ItemStack> items) {
        var out = output(barrel);
        if (out == null) out = barrel.getInventory();
        for (var item : items) {
            for (var rest : out.addItem(item).values()) barrel.getWorld().dropItem(barrel.getLocation().add(.5, 1.1, .5), rest);
        }
    }
}
