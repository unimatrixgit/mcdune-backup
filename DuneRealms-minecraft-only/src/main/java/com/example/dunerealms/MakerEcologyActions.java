package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;

/** Native predation and confirmed, single-use Water of Life rituals for authentic makers. */
final class MakerEcologyActions implements Listener, AutoCloseable {
    private static final NamespacedKey JERBOA = new NamespacedKey("dunerealms", "jerboa"), CHUKKA = new NamespacedKey("dunerealms", "chukka");
    private final DuneCore plugin;
    private final SandwormMobs worms;
    private final NamespacedKey birth, fed, drowned;
    private final Map<UUID, Long> immersed = new HashMap<>();
    private final Map<UUID, Long> huntAfter = new HashMap<>();
    private final Set<UUID> pending = new HashSet<>();
    private final Deque<UUID> queue = new ArrayDeque<>();
    private final Set<UUID> queued = new HashSet<>();
    private final BukkitTask task;
    private int ticks;

    MakerEcologyActions(DuneCore plugin, SandwormMobs worms, NamespacedKey birth) {
        this.plugin = plugin; this.worms = worms; this.birth = birth;
        fed = new NamespacedKey(plugin, "maker_meal_consumed"); drowned = new NamespacedKey(plugin, "maker_drowned");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
    }

    private boolean genuine(Frog maker) {
        Location at = maker.getLocation();
        return maker.isValid() && !maker.isDead() && worms.profile().contains(at.getWorld())
            && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
            && maker.getPersistentDataContainer().has(birth, PersistentDataType.LONG)
            && !maker.getPersistentDataContainer().has(drowned, PersistentDataType.BYTE);
    }

    private WormLifeCycle.Stage stage(Frog maker) {
        Long born = maker.getPersistentDataContainer().get(birth, PersistentDataType.LONG);
        return WormLifeCycle.stage(worms.timing(), System.currentTimeMillis() - (born == null ? System.currentTimeMillis() : born));
    }

    private boolean prey(Entity entity) {
        return entity instanceof LivingEntity living && living.isValid() && !living.isDead() && !living.hasMetadata("NPC")
            && !(living instanceof Tameable tameable && tameable.isTamed())
            && (worms.profile() == WormWorldProfile.SALUSA
                ? living instanceof Rabbit && living.getCustomName() == null
                : living.getPersistentDataContainer().has(JERBOA, PersistentDataType.BYTE)
                    || living.getPersistentDataContainer().has(CHUKKA, PersistentDataType.BYTE));
    }

    private void tick() {
        World world = worms.profile().world(); if (world == null) return;
        if (++ticks % 10 == 0) for (Frog maker : world.getEntitiesByClass(Frog.class))
            if (genuine(maker) && queued.add(maker.getUniqueId())) queue.addLast(maker.getUniqueId());
        int budget = Math.min(32, queue.size());
        for (int i = 0; i < budget && !queue.isEmpty(); i++) {
            UUID id = queue.removeFirst(); Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof Frog maker) || !genuine(maker)) { queued.remove(id); immersed.remove(id); continue; }
            queue.addLast(id);
            var phase = stage(maker);
            if (phase == WormLifeCycle.Stage.LITTLE_MAKER && maker.isInWater()) {
                long since = immersed.computeIfAbsent(id, ignored -> System.currentTimeMillis());
                if (System.currentTimeMillis() - since >= 5000) { drown(maker, null, null, null); continue; }
            } else immersed.remove(id);
            if (phase != WormLifeCycle.Stage.SANDTROUT && phase != WormLifeCycle.Stage.LITTLE_MAKER) continue;
            long now = System.currentTimeMillis();
            if (now < huntAfter.getOrDefault(id, 0L)) continue;
            huntAfter.put(id, now + 500);
            double range = phase == WormLifeCycle.Stage.LITTLE_MAKER ? 14 : 8;
            LivingEntity target = null; double best = Double.MAX_VALUE;
            for (Entity nearby : maker.getNearbyEntities(range, 4, range)) {
                if (!prey(nearby)) continue;
                double distance = nearby.getLocation().distanceSquared(maker.getLocation());
                if (distance < best) { best = distance; target = (LivingEntity) nearby; }
            }
            if (target == null) continue;
            if (best <= 2.5) target.damage(phase == WormLifeCycle.Stage.LITTLE_MAKER ? 5 : 2, maker);
            else maker.getPathfinder().moveTo(target, 1.3);
        }
    }

    private static boolean cancelled(Event event) { return event instanceof Cancellable action && action.isCancelled(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void eaten(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!preyIdentity(victim) || !(victim.getLastDamageCause() instanceof EntityDamageByEntityEvent damage)
            || !(damage.getDamager() instanceof Frog maker) || !genuine(maker)) return;
        event.getDrops().clear(); event.setDroppedExp(0);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (cancelled(event) || !victim.isDead() || !genuine(maker) || victim.getPersistentDataContainer().has(fed, PersistentDataType.BYTE)) return;
            Long born = maker.getPersistentDataContainer().get(birth, PersistentDataType.LONG); if (born == null) return;
            victim.getPersistentDataContainer().set(fed, PersistentDataType.BYTE, (byte) 1);
            maker.getPersistentDataContainer().set(birth, PersistentDataType.LONG, born - 15L * 60_000L);
            maker.getWorld().playSound(maker.getLocation(), "entity.frog.eat", 1, .6f);
        });
    }

    private boolean preyIdentity(LivingEntity victim) {
        if (worms.profile() == WormWorldProfile.SALUSA) return victim instanceof Rabbit && victim.getCustomName() == null;
        return victim.getPersistentDataContainer().has(JERBOA, PersistentDataType.BYTE) || victim.getPersistentDataContainer().has(CHUKKA, PersistentDataType.BYTE);
    }

    ItemStack waterOfLife() {
        ItemStack item = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + "Water of Life");
        meta.setLore(List.of(ChatColor.GRAY + "The bile of a drowned Little Maker.", ChatColor.DARK_RED + "Fatal to all but the one who can change it."));
        meta.setBasePotionType(PotionType.WATER); meta.setColor(Color.fromRGB(0x7fe8ff)); meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "water_of_life"), PersistentDataType.BYTE, (byte) 1);
        // A named ritual item is not ordinary drinking water and must not restore hydration.
        meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms", "item"), PersistentDataType.STRING, "water_of_life");
        meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms", "origin_world"), PersistentDataType.STRING, worms.profile().worldName);
        item.setItemMeta(meta); return item;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void ritual(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Frog maker) || !genuine(maker) || stage(maker) != WormLifeCycle.Stage.LITTLE_MAKER) return;
        Player player = event.getPlayer(); EquipmentSlot hand = event.getHand(); ItemStack held = player.getInventory().getItem(hand);
        if (held == null || held.getType() != Material.WATER_BUCKET || held.getAmount() != 1 || !pending.add(maker.getUniqueId())) return;
        ItemStack snapshot = held.clone();
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (!event.isCancelled() && player.isOnline() && player.getWorld() == maker.getWorld()
                    && player.getLocation().distanceSquared(maker.getLocation()) <= 36 && genuine(maker)
                    && stage(maker) == WormLifeCycle.Stage.LITTLE_MAKER) drown(maker, player, hand, snapshot);
            } finally { pending.remove(maker.getUniqueId()); }
        });
    }

    private boolean drown(Frog maker, Player player, EquipmentSlot hand, ItemStack held) {
        if (!genuine(maker) || stage(maker) != WormLifeCycle.Stage.LITTLE_MAKER) return false;
        Location at = maker.getLocation();
        if (!WormHabitat.unclaimed(at.getWorld(), at.getBlockX(), at.getBlockZ(), at.getBlockX(), at.getBlockZ())) return false;
        if (player != null && (player.getGameMode() == GameMode.SPECTATOR || !held.equals(player.getInventory().getItem(hand)))) return false;
        maker.getPersistentDataContainer().set(drowned, PersistentDataType.BYTE, (byte) 1);
        Item potion;
        try { potion = at.getWorld().dropItemNaturally(at.clone().add(0, .5, 0), waterOfLife()); }
        catch (RuntimeException error) { maker.getPersistentDataContainer().remove(drowned); return false; }
        if (potion == null || !potion.isValid() || (player != null && !held.equals(player.getInventory().getItem(hand)))) {
            if (potion != null) potion.remove(); maker.getPersistentDataContainer().remove(drowned); return false;
        }
        if (player != null && player.getGameMode() != GameMode.CREATIVE) player.getInventory().setItem(hand, new ItemStack(Material.BUCKET));
        immersed.remove(maker.getUniqueId()); maker.remove();
        at.getWorld().spawnParticle(Particle.BUBBLE_POP, at, 40, .5, .4, .5, .05);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_SPLASH, 1.2f, .5f);
        if (player != null) player.sendMessage(ChatColor.AQUA + "The Little Maker yields the Water of Life.");
        return true;
    }

    @EventHandler public void removed(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent event) {
        UUID id = event.getEntity().getUniqueId(); immersed.remove(id); huntAfter.remove(id); queued.remove(id); queue.remove(id);
    }

    @Override public void close() {
        task.cancel(); HandlerList.unregisterAll(this); immersed.clear(); huntAfter.clear(); pending.clear(); queue.clear(); queued.clear();
    }
}
