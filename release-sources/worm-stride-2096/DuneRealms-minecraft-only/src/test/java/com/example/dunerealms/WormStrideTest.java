package com.example.dunerealms;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WormStrideTest {
    @Test void wildAndRiddenUseSameFactor() {
        assertEquals(.495,WormStride.speed(.33),1e-8);
        assertEquals(.075,WormStride.speed(.05),1e-8);
        assertEquals(4,WormStride.STEP);
    }
    @Test void mountedFootprintAcceptsFourButNotFiveAndHoldsTheEdge() {
        assertEquals(68,WormStride.support(64,68,65));
        assertEquals(64,WormStride.support(64,69,65));
        assertEquals(68,WormStride.support(64,68,69));
        assertEquals(68,WormStride.support(68,64,69));
        assertEquals(-16,WormStride.support(-20,-16,-19));
    }
}
