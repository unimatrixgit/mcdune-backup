package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ActiveQuestMinuteTest {
 @Test void activeMinuteCountsOnceAndAfkDoesNotCount(){var timer=new ActiveQuestMinute(0);int awards=0;for(int second=1;second<=180;second++)if(timer.sample(second*1_000_000_000L,second<=60))awards++;assertEquals(1,awards);}
 @Test void OneMoveAtEndOfAnAfkMinuteIsInsufficient(){var timer=new ActiveQuestMinute(0);for(int second=1;second<=60;second++)assertFalse(timer.sample(second*1_000_000_000L,second==60));}
 @Test void longServerStallCannotTurnIntoSurvivalCredit(){var timer=new ActiveQuestMinute(0);assertFalse(timer.sample(600_000_000_000L,true));assertFalse(timer.sample(600_000_000_000L,true));}
}
