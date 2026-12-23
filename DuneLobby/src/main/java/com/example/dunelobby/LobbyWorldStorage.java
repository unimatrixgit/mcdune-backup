package com.example.dunelobby;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Discover an imported lobby in legacy or Paper's consolidated dimension layout. */
final class LobbyWorldStorage {
    private LobbyWorldStorage() {}

    private static Path migrated(File legacyFolder) throws IOException {
        Path legacy=legacyFolder.toPath().toAbsolutePath().normalize();
        Path container=legacy.getParent();
        String name=legacy.getFileName().toString();
        if (!name.matches("[a-zA-Z0-9_-]+")) throw new IOException("Invalid lobby world name");
        Properties properties=new Properties();
        try (var in=Files.newInputStream(container.resolve("server.properties"))) { properties.load(in); }
        String base=properties.getProperty("level-name","world");
        if (!base.matches("[a-zA-Z0-9_-]+")) throw new IOException("Invalid primary world name");
        return container.resolve(base).resolve("dimensions/minecraft").resolve(name.toLowerCase(java.util.Locale.ROOT));
    }

    static boolean imported(File legacyLevelDat) {
        if (legacyLevelDat.isFile()) return true;
        try {
            Path dimension=migrated(legacyLevelDat.getParentFile());
            if (!Files.isRegularFile(dimension.resolve("data/minecraft/world_gen_settings.dat")) ||
                !Files.isRegularFile(dimension.resolve("data/paper/metadata.dat"))) return false;
            try (var files=Files.list(dimension.resolve("region"))) {
                return files.anyMatch(p -> Files.isRegularFile(p) && p.getFileName().toString().matches("r\\.-?\\d+\\.-?\\d+\\.mca"));
            }
        } catch (IOException | RuntimeException unavailable) { return false; }
    }

    static boolean buildBlocked(File legacyFolder) {
        if (legacyFolder.exists()) return true;
        // Fail closed when storage cannot be determined; never regenerate an
        // incomplete or inaccessible migrated world.
        try { return Files.exists(migrated(legacyFolder)); }
        catch (IOException | RuntimeException unavailable) { return true; }
    }
}
