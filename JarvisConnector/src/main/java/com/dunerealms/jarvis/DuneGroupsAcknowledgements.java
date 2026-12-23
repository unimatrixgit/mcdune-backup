package com.dunerealms.jarvis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/** Publishes a replayable Home Block receipt only after the journal write succeeds. */
final class DuneGroupsAcknowledgements {
    @FunctionalInterface interface Writer {
        void write(List<String> pending) throws IOException;
    }

    private List<String> pending = List.of();

    List<String> pending() { return pending; }

    void restore(Collection<String> receipts) {
        pending = List.copyOf(new LinkedHashSet<>(receipts));
    }

    void append(Collection<String> receipts, Writer writer) throws IOException {
        var next = new LinkedHashSet<>(pending);
        next.addAll(receipts);
        publish(List.copyOf(next), writer);
    }

    void remove(String receipt, Writer writer) throws IOException {
        var next = new ArrayList<>(pending);
        next.remove(receipt);
        publish(List.copyOf(next), writer);
    }

    private void publish(List<String> next, Writer writer) throws IOException {
        writer.write(next);
        pending = next;
    }
}
