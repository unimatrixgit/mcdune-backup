package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuestCategoriesTest {
 private static final List<String> PERSONAL=List.of("a","b","c","d","e","f","g","h","i","discoveries","acquisitions");
 private static final List<String> POL=List.of("atreides","harkonnen","corrino","ordos","fremen","bene","guild","smugglers","clan","company","faith-sisterhood","faith-church","fremen-husbandry","bounty-jobs","spice-upgrading","elytra","war-service","spice-harvesting","leto-search");

 private static QuestCategories shipped(){
  var in=QuestCategoriesTest.class.getResourceAsStream("/quest-categories.json");assertNotNull(in,"quest-categories.json must ship with the plugin");
  return QuestCategories.parse(new InputStreamReader(in,StandardCharsets.UTF_8));
 }
 private static List<JournalModel.Arc> arcs(String... branches){
  var quests=new StringBuilder();
  for(int i=0;i<branches.length;i++)quests.append(i>0?",":"").append("{\"id\":\"").append(branches[i]).append("-1\",\"title\":\"T\",\"branch\":\"").append(branches[i]).append("\",\"metric\":\"m\",\"target\":1,\"progress\":0,\"state\":\"not-started\"}");
  return JournalModel.arcs(JsonParser.parseString("{\"state\":\"active\",\"quests\":["+quests+"]}").getAsJsonObject());
 }

 @Test void shippedCatalogueIsWellFormedAndCoversEveryKnownBranch(){
  var c=shipped();assertEquals(14,c.categories().size());
  var ids=new java.util.HashSet<String>();var branches=new java.util.HashSet<String>();
  for(var cat:c.categories()){
   assertTrue(ids.add(cat.id()));assertFalse(cat.title().isBlank());assertFalse(cat.tagline().isBlank());
   assertEquals("quests/"+cat.id(),cat.icon());assertTrue(cat.accent().matches("#[0-9a-f]{6}"));
   assertFalse(cat.branches().isEmpty());branches.addAll(cat.branches());
  }
  var known=new ArrayList<>(PERSONAL);known.addAll(POL);
  for(String branch:known)assertTrue(branches.contains(branch),"unmapped branch "+branch);
 }
 @Test void groupsFollowTheCatalogueNotTheDataOrder(){
  var groups=shipped().group(arcs("elytra","atreides","a","c","spice-upgrading","ordos"));
  assertEquals(List.of("arrival","melange","landsraad","wings"),groups.stream().map(g->g.category().id()).toList());
  assertEquals(List.of("c","spice-upgrading"),groups.get(1).arcs().stream().map(JournalModel.Arc::id).toList());
  assertEquals(List.of("atreides","ordos"),groups.get(2).arcs().stream().map(JournalModel.Arc::id).toList());
 }
 @Test void unmappedBranchesAreNeverHidden(){
  var groups=shipped().group(arcs("a","brand-new-branch"));
  assertEquals("other",groups.get(groups.size()-1).category().id());
  assertEquals(List.of("brand-new-branch"),groups.get(groups.size()-1).arcs().stream().map(JournalModel.Arc::id).toList());
 }
 @Test void everyMissionAppearsExactlyOnce(){
  var all=new ArrayList<>(PERSONAL);all.addAll(POL);all.add("mystery");
  var input=arcs(all.toArray(String[]::new));var seen=new java.util.HashSet<String>();int total=0;
  for(var g:shipped().group(input))for(var a:g.arcs())for(var m:a.missions()){assertTrue(seen.add(m.id()));total++;}
  assertEquals(all.size(),total);
 }
 @Test void progressCountsComeFromTheMissions(){
  var data=JsonParser.parseString("{\"state\":\"active\",\"quests\":[{\"id\":\"x1\",\"title\":\"A\",\"branch\":\"guild\",\"metric\":\"m\",\"target\":1,\"progress\":1,\"state\":\"claimed\"},{\"id\":\"x2\",\"title\":\"B\",\"branch\":\"guild\",\"metric\":\"m\",\"target\":1,\"progress\":1,\"state\":\"completed\",\"canClaim\":true,\"requires\":[\"x1\"]},{\"id\":\"x3\",\"title\":\"C\",\"branch\":\"smugglers\",\"metric\":\"m\",\"target\":1,\"progress\":0,\"state\":\"not-started\"}]}").getAsJsonObject();
  var g=shipped().group(JournalModel.arcs(data)).get(0);
  assertEquals("lanes",g.category().id());assertEquals(1,g.done());assertEquals(3,g.total());assertEquals(1,g.ready());assertFalse(g.complete());
 }
 @Test void duplicateBranchOrCategoryIsRejected(){
  assertThrows(IllegalArgumentException.class,()->QuestCategories.parse(new StringReader("{\"categories\":[{\"id\":\"x\",\"title\":\"X\",\"branches\":[\"a\"]},{\"id\":\"y\",\"title\":\"Y\",\"branches\":[\"a\"]}]}")));
  assertThrows(IllegalArgumentException.class,()->QuestCategories.parse(new StringReader("{\"categories\":[{\"id\":\"x\",\"title\":\"X\",\"branches\":[\"a\"]},{\"id\":\"x\",\"title\":\"Y\",\"branches\":[\"b\"]}]}")));
 }
 @Test void missingCatalogueFallsBackToThePlainJournal(){assertTrue(QuestCategories.NONE.isEmpty());}
}
