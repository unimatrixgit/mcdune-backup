package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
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
    void everyRequestedModelHasAnItemDefinitionBlockModelAndAtlasEntry() throws Exception {
        Path assets = pack();
        String atlas = Files.readString(assets.resolve("minecraft/atlases/blocks.json"));
        assertFalse(Files.exists(assets.resolve("minecraft/atlases/items.json")));
        for (String model : CropCatalog.allModels()) {
            Path item = assets.resolve("dunerealms/items/crops/" + model + ".json");
            assertTrue(Files.isRegularFile(item), "missing item definition " + model);
            assertTrue(Files.readString(item).contains("dunerealms:block/crops/" + model), model);
            assertTrue(Files.isRegularFile(assets.resolve("dunerealms/models/block/crops/" + model + ".json")), "missing model " + model);
        }
        for (String id : CropCatalog.ids()) {
            String ripe = "witloof".equals(id) ? "witloof" : id + "_3";
            assertTrue(Files.isRegularFile(assets.resolve("dunerealms/textures/block/crops/" + ripe + ".png")), id);
        }
        assertTrue(atlas.contains("dunerealms:block/crops/witloof_0"));
    }

    @Test
    void onlyTheCarrierBlocksAreReskinnedAndWheatStaysVanilla() throws Exception {
        var states = pack().resolve("minecraft/blockstates");
        var names = new java.util.TreeSet<String>();
        try (var list = Files.list(states)) { list.forEach(path -> names.add(path.getFileName().toString())); }
        var expected = new java.util.TreeSet<String>();
        for (String id : CropCatalog.ids()) expected.add(CropCatalog.carrier(id).name().toLowerCase(java.util.Locale.ROOT) + ".json");
        assertEquals(expected, names);
        assertFalse(names.contains("wheat.json"));
    }

    @Test
    void grapesGrowFromSaplingToVineToFruit() {
        assertEquals("red_grapes_0", CropCatalog.lower("red_grapes", 0, true));
        assertNull(CropCatalog.upper("red_grapes", 1, true));
        assertEquals("red_grapes_stem", CropCatalog.lower("red_grapes", 2, true));
        assertEquals("red_grapes_empty", CropCatalog.upper("red_grapes", 2, true));
        assertEquals("red_grapes_3", CropCatalog.lower("white_grapes".replace("white", "red"), 3, true));
        assertEquals("white_grapes_top", CropCatalog.upper("white_grapes", 3, true));
        assertEquals("white_grapes_stem", CropCatalog.lower("white_grapes", 3, false));
        assertEquals("white_grapes_empty", CropCatalog.upper("white_grapes", 3, false));
    }

    @Test
    void otherCropsStayOneBlockExceptRipeTomato() {
        for (String id : new String[] {"lettuce", "cabbage", "witloof", "brussels_sprouts"})
            for (int stage = 0; stage <= CropCatalog.RIPE; stage++) {
                assertNull(CropCatalog.upper(id, stage, true));
                assertEquals(id + "_" + stage, CropCatalog.lower(id, stage, true));
            }
        assertNull(CropCatalog.upper("tomato", 2, true));
        assertNotNull(CropCatalog.upper("tomato", 3, true));
        assertNull(CropCatalog.upper("tomato", 3, false));
    }

    @Test
    void everyCropHasAGrowthTime() {
        for (String id : CropCatalog.ids()) assertTrue(CropCatalog.stageTicks(id) >= 3600, id);
    }

    @Test
    void everyCropHasItsOwnCarrierBlock() {
        var seen = new java.util.HashSet<org.bukkit.Material>();
        for (String id : CropCatalog.ids()) assertTrue(seen.add(CropCatalog.carrier(id)), id);
        assertFalse(seen.contains(org.bukkit.Material.WHEAT));
        assertNull(CropCatalog.carrier("unknown"));
    }

    @Test
    void savedStagesBecomeMatchingBlockAges() {
        assertEquals(0, CropCatalog.migratedAge("lettuce", 7, 0, false));
        assertEquals(3, CropCatalog.migratedAge("lettuce", 7, 1, false));
        assertEquals(5, CropCatalog.migratedAge("lettuce", 7, 2, false));
        assertEquals(7, CropCatalog.migratedAge("lettuce", 7, 3, true));
        assertEquals(2, CropCatalog.migratedAge("witloof", 3, 2, false));
        assertEquals(3, CropCatalog.migratedAge("witloof", 3, 3, true));
        assertEquals(3, CropCatalog.migratedAge("white_grapes", 3, 3, true));
        assertEquals(2, CropCatalog.migratedAge("white_grapes", 3, 3, false));
        assertEquals(4, CropCatalog.migratedAge("red_grapes", 4, 3, true));
        assertEquals(2, CropCatalog.migratedAge("red_grapes", 4, 2, false));
        assertEquals(1, CropCatalog.migratedAge("red_grapes", 4, 1, false));
        assertEquals(2, CropCatalog.regrowAge("white_grapes", 3));
        assertEquals(5, CropCatalog.regrowAge("tomato", 7));
        assertTrue(CropCatalog.picked("tomato") && CropCatalog.picked("red_grapes") && !CropCatalog.picked("cabbage"));
    }
}
