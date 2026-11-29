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
 @Test void eachPrimaryLayoutHasItsOwnPresentation(){
  for(String id:List.of("hub","travel","exchange","clan","company","missions","spice","war","politics","house","equipment","bank","atm")){
   String html=SuppliedDocument.html(id,id,"",List.of(),List.of());assertTrue(html.contains("frame "+id));assertTrue(html.contains(SuppliedDocument.accent(id)));
  }
  assertTrue(SuppliedDocument.html("travel","Passage","",List.of(),List.of()).contains("main class='constellation'"));
  assertTrue(SuppliedDocument.html("missions","Journal","",List.of(),List.of()).contains("main class='journal'"));
 }
}
