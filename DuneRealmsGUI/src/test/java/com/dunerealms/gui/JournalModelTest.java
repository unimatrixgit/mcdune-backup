package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class JournalModelTest {
 private static String q(String id,String extra){return "{\"id\":\""+id+"\",\"title\":\""+id.toUpperCase()+"\",\"branch\":\"a\",\"metric\":\"m\",\"target\":1,\"progress\":0,\"state\":\"not-started\",\"requires\":[],\"rewardConfigured\":true,\"revision\":1,\"xp\":50"+(extra.isEmpty()?"":","+extra)+"}";}
 private static List<JournalModel.Arc> arcs(String... quests){return JournalModel.arcs(JsonParser.parseString("{\"state\":\"active\",\"branches\":[{\"id\":\"a\",\"title\":\"Citizen path\"},{\"id\":\"b\",\"title\":\"Smuggler path\"}],\"quests\":["+String.join(",",quests)+"]}").getAsJsonObject());}

 @Test void missionsGroupByArcInPrerequisiteOrderWithStatuses(){
  var arcs=arcs(q("a3","\"requires\":[\"a2\"]"),q("a1","\"state\":\"claimed\",\"canStart\":true"),q("a2","\"requires\":[\"a1\"],\"state\":\"active\""),q("b1","\"branch\":\"b\",\"canStart\":true"));
  assertEquals(List.of("Citizen path","Smuggler path"),arcs.stream().map(JournalModel.Arc::title).toList());
  var a=arcs.get(0);assertEquals(List.of("a1","a2","a3"),a.missions().stream().map(JournalModel.Mission::id).toList());
  assertEquals(List.of("done","active","locked"),a.missions().stream().map(JournalModel.Mission::status).toList());
  assertEquals(1,a.done());assertEquals("Complete A2 first.",a.missions().get(2).lockedBy());
 }
 @Test void statusNeverPromotesLockedOrUnclaimable(){
  assertEquals("locked",arcs(q("x","")).get(0).missions().get(0).status());
  assertEquals("ready",arcs(q("x","\"state\":\"completed\",\"canClaim\":true,\"progress\":1")).get(0).missions().get(0).status());
  assertEquals("available",arcs(q("x","\"canStart\":true")).get(0).missions().get(0).status());
  assertEquals("done",arcs(q("x","\"state\":\"claimed\"")).get(0).missions().get(0).status());
 }
 @Test void selectionPrefersPickThenTrackedThenAttention(){
  var arcs=arcs(q("a1","\"state\":\"claimed\""),q("a2","\"requires\":[\"a1\"],\"state\":\"active\""),q("a3","\"requires\":[\"a2\"],\"state\":\"completed\",\"canClaim\":true,\"progress\":1"));
  assertEquals("a2",JournalModel.pick(arcs,"a2",null));assertEquals("a2",JournalModel.pick(arcs,"zzz","a2"));assertEquals("a3",JournalModel.pick(arcs,null,null));
  assertNull(JournalModel.pick(JournalModel.arcs(JsonParser.parseString("{\"quests\":[]}").getAsJsonObject()),null,null));
 }
 @Test void nextInArcStaysInsideTheArc(){
  var arcs=arcs(q("a1","\"state\":\"claimed\""),q("a2","\"requires\":[\"a1\"],\"state\":\"claimed\""),q("a3","\"requires\":[\"a2\"],\"canStart\":true"),q("b1","\"branch\":\"b\",\"canStart\":true"));
  assertEquals("a3",JournalModel.nextInArc(arcs,"a2"));assertNull(JournalModel.nextInArc(arcs,"a3"));assertNull(JournalModel.nextInArc(arcs,"nope"));
 }
 @Test void currentFollowsTrackedElseFirstActive(){
  var arcs=arcs(q("a1","\"state\":\"active\",\"target\":4"),q("a2","\"requires\":[\"a1\"],\"state\":\"active\",\"progress\":2,\"target\":4"));
  assertEquals("a2",JournalModel.current(arcs,"a2").id());assertEquals("a1",JournalModel.current(arcs,null).id());assertEquals(50,JournalModel.current(arcs,"a2").percent());
 }
 @Test void completionsAnnounceOnlyRealTransitions(){
  var before=JournalModel.statuses(arcs(q("a1","\"state\":\"active\""),q("a2","\"requires\":[\"a1\"]")));
  var after=arcs(q("a1","\"state\":\"claimed\""),q("a2","\"requires\":[\"a1\"],\"canStart\":true,\"state\":\"active\""));
  assertEquals(List.of("a1"),JournalModel.completions(before,after).stream().map(JournalModel.Mission::id).toList());
  assertTrue(JournalModel.completions(JournalModel.statuses(after),after).isEmpty());assertTrue(JournalModel.completions(null,after).isEmpty());
 }
 @Test void briefingBarsAndMoneyReadClearly(){
  assertEquals("Do the thing.",JournalModel.briefing("Do the thing. Then more.",220));assertEquals("Follow the objective below.",JournalModel.briefing("",220));assertEquals(50,JournalModel.briefing("x".repeat(400),50).length());
  assertEquals("▰▰▱▱",JournalModel.bar(1,2,4));assertEquals("▰▰▰▰",JournalModel.bar(99,2,4));assertEquals("▱▱▱▱",JournalModel.bar(0,0,4));
  var m=arcs(q("x","\"metric\":\"spent-minor\",\"target\":50000,\"progress\":12500,\"state\":\"active\"")).get(0).missions().get(0);
  assertEquals("125.00 DM / 500.00 DM",JournalModel.progressText(m));assertEquals(25,m.percent());
 }
 @Test void wrapKeepsLinesShort(){
  for(String line:JournalModel.wrap("one two three four five six seven eight nine ten eleven twelve",20))assertTrue(line.length()<=20);
  assertTrue(JournalModel.wrap("",20).isEmpty());
 }
 @Test void aCycleStillOrdersEveryMission(){assertEquals(2,arcs(q("a","\"requires\":[\"b\"]"),q("b","\"requires\":[\"a\"]")).get(0).missions().size());}
 @Test void websiteOnlyObjectivesAreFlagged(){
  assertTrue(arcs(q("w","\"executionRequirements\":{\"website\":true}")).get(0).missions().get(0).webOnly());
  assertFalse(arcs(q("g","\"executionRequirements\":{\"website\":true,\"minecraft\":true}")).get(0).missions().get(0).webOnly());
  assertFalse(arcs(q("n","")).get(0).missions().get(0).webOnly());
 }
}
