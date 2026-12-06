package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class InventorySortTest {
 private static List<Integer> run(boolean desc,InventorySort.Key... keys){
  List<InventorySort.Key> list=new ArrayList<>(List.of(keys));list.sort(InventorySort.order(desc));
  return list.stream().map(InventorySort.Key::original).toList();
 }
 private static InventorySort.Key k(int mark,String quality,String material,int amount,int original){return new InventorySort.Key(InventorySort.markValue(mark<0?null:String.valueOf(mark)),InventorySort.qualityValue(quality),material,amount,original);}
 @Test void highestMarkComesFirstThenQuality(){
  assertEquals(List.of(2,0,1),run(true,k(3,"uncommon","IRON_SWORD",1,0),k(3,"common","IRON_SWORD",1,1),k(12,"legendary","IRON_SWORD",1,2)));
 }
 @Test void ascendingReversesMarkAndQualityButKeepsUntaggedLast(){
  assertEquals(List.of(1,0,2),run(false,k(5,"rare","STONE",1,0),k(1,"common","STONE",1,1),k(-1,null,"DIRT",64,2)));
 }
 @Test void untaggedSortsAfterTaggedByMaterialThenLargerStackFirst(){
  assertEquals(List.of(0,2,1,3),run(true,k(1,"common","BONE",1,0),k(-1,null,"APPLE",3,1),k(-1,null,"APPLE",9,2),k(-1,null,"ZOMBIE_HEAD",1,3)));
 }
 @Test void relicInfiniteMarkOutranksEveryNumericMark(){
  assertEquals(15,InventorySort.markValue("infinite"));assertEquals(14,InventorySort.markValue("14"));
  assertEquals(List.of(1,0),run(true,k(14,"mythic","X",1,0),new InventorySort.Key(InventorySort.markValue("infinite"),InventorySort.qualityValue("relic"),"X",1,1)));
 }
 @Test void badOrMissingMetadataIsUntagged(){
  assertEquals(-1,InventorySort.markValue(null));assertEquals(-1,InventorySort.markValue("15"));assertEquals(-1,InventorySort.markValue("abc"));assertEquals(-1,InventorySort.qualityValue("nonsense"));
 }
 @Test void equalKeysKeepOriginalOrder(){
  assertEquals(List.of(0,1,2),run(true,k(4,"rare","STONE",1,0),k(4,"rare","STONE",1,1),k(4,"rare","STONE",1,2)));
 }
}
