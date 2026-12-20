package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PowerCellsTest {
    @Test void cellsFillAtALimitedRateAndNeverOverflowOrOverdraw() {
        assertEquals(PowerCells.RATE, PowerCells.transfer(Integer.MAX_VALUE, 0));
        assertEquals(3, PowerCells.transfer(3, 0));
        assertEquals(0, PowerCells.transfer(0, 0));
        assertEquals(5, PowerCells.transfer(Integer.MAX_VALUE, PowerCells.CAPACITY - 5));
        assertEquals(0, PowerCells.transfer(Integer.MAX_VALUE, PowerCells.CAPACITY));
        int cell = 0, box = PowerCells.CAPACITY * 2;
        while (true) { int moved = PowerCells.transfer(box, cell); if (moved == 0) break; cell += moved; box -= moved; }
        assertEquals(PowerCells.CAPACITY, cell);
        assertEquals(PowerCells.CAPACITY, box);
    }

    @Test void aFullCellIsSeveralFuelItemsAndPercentIsBounded() {
        assertEquals(2 * Ornithopters.FUEL_PER_ITEM, PowerCells.seconds(PowerCells.CAPACITY));
        assertEquals(100, PowerCells.percent(PowerCells.CAPACITY * 2));
        assertEquals(0, PowerCells.percent(-5));
    }
}
