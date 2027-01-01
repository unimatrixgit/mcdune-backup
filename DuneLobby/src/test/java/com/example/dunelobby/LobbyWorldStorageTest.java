package com.example.dunelobby;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class LobbyWorldStorageTest {
    @TempDir Path root;
    @Test void recognizesLegacyLobbyWithoutRegeneration() throws Exception {
        Path old=root.resolve("guild_lobby");
        Files.createDirectories(old);
        Files.writeString(old.resolve("level.dat"),"existing");
        assertTrue(LobbyWorldStorage.imported(old.resolve("level.dat").toFile()));
        assertTrue(LobbyWorldStorage.buildBlocked(old.toFile()));
    }
    @Test void recognizesConsolidatedPaperDimensionAndBlocksBuild() throws Exception {
        Files.writeString(root.resolve("server.properties"),"level-name=lobby_base\n");
        Path old=root.resolve("guild_lobby");
        Path dim=root.resolve("lobby_base/dimensions/minecraft/guild_lobby");
        Files.createDirectories(dim.resolve("data/minecraft"));
        Files.createDirectories(dim.resolve("data/paper"));
        Files.createDirectories(dim.resolve("region"));
        Files.writeString(dim.resolve("data/minecraft/world_gen_settings.dat"),"existing");
        Files.writeString(dim.resolve("data/paper/metadata.dat"),"existing");
        Files.writeString(dim.resolve("region/r.-1.0.mca"),"existing");
        assertFalse(Files.exists(old));
        assertTrue(LobbyWorldStorage.imported(old.resolve("level.dat").toFile()));
        assertTrue(LobbyWorldStorage.buildBlocked(old.toFile()));
    }
    @Test void incompleteDimensionIsNeverRebuilt() throws Exception {
        Files.writeString(root.resolve("server.properties"),"level-name=lobby_base\n");
        Path old=root.resolve("guild_lobby");
        Files.createDirectories(root.resolve("lobby_base/dimensions/minecraft/guild_lobby"));
        assertFalse(LobbyWorldStorage.imported(old.resolve("level.dat").toFile()));
        assertTrue(LobbyWorldStorage.buildBlocked(old.toFile()));
    }
    @Test void absentWorldIsOnlyBuildableWithKnownStorage() throws Exception {
        Path old=root.resolve("guild_lobby");
        assertTrue(LobbyWorldStorage.buildBlocked(old.toFile()));
        Files.writeString(root.resolve("server.properties"),"level-name=lobby_base\n");
        assertFalse(LobbyWorldStorage.imported(old.resolve("level.dat").toFile()));
        assertFalse(LobbyWorldStorage.buildBlocked(old.toFile()));
    }
}
