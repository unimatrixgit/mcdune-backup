package com.dunerealms.jarvis;

import io.papermc.paper.potion.PotionMix;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class CoffeeBrewing implements Listener {
    static final Set<String> WORLDS = Set.of("caladan", "kaitain");
    private static final NamespacedKey BREWER = new NamespacedKey("dunerealms", "coffee_brewer");
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<Location, ItemDisplay> displays = new HashMap<>();
    private final ArrayDeque<Chunk> chunks = new ArrayDeque<>();
    private static CoffeeBrewing active;
    private final List<RecipeChoice.ExactChoice> drinks = new ArrayList<>();
    private final List<BrewStep> steps = new ArrayList<>();
    private record BrewStep(RecipeChoice base, RecipeChoice ingredient, ItemStack result) {}
    private final RecipeChoice.ExactChoice brewerItem;

    static void start(Plugin plugin, RegionalCooking cooking, String server) {
        if (WORLDS.contains(server) && cooking.product("coffee_brewer") != null)
            active = new CoffeeBrewing(plugin, cooking, server);
    }

    private CoffeeBrewing(Plugin plugin, RegionalCooking cooking, String server) {
        this.plugin = plugin;
        this.cooking = cooking;
        brewerItem = new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "coffee_brewer"));
        for (var recipe : cooking.brews()) {
            var output = cooking.item(recipe.id());
            drinks.add(new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, recipe.id())));
            if (!server.equals(recipe.world())) continue;
            var inputs = recipe.inputs();
            if (inputs.size() != 2 || inputs.stream().anyMatch(input -> input.amount() != 1)
                || !isBottle(inputs.get(0).id()))
                throw new IllegalArgumentException("Coffee brew steps take one bottle and one ingredient: " + recipe.id());
            RecipeChoice bottle = choice(inputs.get(0).id());
            var base = PotionMix.createPredicateChoice(item -> item != null && item.getAmount() == 1 && bottle.test(item));
            var ingredient = choice(inputs.get(1).id());
            Bukkit.getPotionBrewer().addPotionMix(new PotionMix(new NamespacedKey("dunerealms", recipe.id()), output, base, ingredient));
            steps.add(new BrewStep(base, ingredient, output));
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (World world : Bukkit.getWorlds()) if (allowed(world)) chunks.addAll(List.of(world.getLoadedChunks()));
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateDisplays, 1, 10);
        plugin.getLogger().info("Culinary coffee brewer ready on " + server);
    }

    @EventHandler
    public void load(ChunkLoadEvent event) {
        if (allowed(event.getWorld())) chunks.add(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        chunks.remove(chunk);
        displays.entrySet().removeIf(entry -> {
            Location location = entry.getKey();
            if (location.getWorld() != chunk.getWorld() || location.getBlockX() >> 4 != chunk.getX()
                || location.getBlockZ() >> 4 != chunk.getZ()) return false;
            entry.getValue().remove();
            return true;
        });
    }

    private void updateDisplays() {
        for (int i = 0; i < 2 && !chunks.isEmpty(); i++) {
            Chunk chunk = chunks.removeFirst();
            if (!chunk.isLoaded()) continue;
            for (var tile : chunk.getTileEntities()) if (tile instanceof BrewingStand stand && marked(stand))
                render(stand.getLocation());
        }
        displays.entrySet().removeIf(entry -> {
            Location location = entry.getKey();
            if (location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                && location.getBlock().getState() instanceof BrewingStand stand && marked(stand)) return false;
            entry.getValue().remove();
            return true;
        });
    }

    private void render(Location location) {
        if (displays.containsKey(location)
            || !(location.getBlock().getState() instanceof BrewingStand stand) || !marked(stand)) return;
        displays.put(location, location.getWorld().spawn(location.clone().add(.5, .5, .5), ItemDisplay.class, display -> {
            display.setItemStack(cooking.item("coffee_brewer").asOne());
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setBrightness(new org.bukkit.entity.Display.Brightness(11, 0));
            display.setPersistent(false);
            display.setViewRange(.6f);
        }));
    }

    private static boolean lightSpice(ItemStack item) {
        if (item == null || item.isEmpty() || item.getType() != Material.YELLOW_DYE || !item.hasItemMeta()) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        return !data.has(new NamespacedKey("dunerealms", "preview_only")) && !data.has(RegionalFoodItem.ENGINE_ID)
            && "light_spice".equals(data.get(new NamespacedKey("dunerealms", "item"), PersistentDataType.STRING))
            && "salusa_secundus".equals(data.get(ItemOrigin.WORLD, PersistentDataType.STRING))
            && Byte.valueOf((byte) 1).equals(data.get(new NamespacedKey("dunerealms", "salusa_light_spice"), PersistentDataType.BYTE));
    }

    private boolean isBottle(String id) {
        if (id.equals("minecraft:potion")) return true;
        var product = cooking.product(id);
        return product != null && product.material() == Material.POTION && product.station().equals("brew");
    }

    private RecipeChoice choice(String id) {
        if (id.equals("minecraft:potion")) return PotionMix.createPredicateChoice(RegionalCooking::plainWater);
        if (id.equals("light_spice")) return PotionMix.createPredicateChoice(CoffeeBrewing::lightSpice);
        if (id.equals("spice")) {
            var spice = new RegionalFoodStations.Ingredient(new RecipeChoice.MaterialChoice(Material.ORANGE_DYE), id, null);
            return PotionMix.createPredicateChoice(spice::matches);
        }
        if (id.startsWith("minecraft:")) {
            var material = Material.valueOf(id.substring("minecraft:".length()).toUpperCase(Locale.ROOT));
            var ingredient = new RegionalFoodStations.Ingredient(new RecipeChoice.MaterialChoice(material), null, null);
            return PotionMix.createPredicateChoice(ingredient::matches);
        }
        return new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, id));
    }

    private static boolean allowed(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && WORLDS.contains(world.getName());
    }

    private static boolean marked(BrewingStand stand) {
        return stand.getPersistentDataContainer().has(BREWER, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void limitPlacement(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() == Material.BREWING_STAND && brewerItem.test(event.getItemInHand())
            && !allowed(event.getBlockPlaced().getWorld())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (!(event.getBlockPlaced().getState() instanceof BrewingStand stand) || !brewerItem.test(event.getItemInHand())
            || !allowed(stand.getWorld()) || !event.canBuild()) return;
        stand.getPersistentDataContainer().set(BREWER, PersistentDataType.BYTE, (byte) 1);
        if (stand.update(false, false)) Bukkit.getScheduler().runTask(plugin, () -> render(stand.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void remove(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof BrewingStand stand) || !marked(stand)) return;
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.BREWING_STAND) {
                drop.setItemStack(cooking.item("coffee_brewer", stand.getWorld().getName()));
                break;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void standardFuel(BrewingStandFuelEvent event) {
        if (event.getBlock().getState() instanceof BrewingStand stand && marked(stand)) event.setCancelled(true);
    }

    static boolean acceptsFuel(Material material) {
        return material != Material.BLAZE_POWDER && (material.isFuel() || Tag.LEAVES.isTagged(material));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void addFuel(PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        var player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || !player.isSneaking() || block == null || block.getType() != Material.BREWING_STAND
            || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY
            || !allowed(block.getWorld()) || !(block.getState() instanceof BrewingStand stand) || !marked(stand)) return;
        var held = player.getInventory().getItemInMainHand();
        if (held.isEmpty() || !acceptsFuel(held.getType()) || stand.getFuelLevel() > 0) return;
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        var tags = held.getItemMeta().getPersistentDataContainer();
        if (tags.has(RegionalFoodItem.ENGINE_ID) || tags.has(RegionalFoodItem.FOOD_ID)
            || tags.has(new NamespacedKey("dunerealms", "preview_only"))) return;
        event.setCancelled(true);
        stand.setFuelLevel(held.getType() == Material.LAVA_BUCKET ? 20
            : held.getType() == Material.COAL || held.getType() == Material.CHARCOAL ? 8 : 1);
        if (!stand.update(false, false) || player.getGameMode() == GameMode.CREATIVE) return;
        ItemStack replacement = held.getType() == Material.LAVA_BUCKET ? new ItemStack(Material.BUCKET)
            : held.getAmount() > 1 ? held.asQuantity(held.getAmount() - 1) : null;
        player.getInventory().setItemInMainHand(replacement);
    }

    static boolean authorized(BrewEvent event) {
        return active != null && active.approvedBrew(event);
    }

    private boolean approvedBrew(BrewEvent event) {
        if (!(event.getBlock().getState() instanceof BrewingStand stand) || !marked(stand) || !allowed(stand.getWorld()))
            return false;
        int brewed = 0;
        int melange = 0;
        var ingredient = event.getContents().getIngredient();
        if (ingredient == null || ingredient.isEmpty()) return false;
        for (int slot = 0; slot < event.getResults().size(); slot++) {
            var result = event.getResults().get(slot);
            var prior = event.getContents().getItem(slot);
            if (result == null || result.isEmpty() || result.isSimilar(prior)) continue;
            if (prior == null || steps.stream().noneMatch(step -> step.base().test(prior)
                && step.ingredient().test(ingredient) && step.result().isSimilar(result))) return false;
            brewed++;
            if (result.isSimilar(cooking.item("melange_espresso"))) melange++;
        }
        return brewed > 0 && melange <= 1;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void brew(BrewEvent event) {
        if (approvedBrew(event)) return;
        if (event.getBlock().getState() instanceof BrewingStand stand && marked(stand)
            || event.getResults().stream().anyMatch(result -> result != null && !result.isEmpty()
                && drinks.stream().anyMatch(drink -> drink.test(result)))) event.setCancelled(true);
    }
}
