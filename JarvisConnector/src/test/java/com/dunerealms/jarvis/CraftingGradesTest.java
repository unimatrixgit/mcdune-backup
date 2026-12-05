package com.dunerealms.jarvis;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CraftingGradesTest {
 private CraftingGrades.Recipe recipe(String output,String...inputs){return new CraftingGrades.Recipe(output,Arrays.stream(inputs).map(Set::of).toList());}
 @Test void processingAddsOneAndRaisesQualityWithoutPromotingReverseRecipes(){
  var recipes=List.of(recipe("powder","rod"),recipe("eye","powder","pearl"),recipe("crystal","eye","tear"),recipe("rod","powder"));
  var grades=CraftingGrades.resolve(Map.of("rod",1,"powder",1,"eye",1,"pearl",1,"crystal",1,"tear",1),Map.of("rod",6,"pearl",6,"tear",8),recipes);
  assertEquals(7,grades.get("powder"));assertEquals(8,grades.get("eye"));assertEquals(9,grades.get("crystal"));assertEquals("very_rare",CraftingGrades.quality(grades.get("crystal")));assertEquals(6,grades.get("rod"));
 }
 @Test void alternativeRecipesHaveOneStableMaterialGradeAndRespectSeasonCap(){
  var grades=CraftingGrades.resolve(Map.of("cheap",1,"costly",14,"output",1,"final",1),Map.of("cheap",2,"costly",14),List.of(recipe("output","costly"),recipe("output","cheap"),recipe("final","costly")));
  assertEquals(3,grades.get("output"));assertEquals(14,grades.get("final"));
 }
 @Test void infusedCampfiresFollowTheirDistinctVanillaRecipes() throws Exception {
  var nativeMarks=Map.of("bamboo",1,"log",1,"soul_sand",1,"soul_soil",1);
  var fixed=Map.of("planks",2,"coal",3,"charcoal",3);
  var recipes=List.of(recipe("stick","planks"),recipe("stick","bamboo"),
      new CraftingGrades.Recipe("campfire",List.of(Set.of("stick"),Set.of("log"),Set.of("coal","charcoal"))),
      new CraftingGrades.Recipe("soul_campfire",List.of(Set.of("stick"),Set.of("log"),Set.of("soul_sand","soul_soil"))));
  var grades=CraftingGrades.resolve(nativeMarks,fixed,recipes);
  try(var template=CraftingGradesTest.class.getResourceAsStream("/item-templates.json")){
   var policy=new ItemMetadataPolicy(template);
   assertEquals(String.valueOf(grades.get("campfire")+1),policy.template("spice_campfire","CAMPFIRE").mark());
   assertEquals(String.valueOf(grades.get("soul_campfire")+1),policy.template("spice_soul_campfire","SOUL_CAMPFIRE").mark());
  }
 }
 @Test void unanchoredCyclesCannotManufactureMarks(){
  assertEquals(Map.of("a",1,"b",1),CraftingGrades.resolve(Map.of("a",1,"b",1),Map.of(),List.of(recipe("a","b"),recipe("b","a"))));
 }
}

