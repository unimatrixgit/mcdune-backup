package com.dunerealms.jarvis;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TekkitProcessingTest {
    @Test void palletExtractionIsSeparateFromResin() {
        var unpack = new NamespacedKey("dunerealms","extractor_unpack_pale_oak_log");
        assertTrue(FoodWorkshops.directProcessing(unpack));
        assertFalse(FoodWorkshops.directMaceration(unpack));
        assertEquals(1, FoodWorkshops.macerateInputs(unpack.getKey()));
        assertTrue(FoodWorkshops.directMaceration(new NamespacedKey("dunerealms","macerator_crush_pale_oak_pallet")));
        assertFalse(FoodWorkshops.directProcessing(new NamespacedKey("other",unpack.getKey())));
    }

    @Test void onlyMaceratorsRunAtTenTimesBaseSpeed() {
        assertEquals(40, FoodWorkshops.workshopDuration(true, 400));
        assertEquals(11, FoodWorkshops.workshopDuration(true, 101));
        assertEquals(1, FoodWorkshops.workshopDuration(true, 1));
        assertEquals(100, FoodWorkshops.workshopDuration(false, 400));
    }

    @Test void quarterDurationRoundsUp() {
        assertEquals(50, BatBox.boostedDuration(200));
        assertEquals(25, BatBox.boostedDuration(100));
        assertEquals(100, BatBox.boostedDuration(400));
        assertEquals(26, BatBox.boostedDuration(101));
        assertEquals(1, BatBox.boostedDuration(1));
    }

    @Test void clearAndAllDyedGlassHaveMatchingPanes() throws Exception {
        var path = Path.of("../network/content-assets/cookbook/regional-cooking.json");
        var rows = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("additionalRecipes");
        var seen = new HashSet<String>();
        for (var element : rows) {
            var row = element.getAsJsonObject();
            String id = row.get("id").getAsString();
            if (!id.startsWith("macerator_crush_") || !id.endsWith("glass")) continue;
            assertTrue(FoodWorkshops.directMaceration(new NamespacedKey("dunerealms", id)));
            var input = row.getAsJsonArray("inputs").get(0).getAsJsonObject();
            String glass = input.get("id").getAsString();
            assertTrue(seen.add(glass));
            assertEquals(1, input.get("amount").getAsInt());
            assertEquals(glass + "_pane", row.get("output").getAsString());
            assertEquals(4, row.get("amount").getAsInt());
            assertEquals("flour_mill", row.get("machine").getAsString());
        }
        assertTrue(seen.contains("minecraft:glass"));
        assertEquals(17, seen.size());
    }
    @Test void masonryAndDirtHaveUniqueInputsAndKeepSandAvailable() throws Exception {
        var path = Path.of("../network/content-assets/cookbook/regional-cooking.json");
        var rows = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("additionalRecipes");
        var outputs = new java.util.HashMap<String,String>();
        for (var entry : rows) {
            var row = entry.getAsJsonObject();
            if (!row.has("machine") || !"flour_mill".equals(row.get("machine").getAsString())) continue;
            var input = row.getAsJsonArray("inputs").get(0).getAsJsonObject();
            String key = input.get("id").getAsString();
            String out = row.get("output").getAsString();
            assertNull(outputs.put(key,out), key);
            String id = row.get("id").getAsString();
            if (!id.startsWith("macerator_crush_masonry_")) continue;
            assertTrue(FoodWorkshops.directMaceration(new NamespacedKey("dunerealms",id)));
            assertEquals(1, input.get("amount").getAsInt());
            assertEquals(1, row.get("amount").getAsInt());
            for (String material : java.util.List.of(key,out))
                assertNotNull(org.bukkit.Material.valueOf(material.substring(10).toUpperCase(java.util.Locale.ROOT)));
        }
        assertEquals("minecraft:stone_bricks", outputs.get("minecraft:stone"));
        assertEquals("minecraft:deepslate_bricks", outputs.get("minecraft:deepslate"));
        assertEquals("minecraft:sand", outputs.get("minecraft:cobblestone"));
        assertEquals("stone_dust", outputs.get("minecraft:gravel"));
        assertEquals(4, FoodWorkshops.macerateInputs("macerator_crush_coarse_dirt"));
        assertEquals("minecraft:dirt", outputs.get("minecraft:coarse_dirt"));
    }
}
