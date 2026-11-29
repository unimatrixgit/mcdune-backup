package com.dunerealms.menus;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RihlaReceiptTest {
 @Test void recoveredReceiptUsesSettledFactsInsteadOfNewSelection(){
  var row=new JsonObject();row.addProperty("state","committed");row.addProperty("amountMinor",2000);row.addProperty("voucher","RIA-0123456789ABCDEF0123456789ABCDEF");row.addProperty("recovered",true);
  var result=JarvisBackend.cashResult(row);
  assertTrue(result.ok());assertEquals(2000,result.receipt().amountMinor());assertTrue(result.receipt().recovered());assertEquals(row.get("voucher").getAsString(),result.receipt().riaId());
 }
 @Test void nonCommittedResultsDoNotProduceSuccessfulReceipts(){
  for(String state:new String[]{"aborted","prepared","queued"}){var row=new JsonObject();row.addProperty("state",state);row.addProperty("amountMinor",5000);var result=JarvisBackend.cashResult(row);assertFalse(result.ok());assertNull(result.receipt());}
 }
}
