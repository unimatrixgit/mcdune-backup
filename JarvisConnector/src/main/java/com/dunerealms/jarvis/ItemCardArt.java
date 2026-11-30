package com.dunerealms.jarvis;

import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class ItemCardArt {
    private static final Key FONT = Key.key("dunerealms", "card_art");
    private final Map<String,Integer> glyphs;

    ItemCardArt(InputStream source) {
        if (source == null) throw new IllegalArgumentException("Missing item-card glyph index.");
        var json = JsonParser.parseReader(new InputStreamReader(source, StandardCharsets.UTF_8)).getAsJsonObject();
        var byItem = new HashMap<String,Integer>();
        for (var entry : json.entrySet()) {
            int codePoint = entry.getValue().getAsInt();
            if (entry.getKey().equals("generic") ? codePoint != 0xe000 : codePoint < 0xe100 || codePoint > 0xf8ff) {
                throw new IllegalArgumentException("Invalid item-card glyph.");
            }
            byItem.put(entry.getKey(),codePoint);
        }
        if (!byItem.containsKey("generic")) throw new IllegalArgumentException("Missing generic item-card glyph.");
        glyphs = Map.copyOf(byItem);
    }

    Component banner(String template, String model, String material, String quality) {
        Integer glyph = glyphs.get(template);
        if (glyph == null && model != null) glyph = glyphs.get(model);
        if (glyph == null) glyph = glyphs.get("minecraft:"+material+"/"+quality);
        if (glyph == null) glyph = glyphs.get("generic");
        return Component.text(Character.toString(glyph), NamedTextColor.WHITE)
            .font(FONT).decoration(TextDecoration.ITALIC,false);
    }
}
