package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ImperialRaidJournalTest {
 @TempDir Path dir;
 private JsonObject permit(){JsonObject p=new JsonObject();p.addProperty("receiptId",UUID.randomUUID().toString());return p;}
 @Test void duplicateOrderSurvivesReloadAndRejectsChangedTerms()throws Exception{
  Path file=dir.resolve("raids.json");var journal=new ImperialRaidJournal(file);UUID id=UUID.randomUUID();JsonObject p=permit();
  journal.accept(id,p);p.addProperty("amount",999);assertFalse(journal.get(id).permit().has("amount"));
  var restored=new ImperialRaidJournal(file);assertEquals(1,restored.entries().size());
  assertEquals(restored.get(id),restored.accept(id,restored.get(id).permit()));
  assertThrows(IllegalStateException.class,()->restored.accept(id,p));
 }
 @Test void noSuccessWithoutPartyAndFullActiveDuration()throws Exception{
  var j=new ImperialRaidJournal(dir.resolve("raids.json"));UUID id=UUID.randomUUID();j.accept(id,permit());
  assertThrows(IllegalStateException.class,()->j.start(id,100));
  assertThrows(IllegalStateException.class,()->j.terminal(id,ImperialRaidResolution.Outcome.SUCCESS,1_000_000,900_000));
  j.unit(id,UUID.randomUUID());j.start(id,100);
  assertThrows(IllegalStateException.class,()->j.terminal(id,ImperialRaidResolution.Outcome.SUCCESS,900_099,900_000));
  assertEquals(ImperialRaidResolution.Outcome.SUCCESS,j.terminal(id,ImperialRaidResolution.Outcome.SUCCESS,900_100,900_000).outcome());
 }
 @Test void unitDeathCanOnlyBeClaimedOnceAcrossRestartAndNeverAfterCleanup()throws Exception{
  Path file=dir.resolve("raids.json");var j=new ImperialRaidJournal(file);UUID id=UUID.randomUUID(),unit=UUID.randomUUID();
  j.accept(id,permit());j.unit(id,unit);UUID second=UUID.randomUUID();j.unit(id,second);j.start(id,100);assertFalse(j.claimDeath(id,UUID.randomUUID()));assertTrue(j.claimDeath(id,unit));
  j=new ImperialRaidJournal(file);assertFalse(j.claimDeath(id,unit));
  j.terminal(id,ImperialRaidResolution.Outcome.CANCELLED,101,900_000);
  assertFalse(j.claimDeath(id,second));
 }
 @Test void restartIsNeutralAndTerminalEventRetriesRemainIdentical()throws Exception{
  Path file=dir.resolve("raids.json");var j=new ImperialRaidJournal(file);UUID id=UUID.randomUUID();j.accept(id,permit());
  var interrupted=j.terminal(id,ImperialRaidResolution.Outcome.INTERRUPTED,200,900_000);
  j=new ImperialRaidJournal(file);var retry=j.get(id);
  assertEquals(interrupted.eventId(),retry.eventId());assertEquals(0,retry.outcome().reputationXp);
  assertEquals(retry,j.terminal(id,ImperialRaidResolution.Outcome.FAILURE,201,900_000));
  ImperialRaidJournal stable=j;assertThrows(IllegalStateException.class,()->stable.acknowledge(id,UUID.randomUUID()));
  j.acknowledge(id,retry.eventId());assertEquals(ImperialRaidJournal.Phase.ACKNOWLEDGED,new ImperialRaidJournal(file).get(id).phase());
 }
 @Test void failedPersistenceDoesNotAcceptInMemoryAndCorruptionFailsClosed()throws Exception{
  Path blocked=dir.resolve("file");Files.writeString(blocked,"not a folder");var j=new ImperialRaidJournal(blocked.resolve("raids.json"));
  assertThrows(java.io.IOException.class,()->j.accept(UUID.randomUUID(),permit()));assertTrue(j.entries().isEmpty());
  Path corrupt=dir.resolve("bad.json");Files.writeString(corrupt,"{broken");
  assertThrows(java.io.IOException.class,()->new ImperialRaidJournal(corrupt));
 }
 @Test void commanderLootClaimAndFailureAreAtomicAndReplayProof()throws Exception{
  Path file=dir.resolve("raids.json");var j=new ImperialRaidJournal(file);UUID id=UUID.randomUUID(),commander=UUID.randomUUID();j.accept(id,permit());j.unit(id,commander);j.start(id,1000);
  assertTrue(j.commanderDeath(id,commander,1001,900000));var restored=new ImperialRaidJournal(file);
  assertEquals(ImperialRaidResolution.Outcome.FAILURE,restored.get(id).outcome());assertTrue(restored.get(id).paidDeaths().contains(commander));assertFalse(restored.commanderDeath(id,commander,1002,900000));
 }
 @Test void aDeathAfterTheFullDurationIsVictoryAndPartyCannotBeExpandedAfterStart()throws Exception{
  var j=new ImperialRaidJournal(dir.resolve("raids.json"));UUID id=UUID.randomUUID(),commander=UUID.randomUUID();j.accept(id,permit());j.unit(id,commander);j.start(id,1000);
  assertThrows(IllegalStateException.class,()->j.unit(id,UUID.randomUUID()));assertTrue(j.commanderDeath(id,commander,901000,900000));assertEquals(ImperialRaidResolution.Outcome.SUCCESS,j.get(id).outcome());
 }
}
