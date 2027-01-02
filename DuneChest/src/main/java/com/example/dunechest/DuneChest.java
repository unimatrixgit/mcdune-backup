package com.example.dunechest;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/** DuneChest: colour-linked Ender Chests, Speed Hoppers and Auto Crafters, per planet. */
public final class DuneChest extends JavaPlugin {
    /** Return the original stack only for validated Guild pallets, never food or liquid crates. */
    public org.bukkit.inventory.ItemStack unpackPallet(org.bukkit.inventory.ItemStack box) {
        var stack = GuildFreight.unpack(box);
        if (stack == null || stack.getAmount() > stack.getMaxStackSize()) return null;
        String key = GuildFreight.freightKey(stack);
        return key != null && GuildFreight.label(key).endsWith(" Pallet") ? stack : null;
    }

    public boolean paleOakPallet(org.bukkit.inventory.ItemStack box) {
        var unpacked = GuildFreight.unpack(box);
        return unpacked != null && unpacked.getType() == org.bukkit.Material.PALE_OAK_LOG
                && unpacked.getAmount() == 64;
    }

    public boolean canBox(org.bukkit.entity.Player player) {
        return player.hasPermission("dune.admin") && GuildFreight.staff(player);
    }

    // DuneEss owns the network inventory transaction and applies the final slots once.
    public org.bukkit.inventory.ItemStack[] boxInventory(org.bukkit.entity.Player player,
            org.bukkit.inventory.ItemStack[] slots, int[] report) {
        if (!canBox(player)) throw new SecurityException("Staff freight access required");
        var packed = GuildFreight.consolidate(slots, GuildFreight::pack);
        report[0] = packed.boxes();
        report[1] = packed.skipped();
        return packed.slots();
    }

    private StorageModule storage;
    private Chopblock chopblock;
    private Quarry quarry;
    private TntTiers tntTiers;
    private WaterMachines waterMachines;
    private BoxingMachine boxingMachine;
    private Transmutator transmutator;
    private Livestock livestock;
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
        new Mooshroom(this);
        chopblock = Chopblock.start(this);
        quarry = Quarry.start(this);
        tntTiers = TntTiers.start(this);
        GuildFreight.start(this);
        GuildCrates.start(this);
        boxingMachine = BoxingMachine.start(this);
        transmutator = Transmutator.start(this);
        livestock = Livestock.start(this);
        transporter = Transporter.start(this);
        Objects.requireNonNull(getCommand("dunechest")).setExecutor(storage);
    }

    @Override public void onDisable() { if (transporter != null) transporter.stop(); if (livestock != null) livestock.stop(); if (transmutator != null) transmutator.stop(); if (boxingMachine != null) boxingMachine.stop(); if (tntTiers != null) tntTiers.stop(); if (quarry != null) quarry.stop(); if (chopblock != null) chopblock.stop(); shield.stop(); if (waterMachines != null) waterMachines.stop(); Lasgun.stop(); VoidCrystal.stop(); VoidRing.stop(); if (storage != null) storage.stop(); storage = null; }
}
