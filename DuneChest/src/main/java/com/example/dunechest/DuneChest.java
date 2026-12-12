package com.example.dunechest;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/** DuneChest: colour-linked Ender Chests, Speed Hoppers and Auto Crafters, per planet. */
public final class DuneChest extends JavaPlugin {
    private StorageModule storage;
    private Chopblock chopblock;
    private Quarry quarry;
    private TntTiers tntTiers;
    private WaterMachines waterMachines;
    private final PersonalShield shield = new PersonalShield();
    public StorageModule storage() { return storage; }

    @Override public void onEnable() {
        storage = new StorageModule(this);
        storage.start();
        getServer().getPluginManager().registerEvents(new MachineDock(this),this);
        VoidRing.start(this, storage);
        VoidCrystal.start(this);
        Lasgun.start(this);
        waterMachines = WaterMachines.start(this);
        shield.start(this);
        chopblock = Chopblock.start(this);
        quarry = Quarry.start(this);
        tntTiers = TntTiers.start(this);
        Objects.requireNonNull(getCommand("dunechest")).setExecutor(storage);
    }

    @Override public void onDisable() { if (tntTiers != null) tntTiers.stop(); if (quarry != null) quarry.stop(); if (chopblock != null) chopblock.stop(); shield.stop(); if (waterMachines != null) waterMachines.stop(); Lasgun.stop(); VoidCrystal.stop(); VoidRing.stop(); if (storage != null) storage.stop(); storage = null; }
}
