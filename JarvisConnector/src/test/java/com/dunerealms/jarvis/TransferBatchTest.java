package com.dunerealms.jarvis;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransferBatchTest {
    @Test void scansEachEndpointOncePerBatchAndQueuesAgainAfterDrain() {
        var batch = new TransferBatch<String>();
        assertTrue(batch.add("dock","hopper"));
        for (int i=0;i<500;i++) assertFalse(batch.add("dock","hopper"));
        assertFalse(batch.add("hopper","chest"));
        var first = batch.drain();
        assertTrue(batch.add("hopper","dock"));
        assertEquals(Set.of("dock","hopper","chest"),first);
        assertEquals(Set.of("dock","hopper"),batch.drain());
    }
}
