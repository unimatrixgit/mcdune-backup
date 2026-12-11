package com.dunerealms.jarvis;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Crafting and persisted fuel metering for the Reactor Core. */
final class FusionFuel implements Listener {
    private static final String GEMS = "precious_gems";
    private static final String FUEL_ROD = "fuel_rod";
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "fusion_fuel");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final int TICKS_PER_ROD = 6_000;

    enum Kind {
        GIEDI("giedi_prime", "uranium_rod", "Uranium Rod", Material.BLAZE_ROD),
        ORDOS("sigma_draconis_iv", "fusion_rod", "Cold Fusion Rod", Material.ECHO_SHARD),
        WATER("caladan", "heavy_water_power_cell", "Heavy Water Power Cell", Material.PRISMARINE_CRYSTALS),
        ARRAKIS("arrakis", "spice", "Melange Spice", Material.ORANGE_DYE),
        SALUSA("salusa_secundus", "light_spice", "Light Spice", Material.YELLOW_DYE);

        final String world;
        final String id;
        final String label;
        final Material material;
        final NamespacedKey recipe;
        final NamespacedKey remaining;

        Kind(String world, String id, String label, Material material) {
            this.world = world;
            this.id = id;
            this.label = label;
            this.material = material;
            recipe = new NamespacedKey("dunerealms", id);
            remaining = new NamespacedKey("dunerealms", id + "_remaining_charge");
        }

        boolean allowed(World candidate) {
            return candidate.getEnvironment() == World.Environment.NORMAL
                && (world.equals(candidate.getName()) || this == WATER && candidate.getName().equals("kaitain"));
        }

        ItemStack item() {
            var stack = new ItemStack(material);
            stack.editMeta(meta -> {
                meta.displayName(Component.text(label));
                meta.lore(List.of(Component.text("Generates up to " + POWER_PER_TICK + " power per tick for 5 minutes.")));
                meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/" + id));
                meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
            });
            ItemOrigin.created(stack, world);
            return stack;
        }

        int chargePerTick() { return POWER_PER_TICK / RenewablePower.COAL_POWER_PER_TICK; }
    }

    static final int POWER_PER_TICK = 400 * RenewablePower.SOLAR_POWER_PER_TICK;

    private FusionFuel() {}

    static Kind forWorld(World world) {
        for (var kind : Kind.values()) if (kind.allowed(world)) return kind;
        return null;
    }

    static void register(Plugin plugin, RegionalCooking cooking) {
        if (cooking.product(GEMS) != null) {
            var gems = new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, GEMS));
            if (cooking.product(FUEL_ROD) != null)
                register(Kind.GIEDI, gems, new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, FUEL_ROD)));
            register(Kind.ORDOS, gems, cooking.craftIngredient(Material.PACKED_ICE, null, Kind.ORDOS.world).choice());
        }
        if (cooking.product("sea_salt") != null) {
            var salt = new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "sea_salt"));
            register(Kind.WATER, new RecipeChoice.MaterialChoice(Material.WATER_BUCKET), salt,
                new RecipeChoice.MaterialChoice(Material.IRON_INGOT));
        }
        Bukkit.getPluginManager().registerEvents(new FusionFuel(), plugin);
    }

    private static void register(Kind kind, RecipeChoice... ingredients) {
        var recipe = new ShapelessRecipe(kind.recipe, kind.item());
        for (var ingredient : ingredients) recipe.addIngredient(ingredient);
        Bukkit.addRecipe(recipe);
    }

    private static Kind kind(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed)) return null;
        for (var kind : Kind.values()) if (kind.recipe.equals(keyed.getKey())) return kind;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent event) {
        var kind = kind(event.getRecipe());
        if (kind != null && !kind.allowed(event.getView().getPlayer().getWorld())) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        var kind = kind(event.getRecipe());
        if (kind != null && !kind.allowed(event.getWhoClicked().getWorld())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CrafterCraftEvent event) {
        var kind = kind(event.getRecipe());
        if (kind != null && !kind.allowed(event.getBlock().getWorld())) event.setCancelled(true);
    }

    private static boolean genuine(Kind kind, ItemStack stack) {
        if (kind == Kind.ARRAKIS) return ExchangeInventory.rawSpice(stack);
        if (kind == Kind.SALUSA) return ExchangeInventory.saleSpice(stack, "light");
        if (stack == null || stack.isEmpty() || stack.getType() != kind.material || !stack.hasItemMeta()) return false;
        var data = stack.getItemMeta().getPersistentDataContainer();
        return !data.has(PREVIEW) && kind.id.equals(data.get(ID, PersistentDataType.STRING));
    }

    static int available(Barrel reactor, Kind kind, int limit) {
        var data = reactor.getPersistentDataContainer();
        int remaining = data.getOrDefault(kind.remaining, PersistentDataType.INTEGER, 0);
        if (remaining > 0) return Math.min(remaining, limit);
        for (var item : reactor.getInventory().getStorageContents())
            if (genuine(kind, item)) return Math.min(limit, TICKS_PER_ROD * kind.chargePerTick());
        return 0;
    }

    /** Take one shared source budget, in BatBox charge units. Idle or full networks burn no fuel. */
    static int generate(Barrel reactor, Kind kind, int ticks, int availableCapacity) {
        if (ticks <= 0 || availableCapacity <= 0 || !kind.allowed(reactor.getWorld())) return 0;
        var inventory = reactor.getInventory();
        var data = reactor.getPersistentDataContainer();
        int fullRod = TICKS_PER_ROD * kind.chargePerTick();
        Integer prior = data.get(kind.remaining, PersistentDataType.INTEGER);
        int remaining = prior == null ? 0 : Math.max(0, Math.min(fullRod, prior));
        int fuelSlot = -1;
        ItemStack fuel = null;
        if (remaining == 0) {
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                var candidate = inventory.getItem(slot);
                if (!genuine(kind, candidate)) continue;
                fuelSlot = slot;
                fuel = candidate.clone();
                break;
            }
            if (fuel == null) return 0;
            remaining = fullRod;
        }

        int produced = (int) Math.min(Math.min((long) ticks * kind.chargePerTick(), availableCapacity), remaining);
        if (fuel != null) inventory.setItem(fuelSlot, fuel.getAmount() == 1 ? null : fuel.asQuantity(fuel.getAmount() - 1));
        if (remaining == produced) data.remove(kind.remaining);
        else data.set(kind.remaining, PersistentDataType.INTEGER, remaining - produced);
        if (reactor.update(false, false)) return produced;

        if (prior == null) data.remove(kind.remaining);
        else data.set(kind.remaining, PersistentDataType.INTEGER, prior);
        if (fuel != null) inventory.setItem(fuelSlot, fuel);
        return 0;
    }
}
