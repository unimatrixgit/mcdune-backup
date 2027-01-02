package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class TransporterTest {
 @Test void namesAreCleanedAndCapped(){
  assertEquals("Home Base",Transporter.cleanName("  Home   Base "));
  assertEquals("Arrakis 2",Transporter.cleanName("Arrakis §2<>"));
  assertEquals("",Transporter.cleanName("§§<>"));
  assertEquals(Transporter.NAME_MAX,Transporter.cleanName("x".repeat(60)).length());
  assertEquals("Café d'Or",Transporter.cleanName("Café d'Or"));
 }
 @Test void lowestFreeSlotIsReusedAndFullNetworkIsRejected(){
  assertEquals(1,Transporter.freeSlot(Set.of(),16));
  assertEquals(2,Transporter.freeSlot(Set.of(1,3),16));
  var all=new HashSet<Integer>();for(int i=1;i<=16;i++)all.add(i);
  assertEquals(-1,Transporter.freeSlot(all,16));
  all.remove(7);assertEquals(7,Transporter.freeSlot(all,16));
 }
 @Test void duplicateNamesAreCaseInsensitiveButOwnNameIsAllowed(){
  var names=Map.of(1,"Home",2,"Mine");
  assertTrue(Transporter.nameTaken(names,"home",2));
  assertFalse(Transporter.nameTaken(names,"home",1));
  assertFalse(Transporter.nameTaken(names,"Fort",1));
 }
 @Test void sixteenPadButtonsFitTheMenuWithoutTouchingTheControls(){
  assertEquals(16,Transporter.PAD_SLOTS.length);
  var seen=new HashSet<Integer>();
  for(int s:Transporter.PAD_SLOTS){assertTrue(s>=0&&s<45);assertTrue(seen.add(s));}
  for(int control:new int[]{6,15,24,33})assertFalse(seen.contains(control));
  assertEquals("Pad 5",Transporter.defaultName(5));
 }
}
