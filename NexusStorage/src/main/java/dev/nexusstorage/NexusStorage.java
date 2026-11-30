package dev.nexusstorage;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/** NexusStorage: colour-linked Quantum Chests, Turbo Hoppers, Auto Fabricators and the Stasis Beacon. */
public final class NexusStorage extends JavaPlugin {
    private StorageModule storage; private PackHost pack;
    public StorageModule storage() { return storage; }

    @Override public void onEnable() {
        saveDefaultConfig();
        MenuBridge.init(this);
        pack = new PackHost(this); pack.start();
        storage = new StorageModule(this);
        storage.start();
        Objects.requireNonNull(getCommand("nexus")).setExecutor(storage);
    }

    @Override public void onDisable() { if (storage != null) storage.stop(); storage = null; if (pack != null) pack.stop(); pack = null; }
}
