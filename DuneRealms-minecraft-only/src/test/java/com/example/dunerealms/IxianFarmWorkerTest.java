package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class IxianFarmWorkerTest {
    @Test
    void carriesFractionsAcrossTwentySmallHarvests() {
        int remainder = 0;
        int burned = 0;
        for (int i=0; i<20; i++) {
            var fuel = IxianFarmWorker.Fuel.from(1,remainder);
            burned += fuel.burned();
            remainder = fuel.remainder();
        }
        assertEquals(3,burned);
        assertEquals(0,remainder);
    }

    @Test
    void emptyHarvestDoesNotConsumeFuelOrDiscardCredit() {
        assertEquals(new IxianFarmWorker.Fuel(0,95),IxianFarmWorker.Fuel.from(0,95));
    }
}
