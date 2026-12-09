package com.example.dunerealms;

import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;

/** The visible home container is an identity marker. Real contents stay in the machine ledger. */
final class MachineHome {
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "machine_home");
    private static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "machine_home_owner");

    record Binding(UUID machine, UUID owner) {}

    private MachineHome() {}

    static Binding identify(Block block) {
        if (!MachineProtection.loaded(block) || block.getType() != Material.BARREL || !(block.getState() instanceof Barrel barrel))
            return null;
        var data = barrel.getPersistentDataContainer();
        String id = data.get(ID, PersistentDataType.STRING);
        String owner = data.get(OWNER, PersistentDataType.STRING);
        if (id == null || owner == null) return null;
        try {
            return new Binding(UUID.fromString(id), UUID.fromString(owner));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    /** Caller owns a deployed ledger row and has already checked the accepted placement event. */
    static boolean bindFreshBarrel(Block block, Binding binding) {
        if (!MachineProtection.loaded(block) || !(block.getState() instanceof Barrel barrel) || !barrel.getSnapshotInventory().isEmpty()) return false;
        var data = barrel.getPersistentDataContainer();
        if (data.has(ID) || data.has(OWNER)) return false;
        data.set(ID, PersistentDataType.STRING, binding.machine().toString());
        data.set(OWNER, PersistentDataType.STRING, binding.owner().toString());
        if (!barrel.update(false, false)) return false;
        MachineHomeArtwork.show(block);
        return true;
    }

    static boolean matches(Block block, MachineLedger.Stock stock) {
        var binding = identify(block);
        return binding != null && binding.machine().equals(stock.id()) && binding.owner().equals(stock.owner());
    }
}
