package com.dunerealms.jarvis;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Sandworm kills can drop a Maker's Tooth; a tooth plus Melange Spice is crafted into a crysknife.
 * The knife binds to its crafter and crumbles if someone else holds it for a while, so theft is useless.
 * Items use the existing {@code dunerealms:item} tag and J.A.R.V.I.S. item metadata.
 */
final class Crysknife implements Listener {
    private static final String TOOTH = "maker_tooth", KNIFE = "crysknife";
    private final JarvisTranslator plugin;
    private final NamespacedKey itemKey = new NamespacedKey("dunerealms", "item");
    private final NamespacedKey ownerKey = new NamespacedKey("dunerealms", "crysknife_owner");
    private final NamespacedKey recipeKey = new NamespacedKey("dunerealms", "crysknife_recipe");
    private final NamespacedKey bodyKey, brainKey;
    private final Map<UUID, Long> heldSince = new HashMap<>();
    private final Random random = new Random();
    private final BukkitTask sweep;

    Crysknife(JarvisTranslator plugin) {
        this.plugin = plugin;
        bodyKey = new NamespacedKey("dunecore", "sandworm_body");
        brainKey = new NamespacedKey("dunecore", "sandworm_brain");
        var recipe = new ShapelessRecipe(recipeKey, knife(null));
        recipe.addIngredient(Material.BONE);
        recipe.addIngredient(Material.ORANGE_DYE);
        plugin.getServer().addRecipe(recipe);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        sweep = plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweepForeignKnives, 100L, 100L);
    }

    void close() { sweep.cancel(); plugin.getServer().removeRecipe(recipeKey); }

    // ---- items ----
    ItemStack tooth() {
        var item = new ItemStack(Material.BONE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Maker's Tooth", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Shed by a dying Shai-Hulud.", NamedTextColor.GRAY),
            Component.text("Fremen shape it with spice into a crysknife.", NamedTextColor.DARK_GRAY)));
        meta.setItemModel(new NamespacedKey("dunerealms", TOOTH));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, TOOTH);
        item.setItemMeta(meta);
        plugin.markCreatedItem(item);
        return item;
    }

    /** A knife with no owner (placeholder, admin give) never crumbles; crafting stamps the crafter. */
    ItemStack knife(UUID owner) {
        var item = new ItemStack(Material.IRON_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Crysknife", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("A milk-white blade, bound to the one who shaped it.", NamedTextColor.GRAY),
            Component.text("It crumbles if another keeps it too long.", NamedTextColor.DARK_GRAY)));
        meta.setItemModel(new NamespacedKey("dunerealms", KNIFE));
        meta.setUnbreakable(true);
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(new NamespacedKey("dunerealms", "crysknife_damage"),
            plugin.getConfig().getDouble("crysknife.attack-bonus", 4.0), AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(new NamespacedKey("dunerealms", "crysknife_speed"),
            -1.8, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        var data = meta.getPersistentDataContainer();
        data.set(itemKey, PersistentDataType.STRING, KNIFE);
        if (owner != null) data.set(ownerKey, PersistentDataType.STRING, owner.toString());
        item.setItemMeta(meta);
        if (owner != null) plugin.markCreatedItem(item);
        return item;
    }

    private String tag(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        if (data.has(new NamespacedKey("dunerealms", "preview_only"))) return null;
        return data.get(itemKey, PersistentDataType.STRING);
    }
    private boolean isKnife(ItemStack item) { return KNIFE.equals(tag(item)); }
    private UUID ownerOf(ItemStack item) {
        String raw = item.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        try { return raw == null ? null : UUID.fromString(raw); } catch (IllegalArgumentException invalid) { return null; }
    }
    private boolean isWorm(Entity e) {
        if (!e.getWorld().getName().equalsIgnoreCase("arrakis")) return false;
        var data = e.getPersistentDataContainer();
        String partner = data.get(e instanceof org.bukkit.entity.Sniffer ? brainKey : bodyKey, PersistentDataType.STRING);
        return (e instanceof org.bukkit.entity.Sniffer || e instanceof org.bukkit.entity.Husk)
            && partner != null && !partner.equals("pending");
    }

    // ---- tooth drop ----
    /** Runs after SandwormMobs has cleared the worm's drops. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onWormDeath(EntityDeathEvent event) {
        if (!isWorm(event.getEntity())) return;
        if (CrysknifeRules.toothDrops(random.nextDouble(), plugin.getConfig().getDouble("crysknife.tooth-chance", 0.15)))
            event.getDrops().add(tooth());
    }

    // ---- crafting: one Maker's Tooth and one Melange Spice, nothing else ----
    private boolean isRecipe(Recipe recipe) {
        return recipe instanceof ShapelessRecipe shapeless && recipeKey.equals(shapeless.getKey());
    }

    private boolean ingredients(ItemStack[] matrix) {
        boolean tooth = false, spice = false;
        for (ItemStack ingredient : matrix) {
            if (ingredient == null || ingredient.getType().isAir()) continue;
            if (!tooth && ingredient.getType() == Material.BONE && TOOTH.equals(tag(ingredient))) tooth = true;
            else if (!spice && ExchangeInventory.saleSpice(ingredient, "guild")) spice = true;
            else return false;
        }
        return tooth && spice;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareItemCraftEvent event) {
        if (!isRecipe(event.getRecipe())) return;
        event.getInventory().setResult(ingredients(event.getInventory().getMatrix())
            ? knife(event.getView().getPlayer().getUniqueId()) : null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (isRecipe(event.getRecipe()) && (!ingredients(event.getInventory().getMatrix())
            || !event.getWhoClicked().getUniqueId().equals(ownerOfResult(event.getCurrentItem())))) event.setCancelled(true);
    }

    private UUID ownerOfResult(ItemStack item) {
        return isKnife(item) ? ownerOf(item) : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (isRecipe(event.getRecipe())) event.setCancelled(true);
    }

    // ---- worm bonus ----
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !isWorm(event.getEntity())) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!isKnife(held)) return;
        event.setDamage(CrysknifeRules.wormDamage(event.getDamage(), plugin.getConfig().getDouble("crysknife.worm-damage-multiplier", 1.5)));
    }

    // ---- binding: foreign knives crumble ----
    private void sweepForeignKnives() {
        long now = System.currentTimeMillis(), grace = plugin.getConfig().getLong("crysknife.crumble-seconds", 180) * 1000L;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            boolean foreign = false;
            ItemStack[] contents = player.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                ItemStack item = contents[i];
                if (!isKnife(item)) continue;
                UUID owner = ownerOf(item);
                if (owner == null || owner.equals(player.getUniqueId())) continue;
                foreign = true;
                if (CrysknifeRules.crumbleDue(heldSince.get(player.getUniqueId()), now, grace)) {
                    player.getInventory().setItem(i, null);
                    player.sendMessage(Component.text("The crysknife crumbles to dust in hands that did not shape it.", NamedTextColor.GRAY));
                }
            }
            if (foreign) heldSince.putIfAbsent(player.getUniqueId(), now); else heldSince.remove(player.getUniqueId());
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { heldSince.remove(event.getPlayer().getUniqueId()); }
}
