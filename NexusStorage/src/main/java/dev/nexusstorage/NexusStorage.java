package dev.nexusstorage;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/** NexusStorage: colour-linked Quantum Chests, Turbo Hoppers, Auto Fabricators and the Stasis Beacon. */
public final class NexusStorage extends JavaPlugin {
    private StorageModule storage;
    public StorageModule storage() { return storage; }

    @Override public void onEnable() {
        MenuBridge.init(this);
        storage = new StorageModule(this);
        storage.start();
        Objects.requireNonNull(getCommand("nexus")).setExecutor(storage);
    }

    @Override public void onDisable() { if (storage != null) storage.stop(); storage = null; }
}
