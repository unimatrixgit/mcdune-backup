package com.dunerealms.jarvis;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Coriolis storms on Arrakis. The schedule is a pure function of the world seed and the world clock, so it needs no saved
 * state, survives restarts and gives every player the same storm. Players caught in the open are slowed and half blinded,
 * and take small damage unless they wear a helmet. Aircraft ask {@link #peril} for how dangerous the air is.
 */
final class Sandstorms {
    /** A storm slot is {@code PERIOD} ticks long; most slots hold one storm of {@code DURATION} ticks at a hashed offset. */
    static final long PERIOD = 48_000, DURATION = 6_000, WARNING = 600, FADE = 600;
    static final double CHANCE = 0.7;
    enum Phase { CLEAR, WARNING, PEAK, FADING }

    private Sandstorms() {}

    private static long mix(long h) {
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    /** Start tick of this slot's storm, or -1 when the slot is calm. */
    static long start(long seed, long slot) {
        long h = mix(seed ^ slot * 0x9E3779B97F4A7C15L);
        if (((h >>> 11) * 0x1.0p-53) >= CHANCE) return -1;
        long room = PERIOD - DURATION - WARNING;
        return slot * PERIOD + WARNING + Math.floorMod(mix(h), room);
    }

    static Phase phase(long seed, long time) {
        long slot = Math.floorDiv(time, PERIOD);
        for (long s = slot; s <= slot + 1; s++) {   // the next slot's warning can begin in this one
            long start = start(seed, s);
            if (start < 0) continue;
            if (time >= start - WARNING && time < start) return Phase.WARNING;
            if (time >= start && time < start + DURATION - FADE) return Phase.PEAK;
            if (time >= start + DURATION - FADE && time < start + DURATION) return Phase.FADING;
        }
        return Phase.CLEAR;
    }

    static boolean arrakis(World world) { return world != null && "arrakis".equals(world.getName()) && world.getEnvironment() == World.Environment.NORMAL; }

    /** 0 calm, 1 gusting, 2 full storm. Used by aircraft. */
    static int peril(World world) {
        if (!arrakis(world)) return 0;
        return switch (phase(world.getSeed(), world.getFullTime())) { case PEAK -> 2; case WARNING, FADING -> 1; case CLEAR -> 0; };
    }

    static boolean exposed(Player player) {
        var loc = player.getLocation();
        return loc.getWorld().getHighestBlockYAt(loc, HeightMap.MOTION_BLOCKING) <= loc.getBlockY() + 1;
    }

    private static Phase announced = Phase.CLEAR;

    static void start(Plugin plugin) {
        if (!plugin.getConfig().getBoolean("sandstorms.enabled", true)) return;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (var world : Bukkit.getWorlds()) {
                if (!arrakis(world)) continue;
                var phase = phase(world.getSeed(), world.getFullTime());
                if (phase != announced) {
                    announced = phase;
                    if (phase == Phase.WARNING) world.getPlayers().forEach(p -> p.sendActionBar(Component.text("A Coriolis storm is rising. Find shelter.", NamedTextColor.GOLD)));
                    if (phase == Phase.FADING) world.getPlayers().forEach(p -> p.sendActionBar(Component.text("The storm is passing.", NamedTextColor.GRAY)));
                }
                if (phase == Phase.CLEAR) continue;
                for (var player : world.getPlayers()) {
                    if (player.getGameMode() == GameMode.SPECTATOR || !exposed(player)) continue;
                    int strength = phase == Phase.PEAK ? 2 : 1;
                    var loc = player.getLocation().add(0, 1, 0);
                    world.spawnParticle(Particle.FALLING_DUST, loc, 18 * strength, 5, 2, 5, 0, Material.SAND.createBlockData());
                    world.spawnParticle(Particle.CLOUD, loc, 4 * strength, 6, 1.5, 6, 0.1);
                    if (phase == Phase.WARNING) continue;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, strength - 1, true, false));
                    if (phase == Phase.PEAK) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0, true, false));
                        var helmet = player.getInventory().getHelmet();
                        if ((helmet == null || helmet.isEmpty()) && player.getGameMode() == GameMode.SURVIVAL && world.getFullTime() % 80 < 20) player.damage(1.0);
                    }
                }
            }
        }, 20L, 20L);
    }
}
