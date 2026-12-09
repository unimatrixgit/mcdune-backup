package com.example.dunechest;

import io.papermc.paper.event.entity.EntityLoadCrossbowEvent;
import java.util.HashSet;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class Lasgun implements Listener {
    private static final NamespacedKey GUN = key("lasgun");
    private static final NamespacedKey CELL = key("power_cell");
    private static final NamespacedKey EMPTY = key("spent_power_cell");
    private static final NamespacedKey BATBOX = new NamespacedKey("dunerealms", "batbox");
    private static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "batbox_charge");
    private static final int RECHARGE_TICKS = 200;
    private static final double RANGE = 40;
    private final Plugin plugin;

    static void start(Plugin plugin) {
        var gun = new ShapedRecipe(GUN, item(Material.CROSSBOW, GUN, "Lasgun"));
        gun.shape("CRC", "IXI", " A ");
        gun.setIngredient('C', Material.COPPER_INGOT);
        gun.setIngredient('R', Material.REDSTONE);
        gun.setIngredient('I', Material.IRON_INGOT);
        gun.setIngredient('X', Material.CROSSBOW);
        gun.setIngredient('A', Material.AMETHYST_SHARD);
        Bukkit.addRecipe(gun);

        var cells = new ShapedRecipe(CELL, item(Material.ARROW, CELL, "Charged Power Cell").asQuantity(4));
        cells.shape(" C ", "RAR", " C ");
        cells.setIngredient('C', Material.COPPER_INGOT);
        cells.setIngredient('R', Material.REDSTONE);
        cells.setIngredient('A', Material.AMETHYST_SHARD);
        Bukkit.addRecipe(cells);
        Bukkit.getPluginManager().registerEvents(new Lasgun(plugin), plugin);
    }

    private Lasgun(Plugin plugin) { this.plugin = plugin; }

    private static NamespacedKey key(String id) { return new NamespacedKey("dunetekkit", id); }

    private static ItemStack item(Material material, NamespacedKey id, String label) {
        var item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(Component.text(label));
            meta.setItemModel(new NamespacedKey("dunerealms", "tekkit/" + id.getKey()));
            meta.getPersistentDataContainer().set(id, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private static boolean tagged(ItemStack item, Material material, NamespacedKey key) {
        return item != null && item.getType() == material && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void load(EntityLoadCrossbowEvent event) {
        if (!tagged(event.getCrossbow(), Material.CROSSBOW, GUN)) return;
        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!tagged(stack, Material.ARROW, CELL)) continue;
            event.setConsumeItem(false);
            inventory.setItem(slot, stack.getAmount() == 1 ? null : stack.asQuantity(stack.getAmount() - 1));
            var spent = item(Material.COPPER_INGOT, EMPTY, "Spent Power Cell");
            inventory.addItem(spent).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            return;
        }
        event.setCancelled(true);
        player.sendActionBar(Component.text("The Lasgun needs a charged power cell."));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shoot(EntityShootBowEvent event) {
        var gun = event.getBow();
        if (!tagged(gun, Material.CROSSBOW, GUN)) return;
        var shooter = event.getEntity();
        var projectile = event.getProjectile();
        var direction = projectile.getVelocity().normalize();
        if (!Double.isFinite(direction.lengthSquared())) direction = shooter.getEyeLocation().getDirection();
        var aim = direction;
        var origin = shooter.getEyeLocation();
        int pierce = gun.getEnchantmentLevel(Enchantment.PIERCING);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!projectile.isValid()) return;
            projectile.remove();
            beam(shooter, origin, aim, pierce);
        });
    }

    private static void beam(LivingEntity shooter, org.bukkit.Location origin, org.bukkit.util.Vector direction, int pierce) {
        var world = origin.getWorld();
        var impacted = new HashSet<org.bukkit.entity.Entity>();
        var end = origin.toVector().add(direction.clone().multiply(RANGE));
        for (int hit = 0; hit <= pierce; hit++) {
            var trace = world.rayTrace(origin, direction, RANGE, FluidCollisionMode.NEVER, true, 0.1,
                mob -> mob instanceof LivingEntity && mob != shooter && !impacted.contains(mob));
            if (trace == null) break;
            end = trace.getHitPosition();
            if (!(trace.getHitEntity() instanceof LivingEntity victim)) break;
            impacted.add(victim);
            victim.damage(8.0, shooter);
        }
        double length = end.distance(origin.toVector());
        var dust = new Particle.DustOptions(Color.fromRGB(90, 225, 255), 0.8f);
        for (double offset = 0.35; offset < length; offset += 0.55) {
            var point = origin.clone().add(direction.clone().multiply(offset));
            world.spawnParticle(Particle.DUST, point, 1, dust);
        }
        world.playSound(origin, Sound.BLOCK_BEACON_POWER_SELECT, 0.65f, 1.65f);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recharge(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null) return;
        var spent = event.getItem();
        if (!tagged(spent, Material.COPPER_INGOT, EMPTY)
            || !(event.getClickedBlock().getState(false) instanceof org.bukkit.block.Furnace box)) return;
        var data = box.getPersistentDataContainer();
        if (!data.has(BATBOX, PersistentDataType.BYTE)) return;
        event.setCancelled(true);
        int charge = data.getOrDefault(CHARGE, PersistentDataType.INTEGER, 0);
        if (charge < RECHARGE_TICKS) {
            event.getPlayer().sendActionBar(Component.text("The BatBox needs more stored power."));
            return;
        }
        data.set(CHARGE, PersistentDataType.INTEGER, charge - RECHARGE_TICKS);
        if (!box.update(false, false)) return;
        var player = event.getPlayer();
        player.getInventory().setItem(event.getHand(), spent.getAmount() == 1 ? null : spent.asQuantity(spent.getAmount() - 1));
        var charged = item(Material.ARROW, CELL, "Charged Power Cell");
        player.getInventory().addItem(charged).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
    }

    static void stop() {
        Bukkit.removeRecipe(GUN);
        Bukkit.removeRecipe(CELL);
    }
}
