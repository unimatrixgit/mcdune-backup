package com.example.dunerealms;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Frog;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** Loaded-only, ground-following movement; the hidden carrier never uses frog jumping AI. */
final class MakerCrawl {
    private static final LinkedHashMap<UUID, UUID> prey = new LinkedHashMap<>();
    private MakerCrawl() {}

    static void hunt(Frog maker, LivingEntity target) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Maker movement requires the server thread");
        if (target == null || !target.isValid() || target.isDead() || target.getWorld() != maker.getWorld()) {
            prey.remove(maker.getUniqueId());
            return;
        }
        if (prey.size() >= 1024 && !prey.containsKey(maker.getUniqueId())) prey.pollFirstEntry();
        prey.put(maker.getUniqueId(), target.getUniqueId());
    }

    static void hide(Frog maker) {
        maker.setInvisible(true);
        maker.setSilent(true);
        maker.setAI(false);
        maker.setGravity(false);
        maker.setVelocity(new Vector());
    }
    static void forget(Frog maker) { prey.remove(maker.getUniqueId()); }

    static void move(Frog maker, boolean grown) {
        hide(maker);
        Location at = maker.getLocation();
        World world = at.getWorld();
        if (!loaded(world, at.getX(), at.getZ()) || maker.isInWater() || at.getBlock().isLiquid()) return;
        LivingEntity target = null;
        UUID targetId = prey.get(maker.getUniqueId());
        if (targetId != null) {
            var entity = Bukkit.getEntity(targetId);
            if (entity instanceof LivingEntity living && living.isValid() && !living.isDead()
                && living.getWorld() == world && !living.hasMetadata("NPC")
                && at.distanceSquared(living.getLocation()) <= (grown ? 196 : 64)) target = living;
            else prey.remove(maker.getUniqueId());
        }
        float yaw = at.getYaw();
        if (target != null) {
            double dx = target.getX() - at.getX(), dz = target.getZ() - at.getZ();
            if (dx * dx + dz * dz < 0.16) return;
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        } else if (maker.getTicksLived() % 80 < 4) {
            yaw += (float) ThreadLocalRandom.current().nextDouble(-25, 25);
        }
        double radians = Math.toRadians(yaw), speed = grown ? 0.18 : 0.12;
        double x = at.getX() - Math.sin(radians) * speed, z = at.getZ() + Math.cos(radians) * speed;
        if (!loaded(world, x, z)) { maker.setRotation(yaw + 90, 0); return; }
        int base = (int) Math.floor(at.getY() - 0.01);
        Location next = null;
        for (int y = Math.min(world.getMaxHeight() - 2, base + 1); y >= Math.max(world.getMinHeight(), base - 2); y--) {
            Block ground = world.getBlockAt((int) Math.floor(x), y, (int) Math.floor(z));
            Block above = ground.getRelative(0, 1, 0);
            if (ground.getType().isSolid() && above.isPassable() && !above.isLiquid()) {
                next = new Location(world, x, y + 1.01, z, yaw, 0);
                break;
            }
        }
        if (next == null || !world.getWorldBorder().isInside(next)) { maker.setRotation(yaw + 90, 0); return; }
        maker.teleport(next);
        maker.setVelocity(new Vector());
    }

    private static boolean loaded(World world, double x, double z) {
        for (int dx : new int[]{-4, 4}) for (int dz : new int[]{-4, 4})
            if (!world.isChunkLoaded(((int) Math.floor(x) + dx) >> 4, ((int) Math.floor(z) + dz) >> 4)) return false;
        return true;
    }
}
