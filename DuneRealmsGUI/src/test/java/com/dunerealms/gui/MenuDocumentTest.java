package com.dunerealms.gui;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MenuDocumentTest {
 @Test void compactTradeControlsActDirectlyAndNavigationUsesTheActualBackCallback(){
  var amount=new MenuDocument.Card(21,"16",List.of(),"chest",1,true,"");var price=new MenuDocument.Card(27,"− 0.01 DM",List.of(),"red_dye",1,true,"");var back=new MenuDocument.Card(45,"Back",List.of(),"arrow",1,true,"");
  String html=MenuDocument.html("Exchange","","Player",List.of(amount,price,back),-1,Path.of("."));
  assertTrue(MenuDocument.compactControl(amount));assertTrue(MenuDocument.compactControl(price));assertFalse(MenuDocument.compactControl(back));assertTrue(html.contains("data-slot=\"21\">16</button>"));assertFalse(html.contains("data-pick=\"21\""));assertTrue(html.contains("data-slot=\"-3\">⌂ Home"));assertTrue(html.contains("data-slot=\"45\">← Back"));
 }
 @Test void itemNamesAndLoreCannotBecomeHtmlOrCommands(){
  var card=new MenuDocument.Card(13,"<script>bad</script>",List.of("<button data-console=\"op me\">click</button>"),"../../secret",1,true,"legendary");
  String html=MenuDocument.html("Imperial Codex","<iframe>","<img>",List.of(card),13,Path.of("."));
  assertFalse(html.contains("<script>"));assertFalse(html.contains("<iframe>"));assertFalse(html.contains("<button data-console="));assertFalse(html.contains("src=\"art/../../"));assertTrue(html.contains("&lt;script&gt;"));assertTrue(html.contains("data-slot=\"13\""));
 }
 @Test void displayGlyphsAreRemovedWithoutLosingTextOrRomanMarks(){
  assertEquals("LEGENDARY · MK XIV",MenuDocument.clean("\uE400§6LEGENDARY · MK XIV\u0000"));
  assertEquals("First\nSecond",MenuDocument.clean("First\nSecond"));
 }
 @Test void warRosterUsesDirectOwnSlotActionsAndReadOnlyOpposingStatus(){
  var blue=new MenuDocument.Card(2,"Blue · Own",List.of("Your team","6 / 8","Province: arrakis · 1, 2"),"blue_banner",1,false,"");var red=new MenuDocument.Card(6,"Red · Opponent",List.of("Opposing team · read only","7 / 8"),"red_banner",1,false,"");var player=new MenuDocument.Card(19,"<Herald>",List.of(),"player_head",1,true,"");var empty=new MenuDocument.Card(20,"Empty slot 2",List.of(),"light_gray_stained_glass_pane",1,true,"");var launch=new MenuDocument.Card(51,"Launch War",List.of(),"clock",1,false,"");String html=MenuDocument.html("War Muster Room","8 vs 8","Leader",List.of(blue,red,player,empty,launch),-1,Path.of("."));assertTrue(html.contains("WAR MUSTER ROOM"));assertTrue(html.contains("data-slot=\"19\""));assertTrue(html.contains("data-slot=\"20\""));assertFalse(html.contains("data-slot=\"6\""));assertFalse(html.contains("data-slot=\"51\""));assertTrue(html.contains("&lt;Herald&gt;"));
 }
 @Test void sharedRoleplayScreensDistinguishDecisionsAndKeepExplicitSelection(){
  var row=new MenuDocument.Card(10,"Imperial passage",List.of("Current eligible decision"),"book",1,true,"");
  var journal=new MenuDocument.Card(49,"Website journal",List.of(),"map",1,true,"");
  String before=MenuDocument.html("NPC dashboard decision · Emperor","", "Player",List.of(row,journal),-1,Path.of("."));
  assertTrue(before.contains("YOUR DECISIONS"));assertTrue(before.contains("data-pick=\"10\""));assertFalse(before.contains("data-slot=\"10\""));
  String picked=MenuDocument.html("NPC dashboard decision · Emperor","", "Player",List.of(row,journal),10,Path.of("."));
  assertTrue(picked.contains("data-slot=\"10\">SELECT DECISION"));
  assertTrue(MenuDocument.html("NPC next quest decision · Emperor","", "Player",List.of(journal),-1,Path.of(".")).contains("DECISION RECORDED"));
 }

 @Test void themedActionTilesUseOriginalCallbacksWithoutConfirmation(){
  var action=new MenuDocument.Card(13,"Book passage",List.of("250 DM"),"compass",1,true,"");
  var info=new MenuDocument.Card(20,"Your balance",List.of("500 DM"),"gold_ingot",1,false,"");
  for(String title:List.of("Imperial Codex","Spacing Guild","Clan","Politics","Spice","Equipment","Bank","Mission journal","Exchange")){
   String html=MenuDocument.html(title,"Live JARVIS data","Player",List.of(action,info),13,Path.of("."));
   assertTrue(html.contains("data-slot=\"13\" class=\"slot"),title);
   assertFalse(html.contains("data-pick=\"13\""),title);
   assertTrue(html.contains("data-pick=\"20\""),title);
   assertFalse(html.contains("data-slot=\"20\""),title);
   assertFalse(html.contains("class=\"primary\""),title);
   assertFalse(html.contains("Confirm on the left"),title);
  }
 }
 @Test void previewThemesFollowMenuFunctions(){
  assertEquals("hub",MenuDocument.theme("Imperial Codex"));
  assertEquals("travel",MenuDocument.theme("Spacing Guild"));
  assertEquals("community",MenuDocument.theme("Clan"));
  assertEquals("quest",MenuDocument.theme("Mission journal"));
  assertEquals("spice",MenuDocument.theme("Spice trade"));
  assertEquals("bank",MenuDocument.theme("Rihla ATM"));
 }
}
