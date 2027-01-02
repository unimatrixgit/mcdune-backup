package com.dunerealms.jarvis;

import org.junit.jupiter.api.Test;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.TextComponent;
import static org.junit.jupiter.api.Assertions.*;

class ItemCardArtTest {
    @Test void knownItemsAndGenericFallbackUseTheCardFont() {
        var art=new ItemCardArt(getClass().getResourceAsStream("/item-card-glyphs.json"));
        var spy=(TextComponent)art.banner("spy_module","dunerealms:spy_module","egg","uncommon");
        var diamond=(TextComponent)art.banner("unknown",null,"diamond_shovel","mythic");
        var unknown=(TextComponent)art.banner("unknown",null,"missing","common");
        assertEquals(Key.key("dunerealms","card_art"),spy.font());
        assertTrue(spy.content().codePointAt(0)>=0xe100);
        assertTrue(diamond.content().codePointAt(0)>=0xe100);
        assertNotEquals(spy.content(),diamond.content());
        assertEquals("\ue000",unknown.content());
    }
}
