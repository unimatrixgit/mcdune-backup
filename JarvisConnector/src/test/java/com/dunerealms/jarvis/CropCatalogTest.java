package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class CropCatalogTest {
    private static Path pack() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path found = dir.resolve("network/resource-pack/regional-crop-blocks/overlay/assets");
            if (Files.isDirectory(found)) return found;
        }
        throw new IllegalStateException("regional-crop-blocks overlay not found");
    }

    @Test
    void everyCropHasItsOwnPlantAndNoCommonFieldCropIsUsed() {
        Set<Material> seen = new HashSet<>();
        for (String id : CropCatalog.ids()) {
            Material carrier = CropCatalog.carrier(id);
            assertTrue(seen.add(carrier), id);
            assertTrue(CropCatalog.maxAge(carrier) >= 1, id);
        }
        for (Material common : new Material[] {Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS})
            assertFalse(seen.contains(common), common.name());
        assertNull(CropCatalog.carrier("unknown"));
    }

    @Test
    void onlyThosePlantsAreReskinnedByThePack() throws Exception {
        Set<String> names = new TreeSet<>();
        try (var list = Files.list(pack().resolve("minecraft/blockstates"))) {
            list.forEach(path -> names.add(path.getFileName().toString()));
        }
        Set<String> expected = new TreeSet<>();
        for (String id : CropCatalog.ids()) expected.add(CropCatalog.carrier(id).name().toLowerCase(Locale.ROOT) + ".json");
        assertEquals(expected, names);
    }

    @Test
    void everyCropHasRipeArtworkInThePack() {
        for (String id : CropCatalog.ids()) {
            String ripe = "witloof".equals(id) ? "witloof" : id + "_3";
            assertTrue(Files.isRegularFile(pack().resolve("dunerealms/textures/block/crops/" + ripe + ".png")), id);
        }
    }

    @Test
    void savedStagesBecomeMatchingGrowthValues() {
        assertEquals(0, CropCatalog.migratedAge("tomato", 7, 0, false));
        assertEquals(3, CropCatalog.migratedAge("tomato", 7, 1, false));
        assertEquals(5, CropCatalog.migratedAge("tomato", 7, 2, false));
        assertEquals(7, CropCatalog.migratedAge("tomato", 7, 3, true));
        assertEquals(2, CropCatalog.migratedAge("witloof", 4, 1, false));
        assertEquals(4, CropCatalog.migratedAge("witloof", 4, 3, true));
        assertEquals(0, CropCatalog.migratedAge("lettuce", 1, 2, false));
        assertEquals(1, CropCatalog.migratedAge("cabbage", 1, 3, true));
        assertEquals(3, CropCatalog.migratedAge("white_grapes", 3, 3, true));
        assertEquals(2, CropCatalog.migratedAge("white_grapes", 3, 3, false));
        assertEquals(4, CropCatalog.migratedAge("red_grapes", 4, 3, true));
        assertEquals(2, CropCatalog.regrowAge("white_grapes", 3));
        assertEquals(5, CropCatalog.regrowAge("tomato", 7));
        assertTrue(CropCatalog.picked("tomato") && CropCatalog.picked("red_grapes") && !CropCatalog.picked("cabbage"));
    }
}
