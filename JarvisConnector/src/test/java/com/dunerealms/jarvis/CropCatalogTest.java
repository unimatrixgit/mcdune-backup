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

    private static boolean usesVanillaAppearance(String id) {
        return Set.of("corrupted_wheat", "scottish_turnip", "truffle", "strawberries").contains(id);
    }

    @Test
    void noCommonFieldCropOrBerryBushIsReskinned() {
        Set<Material> seen = new HashSet<>();
        for (String id : CropCatalog.ids()) {
            Material carrier = CropCatalog.carrier(id);
            if (!usesVanillaAppearance(id)) seen.add(carrier);
            assertTrue(CropCatalog.maxAge(carrier) >= 1, id);
        }
        for (Material common : new Material[] {Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
                Material.SWEET_BERRY_BUSH, Material.PUMPKIN_STEM, Material.MELON_STEM})
            assertFalse(seen.contains(common), common.name());
        assertEquals(Material.WHEAT, CropCatalog.carrier("corrupted_wheat"));
        assertEquals(Material.BEETROOTS, CropCatalog.carrier("scottish_turnip"));
        assertEquals(3, CropCatalog.ripeAge(Material.BEETROOTS));
        assertEquals(Set.of("sigma_draconis_iv"), RegionalCrops.origins("scottish_turnip"));
        assertNull(CropCatalog.carrier("unknown"));
    }

    @Test
    void strawberryBushAndTruffleUseIndependentStockAndOnlyDropTheirFruit() {
        assertEquals(Material.SWEET_BERRY_BUSH, CropCatalog.carrier("strawberries"));
        assertEquals(Set.copyOf(RegionalFoodAcquisition.STRAWBERRY_WORLDS), RegionalCrops.origins("strawberries"));
        assertEquals("strawberries_seeds", CropCatalog.plantingStock("strawberries"));
        assertFalse(CropCatalog.dropsSeeds("strawberries"));
        assertEquals(Material.DEAD_BUSH, CropCatalog.carrier("truffle"));
        assertEquals(Set.of("giedi_prime"), RegionalCrops.origins("truffle"));
        assertTrue(CropCatalog.managedAge("truffle"));
        assertFalse(CropCatalog.compact("truffle"));
        assertEquals("truffle", CropCatalog.plantingStock("truffle"));
        assertFalse(CropCatalog.dropsSeeds("truffle"));
        assertTrue(CropCatalog.dropsSeeds("tomato"));
    }

    @Test
    void tomatoesAndSproutsUseDisjointFiveStageCarrierCodesAndMigrateLegacyRipeness() {
        assertEquals(Material.TRIPWIRE, CropCatalog.carrier("tomato"));
        assertEquals(Material.TRIPWIRE, CropCatalog.carrier("brussels_sprouts"));
        for (int age = 0; age <= CropCatalog.COMPACT_RIPE; age++) {
            assertEquals(8 + age, CropCatalog.compactCode("tomato", age));
            assertEquals(age, CropCatalog.compactCode("brussels_sprouts", age));
        }
        assertEquals(0, CropCatalog.compactMigrationAge(0));
        assertEquals(3, CropCatalog.compactMigrationAge(5));
        assertEquals(4, CropCatalog.compactMigrationAge(6));
        assertEquals(4, CropCatalog.compactMigrationAge(7));
    }

    @Test
    void onlyThosePlantsAreReskinnedByThePack() throws Exception {
        Set<String> names = new TreeSet<>();
        try (var list = Files.list(pack().resolve("minecraft/blockstates"))) {
            list.forEach(path -> names.add(path.getFileName().toString()));
        }
        Set<String> expected = new TreeSet<>();
        for (String id : CropCatalog.ids()) if (!usesVanillaAppearance(id)) expected.add(CropCatalog.carrier(id).name().toLowerCase(Locale.ROOT) + ".json");
        assertEquals(expected, names);
    }

    @Test
    void everyCropHasRipeArtworkInThePack() {
        for (String id : CropCatalog.ids()) {
            if (usesVanillaAppearance(id)) continue;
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
    }
}
