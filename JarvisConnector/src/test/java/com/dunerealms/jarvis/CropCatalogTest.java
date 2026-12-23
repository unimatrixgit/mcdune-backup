package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.StringReader;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class CropCatalogTest {
    @Test void desertSaladUsesExistingCabbageStagesAndSeeds() {
        assertEquals(Set.of("arrakis","sigma_draconis_iv"),RegionalCrops.origins("cabbage"));
        assertEquals("cabbage_seeds",CropCatalog.plantingStock("cabbage"));
        assertEquals(2,CropCatalog.seedCount("cabbage",true));
        assertEquals(3,CropCatalog.ripe("cabbage"));
    }
    @Test void regionalSeedMarkerDoesNotClaimVanillaSeeds() {
        assertTrue(CropCatalog.regionalSeedMarker("lettuce_seeds"));
        assertTrue(CropCatalog.regionalSeedMarker("ashcap_mushroom_seeds"));
        assertTrue(CropCatalog.regionalSeedMarker("tomato_seeds"));
        assertFalse(CropCatalog.regionalSeedMarker("wheat_seeds"));
        assertFalse(CropCatalog.regionalSeedMarker("truffle_seeds"));
        assertFalse(CropCatalog.regionalSeedMarker("lettuce"));
        assertFalse(CropCatalog.regionalSeedMarker(null));
    }

    @Test void neighbourChangesCanAliasEveryCropStage() {
        int ripe = CropCatalog.code("witloof", 3);
        assertEquals(CropCatalog.code("red_grapes", 3), ripe ^ 4);
        for (int code = 1; code <= CropCatalog.LAST_CODE; code++) {
            String id = CropCatalog.idOf(code);
            boolean aliases = false;
            for (int bit = 1; bit <= 8; bit <<= 1) {
                String shown = CropCatalog.idOf(code ^ bit);
                if (shown != null && !shown.equals(id)) aliases = true;
            }
            assertTrue(aliases, id);
        }
    }

    private static Path packRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path found = dir.resolve("network/resource-pack/regional-crop-blocks");
            if (Files.isDirectory(found.resolve("overlay/assets"))) return found;
        }
        throw new IllegalStateException("regional-crop-blocks pack not found");
    }

    private static Path pack() { return packRoot().resolve("overlay/assets"); }

    @Test
    void everyCropAgeHasItsOwnReservedTripwireCode() {
        Set<Integer> seen = new HashSet<>();
        int total = 0;
        for (String id : CropCatalog.ids()) {
            assertTrue(CropCatalog.stages(id) == 4 || CropCatalog.stages(id) == 5, id);
            for (int age = 0; age < CropCatalog.stages(id); age++) {
                int code = CropCatalog.code(id, age);
                assertTrue(code >= 1 && code <= 61, id + age);
                assertTrue(seen.add(code), "duplicate code " + code);
                assertEquals(id, CropCatalog.idOf(code));
                assertEquals(age, CropCatalog.ageOf(code));
                assertEquals(code, CropCatalog.code(CropCatalog.north(code), CropCatalog.east(code), CropCatalog.south(code),
                    CropCatalog.west(code), CropCatalog.powered(code), CropCatalog.disarmed(code)));
                total++;
            }
        }
        assertEquals(61, total);
        assertEquals(61, CropCatalog.LAST_CODE);
        assertEquals(14, CropCatalog.ids().size());
        assertNull(CropCatalog.idOf(0));
        assertNull(CropCatalog.idOf(62));
        assertEquals(-1, CropCatalog.ageOf(0));
    }

    @Test
    void ageIsClampedAndTheFiveOriginalCompactCropsKeepFiveStages() {
        for (String id : List.of("tomato", "brussels_sprouts", "sootroot", "slag_pepper", "ashcap_mushroom"))
            assertEquals(5, CropCatalog.stages(id), id);
        for (String id : List.of("lettuce", "cabbage", "white_grapes", "red_grapes", "witloof", "corrupted_wheat",
                "scottish_turnip", "strawberries", "truffle"))
            assertEquals(4, CropCatalog.stages(id), id);
        assertEquals(CropCatalog.code("tomato", 4), CropCatalog.code("tomato", 99));
        assertEquals(CropCatalog.code("tomato", 0), CropCatalog.code("tomato", -3));
        assertEquals(3, CropCatalog.ripe("cabbage"));
    }

    @Test
    void ripeStrawberriesReturnPlantingStockAndTrufflesRemainSelfPlanting() {
        assertEquals(Set.copyOf(RegionalFoodAcquisition.STRAWBERRY_WORLDS), RegionalCrops.origins("strawberries"));
        assertEquals("strawberries_seeds", CropCatalog.plantingStock("strawberries"));
        assertEquals(2, CropCatalog.seedCount("strawberries", true));
        assertEquals(0, CropCatalog.seedCount("strawberries", false));
        assertEquals(Set.of("giedi_prime"), RegionalCrops.origins("truffle"));
        assertEquals("truffle", CropCatalog.plantingStock("truffle"));
        assertEquals(0, CropCatalog.seedCount("truffle", true));
        assertEquals(2, CropCatalog.seedCount("tomato", false));
        assertEquals(Set.of("sigma_draconis_iv"), RegionalCrops.origins("scottish_turnip"));
    }

    @Test
    void cropsPlantedAsOtherPlantsByEarlierVersionsAreRecognisedAndRescaled() {
        assertTrue(CropCatalog.legacyCarrier("white_grapes", Material.MANGROVE_PROPAGULE));
        assertTrue(CropCatalog.legacyCarrier("witloof", Material.MANGROVE_PROPAGULE));
        assertTrue(CropCatalog.legacyCarrier("red_grapes", Material.PITCHER_CROP));
        assertTrue(CropCatalog.legacyCarrier("lettuce", Material.TORCHFLOWER_CROP));
        assertTrue(CropCatalog.legacyCarrier("cabbage", Material.ACACIA_SAPLING));
        assertTrue(CropCatalog.legacyCarrier("truffle", Material.DEAD_BUSH));
        assertTrue(CropCatalog.legacyCarrier("strawberries", Material.SWEET_BERRY_BUSH));
        assertTrue(CropCatalog.legacyCarrier("corrupted_wheat", Material.WHEAT));
        assertTrue(CropCatalog.legacyCarrier("scottish_turnip", Material.BEETROOTS));
        assertTrue(CropCatalog.legacyCarrier("tomato", Material.PUMPKIN_STEM));
        assertFalse(CropCatalog.legacyCarrier("tomato", Material.WHEAT));
        assertFalse(CropCatalog.legacyCarrier("unknown", Material.WHEAT));
        // A saved ripe crop stays ripe, a seedling stays a seedling, and the middle follows the new scale.
        assertEquals(3, CropCatalog.scaleAge("corrupted_wheat", 7, CropCatalog.legacyRipe(Material.WHEAT)));
        assertEquals(0, CropCatalog.scaleAge("corrupted_wheat", 0, 7));
        assertEquals(1, CropCatalog.scaleAge("corrupted_wheat", 3, 7));
        assertEquals(3, CropCatalog.scaleAge("strawberries", 3, 3));
        assertEquals(3, CropCatalog.scaleAge("white_grapes", 4, 4));
        assertEquals(3, CropCatalog.scaleAge("truffle", 4, 4));
        assertEquals(4, CropCatalog.scaleAge("tomato", 6, CropCatalog.legacyRipe(Material.PUMPKIN_STEM)));
        assertEquals(4, CropCatalog.scaleAge("tomato", 0, -1));
        assertEquals(3, CropCatalog.scaleAge("lettuce", 1, 1));
        assertEquals(0, CropCatalog.scaleAge("lettuce", 0, 1));
    }

    @Test
    void thePackReskinsOnlyTripwireAndGivesEveryCropStateItsModel() throws Exception {
        Set<String> names = new TreeSet<>();
        try (var list = Files.list(pack().resolve("minecraft/blockstates"))) {
            list.forEach(path -> names.add(path.getFileName().toString()));
        }
        assertEquals(Set.of("tripwire.json"), names);

        var spec = JsonParser.parseString(Files.readString(packRoot().resolve("crop-states.json"))).getAsJsonObject()
            .getAsJsonArray("crops");
        var variants = JsonParser.parseString(Files.readString(pack().resolve("minecraft/blockstates/tripwire.json")))
            .getAsJsonObject().getAsJsonObject("variants");
        assertEquals(128, variants.size());
        assertEquals(CropCatalog.ids().size(), spec.size());
        for (int i = 0; i < spec.size(); i++) {
            var entry = spec.get(i).getAsJsonObject();
            String id = entry.get("id").getAsString();
            assertEquals(CropCatalog.ids().get(i), id);
            var models = entry.getAsJsonArray("models");
            assertEquals(CropCatalog.stages(id), models.size(), id);
            for (int age = 0; age < models.size(); age++) {
                int code = CropCatalog.code(id, age);
                String key = "attached=false,disarmed=" + CropCatalog.disarmed(code) + ",east=" + CropCatalog.east(code)
                    + ",north=" + CropCatalog.north(code) + ",powered=" + CropCatalog.powered(code)
                    + ",south=" + CropCatalog.south(code) + ",west=" + CropCatalog.west(code);
                String model = models.get(age).getAsString();
                assertEquals(model, variants.getAsJsonObject(key).get("model").getAsString(), id + age);
                if (model.startsWith("dunerealms:"))
                    assertTrue(Files.isRegularFile(pack().resolve("dunerealms/models/" + model.substring("dunerealms:".length()) + ".json")), model);
            }
        }
        // Plain tripwire and every attached state keep their vanilla models.
        assertTrue(variants.getAsJsonObject("attached=false,disarmed=false,east=false,north=false,powered=false,south=false,west=false")
            .get("model").getAsString().startsWith("minecraft:block/tripwire_"));
        for (var entry : variants.entrySet())
            if (entry.getKey().contains("attached=true"))
                assertTrue(entry.getValue().getAsJsonObject().get("model").getAsString().startsWith("minecraft:block/tripwire_attached_"));
    }

    @Test
    void jarvisAndTheIxianHarvestersStillReachTheCropsThroughTheSameEntryPoints() throws Exception {
        var harvest = RegionalCrops.class.getDeclaredMethod("ixianHarvest", Plugin.class, Block.class, ItemStack.class, boolean.class);
        assertTrue(Modifier.isStatic(harvest.getModifiers()));
        assertEquals(List.class, harvest.getReturnType());
        var drops = JarvisTranslator.class.getMethod("ixianCropDrops", Block.class, ItemStack.class, boolean.class);
        assertEquals(List.class, drops.getReturnType());
        assertEquals(ItemStack.class, JarvisTranslator.class.getMethod("ixianCropHarvest", Block.class, ItemStack.class, boolean.class).getReturnType());
        assertEquals(org.bukkit.block.data.BlockData.class, JarvisTranslator.class.getMethod("ixianCropReplantState", Block.class).getReturnType());
    }

    @Test
    void thePaperSettingThatKeepsCropStatesStableIsRecognised() {
        assertTrue(RegionalCrops.disablesTripwireUpdates(new StringReader("block-updates:\n  disable-tripwire-updates: true\n")));
        assertFalse(RegionalCrops.disablesTripwireUpdates(new StringReader("block-updates:\n  disable-tripwire-updates: false\n")));
        assertFalse(RegionalCrops.disablesTripwireUpdates(new StringReader("block-updates:\n  disable-noteblock-updates: true\n")));
        assertFalse(RegionalCrops.disablesTripwireUpdates(new StringReader("")));
    }
}
