package com.example.dunelobby;

import org.bukkit.plugin.java.JavaPlugin;

/** Standalone entry point for Lobby installations that still use DuneBuilder. */
public final class LegacyBuilderPlugin extends JavaPlugin {
    private BuilderTransfer transfer;

    @Override public void onEnable() {
        transfer = new BuilderTransfer(this, getDataFolder().toPath());
        transfer.start();
    }

    @Override public void onDisable() {
        if (transfer != null) transfer.stop();
    }
}
