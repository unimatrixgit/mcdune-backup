package com.example.dunerealms;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/** Small sniffer-shaped Ixian shell carried by a temporary display. */
final class IxianTurtle implements AutoCloseable {
    enum Movement { ARRIVED, MOVING, BLOCKED }
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms","ixian_farm_turtle");
    private final ItemDisplay display;

    IxianTurtle(Location home) {
        var stack=new ItemStack(Material.PAPER);
        stack.editMeta(meta->meta.setItemModel(MODEL));
        display=home.getWorld().spawn(home,ItemDisplay.class,entity->{
            entity.setItemStack(stack);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setPersistent(false);
            entity.setTeleportDuration(10);
            entity.setViewRange(0.7f);
        });
    }

    boolean valid() { return display.isValid(); }

    Movement approach(Location ground) {
        var goal=ground.clone().add(.5,.8,.5);
        var from=display.getLocation();
        if (!from.getWorld().equals(goal.getWorld()) || !goal.isChunkLoaded()) return Movement.BLOCKED;
        var vector=goal.toVector().subtract(from.toVector());
        double distance=vector.length();
        if (distance<.75) return Movement.ARRIVED;
        var next=from.clone().add(vector.multiply(Math.min(distance,2.4)/distance));
        if (!next.isChunkLoaded() || !next.getWorld().getWorldBorder().isInside(next)
            || next.getBlock().getType().isSolid()) return Movement.BLOCKED;
        next.setYaw((float)Math.toDegrees(Math.atan2(-vector.getX(),vector.getZ())));
        return display.teleport(next)?Movement.MOVING:Movement.BLOCKED;
    }

    @Override public void close() { display.remove(); }
}
