package com.example.dunechest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Furnace;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class PersonalShield implements Listener {
    private static final NamespacedKey SHIELD = new NamespacedKey("dunetekkit", "personal_shield");
    private static final NamespacedKey HITS = new NamespacedKey("dunetekkit", "shield_hits");
    private static final NamespacedKey BATBOX = new NamespacedKey("dunerealms", "batbox");
    private static final NamespacedKey COAL = new NamespacedKey("dunerealms", "batbox_charge");
    private static final NamespacedKey RESERVE = new NamespacedKey("dunerealms", "batbox_renewable_reserve");
    private static final int CAPACITY = 10;
    private static final int TICKS_PER_HIT = 200;

    private final Map<UUID,BossBar> bars = new HashMap<>();

    void start(Plugin plugin) {
        var stack = new ItemStack(Material.ECHO_SHARD);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Personal Shield"));
            meta.lore(java.util.List.of(Component.text("Equip in your off hand. Recharge at a BatBox.")));
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(SHIELD, PersistentDataType.BYTE, (byte) 1);
        });
        var recipe = new ShapedRecipe(SHIELD, stack);
        recipe.shape("CRC", "ASA", "CRC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('A', Material.AMETHYST_SHARD);
        recipe.setIngredient('S', Material.ECHO_SHARD);
        Bukkit.addRecipe(recipe);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::refresh), 5, 5);
    }

    void stop() {
        Bukkit.removeRecipe(SHIELD);
        bars.values().forEach(BossBar::removeAll);
        bars.clear();
    }

    private static boolean shield(ItemStack item) {
        return item != null && item.getType() == Material.ECHO_SHARD && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(SHIELD, PersistentDataType.BYTE);
    }

    private static int hits(ItemStack item) {
        return Math.clamp(item.getItemMeta().getPersistentDataContainer().getOrDefault(HITS, PersistentDataType.INTEGER, 0), 0, CAPACITY);
    }

    private static void setHits(Player player, EquipmentSlot slot, ItemStack shield, int hits) {
        shield.editMeta(meta -> meta.getPersistentDataContainer().set(HITS, PersistentDataType.INTEGER, hits));
        player.getInventory().setItem(slot, shield);
    }

    private void refresh(Player player) {
        var held = player.getInventory().getItemInOffHand();
        if (!shield(held)) {
            hide(player.getUniqueId());
            return;
        }
        var bar = bars.computeIfAbsent(player.getUniqueId(), id -> {
            var created = Bukkit.createBossBar("Personal Shield", BarColor.PURPLE, BarStyle.SEGMENTED_10);
            created.addPlayer(player);
            return created;
        });
        bar.setProgress(hits(held) / (double) CAPACITY);
    }

    private void hide(UUID player) {
        var bar = bars.remove(player);
        if (bar != null) bar.removeAll();
    }

    @EventHandler public void quit(PlayerQuitEvent event) { hide(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void absorb(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getFinalDamage() <= 0) return;
        var item = player.getInventory().getItemInOffHand();
        if (!shield(item) || hits(item) == 0) return;
        setHits(player, EquipmentSlot.OFF_HAND, item, hits(item) - 1);
        event.setCancelled(true);
        refresh(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recharge(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null || !shield(event.getItem())
            || !(event.getClickedBlock().getState(false) instanceof Furnace box)) return;
        var data = box.getPersistentDataContainer();
        if (!data.has(BATBOX, PersistentDataType.BYTE)) return;
        event.setCancelled(true);
        var shield = event.getItem();
        int remaining = CAPACITY - hits(shield);
        int reserve = data.getOrDefault(RESERVE, PersistentDataType.INTEGER, 0);
        int coal = data.getOrDefault(COAL, PersistentDataType.INTEGER, 0);
        int restored = Math.min(remaining, (reserve + coal) / TICKS_PER_HIT);
        if (restored <= 0) return;
        int cost = restored * TICKS_PER_HIT;
        int renewable = Math.min(reserve, cost);
        data.set(RESERVE, PersistentDataType.INTEGER, reserve - renewable);
        data.set(COAL, PersistentDataType.INTEGER, coal - (cost - renewable));
        if (!box.update(false, false)) return;
        setHits(event.getPlayer(), event.getHand(), shield, hits(shield) + restored);
        refresh(event.getPlayer());
    }
}
