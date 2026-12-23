package com.dunerealms.menus;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SuppliedDocumentTest {
 @Test void actionsKeepTheirOriginalOpaqueSlotsWithoutAnExtraConfirmation(){
  String html=SuppliedDocument.html("hub","Dune Realms","",List.of(new Card(10,"Travel",List.of("Imperial passage"),"compass"),new Card(51,"Collect",List.of(),"chest")),List.of());
  assertTrue(html.contains("data-slot='10'"));assertTrue(html.contains("data-slot='51'"));assertFalse(html.contains("data-pick"));assertFalse(html.contains("Confirm"));
 }
 @Test void playerControlledTextCannotInjectActionsOrMarkup(){
  String html=SuppliedDocument.html("exchange","<script>alert(1)</script>","quoted",List.of(new Card(12,"<button data-slot='999'>",List.of("A & B"),"paper")),List.of("<img src=x>"));
  assertFalse(html.contains("<script>"));assertFalse(html.contains("<button data-slot='999'>"));assertTrue(html.contains("&lt;img src=x&gt;"));assertTrue(html.contains("A &amp; B"));
 }
 @Test void pagingControlsDoNotOverlapTheBackAction(){
  String html=SuppliedDocument.html("exchange","Market","",List.of(new Card(45,"Previous",List.of(),"arrow"),new Card(46,"Back",List.of(),"arrow"),new Card(53,"Next",List.of(),"arrow")),List.of());
  assertTrue(html.contains("class='market-tool' data-slot='45'"));
  assertTrue(html.contains("class='market-tool' data-slot='46'"));
  assertTrue(html.contains("class='market-tool' data-slot='53'"));
 }
 @Test void legacyHitboxAliasesBecomeOneCardWithoutDroppingDistinctActions(){
  Runnable same=()->{};Runnable different=()->System.nanoTime();
  var unique=ServiceMenu.uniqueActions(java.util.Map.of(18,same,19,same,20,same,22,different));
  assertEquals(java.util.Set.of(18,22),unique.keySet());assertSame(same,unique.get(18));assertSame(different,unique.get(22));
 }
 @Test void eachPrimaryLayoutHasItsOwnPresentation(){
  for(String id:List.of("hub","travel","exchange","clan","company","missions","spice","war","politics","house","equipment","bank","atm")){
   String html=SuppliedDocument.html(id,id,"",List.of(),List.of());assertTrue(html.contains("frame "+id));assertTrue(html.contains(SuppliedDocument.accent(id)));
  }
  assertTrue(SuppliedDocument.html("travel","Passage","",List.of(),List.of()).contains("main class='constellation'"));
  assertTrue(SuppliedDocument.html("missions","Journal","",List.of(),List.of()).contains("main class='journal'"));
 }
 @Test void legacyFormattingIsRemovedWithoutLosingItemNamesOrMarks(){
  assertEquals("Paul's chopper",SuppliedDocument.clean("\uE400§6Paul's chopper\uE401"));
  assertEquals("LEGENDARY | MK XIV",SuppliedDocument.clean("§x§f§f§0§0§a§aLEGENDARY | MK XIV"));
 }
 @Test void longListingLoreIsBoundedInCardsAndRetainedInDetails(){
  var lore=List.of("LEGENDARY | MK XIV","Used by Paul himself.","Efficiency VIII","Fortune IV","Mending I","Unbreaking IV","Seller: JARVIS HQ","1 available · 500 DM each");
  String html=SuppliedDocument.html("exchange","Buy","",List.of(new Card(13,"Paul's chopper",lore,"netherite_axe")),List.of(),java.util.Map.of(),13);
  String button=html.substring(html.indexOf("data-slot='13'"),html.indexOf("</button>",html.indexOf("data-slot='13'")));
  assertFalse(button.contains("Mending I"));assertTrue(html.contains("class='item-details'"));assertTrue(html.contains("Mending I"));assertTrue(html.contains("data-slot='13'"));
 }
 @Test void adviserLabelDoesNotInventANpcProfession(){assertEquals("Your House adviser · Stilgar",ServiceMenu.displayTitle("Your Mentat · Stilgar"));assertEquals("Exchange · Buy",ServiceMenu.displayTitle("Exchange · Buy"));}
 @Test void houseArrowIsAnOrdinaryCardAndEveryWrappedLineIsBounded(){
  assertEquals("card",SuppliedDocument.kind(new Card(45,"Your House",List.of(),"arrow")));
  for(String line:SuppliedDocument.lines("Personal level, Reputation and active quests with a verylongunbrokenwordthatmustalsofit",24))assertTrue(line.length()<=24);
 }
 @Test void houseChoiceDensityDoesNotCarryOverToAdvisersOrOtherCouncilMenus(){
  var cards=List.of(new Card(10,"Aerdrecht",List.of("Click to select this House"),"paper"));
  for(String title:List.of("Choose your House","Your House"))
   assertTrue(SuppliedDocument.html("house",title,"",cards,List.of()).contains("<main class='council house-choices'>"));
  assertTrue(SuppliedDocument.html("house","Your House adviser · Stilgar","",cards,List.of()).contains("<main class='council'>"));
  assertTrue(SuppliedDocument.html("company","Your Company","",cards,List.of()).contains("<main class='council'>"));
 }
 @Test void localArtworkPathsAreEscapedAndNeverRemoteOrTraversable(){
  var card=new Card(13,"Axe",List.of(),"netherite_axe");assertTrue(SuppliedDocument.image(card,java.util.Map.of(13,"pack/assets/dunerealms/textures/item/equipment/legendary_mk14_axe.png")).contains("<img"));
  assertFalse(SuppliedDocument.image(card,java.util.Map.of(13,"https://evil/image.png")).contains("<img"));assertFalse(SuppliedDocument.image(card,java.util.Map.of(13,"pack/assets/../secret.png")).contains("<img"));
 }
 @Test void listingPriceAndStockStayVisibleAndOnlySelectedFullLoreIsRendered(){
  var lore=List.of("LEGENDARY | MK XIV","Long flavour text","Efficiency VIII","Fortune IV","Mending I","Seller: Guild","4 available · 500 DM each");var first=new Card(13,"First",lore,"netherite_axe");var second=new Card(14,"Second",lore,"netherite_axe");
  assertTrue(SuppliedDocument.summary(first).subList(0,3).stream().anyMatch(x->x.contains("500 DM")));
  String html=SuppliedDocument.html("exchange","Buy","",List.of(first,second),List.of(),java.util.Map.of(),14);
  assertEquals(1,html.split("class='item-details'",-1).length-1);assertTrue(html.contains("data-slot='1013'"));assertTrue(html.contains("data-slot='1014'"));assertTrue(html.contains("<div class='item-details'><h2>Second</h2>"));
 }
 @Test void exchangeControlsUseCompactToolbarWithoutDuplicatingSell(){
  var sell=new Card(49,"Sell item",List.of("List the item in your main hand"),"hopper");var mine=new Card(7,"My listings",List.of("Manage existing listings"),"chest");var item=new Card(13,"Real item",List.of("100 DM"),"iron_sword");
  String html=SuppliedDocument.html("exchange","Buy","",List.of(sell,mine,item),List.of());assertTrue(html.contains("class='market-tool' data-slot='49'"));assertTrue(html.contains("class='market-tool' data-slot='7'"));assertTrue(html.contains("class='card n0' data-slot='13'"));assertEquals(1,html.split("data-slot='49'",-1).length-1);
 }

 @Test void everyFamilyHasOnlyLocalAssetsAndRealActions(){
  var allowedSrc=java.util.regex.Pattern.compile("(art/(logo|rihla)\\.png|pack/assets/[a-z0-9_/.-]+\\.png)");
  for(String id:List.of("hub","travel","exchange","clan","company","missions","spice","war","politics","house","equipment","bank","atm","withdraw","deposit","redeem","receipt","transfer")){
   var cards=new java.util.ArrayList<Card>();var images=new java.util.HashMap<Integer,String>();
   for(int n=0;n<6;n++){cards.add(new Card(n,"Entry "+n,List.of("Line "+n),"compass",n!=2));images.put(n,"pack/assets/dunerealms/textures/item/x"+n+".png");}
   cards.add(new Card(45,"Back",List.of(),"arrow"));
   String html=SuppliedDocument.html(id,id,"sub",cards,List.of("info"),images);
   assertFalse(html.matches("(?is).*(href\\s*=|https?:|javascript:|<script|\\son[a-z]+\\s*=|<iframe|<form).*"),id+" has a link or script");
   var src=java.util.regex.Pattern.compile("src='([^']*)'").matcher(html);
   while(src.find())assertTrue(allowedSrc.matcher(src.group(1)).matches()&&!src.group(1).contains(".."),id+" bad image "+src.group(1));
   var slots=new java.util.ArrayList<String>();var m=java.util.regex.Pattern.compile("data-slot='(\\d+)'").matcher(html.replaceAll("(?s)<style>.*?</style>",""));
   while(m.find())slots.add(m.group(1));
   assertEquals(slots.size(),new java.util.HashSet<>(slots).size(),id+" duplicate action slot");
   assertFalse(slots.contains("2"),id+" locked card has an action");
   for(String slot:slots){int value=Integer.parseInt(slot);int real=value>=1000?value-1000:value;assertTrue(cards.stream().anyMatch(c->c.slot()==real&&c.enabled()),id+" unknown or locked slot "+slot);}
  }
 }
 @Test void bundledArtFilesExist(){
  for(String f:List.of("menu-art/art/logo.png","menu-art/art/rihla.png"))assertNotNull(getClass().getClassLoader().getResource(f),f);
 }
 @Test void menuIsCentredAtThreeQuartersOfTheCanvas(){
  String html=SuppliedDocument.html("hub","Hub","",List.of(),List.of());
  assertTrue(html.contains(".frame{width:75%;margin:0 auto"));assertTrue(html.contains("THE SPICE MUST FLOW"));
 }
}
