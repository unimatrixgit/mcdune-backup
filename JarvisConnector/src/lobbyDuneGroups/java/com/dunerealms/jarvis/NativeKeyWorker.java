package com.dunerealms.jarvis;

import org.bukkit.plugin.java.JavaPlugin;

/** Entry point for the retained Lobby translator, which does not expose a backend switch. */
final class NativeKeyWorker implements AutoCloseable {
    private final DuneGroupsKeyWorker worker;

    NativeKeyWorker(JavaPlugin plugin, SharedGameApi api) throws ReflectiveOperationException {
        if (!"dunegroups".equals(plugin.getConfig().getString("native.backend"))) {
            throw new IllegalStateException("Expected the explicit Lobby DuneGroups profile");
        }
        try {
            worker = new DuneGroupsKeyWorker(plugin, api);
        } catch (Exception failure) {
            throw new ReflectiveOperationException("Lobby DuneGroups unavailable", failure);
        }
    }

    String status() { return worker.status(); }
    void request() { worker.request(); }
    @Override public void close() { worker.close(); }
}
