package com.dunerealms.gui;
import org.junit.jupiter.api.Test;import java.util.*;import static org.junit.jupiter.api.Assertions.*;
class NameplateStyleTest {
 @Test void identityFollowsTheApprovedOrderAndOmitsMissingFields(){
  var identity=new NameplateStyle.Identity(true,true,List.of("Emperor"),List.of("MOM"),List.of("Unicorp"),List.of("Imperium"));
  var lines=NameplateStyle.lines("Player","atreides","Aerdrecht",identity,41,42);
  assertEquals(5,lines.size());assertTrue(lines.get(0).contains("[STAFF]"));assertTrue(lines.get(0).contains("[VIP]"));assertEquals("&aAerdrecht",lines.get(1));assertEquals("&6Emperor",lines.get(2));assertEquals("&aMOM &8· &bUnicorp &8· &dImperium",lines.get(3));assertEquals("&c♥ 20.5/21",lines.get(4));
  var basic=NameplateStyle.lines("Player",null,null,null,20,20);assertEquals(List.of("&fPlayer","&c♥ 10/10"),basic);
 }
 @Test void numericHeartsStayBoundedAndCannotBecomeRepeatedIcons(){assertEquals("&c♥ 21/21",NameplateStyle.hearts(100,42));assertEquals("&c♥ 0/10",NameplateStyle.hearts(-2,20));assertEquals("&c♥ 0/0",NameplateStyle.hearts(Double.NaN,Double.NaN));assertEquals(1,NameplateStyle.hearts(42,42).chars().filter(c->c=='♥').count());assertFalse(NameplateStyle.clean("%vault_balance%&c<click>\n").matches(".*[%&<>\\n].*"));}
}
