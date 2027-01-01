package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SuppliedMenusTest {
 @Test void nativeContactFamiliesRetainTheirPresentationSection(){
  assertEquals("missions",SuppliedMenus.section("NPC dashboard · Stilgar"));
  assertEquals("war",SuppliedMenus.section("War Muster Room"));
  assertEquals("exchange",SuppliedMenus.section("Exchange · Buy"));
  assertEquals("travel",SuppliedMenus.section("Spacing Guild · Imperial passage"));
  assertEquals("clan",SuppliedMenus.section("Clan home"));
 }
}
