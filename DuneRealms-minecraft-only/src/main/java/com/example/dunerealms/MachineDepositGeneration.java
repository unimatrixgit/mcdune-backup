package com.example.dunerealms;

import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BrushableBlock;
import org.bukkit.persistence.PersistentDataType;

/** Changes with each authoritative production, even when separate deposits occupy the same position. */
final class MachineDepositGeneration {
    static final String LEGACY = "legacy";
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "machine_deposit_generation");

    private static final NamespacedKey CORE_POSITION = new NamespacedKey("dunerealms", "machine_deposit_core_position");

    private MachineDepositGeneration() {}

    static boolean place(Block block, Material type) {
        var before = block.getBlockData();
        block.setType(type, false);
        if (block.getState() instanceof BrushableBlock tile && empty(tile)) {
            tile.getPersistentDataContainer().set(ID, PersistentDataType.STRING, UUID.randomUUID().toString());
            tile.getPersistentDataContainer().set(CORE_POSITION, PersistentDataType.STRING, coordinate(block));
            if (tile.update(false, false)) return true;
        }
        // Producers only pass plain sand. Never leave an unmarked brushable block after a failed placement.
        block.setBlockData(before, false);
        return false;
    }

    /** Equivalent call-site shape for a retained native producer that previously invoked Block.setType. */
    static void placeRetained(Block block, Material type) {
        if (!place(block, type)) throw new IllegalStateException("Could not write the native spice generation marker");
    }
    /** Null is unavailable/corrupt, not legacy. The caller verifies the separate native origin marker. */
    static String read(Block block) {
        if (!(block.getState() instanceof BrushableBlock tile) || !empty(tile)) return null;
        var data = tile.getPersistentDataContainer();
        if (!data.has(ID)) return LEGACY;
        String value = data.get(ID, PersistentDataType.STRING);
        return valid(value) && !LEGACY.equals(value) ? value : null;
    }

    static boolean matchesCorePosition(Block block) {
        return block.getState() instanceof BrushableBlock tile
            && coordinate(block).equals(tile.getPersistentDataContainer().get(CORE_POSITION, PersistentDataType.STRING))
            && !LEGACY.equals(read(block)) && read(block) != null;
    }

    private static String coordinate(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }
    static boolean valid(String value) {
        if (LEGACY.equals(value)) return true;
        if (value == null || value.length() != 36) return false;
        try {
            return UUID.fromString(value).toString().equals(value);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private static boolean empty(BrushableBlock tile) {
        return tile.getLootTable() == null && (tile.getItem() == null || tile.getItem().isEmpty());
    }
}
