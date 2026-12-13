package com.example.dunechest;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuildOriginTest {
    @Test void updatesExactlyOneWorldLineAndKeepsQuality() {
        var grade = Component.text("Rare | MK III");
        List<Component> old = List.of(grade, Component.text("Origin world: Arrakis"), Component.text("Origin world: Kaitain"));
        var result = GuildOrigin.update(old, "Caladan");
        assertEquals(2, result.size());
        assertSame(grade, result.getFirst());
        assertEquals("Origin world: Caladan", PlainTextComponentSerializer.plainText().serialize(result.getLast()));
        assertEquals(result, GuildOrigin.update(result, "Caladan"));
        assertEquals(3, old.size());
    }

    @Test void updatesTranslatedOriginWithoutAddingEnglishDuplicate() {
        var result = GuildOrigin.update(List.of(Component.text("Herkomstwereld: Arrakis")), "Caladan");
        assertEquals(1, result.size());
        assertEquals("Herkomstwereld: Caladan", PlainTextComponentSerializer.plainText().serialize(result.getFirst()));
    }
}
