package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class PluginKeyTest {
 @Test void complexStepsUseOnlyDeclaredTypedFields(){
  var key=new PluginKey("factions.reputation-power","MedievalFactions","11.1.0","medievalfactions:power",Map.of("name",PluginKey.Field.NAME,"power",PluginKey.Field.NON_NEGATIVE_NUMBER),List.of(List.of("setfixed","{name}","{power}"),List.of("set","{name}","{power}")));
  assertEquals(List.of(List.of("setfixed","unimatrix999","25.5"),List.of("set","unimatrix999","25.5")),key.arguments(Map.of("name","unimatrix999","power","25.5")));
  assertThrows(IllegalArgumentException.class,()->key.arguments(Map.of("name","user\nop user","power","25")));
  assertThrows(IllegalArgumentException.class,()->key.arguments(Map.of("name","user","power","NaN")));
  assertThrows(IllegalArgumentException.class,()->key.arguments(Map.of("name","user","power","25","command","op")));
 }
 @Test void invalidMappingCannotIntroduceCommandRootsOrUnboundFields(){
  assertThrows(IllegalArgumentException.class,()->new PluginKey("test","Native","1","op user",Map.of(),List.of(List.of("x"))));
  assertThrows(IllegalArgumentException.class,()->new PluginKey("test","Native","1","native:test",Map.of(),List.of(List.of("{unknown}"))));
 }
}
