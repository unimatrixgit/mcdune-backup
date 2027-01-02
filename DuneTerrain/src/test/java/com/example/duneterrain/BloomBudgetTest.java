package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BloomBudgetTest {
    @Test void previousMarkersAreRememberedOnce() {
        long[] rows=BloomBudget.observe(new long[0],10,10);
        assertSame(rows,BloomBudget.observe(rows,10,10));
        assertNull(BloomBudget.reserve(rows,20,20,BloomBudget.DAY*3,false));
    }
    @Test void rollingLimitAcrossReloadAndSources() {
        long[] rows = {};
        for(int i=0;i<4;i++) rows=BloomBudget.reserve(rows,5000*i,0,100+i,i==1);
        assertNull(BloomBudget.reserve(rows.clone(),20000,0,99+BloomBudget.DAY,false));
        assertNotNull(BloomBudget.reserve(rows.clone(),20000,0,100+BloomBudget.DAY,false));
    }
    @Test void armedSitePersistsUntilTriggeredAndThenCoolsDown() {
        long[] rows=BloomBudget.reserve(new long[0],-3000,-4000,100,true);
        long now=2*BloomBudget.DAY;
        assertNull(BloomBudget.reserve(rows,0,-1,now,false));
        assertNotNull(BloomBudget.reserve(rows,0,0,now,false));
        assertTrue(BloomBudget.finish(rows,-3000,-4000,now));
        assertFalse(BloomBudget.finish(rows,-3000,-4000,now));
        assertNull(BloomBudget.reserve(rows,-3000,-4000,now+1,false));
        assertNotNull(BloomBudget.reserve(rows,-3000,-4000,now+BloomBudget.DAY,false));
    }
}
