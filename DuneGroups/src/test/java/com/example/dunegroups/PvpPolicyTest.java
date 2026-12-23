package com.example.dunegroups;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PvpPolicyTest {
    @Test void insideTheChunkNobodyCanHurtAnybodyAndOutsidersAreIncluded() {
        assertTrue(PvpPolicy.blocked(false, false, true), "outsider hits someone standing on company land");
        assertTrue(PvpPolicy.blocked(false, true, false), "someone on company land shoots out");
        assertTrue(PvpPolicy.blocked(false, true, true));
    }

    @Test void outsideCompanyLandNothingChangesAndSelfDamageIsLeftAlone() {
        assertFalse(PvpPolicy.blocked(false, false, false));
        assertFalse(PvpPolicy.blocked(true, true, true));
    }

    @Test void harmfulEffectsCoverPotionsAndClouds() {
        for (String k : new String[]{"poison", "instant_damage", "slowness", "weakness", "wither", "levitation", "blindness"}) assertTrue(PvpPolicy.harmful(k), k);
        for (String k : new String[]{"speed", "regeneration", "instant_health", "fire_resistance", "", null}) assertFalse(PvpPolicy.harmful(k), String.valueOf(k));
    }
}
