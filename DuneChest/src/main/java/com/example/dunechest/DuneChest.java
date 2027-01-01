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
    private BoxingMachine boxingMachine;
    private Transmutator transmutator;
    private Transporter transporter;
    private final PersonalShield shield = new PersonalShield();
    public org.bukkit.inventory.ItemStack packFreight(org.bukkit.inventory.ItemStack sample) { return GuildFreight.pack(sample); }
    public String freightKey(org.bukkit.inventory.ItemStack sample) { return GuildFreight.freightKey(sample); }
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
        GuildFreight.start(this);
        GuildCrates.start(this);
        boxingMachine = BoxingMachine.start(this);
        transmutator = Transmutator.start(this);
        transporter = Transporter.start(this);
        Objects.requireNonNull(getCommand("dunechest")).setExecutor(storage);
    }

    @Override public void onDisable() { if (transporter != null) transporter.stop(); if (transmutator != null) transmutator.stop(); if (boxingMachine != null) boxingMachine.stop(); if (tntTiers != null) tntTiers.stop(); if (quarry != null) quarry.stop(); if (chopblock != null) chopblock.stop(); shield.stop(); if (waterMachines != null) waterMachines.stop(); Lasgun.stop(); VoidCrystal.stop(); VoidRing.stop(); if (storage != null) storage.stop(); storage = null; }
}
