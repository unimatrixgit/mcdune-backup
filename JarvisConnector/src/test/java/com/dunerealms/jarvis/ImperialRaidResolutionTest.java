package com.dunerealms.jarvis;
import java.util.*;import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class ImperialRaidResolutionTest {
 private ImperialRaidResolution raid(){return new ImperialRaidResolution(UUID.randomUUID(),900_000);}
 @Test void warningTimeDoesNotCountAsSurvival(){var r=raid();assertTrue(r.tick(1_000_000).isEmpty());assertTrue(r.started(1_000_000));assertTrue(r.tick(1_899_999).isEmpty());assertEquals(ImperialRaidResolution.Outcome.SUCCESS,r.tick(1_900_000).orElseThrow().outcome());}
 @Test void commanderDefeatBeforeDeadlineMeansOnlyFailureRep(){var r=raid();r.started(100);var result=r.commanderDefeated(500).orElseThrow();assertEquals(ImperialRaidResolution.Outcome.FAILURE,result.outcome());assertEquals(100,result.outcome().reputationXp);assertSame(result,r.tick(1_000_000).orElseThrow());}
 @Test void commanderSurvivingFullDurationMeansSuccessEvenIfLaterKilled(){var r=raid();r.started(100);var result=r.commanderDefeated(900_100).orElseThrow();assertEquals(ImperialRaidResolution.Outcome.SUCCESS,result.outcome());assertEquals(1000,result.outcome().reputationXp);}
 @Test void cancellationAndRestartAreNeutralAndCannotLaterAwardFailure(){for(boolean restart:List.of(false,true)){var r=raid();r.started(100);var result=restart?r.interrupted(200):r.cancel(200);assertEquals(0,result.outcome().reputationXp);assertSame(result,r.commanderDefeated(300).orElseThrow());assertFalse(r.started(400));}}
 @Test void invalidPrestartDeathsDoNotProduceRewards(){var r=raid();assertTrue(r.commanderDefeated(100).isEmpty());r.started(200);assertTrue(r.commanderDefeated(199).isEmpty());}
 @Test void regularAndCommanderSpiceTotalsAreExactAndStackBounded(){assertEquals(List.of(25),ImperialRaidResolution.deathLoot(false));var stacks=ImperialRaidResolution.deathLoot(true);assertEquals(1000,stacks.stream().mapToInt(Integer::intValue).sum());assertTrue(stacks.stream().allMatch(n->n>0&&n<=64));assertEquals(16,stacks.size());}
}
