package com.example.dunerealms;

import org.bukkit.World;

/** Uses the retained server's audited claim policy; absence or an error is a refusal. */
final class WormHabitat {
    private WormHabitat() {}
    static boolean unclaimed(World world, int minX, int minZ, int maxX, int maxZ) {
        try {
            Class<?> policy = Class.forName("com.example.dunerealms.SafeWormPlacement");
            return Boolean.TRUE.equals(policy.getMethod("unclaimed", World.class, int.class, int.class, int.class, int.class)
                .invoke(null, world, minX, minZ, maxX, maxZ));
        } catch (ReflectiveOperationException | LinkageError error) { return false; }
    }
}
