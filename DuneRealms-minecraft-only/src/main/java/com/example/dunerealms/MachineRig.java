package com.example.dunerealms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Non-persistent native block displays. The inventory and route never live on an entity. */
final class MachineRig implements AutoCloseable {
    private record Part(Material material, float x, float y, float z, float w, float h, float d, boolean load) {}
    private record Display(org.bukkit.entity.Display entity, Part part) {}

    private final List<Display> pieces = new ArrayList<>();
    private float representedFill = -1;
    private Location lastLocation;

    MachineRig(Location home, MachineRules.Type type) {
        Material hull = switch (type) {
            case FREMEN -> Material.SANDSTONE;
            case HOUSE -> Material.IRON_BLOCK;
            case SARDAUKAR -> Material.BLACKSTONE;
        };
        Material stripe = switch (type) {
            case FREMEN -> Material.ORANGE_TERRACOTTA;
            case HOUSE -> Material.YELLOW_CONCRETE;
            case SARDAUKAR -> Material.RED_CONCRETE;
        };
        var layout = List.of(
            new Part(Material.POLISHED_BLACKSTONE, -.70f, .04f, -.80f, .30f, .28f, 1.65f, false),
            new Part(Material.POLISHED_BLACKSTONE, .40f, .04f, -.80f, .30f, .28f, 1.65f, false),
            new Part(hull, -.56f, .30f, -.76f, 1.12f, .47f, 1.54f, false),
            new Part(stripe, -.59f, .48f, -.77f, 1.18f, .12f, 1.55f, false),
            new Part(Material.TINTED_GLASS, -.44f, .77f, .18f, .88f, .45f, .50f, false),
            new Part(type == MachineRules.Type.SARDAUKAR ? Material.IRON_BARS : Material.COPPER_BLOCK,
                -.49f, .13f, .76f, .98f, .34f, .30f, false),
            new Part(Material.ORANGE_TERRACOTTA, -.43f, .78f, -.66f, .86f, .43f, .69f, true));
        try {
            for (var part : layout) {
                if (part.material() == hull) {
                    var item = new org.bukkit.inventory.ItemStack(Material.PAPER);
                    item.editMeta(meta -> meta.setItemModel(MachineHomeArtwork.MODEL));
                    var display = home.getWorld().spawn(home, org.bukkit.entity.ItemDisplay.class, entity -> {
                        entity.setItemStack(item);
                        entity.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                        entity.setPersistent(false);
                        entity.setTeleportDuration(2);
                        entity.setTransformation(new Transformation(
                            new Vector3f(part.x() + part.w() / 2, part.y() + part.h() / 2, part.z() + part.d() / 2),
                            new Quaternionf(), new Vector3f(part.w(), part.h(), part.d()), new Quaternionf()));
                    });
                    pieces.add(new Display(display, part));
                    continue;
                }
                var display = home.getWorld().spawn(home, BlockDisplay.class, entity -> {
                    entity.setBlock(part.material().createBlockData());
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setTeleportDuration(2);
                    entity.setTransformation(shape(part, 0));
                });
                pieces.add(new Display(display, part));
            }
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    void move(Location location, float fill) {
        float clamped = Math.max(0, Math.min(1, fill));
        boolean moved = !location.equals(lastLocation);
        boolean loadChanged = Math.abs(clamped - representedFill) >= .02f;
        if (!moved && !loadChanged) return;
        for (var piece : pieces) {
            if (!piece.entity().isValid()) continue;
            if (moved) piece.entity().teleport(location);
            if (piece.part().load() && loadChanged) piece.entity().setTransformation(shape(piece.part(), clamped));
        }
        if (moved) lastLocation = location.clone();
        if (loadChanged) representedFill = clamped;
    }

    private static Transformation shape(Part part, float fill) {
        float height = part.load() ? Math.max(.001f, part.h() * fill) : part.h();
        return new Transformation(new Vector3f(part.x(), part.y(), part.z()), new Quaternionf(),
            new Vector3f(part.w(), height, part.d()), new Quaternionf());
    }

    @Override public void close() {
        for (var piece : pieces) if (piece.entity().isValid()) piece.entity().remove();
        pieces.clear();
    }
}
