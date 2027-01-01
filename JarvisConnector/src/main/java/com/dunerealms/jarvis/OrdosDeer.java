package com.dunerealms.jarvis;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Reindeer of the Ordos tundra. A small, wild, untameable herd animal (a scaled horse underneath, marked in its own data)
 * that replaces some natural farm-animal spawns on Sigma Draconis IV and drops Venison Cuts and leather instead of horse drops.
 */
final class OrdosDeer implements Listener {
    static final String WORLD = "sigma_draconis_iv";
    static final double REPLACE_CHANCE = 0.35;
    private static final NamespacedKey MARK = new NamespacedKey("dunerealms", "ordos_deer");
    private static final NamespacedKey FED_UNTIL = new NamespacedKey("dunerealms", "ordos_deer_fed_until");
    private final RegionalCooking cooking;

    private OrdosDeer(RegionalCooking cooking) {
        this.cooking = cooking;
    }

    static void start(Plugin plugin, RegionalCooking cooking) {
        Bukkit.getPluginManager().registerEvents(new OrdosDeer(cooking), plugin);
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
        at.getWorld().spawn(at, Horse.class, OrdosDeer::configure);
    }

    /** Breed two adult reindeer for a machine; the caller pays the berries. */
    static boolean breedPair(Horse a, Horse b) {
        if (a == b || !tundra(a.getWorld()) || a.getWorld() != b.getWorld() || !a.canBreed() || !b.canBreed()
            || !a.getPersistentDataContainer().has(MARK, PersistentDataType.BYTE)
            || !b.getPersistentDataContainer().has(MARK, PersistentDataType.BYTE)) return false;
        Horse foal = a.getWorld().spawn(a.getLocation(), Horse.class, CreatureSpawnEvent.SpawnReason.CUSTOM, child -> {
            configure(child);
            child.setBaby();
        });
        if (!foal.isValid()) return false;
        var breed = new EntityBreedEvent(foal, a, b, null, new ItemStack(Material.SWEET_BERRIES), breedingRoll());
        Bukkit.getPluginManager().callEvent(breed);
        if (breed.isCancelled()) {
            foal.remove();
            return false;
        }
        award(foal, breed);
        a.setAge(6000);
        b.setAge(6000);
        a.getWorld().spawnParticle(Particle.HEART, a.getLocation().add(0, 1, 0), 5, 0.3, 0.2, 0.3);
        return true;
    }

    private static int breedingRoll() {
        return java.util.concurrent.ThreadLocalRandom.current().nextInt(1,8);
    }

    private static void award(Horse foal, EntityBreedEvent event) {
        if (event.getExperience()>0 && Boolean.TRUE.equals(foal.getWorld().getGameRuleValue(org.bukkit.GameRule.DO_MOB_LOOT))) {
            foal.getWorld().spawn(foal.getLocation(), org.bukkit.entity.ExperienceOrb.class,
                orb -> orb.setExperience(event.getExperience()));
        }
    }

    private static void configure(Horse horse) {
        horse.getPersistentDataContainer().set(MARK, PersistentDataType.BYTE, (byte) 1);
        horse.setTamed(false);
        horse.setColor(Horse.Color.CHESTNUT);
        horse.setStyle(Horse.Style.NONE);
        horse.setCustomName("Ordos Reindeer");
        horse.setCustomNameVisible(false);
        horse.setPersistent(true);
        horse.setRemoveWhenFarAway(false);
        var scale = horse.getAttribute(Attribute.SCALE);
        if (scale != null) scale.setBaseValue(0.7);
        var health = horse.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(12);
            horse.setHealth(12);
        }
    }

    private static boolean fed(Horse horse, long now) {
        return horse.getPersistentDataContainer().getOrDefault(FED_UNTIL, PersistentDataType.LONG, 0L) > now;
    }


    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mount(EntityMountEvent event) {
        if (deer(event.getMount())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Horse horse) || !deer(horse)) return;
        event.setCancelled(true);
        if (!tundra(horse.getWorld()) || !horse.canBreed()) return;
        var player = event.getPlayer();
        var berries = player.getInventory().getItem(event.getHand());
        if (berries.getType() != Material.SWEET_BERRIES || berries.hasItemMeta()) return;
        long now = horse.getWorld().getGameTime();
        if (fed(horse, now)) return;
        var mate = horse.getNearbyEntities(8, 4, 8).stream()
            .filter(this::deer)
            .map(Horse.class::cast)
            .filter(other -> other.canBreed() && fed(other, now))
            .min(java.util.Comparator.comparingDouble(other -> other.getLocation().distanceSquared(horse.getLocation())));
        if (mate.isPresent()) {
            Horse parent = mate.get();
            Horse foal = horse.getWorld().spawn(horse.getLocation(), Horse.class, CreatureSpawnEvent.SpawnReason.CUSTOM, child -> {
                configure(child);
                child.setBaby();
            });
            if (!foal.isValid()) return;
            var breed = new EntityBreedEvent(foal, horse, parent, player, berries.asOne(), breedingRoll());
            Bukkit.getPluginManager().callEvent(breed);
            if (breed.isCancelled()) {
                foal.remove();
                return;
            }
            award(foal, breed);
            parent.getPersistentDataContainer().remove(FED_UNTIL);
            parent.setAge(6000);
            horse.setAge(6000);
        } else {
            horse.getPersistentDataContainer().set(FED_UNTIL, PersistentDataType.LONG, now + 600);
        }
        if (player.getGameMode() != GameMode.CREATIVE) berries.subtract(1);
        horse.getWorld().spawnParticle(Particle.HEART, horse.getLocation().add(0, 1, 0), 5, 0.3, 0.2, 0.3);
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
        var leather = new ItemStack(org.bukkit.Material.LEATHER, 1);
        ItemOrigin.created(leather, WORLD);
        drops.add(leather);
    }
}
