package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CrysknifeRulesTest {
    @Test void toothRollsAgainstTheChance() {
        assertTrue(CrysknifeRules.toothDrops(0.10, 0.15));
        assertFalse(CrysknifeRules.toothDrops(0.15, 0.15));
        assertFalse(CrysknifeRules.toothDrops(0.0, 0.0));
        assertFalse(CrysknifeRules.toothDrops(0.0, -1.0));
    }
    @Test void crumbleNeedsAForeignHoldForTheWholeGracePeriod() {
        assertFalse(CrysknifeRules.crumbleDue(null, 1_000, 180_000));
        assertFalse(CrysknifeRules.crumbleDue(1_000L, 100_000, 180_000));
        assertTrue(CrysknifeRules.crumbleDue(1_000L, 181_000, 180_000));
    }
    @Test void wormDamageIsNeverReduced() {
        assertEquals(15.0, CrysknifeRules.wormDamage(10.0, 1.5), 1e-9);
        assertEquals(10.0, CrysknifeRules.wormDamage(10.0, 0.5), 1e-9);
    }
}
