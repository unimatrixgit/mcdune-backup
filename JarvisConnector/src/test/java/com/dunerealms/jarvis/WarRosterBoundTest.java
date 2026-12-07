package com.dunerealms.jarvis;
import com.google.gson.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WarRosterBoundTest {
 private JsonObject escalation(){JsonObject campaign=new JsonObject(),marker=new JsonObject();for(String key:List.of("orderId","chainId","receiptKeyId"))marker.addProperty(key,UUID.randomUUID().toString());campaign.add("raidEscalation",marker);return campaign;}
 private JsonArray roster(int size){JsonArray rows=new JsonArray();for(int i=0;i<size;i++){JsonObject p=new JsonObject();p.addProperty("uuid",UUID.randomUUID().toString());rows.add(p);}return rows;}
 @Test void completeTwelveAndHundredMemberVerifiedRostersAreNotTruncated(){
  for(int size:new int[]{12,100}){JsonArray rows=roster(size);var snapshot=rows.deepCopy();assertDoesNotThrow(()->WarRosterBound.validate(escalation(),rows));assertEquals(snapshot,rows);assertEquals(size,rows.size());}
 }
 @Test void ordinaryGuardAndCompleteSnapshotResourceLimitRemain(){
  assertEquals(86,WarRosterBound.limit(new JsonObject()));assertThrows(IllegalStateException.class,()->WarRosterBound.validate(new JsonObject(),roster(100)));
  assertThrows(IllegalStateException.class,()->WarRosterBound.validate(escalation(),roster(5001)));
 }
 @Test void missingOrMalformedReceiptMarkerCannotRaiseTheBound(){
  JsonObject c=escalation();c.getAsJsonObject("raidEscalation").remove("receiptKeyId");assertThrows(RuntimeException.class,()->WarRosterBound.validate(c,roster(100)));
  JsonObject malformed=escalation();malformed.getAsJsonObject("raidEscalation").addProperty("receiptKeyId","not-a-key");assertThrows(RuntimeException.class,()->WarRosterBound.validate(malformed,roster(100)));
 }
}
