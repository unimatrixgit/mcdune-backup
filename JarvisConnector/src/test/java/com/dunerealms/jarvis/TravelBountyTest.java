package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TravelBountyTest {
 @Test void amountsAreShownInDm(){assertEquals("750.00 DM",TravelBounty.dm(75000));assertEquals("375.00 DM",TravelBounty.dm(37500));assertEquals("0.01 DM",TravelBounty.dm(1));}
 @Test void theAnnouncementNamesTheTravellerTheWorldAndTheBounty(){
  String text=TravelBounty.announce("Muad_Dib","giedi_prime",75000);
  assertTrue(text.contains("Muad_Dib")&&text.contains("Giedi Prime")&&text.contains("750.00 DM")&&text.contains("UNSANCTIONED"));
  assertTrue(TravelBounty.warnTraveller("arrakis",37500).contains("375.00 DM"));
 }
 @Test void centralNamesCannotInjectColourOrMarkup(){
  assertEquals("cEvil",TravelBounty.safe("§cEvil§"));assertEquals("A traveller",TravelBounty.safe("§§§"));assertEquals("A traveller",TravelBounty.safe(null));assertEquals(32,TravelBounty.safe("x".repeat(80)).length());
  assertFalse(TravelBounty.announce("§4Bad<red>","kaitain",100).contains("§"));
 }
 @Test void aRepeatedReportOfTheSameDeathHasTheSameReference(){
  UUID victim=UUID.randomUUID(),killer=UUID.randomUUID();
  assertEquals(TravelBounty.claimReference(victim,killer,1000),TravelBounty.claimReference(victim,killer,1000));
  assertNotEquals(TravelBounty.claimReference(victim,killer,1000),TravelBounty.claimReference(victim,killer,2000));
  assertNotEquals(TravelBounty.claimReference(victim,killer,1000),TravelBounty.claimReference(killer,victim,1000));
 }
 @Test void aClaimIsAnnouncedWithTheAmount(){assertEquals("Hunter claimed the 750.00 DM bounty on Prey!",TravelBounty.claimed("Hunter","Prey",75000));}
}
