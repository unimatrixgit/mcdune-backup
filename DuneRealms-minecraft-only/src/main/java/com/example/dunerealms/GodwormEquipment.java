package com.example.dunerealms;

import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

final class GodwormEquipment implements Listener {
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "godworm_equipment");
    private static final NamespacedKey STILLSUIT = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final NamespacedKey ARMOR_ASSET = new NamespacedKey("dunerealms", "godworm");
    private static final NamespacedKey WINGED_ASSET = new NamespacedKey("dunerealms", "godworm_stillsuit");
    private static final String SCUTE = "worm_scute";
    private static final NamespacedKey SET_HEALTH = new NamespacedKey("dunerealms", "godworm_emperor_set_health");
    private static final AttributeModifier HEALTH_MODIFIER =
        new AttributeModifier(SET_HEALTH, 10.0, AttributeModifier.Operation.ADD_NUMBER);
    private static final int CHECK_INTERVAL = 10;
    private static final int EFFECT_TICKS = 30;
    private static final List<PotionEffectType> EFFECTS = List.of(PotionEffectType.HASTE, PotionEffectType.SPEED);

    private record AppliedEffect(UUID playerId, PotionEffectType type) {}
    private static GodwormEquipment active;
    private BukkitTask ticker;
    private final Set<AppliedEffect> effects = new HashSet<>();
    private final Set<AppliedEffect> applying = new HashSet<>();

    private enum Piece {
        HELMET("godworm_helmet", "Godworm Emperor Helmet", Material.NETHERITE_HELMET, EquipmentSlot.HEAD, "SSS", "S S"),
        CHEST("godworm_chestplate", "Godworm Emperor Chestplate", Material.NETHERITE_CHESTPLATE,
            EquipmentSlot.CHEST, "S S", "SSS", "SSS"),
        LEGGINGS("godworm_leggings", "Godworm Emperor Leggings", Material.NETHERITE_LEGGINGS,
            EquipmentSlot.LEGS, "SSS", "S S", "S S"),
        BOOTS("godworm_boots", "Godworm Emperor Boots", Material.NETHERITE_BOOTS, EquipmentSlot.FEET, "S S", "S S"),
        WINGED("godworm_stillsuit", "Winged Godworm Emperor Stillsuit", Material.NETHERITE_CHESTPLATE, EquipmentSlot.CHEST);

        final String id;
        final String label;
        final Material material;
        final EquipmentSlot slot;
        final String[] shape;

        Piece(String id, String label, Material material, EquipmentSlot slot, String... shape) {
            this.id = id;
            this.label = label;
            this.material = material;
            this.slot = slot;
            this.shape = shape;
        }
    }

    private GodwormEquipment() {}

    static void start(Plugin plugin) {
        var scute = new RecipeChoice.ExactChoice(scutes(1));
        for (var piece : Piece.values()) {
            if (piece == Piece.WINGED) continue;
            var recipe = new ShapedRecipe(recipeKey(piece), item(piece)).shape(piece.shape);
            recipe.setIngredient('S', scute);
            register(plugin, recipe);
        }
        var merge = new ShapelessRecipe(recipeKey(Piece.WINGED), item(Piece.WINGED));
        merge.addIngredient(new RecipeChoice.ExactChoice(item(Piece.CHEST)));
        merge.addIngredient(new RecipeChoice.ExactChoice(new ItemStack(Material.ELYTRA)));
        register(plugin, merge);
        var bonus = new GodwormEquipment();
        active = bonus;
        Bukkit.getPluginManager().registerEvents(bonus, plugin);
        bonus.ticker = Bukkit.getScheduler().runTaskTimer(plugin,
            () -> Bukkit.getOnlinePlayers().forEach(bonus::refresh), 1L, CHECK_INTERVAL);
    }

    static void stop() {
        var current = active;
        if (current == null) return;
        active = null;
        current.ticker.cancel();
        Bukkit.getOnlinePlayers().forEach(current::removeBonuses);
        HandlerList.unregisterAll(current);
        for (var piece : Piece.values()) Bukkit.removeRecipe(recipeKey(piece));
    }

    static ItemStack scutes(int amount) {
        var result = new ItemStack(Material.ARMADILLO_SCUTE, amount);
        result.editMeta(meta -> {
            meta.displayName(Component.text("Godworm Scute"));
            meta.setItemModel(model(SCUTE));
            meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, SCUTE);
        });
        return result;
    }

    static List<Player> wormTargets(List<Player> candidates) {
        return candidates.stream().filter(player -> !wearing(player)).toList();
    }

    static boolean wearing(Player player) {
        var inventory = player.getInventory();
        var chest = inventory.getChestplate();
        return genuine(inventory.getHelmet(), Piece.HELMET)
            && (genuine(chest, Piece.CHEST) || genuine(chest, Piece.WINGED))
            && genuine(inventory.getLeggings(), Piece.LEGGINGS)
            && genuine(inventory.getBoots(), Piece.BOOTS);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void equipmentChanged(EntityEquipmentChangedEvent event) {
        if (event.getEntity() instanceof Player player && event.getEquipmentChanges().keySet().stream()
            .anyMatch(slot -> slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST
                || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET)) refresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void potionChanged(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        var applied = new AppliedEffect(player.getUniqueId(), event.getModifiedType());
        if (!applying.contains(applied) && (event.getNewEffect() == null || event.isOverride())) {
            effects.remove(applied);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) { removeBonuses(event.getPlayer()); }

    private void refresh(Player player) {
        if (player.isDead() || !wearing(player)) {
            removeBonuses(player);
            return;
        }
        var health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && health.getModifier(SET_HEALTH) == null) health.addTransientModifier(HEALTH_MODIFIER);
        for (var type : EFFECTS) refreshEffect(player, type);
    }

    private void refreshEffect(Player player, PotionEffectType type) {
        var applied = new AppliedEffect(player.getUniqueId(), type);
        var current = player.getPotionEffect(type);
        // Keep independently supplied effects at every strength and duration.
        if (current != null && (current.getAmplifier() != 0 || !effects.contains(applied)
            || current.getDuration() > CHECK_INTERVAL + 1)) return;
        applying.add(applied);
        try {
            if (player.addPotionEffect(new PotionEffect(type, EFFECT_TICKS, 0, true, false, true))) effects.add(applied);
        } finally {
            applying.remove(applied);
        }
    }

    private void removeBonuses(Player player) {
        var health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && health.getModifier(SET_HEALTH) != null) {
            health.removeModifier(SET_HEALTH);
            if (!player.isDead() && player.getHealth() > health.getValue()) player.setHealth(health.getValue());
        }
        for (var type : EFFECTS) {
            if (!effects.remove(new AppliedEffect(player.getUniqueId(), type))) continue;
            var current = player.getPotionEffect(type);
            if (current != null && current.getAmplifier() == 0) player.removePotionEffect(type);
        }
    }

    private static boolean genuine(ItemStack item, Piece piece) {
        if (item == null || item.getType() != piece.material || !item.hasItemMeta()) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        return !data.has(PREVIEW) && piece.id.equals(data.get(ID, PersistentDataType.STRING));
    }

    private static ItemStack item(Piece piece) {
        var result = new ItemStack(piece.material);
        result.editMeta(meta -> {
            meta.displayName(Component.text(piece.label));
            meta.setItemModel(model(piece.id));
            var equipment = meta.getEquippable();
            equipment.setSlot(piece.slot);
            equipment.setModel(piece == Piece.WINGED ? WINGED_ASSET : ARMOR_ASSET);
            meta.setEquippable(equipment);
            if (piece == Piece.WINGED) meta.setGlider(true);
            meta.lore(List.of(Component.text("Full set: +5 hearts, Haste I and Speed I."),
                Component.text("Full set muffles your vibrations on Arrakis.")));
            var tags = meta.getPersistentDataContainer();
            tags.set(ID, PersistentDataType.STRING, piece.id);
            tags.set(STILLSUIT, PersistentDataType.STRING, "stillsuit");
        });
        return result;
    }

    private static NamespacedKey recipeKey(Piece piece) { return new NamespacedKey("dunerealms", piece.id); }

    private static NamespacedKey model(String id) { return new NamespacedKey("dunerealms", "tekkit/" + id); }

    private static void register(Plugin plugin, org.bukkit.inventory.Recipe recipe) {
        if (!Bukkit.addRecipe(recipe)) plugin.getLogger().warning("A Godworm equipment recipe could not be registered.");
    }
}
