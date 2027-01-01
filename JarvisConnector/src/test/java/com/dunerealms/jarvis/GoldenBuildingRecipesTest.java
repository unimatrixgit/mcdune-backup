package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import org.bukkit.block.BlockFace;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class GoldenBuildingRecipesTest {
 private static void aligned(Quaternionf placement,BlockFace face){
  var tx=GoldenBuilding.goldTransform(placement);
  var v=new Vector3f(0,0,-1).rotateY((float)Math.PI)
      .rotate(tx.getRightRotation()).mul(tx.getScale()).rotate(tx.getLeftRotation()).normalize();
  assertEquals(face.getModX(),v.x,0.00001);
  assertEquals(face.getModY(),v.y,0.00001);
  assertEquals(face.getModZ(),v.z,0.00001);
 }
 @Test void goldSkinsFollowTheCarrierAfterClientItemRotation(){
  for(var face:java.util.List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST)){
   var rotation=new Quaternionf().rotateY(GoldenBuilding.yaw(face));
   aligned(rotation,face);
   aligned(rotation.rotateZ((float)Math.PI),face);
  }
  aligned(new Quaternionf().rotateX((float)Math.PI/2),BlockFace.UP);
  aligned(new Quaternionf().rotateX(-(float)Math.PI/2),BlockFace.DOWN);
 }

 @Test void goldRecipesMirrorTheIronOnesAndUseOnlyGold(){
  var byId=new java.util.HashMap<String,GoldenBuilding.Spec>();
  for(var spec:GoldenBuilding.SPECS)byId.put(spec.id(),spec);
  assertEquals(6,byId.size());
  assertEquals(6,byId.get("golden_door").ingredients());assertEquals(3,byId.get("golden_door").count());
  assertEquals(4,byId.get("golden_trapdoor").ingredients());assertEquals(1,byId.get("golden_trapdoor").count());
  assertEquals(6,byId.get("golden_bars").ingredients());assertEquals(16,byId.get("golden_bars").count());
  var unique=new HashSet<String>();
  for(var spec:GoldenBuilding.SPECS)assertTrue(unique.add(spec.input()+spec.shape().toString()));
  assertEquals(Material.GOLD_BLOCK,byId.get("golden_wall").input());
  assertEquals(6,byId.get("golden_stairs").ingredients());
  assertEquals(3,byId.get("golden_slab").ingredients());
  for(var spec:GoldenBuilding.SPECS)for(var row:spec.shape())assertTrue(row.chars().allMatch(c->c=='G'||c==' '),spec.id());
 }
 @Test void recipeKeysAreUniqueAndNamespaced(){
  var keys=new HashSet<String>();
  for(var spec:GoldenBuilding.SPECS)assertTrue(keys.add(GoldenBuilding.recipeKey(spec).toString()));
  assertTrue(keys.contains("dunerealms:golden_door"));
  assertEquals(Material.IRON_DOOR,GoldenBuilding.SPECS.get(0).material());
 }
}
