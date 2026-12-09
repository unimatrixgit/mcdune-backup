package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IxianFarmWorkerTest {
    @Test
    void acceptsOnlyStorageBoundToTheSameNewDock() {
        assertTrue(IxianFarmWorker.matchingStorageLink("dock-a", "dock-a"));
        assertFalse(IxianFarmWorker.matchingStorageLink("dock-a", "dock-b"));
        assertFalse(IxianFarmWorker.matchingStorageLink("dock-a", null));
        assertFalse(IxianFarmWorker.matchingStorageLink(null, "dock-a"));
        assertFalse(IxianFarmWorker.matchingStorageLink(null, null));
        assertFalse(IxianFarmWorker.matchingStorageLink("", ""));
    }
}
