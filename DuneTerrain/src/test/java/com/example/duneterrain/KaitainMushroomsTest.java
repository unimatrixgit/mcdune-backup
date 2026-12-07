package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KaitainMushroomsTest {
    @Test void fungalAreasAreRareInlandAndKeepSpawnAndCoastsIntact() {
        for (long seed : new long[]{12345, -810567412}) {
            int fungal = 0;
            int samples = 0;
            for (int x = -8192; x <= 8192; x += 128) {
                for (int z = -8192; z <= 8192; z += 128) {
                    int height = TemperateLandscape.height(seed, x, z, "kaitain");
                    if (TemperateLandscape.kaitainMushrooms(seed, x, z, height)) fungal++;
                    samples++;
                }
            }
            assertTrue(fungal > 0 && fungal < samples / 12, "Rare inland patches for seed " + seed);
            assertFalse(TemperateLandscape.kaitainMushrooms(seed, 0, 0, 84));
            assertFalse(TemperateLandscape.kaitainMushrooms(seed, 4096, -4096, 62));
            assertFalse(TemperateLandscape.kaitainMushrooms(seed, 4096, -4096, 124));
        }
    }

    @Test void kaitainAllowsMooshroomsAndStillRejectsHostiles() {
        assertTrue(PlanetMobs.allowedSpawn("kaitain", "MOOSHROOM", true, "NATURAL"));
        assertFalse(PlanetMobs.allowedSpawn("kaitain", "ZOMBIE", true, "NATURAL"));
        assertFalse(PlanetMobs.allowedSpawn("kaitain", "CAVE_SPIDER", true, "SPAWNER"));
    }
}
