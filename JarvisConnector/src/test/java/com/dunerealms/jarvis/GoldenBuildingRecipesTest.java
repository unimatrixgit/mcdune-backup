package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class GoldenBuildingRecipesTest {
 @Test void goldRecipesMirrorTheIronOnesAndUseOnlyGold(){
  var byId=new java.util.HashMap<String,GoldenBuilding.Spec>();
  for(var spec:GoldenBuilding.SPECS)byId.put(spec.id(),spec);
  assertEquals(3,byId.size());
  assertEquals(6,byId.get("golden_door").ingots());assertEquals(3,byId.get("golden_door").count());
  assertEquals(4,byId.get("golden_trapdoor").ingots());assertEquals(1,byId.get("golden_trapdoor").count());
  assertEquals(6,byId.get("golden_bars").ingots());assertEquals(16,byId.get("golden_bars").count());
  for(var spec:GoldenBuilding.SPECS)for(var row:spec.shape())assertTrue(row.chars().allMatch(c->c=='G'),spec.id());
 }
 @Test void recipeKeysAreUniqueAndNamespaced(){
  var keys=new HashSet<String>();
  for(var spec:GoldenBuilding.SPECS)assertTrue(keys.add(GoldenBuilding.recipeKey(spec).toString()));
  assertTrue(keys.contains("dunerealms:golden_door"));
  assertEquals(Material.IRON_DOOR,GoldenBuilding.SPECS.get(0).material());
 }
}
