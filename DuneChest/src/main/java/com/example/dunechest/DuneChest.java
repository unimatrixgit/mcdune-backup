package com.example.dunechest;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/** DuneChest: colour-linked Ender Chests, Speed Hoppers and Auto Crafters, per planet. */
public final class DuneChest extends JavaPlugin {
    private StorageModule storage;
    public StorageModule storage() { return storage; }

    @Override public void onEnable() {
        storage = new StorageModule(this);
        storage.start();
        Objects.requireNonNull(getCommand("dunechest")).setExecutor(storage);
    }

    @Override public void onDisable() { if (storage != null) storage.stop(); storage = null; }
}
