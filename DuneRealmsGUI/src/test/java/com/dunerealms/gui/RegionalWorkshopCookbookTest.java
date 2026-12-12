package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Set;
import java.util.stream.Collectors;
class RegionalWorkshopCookbookTest {
 @Test void multiworldDairyAndWorkshopInstructionsAreVisibleInTheCorrectRegions(){
  var plugin=mock(JavaPlugin.class);when(plugin.getResource("regional-cooking.json")).thenAnswer(a->getClass().getClassLoader().getResourceAsStream("regional-cooking.json"));
  var book=RegionalCookbook.get(plugin);assertTrue(book.available());
  for(String world:Set.of("caladan","kaitain")){
   var ids=book.region(world).stream().map(RegionalCookbook.Entry::id).collect(Collectors.toSet());assertTrue(ids.containsAll(Set.of("cream","butter","cheese","fermenter","fermenter_cheese")));
   assertTrue(book.region(world).stream().allMatch(row->row.region().equals(world)));
  }
  assertTrue(book.region("caladan").stream().anyMatch(row->row.id().equals("mill_flour_sack")));
  for(String world:Set.of("kaitain","sigma_draconis_iv"))
    assertTrue(book.region(world).stream().map(RegionalCookbook.Entry::id).collect(Collectors.toSet()).containsAll(Set.of("flour","baking_dough")));
   var caladan = book.region("caladan").stream().map(RegionalCookbook.Entry::id).collect(Collectors.toSet());
   assertTrue(caladan.containsAll(Set.of("beef_mince","roast_beef","beef_stock")));
   assertFalse(caladan.contains("beef_burger"));
  assertEquals(6,book.entry("flour_sack").inputs().getFirst().amount());
  assertTrue(book.entry("unpack_flour_sack").effect().contains("6 Flour"));
  assertTrue(book.entry("fermenter_cheese").effect().contains("empty milk bucket"));
  assertEquals("Champenoise Barrel",RegionalCookbook.operation(book.entry("caladan_champagne").station()));
  assertTrue(book.entry("caladan_champagne_reserve").effect().contains("Hydration +22"));
  assertTrue(book.entry("caladan_champagne_reserve").effect().contains("450.0 seconds"));
  assertTrue(book.entry("caladan_champagne_reserve").effect().contains("powered Machine Connector"));
  assertTrue(book.entry("macerator_crush_red_stained_glass").effect().contains("2.5 seconds"));
  assertNull(book.entry("age_caladan_champagne_reserve"));
  assertTrue(book.region("salusa_secundus").stream().anyMatch(row->row.id().equals("salusa_desert_rabbit_stew")));
 }
}
