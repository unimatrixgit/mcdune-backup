package com.example.dunerealms;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;

/**
 * The visible sandworm when {@code sandworms.model: display}: a chain of block displays that follows the
 * Husk brain, so no resource pack is needed. The invisible Sniffer body keeps the hitbox, health and rewards.
 * Head: terracotta skull, black mouth, glowing spice throat, ring of bone teeth. Body: fourteen rings that
 * trace the brain's actual path and thin toward the tail. Rises out of the sand on arrival, sinks on death.
 */
final class SandwormModel {
    private static final int SEGMENTS = 14, RISE_TICKS = 25, SINK_TICKS = 30;
    private static final double HEAD_LIFT = 2.0, HEAD = 3.4, HEAD_DROP = 3.6;
    /** Ring side lengths and their distances behind the head: each ring overlaps its neighbour so the body is one piece. */
    private static final double[] RING = new double[SEGMENTS], OFFSET = new double[SEGMENTS];
    static {
        for (int i = 0; i < SEGMENTS; i++) RING[i] = 3.0 - 1.4 * i / (SEGMENTS - 1);
        for (int i = 0; i < SEGMENTS; i++) OFFSET[i] = i == 0 ? HEAD / 2 + 0.5 : OFFSET[i - 1] + 0.62 * (RING[i - 1] + RING[i]) / 2;
    }
    static double[] ringSizes() { return RING.clone(); }
    static double[] ringOffsets() { return OFFSET.clone(); }
    private double burrow, burrowTarget;
    private int surfaceTicks;

    private final World world;
    private final NamespacedKey partKey;
    private final List<BlockDisplay> head = new ArrayList<>(), body = new ArrayList<>();
    private final Deque<Location> path = new ArrayDeque<>(); // newest first
    private Location last;
    private float yaw;
    private int age, sinking = -1, flash;
    private final double size;

    /** Throws IllegalStateException when the displays cannot be spawned; the caller keeps the Sniffer visible. */
    SandwormModel(Location start, Location awayFrom, NamespacedKey partKey) {
        this(start,awayFrom,partKey,1.0);
    }
    SandwormModel(Location start, Location awayFrom, NamespacedKey partKey,double size) {
        if(!Double.isFinite(size)||size<=0||size>1)throw new IllegalArgumentException("Invalid worm model scale");
        this.size=size;
        if(size<1)age=RISE_TICKS;
        this.world = start.getWorld();
        this.partKey = partKey;
        this.last = start.clone();
        double dx = start.getX() - awayFrom.getX(), dz = start.getZ() - awayFrom.getZ(), len = Math.hypot(dx, dz);
        if (len < 0.01) { dx = 1; dz = 0; len = 1; }
        dx /= len; dz /= len;
        yaw = yawOf(-dx, -dz);
        // Lay the body out behind the head across the dunes, so the worm is whole from the first tick.
        for (double d = 0; d <= (OFFSET[SEGMENTS - 1] + 4)*size; d += 0.5*size) {
            int x = (int) Math.floor(start.getX() + dx * d), z = (int) Math.floor(start.getZ() + dz * d);
            path.addLast(new Location(world, start.getX() + dx * d, world.isChunkLoaded(x >> 4, z >> 4) ? world.getHighestBlockYAt(x, z) + 1 : start.getY(), start.getZ() + dz * d));
        }
        Location hidden = start.clone().subtract(0, 8, 0);
        try {
            float h = (float) (HEAD / 2);
            head.add(part(hidden, Material.TERRACOTTA, new Vector3f(-h, -h, -h), new Vector3f((float) HEAD, (float) HEAD, (float) HEAD)));
            head.add(part(hidden, Material.BLACK_CONCRETE, new Vector3f(-1.35f, -1.35f, h), new Vector3f(2.7f, 2.7f, 0.12f)));
            head.add(part(hidden, Material.SHROOMLIGHT, new Vector3f(-0.45f, -0.45f, h + 0.13f), new Vector3f(0.9f, 0.9f, 0.08f)));
            for (int k = 0; k < 10; k++) {
                double a = k * Math.PI * 2 / 10;
                head.add(part(hidden, Material.BONE_BLOCK, new Vector3f((float) Math.cos(a) - 0.13f, (float) Math.sin(a) - 0.13f, h + 0.05f),
                    new Vector3f(0.26f, 0.26f, 0.55f)));
            }
            for (int i = 0; i < SEGMENTS; i++) {
                float s = (float) RING[i];
                Material skin = i % 3 == 2 ? Material.GRAY_TERRACOTTA : i % 2 == 0 ? Material.TERRACOTTA : Material.BROWN_TERRACOTTA;
                // Every other ring is turned 45 degrees so the stacked cubes read as a round, ridged body.
                Quaternionf turn = new Quaternionf().rotateZ(i % 2 == 0 ? 0f : (float) (Math.PI / 4));
                Vector3f half = new Vector3f(s / 2, s / 2, s / 2).rotate(turn);
                body.add(part(hidden, skin, new Vector3f(0, s * 0.05f, 0).sub(half), new Vector3f(s, s, s), turn));
            }
        } catch (RuntimeException ex) { removeNow(); throw ex; }
    }

    double size() { return size; }

    private BlockDisplay part(Location at, Material material, Vector3f translation, Vector3f scale) {
        return part(at, material, translation, scale, new Quaternionf());
    }

    private BlockDisplay part(Location at, Material material, Vector3f translation, Vector3f scale, Quaternionf rotation) {
        BlockDisplay display = world.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(material.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(translation).mul((float)size), rotation, new Vector3f(scale).mul((float)size), new Quaternionf()));
            d.setPersistent(false); // never saved: a fresh model is attached when the pair is restored
            d.setTeleportDuration(3);
            d.setViewRange(2.0f);
            if (material == Material.SHROOMLIGHT) d.setBrightness(new Display.Brightness(15, 15));
            d.getPersistentDataContainer().set(partKey, PersistentDataType.BYTE, (byte) 1);
        });
        if (display == null) throw new IllegalStateException("block display could not be spawned");
        return display;
    }

    void flash() { flash = 6; }

    /** How far the worm travels under the sand (0 = fully surfaced, 1 = hidden); it eases there over a second or so. */
    void burrow(double target) { burrowTarget = Math.max(0, Math.min(0.9, target)); }

    /** Forces the worm up out of the sand, e.g. when it is hit or attacking. */
    void surfaceFor(int ticks) { surfaceTicks = Math.max(surfaceTicks, ticks); }

    double burrowDepth() { return burrow; }

    /** Starts the dive back under the sand; tick(...) returns false once it is gone. */
    void sink() { if (sinking < 0) sinking = 0; }

    void removeNow() {
        head.forEach(Entity::remove); body.forEach(Entity::remove);
        head.clear(); body.clear();
    }

    /** Advances one tick following the brain's location; pass null once the worm is gone. False when removed. */
    boolean tick(Location brain) {
        age++;
        if (brain == null) sink();
        else if (sinking < 0) {
            Location newest = path.peekFirst();
            if (newest == null || newest.distanceSquared(brain) > 0.04) {
                if (newest != null) {
                    double mx = brain.getX() - newest.getX(), mz = brain.getZ() - newest.getZ();
                    if (mx * mx + mz * mz > 0.0004) yaw = yawOf(mx, mz);
                }
                path.addFirst(brain.clone());
                trim();
            }
            last = brain.clone();
        }
        if (sinking >= 0 && ++sinking > SINK_TICKS) { removeNow(); return false; }
        if (surfaceTicks > 0) surfaceTicks--;
        burrow += ((surfaceTicks > 0 ? 0 : burrowTarget) - burrow) * 0.1;
        double sink = sinking >= 0 ? 8.0 * sinking / SINK_TICKS : Math.max(0, 8.0 * (1 - (double) age / RISE_TICKS));

        Location headAt = last.clone().add(0, (HEAD_LIFT - sink - burrow * HEAD_DROP)*size, 0);
        headAt.setYaw(yaw); headAt.setPitch(-20f);
        boolean glow = flash > 0;
        if (flash > 0) flash--;
        for (BlockDisplay d : head) {
            d.teleport(headAt);
            if (d.isGlowing() != glow) { d.setGlowing(glow); d.setGlowColorOverride(glow ? Color.RED : null); }
        }
        // Each ring sits at an even distance along the path the head travelled.
        Iterator<Location> it = path.iterator();
        Location prev = it.hasNext() ? it.next() : last, ahead = last;
        double walked = 0;
        for (int seg = 0; seg < body.size(); seg++) {
            double want = OFFSET[seg]*size;
            while (walked < want && it.hasNext()) {
                Location next = it.next();
                walked += Math.hypot(next.getX() - prev.getX(), next.getZ() - prev.getZ());
                prev = next;
            }
            Location at = prev.clone().subtract(0, (sink + burrow * RING[seg] * 0.9)*size, 0);
            at.setYaw(yawOf(ahead.getX() - prev.getX(), ahead.getZ() - prev.getZ())); at.setPitch(0f);
            body.get(seg).teleport(at);
            ahead = prev;
            // A moving ridge of sand and a dust wake mark the worm while it runs beneath the dunes.
            if (burrow > 0.3 && sinking < 0 && age % 2 == 0 && seg % 3 == 0)
                world.spawnParticle(Particle.BLOCK, prev.clone().add(0, 0.6, 0), 4, 0.5 * RING[seg] * size, 0.1, 0.5 * RING[seg] * size, Material.SAND.createBlockData());
        }
        if (burrow > 0.3 && sinking < 0 && age % 30 == 0) world.playSound(last, Sound.BLOCK_SAND_STEP, 2.5f, 0.4f);
        if (age % 4 == 0 && sinking < 0 && sink < 1)
            world.spawnParticle(Particle.BLOCK, last, 25, 1.6, 0.2, 1.6, Material.SAND.createBlockData());
        if (sinking >= 0 && sinking % 3 == 0)
            world.spawnParticle(Particle.BLOCK, last, 60, 2.2, 0.5, 2.2, Material.SAND.createBlockData());
        return true;
    }

    private void trim() {
        double need = (OFFSET[SEGMENTS - 1] + HEAD + 6)*size, total = 0;
        Location prev = null;
        int keep = 0;
        for (Location l : path) {
            if (prev != null) total += Math.hypot(l.getX() - prev.getX(), l.getZ() - prev.getZ());
            prev = l; keep++;
            if (total > need) break;
        }
        // Bound vertical-only movement and tiny horizontal jitter as well.
        keep = Math.min(keep, 254);
        while (path.size() > keep + 2) path.removeLast();
    }

    /** Minecraft yaw for a horizontal direction (0 = +Z/south, 90 = -X/west). */
    private static float yawOf(double dx, double dz) { return (float) Math.toDegrees(Math.atan2(-dx, dz)); }
    List<Location> surfacePositions(){var positions=new ArrayList<Location>();if(!head.isEmpty())positions.add(head.getFirst().getLocation());for(var part:body)positions.add(part.getLocation());return positions;}
}
