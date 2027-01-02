package com.example.duneess;
import static org.junit.jupiter.api.Assertions.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import static org.mockito.Mockito.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.junit.jupiter.api.Test;

class CondenseTinTest {
 @Test void buildingRecipesKeepRemaindersAndCountBothGravel() {
  assertEquals(Material.BRICKS,StaffItemTools.buildingOutput(Material.BRICK));
  assertEquals(Material.SANDSTONE,StaffItemTools.buildingOutput(Material.SAND));
  assertEquals(Material.GRAVEL,StaffItemTools.buildingOutput(Material.FLINT));
  assertNull(StaffItemTools.buildingOutput(Material.OAK_PLANKS));
  for (int count : new int[]{0,1,2,3,4,7,64,67,2304}) {
   int made=StaffItemTools.completeGroups(count,4);
   assertEquals(count%4,count-4*made);
   for(var input:new Material[]{Material.BRICK,Material.SAND,Material.FLINT})
    assertEquals((count/4)*(input==Material.FLINT?2:1),made*StaffItemTools.buildingYield(input));
  }
 }
 @Test void ordinaryWorldTagsAllowedButCustomCarriersExcluded(){
  var item=mock(ItemStack.class);
  assertTrue(StaffItemTools.ordinaryResource(item));
  var meta=mock(org.bukkit.inventory.meta.ItemMeta.class);
  var data=mock(org.bukkit.persistence.PersistentDataContainer.class);
  when(item.hasItemMeta()).thenReturn(true);
  when(item.getItemMeta()).thenReturn(meta);
  when(meta.getPersistentDataContainer()).thenReturn(data);
  var keys=new java.util.HashSet<NamespacedKey>();
  for(String key:java.util.List.of("origin_world","quality","equipment_mark","item_class","metadata_policy","metadata_lore_header"))
   keys.add(new NamespacedKey("dunerealms",key));
  when(data.getKeys()).thenReturn(keys);
  assertTrue(StaffItemTools.ordinaryResource(item));
  keys.add(new NamespacedKey("executableitems","ei-id"));
  assertFalse(StaffItemTools.ordinaryResource(item));
 }
 @Test void combineOnlyAcceptedStacksAndKeepRemainder() {
  var choice = mock(RecipeChoice.ExactChoice.class);
  var a = mock(ItemStack.class);
  var b = mock(ItemStack.class);
  var other = mock(ItemStack.class);
  when(choice.test(a)).thenReturn(true);
  when(choice.test(b)).thenReturn(true);
  when(other.getAmount()).thenReturn(64);
  when(a.getAmount()).thenReturn(8);
  when(b.getAmount()).thenReturn(12);
  assertArrayEquals(new int[]{0,0}, StaffItemTools.tinDebits(new ItemStack[]{a,other},choice));
  assertArrayEquals(new int[]{8,0,0,10}, StaffItemTools.tinDebits(new ItemStack[]{a,null,other,b},choice));
  when(b.getAmount()).thenReturn(1);
  assertArrayEquals(new int[]{8,1}, StaffItemTools.tinDebits(new ItemStack[]{a,b},choice));
 }
}
