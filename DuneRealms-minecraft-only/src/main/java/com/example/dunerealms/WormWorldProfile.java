package com.example.dunerealms;

import org.bukkit.Bukkit;
import org.bukkit.World;

enum WormWorldProfile {
    ARRAKIS("arrakis"),
    SALUSA("salusa_secundus");

    final String worldName;

    WormWorldProfile(String worldName) {
        this.worldName = worldName;
    }

    boolean contains(World world) {
        return world != null && world.getEnvironment() == World.Environment.NORMAL && worldName.equals(world.getName());
    }

    World world() {
        World world = Bukkit.getWorld(worldName);
        return contains(world) ? world : null;
    }
}
