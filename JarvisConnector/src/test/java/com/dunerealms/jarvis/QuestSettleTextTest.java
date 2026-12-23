package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class QuestSettleTextTest {
 private static com.google.gson.JsonObject json(String text){return JsonParser.parseString(text).getAsJsonObject();}
 @Test void nothingPaidSaysNothing(){assertTrue(QuestSettleText.lines(json("{\"ok\":true,\"settled\":[],\"failed\":0}")).isEmpty());assertTrue(QuestSettleText.lines(null).isEmpty());assertTrue(QuestSettleText.lines(json("{}")).isEmpty());}
 @Test void paidMissionsAreListedWithTheirReward(){
  var lines=QuestSettleText.lines(json("{\"settled\":[{\"title\":\"First objective\",\"xp\":50,\"kind\":\"personal\"},{\"title\":\"Esmar\",\"xp\":250,\"kind\":\"pol\"}],\"failed\":0}"));
  assertTrue(lines.get(0).contains("2 missions were completed while you were away"));assertTrue(lines.get(1).contains("First objective")&&lines.get(1).contains("+50 XP"));assertTrue(lines.get(2).contains("+250 reputation"));
 }
 @Test void aSingleMissionReadsNaturally(){assertTrue(QuestSettleText.lines(json("{\"settled\":[{\"title\":\"One\",\"xp\":1}],\"failed\":0}")).get(0).contains("1 mission was"));}
 @Test void longListsAreCappedAndFailuresAreMentioned(){
  var many=new StringBuilder("{\"settled\":[");for(int i=0;i<12;i++)many.append(i>0?",":"").append("{\"title\":\"Q").append(i).append("\",\"xp\":1}");many.append("],\"failed\":2}");
  var lines=QuestSettleText.lines(json(many.toString()));assertEquals(1+8+1+1,lines.size());assertTrue(lines.get(9).contains("4 more"));assertTrue(lines.get(10).contains("retried"));
  assertTrue(QuestSettleText.lines(json("{\"settled\":[],\"failed\":1}")).get(0).contains("retried"));
 }
 @Test void titlesCannotInjectColourOrMarkup(){assertEquals("cEvilred",QuestSettleText.clean("§cE&vil<red>"));assertEquals("A mission",QuestSettleText.clean("§§"));assertEquals("A mission",QuestSettleText.clean(null));assertEquals(48,QuestSettleText.clean("x".repeat(90)).length());}
}
