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

/** Crafting and persisted fuel metering for the two planetary reactor types. */
final class FusionFuel implements Listener {
    private static final String GEMS = "precious_gems";
    private static final String FUEL_ROD = "fuel_rod";
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "fusion_fuel");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final int TICKS_PER_ROD = 6_000;

    enum Kind {
        GIEDI("giedi_prime", "uranium_rod", "Uranium Rod", Material.BLAZE_ROD, 4_000),
        ORDOS("sigma_draconis_iv", "fusion_rod", "Fusion Rod", Material.ECHO_SHARD, 3_000);

        final String world;
        final String id;
        final String label;
        final Material material;
        final int powerPerTick;
        final NamespacedKey recipe;
        final NamespacedKey remaining;

        Kind(String world, String id, String label, Material material, int powerPerTick) {
            this.world = world;
            this.id = id;
            this.label = label;
            this.material = material;
            this.powerPerTick = powerPerTick;
            recipe = new NamespacedKey("dunerealms", id);
            remaining = new NamespacedKey("dunerealms", id + "_remaining_charge");
        }

        boolean allowed(World candidate) {
            return candidate.getEnvironment() == World.Environment.NORMAL && world.equals(candidate.getName());
        }

        ItemStack item() {
            var stack = new ItemStack(material);
            stack.editMeta(meta -> {
                meta.displayName(Component.text(label));
                meta.lore(List.of(Component.text("Generates up to " + powerPerTick + " power per tick for 5 minutes.")));
                meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/" + id));
                meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
            });
            ItemOrigin.created(stack, world);
            return stack;
        }

        int chargePerTick() { return powerPerTick / RenewablePower.COAL_POWER_PER_TICK; }
    }

    private FusionFuel() {}

    static void register(Plugin plugin, RegionalCooking cooking) {
        if (cooking.product(GEMS) == null) return;
        var gems = new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, GEMS));
        if (cooking.product(FUEL_ROD) != null)
            register(Kind.GIEDI, gems, new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, FUEL_ROD)));
        register(Kind.ORDOS, gems, cooking.craftIngredient(Material.PACKED_ICE, null, Kind.ORDOS.world).choice());
        Bukkit.getPluginManager().registerEvents(new FusionFuel(), plugin);
    }

    private static void register(Kind kind, RecipeChoice gems, RecipeChoice second) {
        var recipe = new ShapelessRecipe(kind.recipe, kind.item());
        recipe.addIngredient(gems);
        recipe.addIngredient(second);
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
        if (stack == null || stack.isEmpty() || stack.getType() != kind.material || !stack.hasItemMeta()) return false;
        var data = stack.getItemMeta().getPersistentDataContainer();
        return !data.has(PREVIEW) && kind.id.equals(data.get(ID, PersistentDataType.STRING));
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
