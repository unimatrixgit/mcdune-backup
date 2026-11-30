package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BeaconRulesTest {
    @Test void acceptsOrdinaryJarvisMetadataAndRejectsCustomIdentities() {
        assertTrue(BeaconRules.ordinaryPaymentMetadata(Set.of()));
        assertTrue(BeaconRules.ordinaryPaymentMetadata(Set.of("dunerealms:quality",
                "dunerealms:equipment_mark", "dunerealms:item_class", "dunerealms:metadata_policy",
                "dunerealms:metadata_lore_header", "dunerealms:origin_world")));
        assertFalse(BeaconRules.ordinaryPaymentMetadata(Set.of("dunerealms:quality", "executableitems:ei-id")));
        assertFalse(BeaconRules.ordinaryPaymentMetadata(Set.of("dunerealms:item")));
    }

    @Test void primariesGrowWithLevel() {
        assertEquals(List.of(), BeaconRules.primaries(0));
        assertEquals(List.of("SPEED", "HASTE"), BeaconRules.primaries(1));
        assertEquals(4, BeaconRules.primaries(2).size());
        assertEquals(5, BeaconRules.primaries(3).size());
        assertEquals(5, BeaconRules.primaries(4).size());
    }
    @Test void secondaryOnlyAtLevelFour() {
        assertTrue(BeaconRules.secondaries(3, "SPEED").isEmpty());
        assertEquals(List.of("REGENERATION", "SPEED"), BeaconRules.secondaries(4, "SPEED"));
        assertTrue(BeaconRules.validChoice(4, "SPEED", "REGENERATION"));
        assertFalse(BeaconRules.validChoice(3, "SPEED", "REGENERATION"));
        assertFalse(BeaconRules.validChoice(1, "STRENGTH", null));
        assertTrue(BeaconRules.validChoice(1, "HASTE", null));
    }
    @Test void rangeDurationAndAmplifier() {
        assertEquals(20, BeaconRules.range(1)); assertEquals(50, BeaconRules.range(4));
        assertEquals(11 * 20, BeaconRules.durationTicks(1)); assertEquals(17 * 20, BeaconRules.durationTicks(4));
        assertEquals(1, BeaconRules.primaryAmplifier(4, "SPEED", "SPEED")); assertEquals(0, BeaconRules.primaryAmplifier(4, "SPEED", "REGENERATION"));
        assertEquals(0, BeaconRules.primaryAmplifier(3, "SPEED", "SPEED"));
        assertTrue(BeaconRules.regeneration(4, "SPEED", "REGENERATION")); assertFalse(BeaconRules.regeneration(4, "SPEED", "SPEED"));
    }
}
