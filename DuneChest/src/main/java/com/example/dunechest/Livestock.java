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

    static final int BREED_CAP = 32, BUTCHER_FLOOR = 16, RADIUS = 16, TROUT_CAP = 10, TROUT_FOOD = 8, MILK_PER_CYCLE = 4,
        MILK_COOLDOWN = 600;
    static final double CREAM_CHANCE = 0.25;
    static final Set<String> WORM_WORLDS = Set.of("arrakis", "salusa_secundus");

    private static final NamespacedKey KIND = new NamespacedKey("dunetekkit", "livestock");
    private static final NamespacedKey OWNER = new NamespacedKey("dunetekkit", "livestock_owner");
    private static final NamespacedKey MILKED = new NamespacedKey("dunetekkit", "milked_until");
    private static final NamespacedKey EI = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey DEER = new NamespacedKey("dunerealms", "ordos_deer");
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

    /** The butcher works only while at least {@link #BUTCHER_FLOOR} animals would remain afterwards. */
    static boolean butcherAllowed(int count) { return count - 1 >= BUTCHER_FLOOR; }

    static boolean wormPlanet(String world) { return WORM_WORLDS.contains(world); }

    /** Species key: custom animals are told apart from the vanilla animal they are built on. */
    static String species(Entity entity) {
        var tags = entity.getPersistentDataContainer();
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
        recipe(Kind.TROUT, new String[] {"DND", "EKE", "NRN"}, Map.of('D', Material.DIAMOND_BLOCK, 'N', Material.NETHERITE_INGOT,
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
    }

    /** The bucket recipe takes only genuine Milk Bottles, not honey, cream or any other bottle. */
    @EventHandler
    public void prepare(PrepareItemCraftEvent event) {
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

    private static Kind kind(Barrel barrel) { return Kind.of(barrel.getPersistentDataContainer().get(KIND, PersistentDataType.STRING)); }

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
            event.getPlayer().sendMessage("The Sandtrout Breeder works only on worm planets (Arrakis and Salusa Secundus).");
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
            if (loaded(block) && block.getState(false) instanceof Barrel placed && kind(placed) != null) track(placed);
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
                case BREEDER -> breed(barrel);
                case MILK -> milk(barrel);
                case BUTCHER -> butcher(barrel);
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
        return CUSTOM.contains(species) || animal.customName() == null;
    }

    private static Map<String, List<Animals>> groups(List<Entity> entities) {
        var groups = new LinkedHashMap<String, List<Animals>>();
        for (var entity : entities)
            if (entity instanceof Animals animal && animal.isValid()) groups.computeIfAbsent(species(animal), k -> new ArrayList<>()).add(animal);
        return groups;
    }

    // Animal Breeder: food in the barrel, two adults of the same species per cycle.
    private void breed(Barrel barrel) {
        var inventory = barrel.getInventory();
        var owner = owner(barrel);
        for (var group : groups(area(barrel.getBlock())).entrySet()) {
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
            var leftover = containerAfter(stack);
            inventory.setItem(slot, stack.getAmount() == 2 ? null : stack.asQuantity(stack.getAmount() - 2));
            if (leftover != null) inventory.addItem(leftover.asQuantity(2)).values().forEach(rest -> barrel.getWorld().dropItem(barrel.getLocation().add(.5, 1, .5), rest));
            pair(ready.get(0), ready.get(1), species);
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

    // Milk Station: glass bottles in, Milk Bottles out, sometimes Cream as well.
    private void milk(Barrel barrel) {
        var inventory = barrel.getInventory();
        var world = barrel.getWorld();
        long now = world.getFullTime();
        var cows = new ArrayList<Cow>();
        for (var entity : area(barrel.getBlock()))
            if (entity instanceof Cow cow && cow.isAdult() && cow.customName() == null && !protectedMob(cow)
                && cow.getPersistentDataContainer().getOrDefault(MILKED, PersistentDataType.LONG, 0L) <= now) cows.add(cow);
        if (cows.isEmpty()) return;
        int bottles = 0;
        for (var stack : inventory.getStorageContents()) if (stack != null && stack.getType() == Material.GLASS_BOTTLE && !stack.hasItemMeta()) bottles += stack.getAmount();
        int made = Math.min(Math.min(cows.size(), bottles), MILK_PER_CYCLE);
        if (made <= 0 || !outputRoom(barrel, 2) || !power.draw(barrel.getBlock(), Kind.MILK.power)) return;
        var output = new ArrayList<ItemStack>();
        for (int i = 0; i < made; i++) {
            var milk = regionalItem("milk_bottle", world);
            if (milk == null) { plugin.getLogger().warning("Milk Station: the milk_bottle item is not defined on this server."); return; }
            output.add(milk);
            if (ThreadLocalRandom.current().nextDouble() < CREAM_CHANCE) {
                var cream = regionalItem("cream", world);
                if (cream != null) output.add(cream);
            }
        }
        removeBottles(inventory, made);
        for (int i = 0; i < made; i++) cows.get(i).getPersistentDataContainer().set(MILKED, PersistentDataType.LONG, now + MILK_COOLDOWN);
        deliver(barrel, output);
    }

    private static void removeBottles(Inventory inventory, int count) {
        for (int slot = 0; slot < inventory.getSize() && count > 0; slot++) {
            var stack = inventory.getItem(slot);
            if (stack == null || stack.getType() != Material.GLASS_BOTTLE || stack.hasItemMeta()) continue;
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
    private void butcher(Barrel barrel) {
        var owner = owner(barrel);
        for (var group : groups(area(barrel.getBlock())).entrySet()) {
            var animals = group.getValue();
            if (!butcherAllowed(animals.size())) continue;
            var victim = animals.stream().filter(a -> a.isAdult() && !(a instanceof Tameable pet && pet.isTamed()) && !(a instanceof Wolf)
                && farmable(a, owner, false) && species(a).equals(group.getKey())).findFirst().orElse(null);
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

    /** Collect the finished drops of the animal this machine is killing, so nothing lands on the ground or gives XP. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void death(EntityDeathEvent event) {
        if (target == null || !target.equals(event.getEntity().getUniqueId())) return;
        captured.addAll(event.getDrops());
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // Sandtrout Breeder: worm planets only, touching a reactor core, eats spice and a lot of core fuel.
    private void trout(Barrel barrel) {
        var block = barrel.getBlock();
        if (!wormPlanet(block.getWorld().getName())) return;
        long young = area(block).stream().filter(e -> e instanceof Frog && e.getPersistentDataContainer().has(MAKER, PersistentDataType.LONG)).count();
        if (young >= TROUT_CAP) return;
        var inventory = barrel.getInventory();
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
        for (var stack : output(barrel).getStorageContents()) if (stack == null || stack.isEmpty()) free++;
        return free >= emptySlots;
    }

    private void deliver(Barrel barrel, List<ItemStack> items) {
        var out = output(barrel);
        for (var item : items) {
            for (var rest : out.addItem(item).values()) barrel.getWorld().dropItem(barrel.getLocation().add(.5, 1.1, .5), rest);
        }
    }
}
