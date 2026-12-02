package com.example.dunegroups;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.potion.PotionEffectType;

import java.util.Set;

/** The only rule: nobody can hurt another player on a PvP-free home block. */
final class PvpListener implements Listener {
    private static final Set<PotionEffectType> HARMFUL = Set.of(PotionEffectType.POISON, PotionEffectType.INSTANT_DAMAGE,
        PotionEffectType.WEAKNESS, PotionEffectType.SLOWNESS, PotionEffectType.WITHER, PotionEffectType.BLINDNESS,
        PotionEffectType.HUNGER, PotionEffectType.MINING_FATIGUE, PotionEffectType.NAUSEA, PotionEffectType.LEVITATION);
    private final DuneGroups plugin;

    PvpListener(DuneGroups plugin) { this.plugin = plugin; }

    private static Player playerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    private boolean blocked(Player attacker, Player victim) {
        return attacker != victim && (plugin.pvpFree(victim.getLocation()) || plugin.pvpFree(attacker.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = playerOf(e.getDamager());
        if (attacker == null || !blocked(attacker, victim)) return;
        e.setCancelled(true);
        attacker.sendMessage(plugin.pvpFreeMessage());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombust(EntityCombustByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = playerOf(e.getCombuster());
        if (attacker != null && blocked(attacker, victim)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player thrower)) return;
        boolean harmful = e.getPotion().getEffects().stream().anyMatch(x -> HARMFUL.contains(x.getType()));
        if (!harmful) return;
        for (var hit : e.getAffectedEntities())
            if (hit instanceof Player victim && blocked(thrower, victim)) e.setIntensity(victim, 0);
    }
}
