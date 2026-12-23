package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LocalCookingCatalogueTest {
    @Test
    void everyLocalRecipeLoadsThroughTheProductionParser() throws Exception {
        try (var stream = RegionalCooking.class.getResourceAsStream("/regional-cooking.json")) {
            var rows = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("items");
            var parse = RegionalCooking.class.getDeclaredMethod("parse", com.google.gson.JsonObject.class);
            parse.setAccessible(true);
            for (var element : rows) {
                var row = element.getAsJsonObject();
                if (row.has("localIngredients")) {
                    assertDoesNotThrow(() -> parse.invoke(null, row), row.get("id").getAsString());
                }
            }
        }
    }
}
