package com.dunerealms.gui;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MenuEntryRoutesTest {
 @Test void everyCodexServiceHasAnExplicitEntryIncludingCookbook(){
  for(String id:Set.of("hub","travel","exchange","clan","company","missions","spice","war","politics","house","equipment","bank","atm","withdraw","lore","cookbook","mentat"))
   assertEquals(id,SuppliedMenus.route("drgui",new String[]{id}),id);
  assertEquals("missions",SuppliedMenus.route("drgui",new String[]{"quests"}));
 }
 @Test void guildEntryDoesNotDependOnAWorldAndTargetedCancellationRemainsNative(){
  assertEquals("travel",SuppliedMenus.route("guildtravel",new String[]{}));
  assertNull(SuppliedMenus.route("guildtravel",new String[]{"cancel"}));
  assertNull(SuppliedMenus.route("drgui",new String[]{"previewitem","id","1"}));
  assertNull(SuppliedMenus.route("drgui",new String[]{"movenpc","stilgar"}));
  assertNull(SuppliedMenus.route("drgui",new String[]{"unknown"}));
 }
}
