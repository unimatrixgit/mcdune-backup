package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WheatGrowthTest {
    @Test void allCropsNeedExactlySevenSteps() {
        for (String id : CropCatalog.ids()) {
            int ripe = CropCatalog.ripe(id);
            for (int step=0; step<7; step++) {
                int age = WheatGrowth.stage(step, ripe);
                assertTrue(age < ripe);
                assertTrue(WheatGrowth.firstStep(age, ripe) <= step);
                assertEquals(age, WheatGrowth.stage(WheatGrowth.firstStep(age, ripe), ripe));
            }
            assertEquals(ripe,WheatGrowth.stage(7,ripe));
        }
    }

    @Test void wheatOddsAndRandomSelection() {
        assertEquals(3,WheatGrowth.divisor(40,false));
        assertEquals(6,WheatGrowth.divisor(40,true));
        assertEquals(7,WheatGrowth.divisor(16,false));
        assertEquals(13,WheatGrowth.divisor(8,false));
        assertEquals(0,WheatGrowth.skip(0));
        assertEquals(1,WheatGrowth.skip(0.0003));
        assertTrue(WheatGrowth.skip(0.5)>60);
    }
}
