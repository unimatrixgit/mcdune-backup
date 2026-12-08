package com.dunerealms.jarvis;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Reindeer of the Ordos tundra. A small, wild, untameable herd animal (a scaled horse underneath, marked in its own data)
 * that replaces some natural farm-animal spawns on Sigmadraken IV and drops Venison Cuts instead of horse drops.
 */
final class OrdosDeer implements Listener {
    static final String WORLD = "sigma_draconis_iv";
    static final double REPLACE_CHANCE = 0.35;
    private static final NamespacedKey MARK = new NamespacedKey("dunerealms", "ordos_deer");
    private final Plugin plugin;
    private final RegionalCooking cooking;

    private OrdosDeer(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
    }

    static void start(Plugin plugin, RegionalCooking cooking) {
        Bukkit.getPluginManager().registerEvents(new OrdosDeer(plugin, cooking), plugin);
    }

    /** Whether a natural spawn of this kind of animal gives way to a reindeer, for a roll in [0,1). */
    static boolean replaces(EntityType type, double roll) {
        return switch (type) {
            case COW, SHEEP, PIG -> roll < REPLACE_CHANCE;
            default -> false;
        };
    }

    /** One to three cuts, one more per looting level, never fewer than one. */
    static int cuts(int roll, int looting) {
        return 1 + Math.floorMod(roll, 3) + Math.max(0, looting) / 2;
    }

    private boolean deer(org.bukkit.entity.Entity entity) {
        return entity instanceof Horse && entity.getPersistentDataContainer().has(MARK, PersistentDataType.BYTE);
    }

    private static boolean tundra(World world) {
        return world != null && world.getEnvironment() == World.Environment.NORMAL && WORLD.equals(world.getName());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void spawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !tundra(event.getLocation().getWorld())) return;
        if (!replaces(event.getEntityType(), ThreadLocalRandom.current().nextDouble())) return;
        event.setCancelled(true);
        var at = event.getLocation();
        at.getWorld().spawn(at, Horse.class, horse -> {
            horse.getPersistentDataContainer().set(MARK, PersistentDataType.BYTE, (byte) 1);
            horse.setTamed(false);
            horse.setAdult();
            horse.setColor(Horse.Color.CHESTNUT);
            horse.setStyle(Horse.Style.NONE);
            horse.setCustomName("Ordos Reindeer");
            horse.setCustomNameVisible(false);
            horse.setPersistent(true);
            horse.setRemoveWhenFarAway(false);
            var scale = horse.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(0.7);
            var health = horse.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) { health.setBaseValue(12); horse.setHealth(12); }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mount(EntityMountEvent event) {
        if (deer(event.getMount())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (deer(event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(EntityDeathEvent event) {
        if (!deer(event.getEntity())) return;
        int looting = 0;
        var killer = event.getEntity().getKiller();
        if (killer != null) looting = killer.getInventory().getItemInMainHand()
            .getEnchantmentLevel(org.bukkit.enchantments.Enchantment.LOOTING);
        var drops = event.getDrops();
        drops.clear();
        ItemStack cuts = cooking.item("venison_cuts", WORLD);
        cuts.setAmount(cuts(ThreadLocalRandom.current().nextInt(3), looting));
        drops.add(cuts);
    }
}
