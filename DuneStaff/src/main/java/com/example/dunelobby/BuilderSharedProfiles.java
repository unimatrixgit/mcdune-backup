package com.example.dunelobby;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Keeps pre-transfer local inventory snapshots subordinate to the shared profile. */
final class BuilderSharedProfiles {
    private static final String SHARED_INVENTORY = "network.share-lobby-inventory";

    static boolean allowTransfer(Player player, Path snapshot) {
        if (Files.exists(snapshot)) return true;
        if (sharingCore() == null) return true;
        player.sendMessage("The build world is temporarily unavailable while shared inventories are protected.");
        return false;
    }

    /**
     * Handles shared-mode snapshots. Only local-only mode may continue into the
     * original inventory and ender-chest restore.
     */
    static boolean restore(Player player, Path snapshot, boolean travel, boolean inBuilder,
            Set<UUID> returning) throws IOException {
        JavaPlugin core = sharingCore();
        if (core == null) return false;
        if (!Files.exists(snapshot) || !loaded(core, player.getUniqueId())) return true;
        if (inBuilder) {
            if (!travel) return true;
            var state = YamlConfiguration.loadConfiguration(snapshot.toFile());
            var destination = state.getLocation("return");
            String name = state.getString("mode");
            if (destination == null || destination.getWorld() == null || name == null) return true;
            GameMode mode = GameMode.valueOf(name);
            returning.add(player.getUniqueId());
            try {
                if (!player.teleport(destination)) return true;
                player.setGameMode(mode);
            } finally {
                returning.remove(player.getUniqueId());
            }
        }
        quarantine(snapshot);
        return true;
    }

    static boolean shared() {
        return sharingCore() != null;
    }

    static boolean isolationAvailable(Player player) {
        JavaPlugin core = sharingCore();
        if (core == null || !loaded(core, player.getUniqueId())) return false;
        try {
            core.getClass().getMethod("freezeBuilderProfile", Player.class);
            var database = core.getClass().getMethod("sharedDatabase").invoke(core);
            database.getClass().getMethod("thawBuilderProfile", Player.class, UUID.class);
            return true;
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    static UUID freeze(Player player) throws ReflectiveOperationException {
        JavaPlugin core = sharingCore();
        if (core == null || !loaded(core, player.getUniqueId())) throw new IllegalStateException("No shared profile");
        return (UUID) core.getClass().getMethod("freezeBuilderProfile", Player.class).invoke(core, player);
    }

    static void thaw(Player player, UUID token) throws ReflectiveOperationException {
        JavaPlugin core = sharingCore();
        if (core == null || !loaded(core, player.getUniqueId())) throw new IllegalStateException("No shared profile");
        var database = core.getClass().getMethod("sharedDatabase").invoke(core);
        database.getClass().getMethod("thawBuilderProfile", Player.class, UUID.class).invoke(database, player, token);
    }

    private static JavaPlugin sharingCore() {
        var registered = Bukkit.getPluginManager().getPlugin("DuneCore");
        if (!(registered instanceof JavaPlugin core) || !core.getConfig().getBoolean(SHARED_INVENTORY, false)) return null;
        return core;
    }

    private static boolean loaded(JavaPlugin core, UUID player) {
        if (!core.isEnabled()) return false;
        try {
            var database = core.getClass().getMethod("sharedDatabase").invoke(core);
            return database != null && Boolean.TRUE.equals(database.getClass().getMethod("isLoaded", UUID.class)
                    .invoke(database, player));
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    private static void quarantine(Path snapshot) throws IOException {
        if (!Files.isRegularFile(snapshot, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Builder recovery snapshot is not a regular file");
        }
        Path retained = snapshot.resolveSibling(snapshot.getFileName() + ".shared-" + UUID.randomUUID());
        Files.move(snapshot, retained, StandardCopyOption.ATOMIC_MOVE);
    }
}
