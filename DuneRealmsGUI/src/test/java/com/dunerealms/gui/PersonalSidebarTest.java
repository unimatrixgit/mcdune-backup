package com.dunerealms.gui;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PersonalSidebarTest {
 @Test void unavailableResponseClearsOldValues(){
  var lines=PersonalSidebar.lines(null,null);
  assertEquals(16,lines.size());
  assertTrue(lines.get(5).endsWith("—"));
  assertTrue(lines.get(14).endsWith("—"));
  assertTrue(lines.get(15).endsWith("—"));
 }
 @Test void missingOrInvalidBriefingAndWarStatsAreSafe(){
  for(String json:new String[]{"{}","{\"briefing\":null}","{\"briefing\":[]}",
          "{\"briefing\":{\"wars\":null}}","{\"briefing\":{\"wars\":false}}"}){
   assertEquals(PersonalSidebar.lines(null,null),PersonalSidebar.lines(JsonParser.parseString(json).getAsJsonObject(),null));
  }
 }
 @Test void healthyResponseAfterUnavailableRendersRealStats(){
  PersonalSidebar.lines(null,null);
  var data=JsonParser.parseString("{\"briefing\":{\"bank\":{\"balance\":45},\"wars\":{\"won\":3,\"lost\":1}}}").getAsJsonObject();
  var lines=PersonalSidebar.lines(data,"Atreides");
  assertTrue(lines.get(5).endsWith("45.00 DM"));
  assertTrue(lines.get(6).endsWith("Atreides"));
  assertTrue(lines.get(14).endsWith("3"));
  assertTrue(lines.get(15).endsWith("1"));
 }
}
