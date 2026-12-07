package com.example.dunerealms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Pack-free look for a sandtrout or Little Maker: block displays glued to an invisible host mob, so the creature
 * is one piece that walks, turns and dies with its body. A sandtrout is a flat leathery mantle with a dark fringe;
 * a Little Maker is a short ringed worm with a black mouth, i.e. a tiny Shai-Hulud.
 */
final class MakerSkin {
    private record Piece(BlockDisplay display, double z, double bob) {}

    private final Entity host;
    private final boolean maker;
    private final List<Piece> pieces = new ArrayList<>();
    private int age;

    MakerSkin(Entity host, boolean maker, NamespacedKey marker) {
        this.host = host; this.maker = maker;
        Location at = host.getLocation();
        try { if (maker) {
            for (int i = 0; i < 5; i++) {
                float s = 0.62f - i * 0.07f;
                Material skin = i % 2 == 0 ? Material.TERRACOTTA : Material.BROWN_TERRACOTTA;
                add(at, marker, skin, new Vector3f(-s / 2, 0.02f, -s / 2), new Vector3f(s, s, s), -0.30 - i * 0.3 * 0.9, 0.5 * i);
            }
            add(at, marker, Material.TERRACOTTA, new Vector3f(-0.34f, 0.0f, -0.34f), new Vector3f(0.68f, 0.68f, 0.68f), 0.0, 0);
            add(at, marker, Material.BLACK_CONCRETE, new Vector3f(-0.22f, 0.12f, 0.33f), new Vector3f(0.44f, 0.44f, 0.06f), 0.0, 0);
            add(at, marker, Material.BONE_BLOCK, new Vector3f(-0.05f, 0.30f, 0.36f), new Vector3f(0.10f, 0.10f, 0.08f), 0.0, 0);
        } else {
            add(at, marker, Material.BROWN_TERRACOTTA, new Vector3f(-0.42f, 0.04f, -0.34f), new Vector3f(0.84f, 0.14f, 0.68f), 0.0, 0);
            add(at, marker, Material.TERRACOTTA, new Vector3f(-0.28f, 0.16f, -0.22f), new Vector3f(0.56f, 0.10f, 0.44f), 0.0, 0);
            add(at, marker, Material.ORANGE_TERRACOTTA, new Vector3f(-0.48f, 0.0f, -0.40f), new Vector3f(0.96f, 0.05f, 0.80f), 0.0, 0);
            for (int k = 0; k < 4; k++) {
                float x = (k % 2 == 0 ? -1 : 1) * 0.42f;
                add(at, marker, Material.BLACK_CONCRETE, new Vector3f(x - 0.04f, 0.0f, k < 2 ? 0.30f : -0.38f), new Vector3f(0.08f, 0.08f, 0.10f), 0.0, 0);
            }
        } } catch (RuntimeException failure) { remove(); throw failure; }
    }

    private void add(Location at, NamespacedKey marker, Material material, Vector3f translation, Vector3f scale, double z, double bob) {
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, e -> {
            e.setBlock(material.createBlockData());
            e.setTransformation(new Transformation(translation, new Quaternionf(), scale, new Quaternionf()));
            e.setPersistent(false);
            e.setTeleportDuration(2);
            e.setViewRange(0.6f);
            e.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        });
        if (d == null || !d.isValid()) throw new IllegalStateException("block display could not be spawned");
        pieces.add(new Piece(d, z, bob));
    }

    boolean isMaker() { return maker; }

    /** Follows the host; a Little Maker's rings trail behind it and wriggle as it moves. Returns false once the host is gone. */
    boolean tick() {
        if (!host.isValid() || host.isDead()) { remove(); return false; }
        age++;
        Location base = host.getLocation();
        float yaw = base.getYaw();
        double rad = Math.toRadians(yaw);
        for (Piece piece : pieces) {
            if (!piece.display().isValid()) continue;
            double wiggle = maker && piece.bob() > 0 ? Math.sin(age * 0.5 + piece.bob()) * 0.08 : 0;
            // Local +Z is the host's facing; shift ring displays backwards along it and sideways by the wiggle.
            double fx = -Math.sin(rad), fz = Math.cos(rad);
            Location at = base.clone().add(fx * piece.z() - fz * wiggle, 0, fz * piece.z() + fx * wiggle);
            at.setYaw(yaw); at.setPitch(0f);
            piece.display().teleport(at);
        }
        return true;
    }

    void remove() { pieces.forEach(p -> p.display().remove()); pieces.clear(); }
}
