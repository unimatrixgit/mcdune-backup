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
 @Test void unanchoredCyclesCannotManufactureMarks(){
  assertEquals(Map.of("a",1,"b",1),CraftingGrades.resolve(Map.of("a",1,"b",1),Map.of(),List.of(recipe("a","b"),recipe("b","a"))));
 }
}

