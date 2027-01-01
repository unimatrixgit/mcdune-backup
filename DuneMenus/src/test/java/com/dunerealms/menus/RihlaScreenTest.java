package com.dunerealms.menus;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RihlaScreenTest {
 @Test void referenceEntryAcceptsOnlyCompleteRiaReferences(){
  assertEquals("RIA-0123456789ABCDEF0123456789ABCDEF",RiaReference.normalize(" ria-0123456789abcdef0123456789abcdef "));
  for(String invalid:List.of("RIA-","RIA-1234","<button>RIA-0123456789ABCDEF0123456789ABCDEF","ITM-0123456789abcdef0123456789abcdef"))assertNull(RiaReference.normalize(invalid));
  assertNull(RiaReference.normalize(null));
 }
 @Test void cashActionAndBackAreOutsideTheDenominationGrid(){
  for(String id:List.of("withdraw","deposit")){
   String verb=id.equals("withdraw")?"Withdraw":"Deposit";
   String html=SuppliedDocument.html(id,"Rihla · "+verb,"Select cash",List.of(new Card(11,"50.00 DM",List.of("Select one"),"paper"),new Card(24,verb+" 50.00 DM",List.of(),"gold_ingot"),new Card(36,"Back",List.of(),"arrow")),List.of());
   assertTrue(html.contains("art/rihla.png"));assertTrue(html.contains("RIHLA MONEY TRANSFER"));
   assertTrue(html.contains("class='cash-action' data-slot='24'"));assertTrue(html.contains("class='cash-action' data-slot='36'"));
   assertTrue(html.indexOf("data-slot='24'")<html.indexOf("<main"));
   assertEquals(1,html.split("class='cash-action' data-slot='24'",-1).length-1);
  }
 }
 @Test void receiptRendersOnlySuppliedReferenceAndResult(){
  String html=SuppliedDocument.html("receipt","Transaction receipt","Bank result",List.of(new Card(36,"Back",List.of(),"arrow")),List.of("Cash deposit — Amount: 50.00 DM","RIA ID — RIA-0123456789ABCDEF0123456789ABCDEF"));
  assertTrue(html.contains("RIA-0123456789ABCDEF0123456789ABCDEF"));assertFalse(html.contains("Fee: 0"));assertFalse(html.contains("Deposit cash"));
 }
}
