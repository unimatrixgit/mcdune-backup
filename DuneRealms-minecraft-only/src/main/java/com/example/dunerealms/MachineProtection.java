package com.example.dunerealms;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Machine actions use the current online owner's real claim permissions. */
final class MachineProtection {
    enum Edit { PLACE("BLOCK_PLACE"), BREAK("BLOCK_BREAK");
        final String flag;
        Edit(String flag) { this.flag = flag; }
    }

    private final Object guard, query;
    private final Method wrapPlayer, adaptLocation, testBuild;
    private final Object place, breakFlags;

    MachineProtection() throws ReflectiveOperationException {
        var worldGuard = Bukkit.getPluginManager().getPlugin("WorldGuard");
        var worldEdit = Bukkit.getPluginManager().getPlugin("WorldEdit");
        if (worldGuard == null || !worldGuard.isEnabled() || worldEdit == null || !worldEdit.isEnabled())
            throw new IllegalStateException("WorldGuard and WorldEdit must be active");
        ClassLoader guardLoader = worldGuard.getClass().getClassLoader();
        ClassLoader editLoader = worldEdit.getClass().getClassLoader();
        guard = worldGuard;
        wrapPlayer = worldGuard.getClass().getMethod("wrapPlayer", Player.class);
        Object platform = invoke(guardLoader.loadClass("com.sk89q.worldguard.WorldGuard").getMethod("getInstance").invoke(null), "getPlatform");
        query = invoke(invoke(platform, "getRegionContainer"), "createQuery");
        Class<?> location = editLoader.loadClass("com.sk89q.worldedit.util.Location");
        adaptLocation = editLoader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter").getMethod("adapt", org.bukkit.Location.class);
        Class<?> associable = guardLoader.loadClass("com.sk89q.worldguard.protection.association.RegionAssociable");
        Class<?> stateFlag = guardLoader.loadClass("com.sk89q.worldguard.protection.flags.StateFlag");
        Class<?> flags = guardLoader.loadClass("com.sk89q.worldguard.protection.flags.Flags");
        place = Array.newInstance(stateFlag, 1);
        breakFlags = Array.newInstance(stateFlag, 1);
        Array.set(place, 0, flags.getField(Edit.PLACE.flag).get(null));
        Array.set(breakFlags, 0, flags.getField(Edit.BREAK.flag).get(null));
        testBuild = query.getClass().getMethod("testBuild", location, associable, place.getClass());
    }

    boolean allowed(Player owner, Block block, Edit edit) {
        if (!eligible(owner, block.getWorld()) || !loaded(block) || !block.getWorld().getWorldBorder().isInside(block.getLocation())) return false;
        try {
            return Boolean.TRUE.equals(testBuild.invoke(query, adaptLocation.invoke(null,block.getLocation()),
                wrapPlayer.invoke(guard,owner), edit == Edit.PLACE ? place : breakFlags));
        } catch (ReflectiveOperationException | IllegalArgumentException refused) {
            return false;
        }
    }

    static boolean eligible(Player player, World world) {
        return Bukkit.isPrimaryThread() && player != null && player.isOnline() && !player.isDead()
            && player.getWorld() == world && world.getEnvironment() == World.Environment.NORMAL
            && player.getGameMode() == GameMode.SURVIVAL;
    }

    static Player owner(UUID owner, World world) {
        Player player = Bukkit.getPlayer(owner);
        return eligible(player, world) ? player : null;
    }

    static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    static boolean openSand(Block block) {
        return loaded(block) && (block.getType() == Material.SAND || block.getType() == Material.RED_SAND)
            && block.getRelative(0, 1, 0).getType().isAir();
    }

    private static Object invoke(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }
}
