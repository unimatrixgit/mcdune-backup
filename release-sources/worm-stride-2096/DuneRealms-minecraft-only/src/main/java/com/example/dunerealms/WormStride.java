package com.example.dunerealms;

import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class WormStride {
    static final int STEP = 4;
    static double speed(double baseline) { return baseline * 1.5; }

    static void wild(Husk brain, Plugin plugin) {
        brain.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(
            speed(plugin.getConfig().getDouble("sandworms.movement-speed", .33)));
        brain.getAttribute(Attribute.STEP_HEIGHT).setBaseValue(STEP);
    }

    static void tame(HappyGhast mount) {
        var flight = mount.getAttribute(Attribute.FLYING_SPEED);
        flight.setBaseValue(speed(flight.getDefaultValue()));
        mount.getAttribute(Attribute.STEP_HEIGHT).setBaseValue(STEP);
    }

    static int support(int center, int edge, double feet) {
        return edge > center && edge + 1 <= feet + STEP + .001 ? edge : center;
    }

    // Keep a native step supported until the mount's centre clears the ledge.
    // Probe a short distance in the driver's actual direction, including reverse.
    static int floor(World world, int x, int z, HappyGhast mount) {
        int center = world.getHighestBlockYAt(x,z);
        var riders = mount.getPassengers();
        if (riders.isEmpty() || !(riders.getFirst() instanceof Player driver)) return center;
        var input = driver.getCurrentInput();
        int forward = (input.isForward()?1:0) - (input.isBackward()?1:0);
        int right = (input.isRight()?1:0) - (input.isLeft()?1:0);
        double yaw = Math.toRadians(driver.getLocation().getYaw());
        double dx = -.18 * (forward * Math.sin(yaw) + right * Math.cos(yaw));
        double dz = .18 * (forward * Math.cos(yaw) - right * Math.sin(yaw));
        var box = mount.getBoundingBox();
        int floor = center;
        int minX=(int)Math.floor(box.getMinX()+Math.min(0,dx)+.001);
        int maxX=(int)Math.floor(box.getMaxX()+Math.max(0,dx)-.001);
        int minZ=(int)Math.floor(box.getMinZ()+Math.min(0,dz)+.001);
        int maxZ=(int)Math.floor(box.getMaxZ()+Math.max(0,dz)-.001);
        for(int i=minX;i<=maxX;i++) for(int j=minZ;j<=maxZ;j++) {
            if ((i==x && j==z) || !world.isChunkLoaded(i>>4,j>>4)) continue;
            floor = support(floor,world.getHighestBlockYAt(i,j),box.getMinY());
        }
        if (floor + 1 > box.getMinY()+.25 && floor > center) {
            // Check the full vertical sweep and rider clearance before lifting.
            for(int i=minX;i<=maxX;i++) for(int j=minZ;j<=maxZ;j++) {
                if (!world.isChunkLoaded(i>>4,j>>4)) return center;
                for(int y=floor+1;y<=floor+5;y++)
                    if (y>=world.getMaxHeight() || !world.getBlockAt(i,y,j).isPassable()) return center;
            }
        }
        return floor;
    }
}
