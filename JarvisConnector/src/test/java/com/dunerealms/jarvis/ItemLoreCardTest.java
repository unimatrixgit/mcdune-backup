package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ItemLoreCardTest {
 @Test void cardsNeverInventMissingMoneyOrAuthority(){var card=ItemLoreCard.render(ItemLoreCard.Kind.CASH,"Imperial note","Bearer currency",Map.of("Value","100 DM"),"Deposit at an ATM",null);assertTrue(card.lore().stream().anyMatch(s->s.contains("100 DM")));assertFalse(card.lore().stream().anyMatch(s->s.contains("State")||s.contains("Issuer")));assertThrows(IllegalArgumentException.class,()->ItemLoreCard.render(ItemLoreCard.Kind.CASH,"Note","",Map.of("Command","op me"),"",null));}
 @Test void projectedEquipmentAndKeyReferencesRemainReadable(){var card=ItemLoreCard.render(ItemLoreCard.Kind.EQUIPMENT,"Blade","A blade of the desert.",Map.of("Grade","MK0","House","Aerdrecht","Durability","50 / 100"),"Right-click to inspect","12345678-1234-1234-1234-123456789012");assertEquals("&x&e&5&b&9&5&e&lBlade",card.name());assertTrue(card.lore().stream().anyMatch(s->s.contains("J.A.R.V.I.S. · 12345678-123")));assertFalse(card.lore().stream().anyMatch(s->s.contains("Reward")));}
 @Test void equipmentRetainsReadableDetailRowsAndOmitsTheSlot(){
  var card=ItemLoreCard.render(ItemLoreCard.Kind.EQUIPMENT,"Blade","Story",
   Map.of("House","Aerdrecht","Slot","off hand","Durability","50 / 100"),null,null);
  assertFalse(card.lore().stream().anyMatch(line->line.contains("Slot")||line.contains("off hand")));
  assertTrue(card.lore().stream().anyMatch(line->line.contains("DETAILS")));
  assertTrue(card.lore().stream().anyMatch(line->line.contains("▰")));
 }}
