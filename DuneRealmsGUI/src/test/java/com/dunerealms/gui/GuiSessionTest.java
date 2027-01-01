package com.dunerealms.gui;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GuiSessionTest {
 @Test void wrongPlayerReopenedScreenAndDuplicateClicksCannotRunAConfirmedAction(){
  UUID player=UUID.randomUUID();GuiSession old=new GuiSession(player);assertFalse(old.claim(UUID.randomUUID()));
  GuiSession fresh=new GuiSession(player);assertFalse(old.claim(player));assertTrue(fresh.claim(player));assertFalse(fresh.claim(player));
  GuiSession expired=new GuiSession(player);expired.expire();assertFalse(expired.claim(player));
 }
}
