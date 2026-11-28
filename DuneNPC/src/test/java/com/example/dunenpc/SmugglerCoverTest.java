package com.example.dunenpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class SmugglerCoverTest {
    @Test void bonusGrowsTwoPercentPerRunAndCapsAtTen() {
        assertEquals(0, SmugglerCover.bonusPercent(0));
        assertEquals(4, SmugglerCover.bonusPercent(2));
        assertEquals(10, SmugglerCover.bonusPercent(5));
        assertEquals(10, SmugglerCover.bonusPercent(50));
        assertEquals(0, SmugglerCover.bonusPercent(-3));
    }
    @Test void coverTimeGrowsTenSecondsPerRunAndCapsAt120() {
        assertEquals(180, SmugglerCover.durationSeconds(180, 0));
        assertEquals(230, SmugglerCover.durationSeconds(180, 5));
        assertEquals(300, SmugglerCover.durationSeconds(180, 99));
        assertEquals(10, SmugglerCover.durationSeconds(0, 0));
    }
}
