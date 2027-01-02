package com.example.dunechest;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class MachineFaces {
    private final Map<Block, ItemDisplay> faces = new HashMap<>();

    void show(Block block, BlockFace front, NamespacedKey model) {
        var existing = faces.get(block);
        if (existing != null && existing.isValid()) return;
        float yaw = switch (front) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        var location = block.getLocation().add(.5, .5, .5);
        var item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(model));
        faces.put(block, block.getWorld().spawn(location, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            display.setItemStack(item);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setViewRange(0.65f);
            display.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotateY((float) Math.toRadians(yaw)), new Vector3f(1.008f), new Quaternionf()));
        }));
    }

    void remove(Block block) {
        var display = faces.remove(block);
        if (display != null) display.remove();
    }

    void remove(Chunk chunk) {
        faces.keySet().stream().filter(block -> block.getWorld() == chunk.getWorld()
            && block.getX() >> 4 == chunk.getX() && block.getZ() >> 4 == chunk.getZ()).toList().forEach(this::remove);
    }

    void clear() { faces.keySet().stream().toList().forEach(this::remove); }
}
