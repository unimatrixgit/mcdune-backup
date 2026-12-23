package com.dunerealms.jarvis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DuneGroupsAcknowledgementsTest {
    @TempDir Path directory;

    @Test void failedWriteNeverMakesNewReceiptAvailableToSendOrReplay() throws IOException {
        var stored = directory.resolve("pending");
        var journal = new DuneGroupsAcknowledgements();
        journal.append(List.of("previous"), pending -> Files.write(stored, pending));
        assertThrows(IOException.class, () -> journal.append(List.of("new"), pending -> {
            throw new IOException("simulated journal failure");
        }));
        assertEquals(List.of("previous"), journal.pending());

        var restarted = new DuneGroupsAcknowledgements();
        restarted.restore(Files.readAllLines(stored));
        assertEquals(List.of("previous"), restarted.pending());
        restarted.append(List.of("new", "new"), pending -> Files.write(stored, pending));
        assertEquals(List.of("previous", "new"), Files.readAllLines(stored));
    }

    @Test void failedRemovalKeepsSentReceiptAvailableForIdempotentReplay() throws IOException {
        var journal = new DuneGroupsAcknowledgements();
        journal.restore(List.of("receipt"));
        assertThrows(IOException.class, () -> journal.remove("receipt", pending -> {
            throw new IOException("simulated journal failure");
        }));
        assertEquals(List.of("receipt"), journal.pending());
        journal.remove("receipt", pending -> assertEquals(List.of(), pending));
        assertTrue(journal.pending().isEmpty());
    }
}
