package com.dunerealms.menus;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiaClipboardTest {
    @Test void copiesTheCompleteReferenceWithoutSubmittingAnyCommand(){
        String id="RIA-0123456789ABCDEF0123456789ABCDEF";
        var message=RiaClipboard.message(" "+id.toLowerCase(java.util.Locale.ROOT)+" ");
        assertEquals(ClickEvent.Action.COPY_TO_CLIPBOARD,message.clickEvent().action());
        assertEquals(id,message.clickEvent().value());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(message).contains(id));
    }
    @Test void incompleteOrForeignReferencesCannotBecomeCopyActions(){
        for(String invalid:new String[]{null,"","RIA-1234","ITM-0123456789ABCDEF0123456789ABCDEF"})
            assertThrows(IllegalArgumentException.class,()->RiaClipboard.message(invalid));
    }
}
