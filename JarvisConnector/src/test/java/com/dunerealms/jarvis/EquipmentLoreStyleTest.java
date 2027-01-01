package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class EquipmentLoreStyleTest {
 @Test void compactCardsShowActualValuesAndNoTechnicalOrInventedStats(){
  var actual=Map.of("protection",5,"unbreaking",4,"mending",1);
  var card=EquipmentLoreStyle.card("legendary",14,"§6§lImperial Boots",actual);
  assertEquals("&6&lImperial Boots",card.name());
  assertTrue(card.lore().contains("&6Protection  &r"+EquipmentLoreStyle.shade("legendary")+"&oV"));
  assertFalse(card.lore().stream().anyMatch(s->s.contains("Protection &fVI")||s.contains("s1-equipment")||s.contains("LORE TEST")||s.contains("────────────────")));
  assertTrue(card.lore().getFirst().contains("MK XIV"));
  assertEquals(actual,Map.of("protection",5,"unbreaking",4,"mending",1));
 }
 @Test void framedRowsUseNativeGlyphsWithoutChangingTheReadableText(){
  String line="&6&lLEGENDARY &r&8| "+EquipmentLoreStyle.shade("legendary")+"&oMK XIV";
  assertTrue(LorePanels.width(line)<LorePanels.WIDTH-8);
  var component=LorePanels.row(4,1,line);
  String visible=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component).replaceAll("\\p{Co}","");
  assertEquals("LEGENDARY | MK XIV",visible);
  assertEquals(4,LorePanels.width(" "));
  assertEquals("0.33",EquipmentLoreStyle.number(1.0/3));
 }
 @Test void colourAndMarkLadderKeepMythicDistinct(){
  assertEquals("&d",EquipmentLoreStyle.colour("mythic"));assertEquals("&5",EquipmentLoreStyle.colour("very_rare"));
  assertEquals("XIV",EquipmentLoreStyle.roman(14));assertEquals("0",EquipmentLoreStyle.roman(0));assertEquals("XL",EquipmentLoreStyle.roman(40));
  assertFalse(EquipmentLoreStyle.valid("common",14));assertFalse(EquipmentLoreStyle.valid("mythic",13));assertTrue(EquipmentLoreStyle.valid("mythic",14));
 }
}
