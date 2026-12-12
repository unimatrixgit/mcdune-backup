package com.dunerealms.jarvis;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TekkitProcessingTest {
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
}
