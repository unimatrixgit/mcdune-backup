package com.example.dunelobby;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuilderSharedProfilesTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-4000-8000-000000000101");
    @TempDir Path directory;

    public abstract static class TestCore extends JavaPlugin {
        public abstract TestDatabase sharedDatabase();
    }

    public abstract static class TestDatabase {
        public abstract boolean isLoaded(UUID player);
    }

    private org.mockito.MockedStatic<Bukkit> core(boolean enabled, boolean loaded) {
        var bukkit = mockStatic(Bukkit.class);
        var plugins = mock(PluginManager.class);
        var plugin = mock(TestCore.class);
        var database = mock(TestDatabase.class);
        var config = new YamlConfiguration();
        config.set("network.share-lobby-inventory", enabled);
        bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
        when(plugins.getPlugin("DuneCore")).thenReturn(plugin);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.sharedDatabase()).thenReturn(database);
        when(database.isLoaded(PLAYER)).thenReturn(loaded);
        return bukkit;
    }

    @Test void confirmedSharedLoadQuarantinesStaleSnapshotWithoutTouchingInventory() throws Exception {
        var file = directory.resolve("snapshot.yml");
        Files.writeString(file, "inventory: [stale]\nender: [stale]\n");
        var stale = Files.readAllBytes(file);
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER);
        try (var ignored = core(true, true)) {
            assertTrue(BuilderSharedProfiles.restore(player, file, true, false, Set.of()));
        }
        assertFalse(Files.exists(file));
        try (var files = Files.list(directory)) {
            var retained = files.toList();
            assertEquals(1, retained.size());
            assertArrayEquals(stale, Files.readAllBytes(retained.getFirst()));
        }
        verify(player).getUniqueId();
        verifyNoMoreInteractions(player);
    }

    @Test void failedSharedLoadDoesNotRestoreOrRemoveLocalData() throws Exception {
        var file = directory.resolve("snapshot.yml");
        Files.writeString(file, "inventory: [stale]\n");
        var stale = Files.readAllBytes(file);
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER);
        try (var ignored = core(true, false)) {
            assertTrue(BuilderSharedProfiles.restore(player, file, true, true, Set.of()));
            assertFalse(BuilderSharedProfiles.allowTransfer(player, directory.resolve("missing.yml")));
        }
        assertArrayEquals(stale, Files.readAllBytes(file));
        verify(player).getUniqueId();
        verify(player).sendMessage("The build world is temporarily unavailable while shared inventories are protected.");
        verifyNoMoreInteractions(player);
    }

    @Test void localOnlyStillUsesOriginalBuilderRestoreAndEntry() throws Exception {
        var file = directory.resolve("snapshot.yml");
        Files.writeString(file, "inventory: [legacy]\n");
        var player = mock(Player.class);
        try (var ignored = core(false, false)) {
            assertFalse(BuilderSharedProfiles.restore(player, file, true, false, Set.of()));
            assertTrue(BuilderSharedProfiles.allowTransfer(player, directory.resolve("missing.yml")));
        }
        assertTrue(Files.exists(file));
        verifyNoInteractions(player);
    }
}
