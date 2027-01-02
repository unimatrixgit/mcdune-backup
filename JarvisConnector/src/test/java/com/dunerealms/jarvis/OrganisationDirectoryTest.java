package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrganisationDirectoryTest {
 private static final String C1="aaaaaaaa-0000-0000-0000-000000000001",C2="aaaaaaaa-0000-0000-0000-000000000002",K1="bbbbbbbb-0000-0000-0000-000000000001",O1="cccccccc-0000-0000-0000-000000000001";
 private static final String P1="11111111-0000-0000-0000-000000000001",P2="11111111-0000-0000-0000-000000000002",P3="11111111-0000-0000-0000-000000000003",W="99999999-0000-0000-0000-000000000009";
 private static JsonObject state(String clans,String companies,String offices,String wars,String review){
  return JsonParser.parseString("{\"clans\":["+clans+"],\"companies\":["+companies+"],\"offices\":["+offices+"],\"wars\":["+wars+"],\"review\":["+review+"]}").getAsJsonObject();
 }
 private static String clan(String id,String life,boolean protectedClan,String parent){
  return "{\"id\":\""+id+"\",\"name\":\"Clan "+id.substring(id.length()-1)+"\",\"tag\":\"T\",\"lifecycle\":\""+life+"\",\"hidden\":false,\"protected\":"+protectedClan+(parent.isEmpty()?"":",\"parent\":"+parent)
   +",\"members\":[{\"uuid\":\""+P1+"\",\"role\":\"owner\"},{\"uuid\":\""+P2+"\",\"role\":\"officer\"},{\"uuid\":\""+(id.equals(C1)?P3:"11111111-0000-0000-0000-000000000004")+"\",\"role\":\"member\"}],"
   +"\"homeBlock\":{\"source\":\"minecraft\",\"worldUuid\":\""+W+"\",\"position\":{\"x\":10,\"y\":70,\"z\":-5},\"revision\":4}}";
 }
 private static String war(String key,String a,String d,boolean active){return "{\"keyId\":\""+key+"\",\"attackerId\":\""+a+"\",\"defenderId\":\""+d+"\",\"active\":"+active+"}";}
 private static final String WK1="dddddddd-0000-0000-0000-000000000001",WK2="dddddddd-0000-0000-0000-000000000002";

 @Test void alliesInEitherOrganisationCannotHurtEachOther(){
  UUID a=UUID.fromString(P1), b=UUID.fromString(P2);
  for(var group:java.util.List.of(state(clan(C1,"active",false,""),"","","",""),state("",clan(K1,"active",false,""),"","",""))){
   var roster=OrganisationDirectory.EMPTY.next(group);
   assertTrue(WarCombatPolicy.allied(roster,a,b));
   assertFalse(WarCombatPolicy.allied(roster,a,UUID.randomUUID()));
   assertFalse(WarCombatPolicy.allied(roster,a,a));
  }
 }
 @Test void rostersRolesNeutralityParentsAndHomesAreKept(){
  var d=OrganisationDirectory.EMPTY.next(state(clan(C1,"active",true,"{\"kind\":\"protected\",\"id\":\""+O1+"\"}")+","+clan(C2,"active",false,""),
   "{\"id\":\""+K1+"\",\"name\":\"Spice Co\",\"lifecycle\":\"active\",\"hidden\":false,\"leader\":{\"uuid\":\""+P1+"\"},\"managers\":[{\"uuid\":\""+P2+"\"}],\"members\":[{\"uuid\":\""+P3+"\",\"role\":\"member\"}]}",
   "{\"id\":\""+O1+"\",\"name\":\"Throne\",\"lifecycle\":\"active\",\"hidden\":false,\"members\":[]}","",""));
  var g=d.clan(C1);
  assertEquals("owner",g.members().get(UUID.fromString(P1)));assertEquals("officer",g.members().get(UUID.fromString(P2)));assertEquals("member",g.members().get(UUID.fromString(P3)));
  assertTrue(g.neutral());assertFalse(d.clan(C2).neutral());
  assertEquals("protected",g.parentKind());assertEquals(O1,g.parentId());
  assertEquals(4,g.home().revision());assertEquals(10,g.home().x());assertEquals(-5,g.home().z());
  assertEquals("owner",d.company(K1).members().get(UUID.fromString(P1)));assertEquals("officer",d.company(K1).members().get(UUID.fromString(P2)));
  assertTrue(d.office(O1).neutral());
  assertEquals(C1,d.clanOfPlayer(UUID.fromString(P3)));
 }

 @Test void activeAndEndedWarsAreSeparate(){
  var d=OrganisationDirectory.EMPTY.next(state("","","",war(WK1,C1,C2,true)+","+war(WK2,C2,K1,false),""));
  assertTrue(d.atWar(C1,C2));assertTrue(d.atWar(C2,C1));assertFalse(d.atWar(C2,K1),"ended war");
  assertEquals(2,d.wars().size());
 }

 @Test void duplicateWarKeysAreRejected(){
  assertThrows(IllegalStateException.class,()->OrganisationDirectory.EMPTY.next(state("","","",war(WK1,C1,C2,true)+","+war(WK1,C1,C2,true),"")));
 }

 @Test void archivedAndHiddenDropButUnresolvedKeepTheirPreviousRecord(){
  var first=OrganisationDirectory.EMPTY.next(state(clan(C1,"active",false,"")+","+clan(C2,"active",false,""),"","","",""));
  assertNotNull(first.clan(C1));assertNotNull(first.clan(C2));
  // C1 is archived, C2 is only listed for review and absent from the rows.
  var second=first.next(state(clan(C1,"archived",false,""),"","","","{\"kind\":\"clan\",\"id\":\""+C2+"\"}"));
  assertNull(second.clan(C1));assertNotNull(second.clan(C2),"unresolved ownership is never erased");
  assertEquals(C2,second.clanOfPlayer(UUID.fromString(P1)));
  // Without a review entry the vanished record is gone.
  assertNull(second.next(state("","","","","")).clan(C2));
 }

 @Test void malformedUuidsAreRejected(){
  assertThrows(IllegalArgumentException.class,()->OrganisationDirectory.EMPTY.next(state(clan("not-a-uuid","active",false,""),"","","","")));
 }

 @Test void storageRoundTripKeepsEverything(){
  var d=OrganisationDirectory.EMPTY.next(state(clan(C1,"active",true,"{\"kind\":\"protected\",\"id\":\""+O1+"\"}"),"","","" +war(WK1,C1,C2,true),""));
  var back=OrganisationDirectory.fromJson(JsonParser.parseString(d.toJson().toString()).getAsJsonObject());
  assertEquals(d.toJson(),back.toJson());
  assertEquals(C1,back.clanOfPlayer(UUID.fromString(P2)));assertEquals("officer",back.role(C1,UUID.fromString(P2)));assertTrue(back.atWar(C1,C2));
 }
}
