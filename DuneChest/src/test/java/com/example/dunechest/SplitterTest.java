package com.example.dunechest;
import org.junit.jupiter.api.Test;
import org.bukkit.Material;
import static org.junit.jupiter.api.Assertions.*;
class SplitterTest {
 @Test void ratiosSurvivePartialMoves(){
  for(int left:new int[]{1,3,6,64}) for(int right:new int[]{1,4,12,64}){
   int[] sent={0,0}; int phase=0;
   for(int i=0;i<left+right;i++) {
    phase=StorageRules.split(left,right,phase,4,(side,n)->{sent[side]+=n;return n;});
   }
   assertArrayEquals(new int[]{left*4,right*4},sent);
   assertEquals(0,phase);
  }
  assertEquals(2,StorageRules.split(3,1,0,4,(side,n)->2));
  assertEquals(3,StorageRules.split(3,1,2,4,(side,n)->side==0?n:0));
  assertEquals(3,StorageRules.split(3,1,3,4,(side,n)->0));
 }
 @Test void toolsButNotBuildingBlocks(){
  assertTrue(StorageModule.tool(Material.DIAMOND_PICKAXE));
  assertTrue(StorageModule.tool(Material.IRON_SHOVEL));
  assertFalse(StorageModule.tool(Material.HOPPER));
  assertFalse(StorageModule.tool(Material.STONE));
 }
}
