package com.example.dunegroups;

import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.potion.PotionEffect;

import java.util.Collection;

/** Cancels player-versus-player harm on PvP-free home blocks. Uses ignoreCancelled and never clears a cancellation. */
final class PvpListener implements Listener {
    private final DuneGroups plugin;

    PvpListener(DuneGroups plugin) { this.plugin = plugin; }

    /** The player a damage source belongs to, or null. Covers arrows, tridents, snowballs, TNT, clouds and tamed pets. */
    static Player attribution(Entity source) {
        if (source instanceof Player p) return p;
        if (source instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        if (source instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        if (source instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) return p;
        if (source instanceof Tameable pet && pet.getOwner() instanceof Player p) return p;
        return null;
    }

    private boolean blocked(Player attacker, Player victim) {
        return plugin.active() && PvpPolicy.blocked(attacker == victim, plugin.pvpFree(attacker.getLocation()), plugin.pvpFree(victim.getLocation()));
    }

    private static boolean harmful(Collection<PotionEffect> effects) {
        for (PotionEffect e : effects) if (PvpPolicy.harmful(e.getType().getKey().getKey())) return true;
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = attribution(e.getDamager());
        if (attacker == null || !blocked(attacker, victim)) return;
        e.setCancelled(true);
        attacker.sendMessage(plugin.pvpFreeMessage());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombust(EntityCombustByEntityEvent e) {
        if (e.getEntity() instanceof Player victim && attribution(e.getCombuster()) instanceof Player attacker && blocked(attacker, victim)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player thrower) || !harmful(e.getPotion().getEffects())) return;
        for (LivingEntity hit : e.getAffectedEntities())
            if (hit instanceof Player victim && blocked(thrower, victim)) e.setIntensity(victim, 0);
    }

    /** Lingering potions: remove protected players from the cloud's current hit list. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent e) {
        if (!(e.getEntity().getSource() instanceof Player thrower)) return;
        AreaEffectCloud cloud = e.getEntity();
        boolean bad = harmful(cloud.getCustomEffects()) || cloud.getBasePotionType() != null && harmful(cloud.getBasePotionType().getPotionEffects());
        if (!bad) return;
        e.getAffectedEntities().removeIf(hit -> hit instanceof Player victim && blocked(thrower, victim));
    }
}
