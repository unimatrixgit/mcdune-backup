package com.example.dunechest;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

final class StorageAccess {
    private StorageAccess() {}

    static boolean ownedDock(Map<String, StorageData.Placed> blocks, String key, StorageData.Placed chest,
                             UUID actor, int[] colors) {
        if (chest.kind != StorageData.Kind.ENDER_CHEST || chest.voidRingChest || chest.harvesterOutput
                || actor == null || !actor.equals(chest.owner)) return false;
        String world = StorageData.worldOf(key);
        for (var entry : blocks.entrySet()) {
            var dock = entry.getValue();
            if (dock.harvesterOutput && dock.priv && !dock.voidRingChest && actor.equals(dock.owner)
                    && Arrays.equals(dock.colors, colors) && world.equals(StorageData.worldOf(entry.getKey()))) return true;
        }
        return false;
    }

    static boolean connects(StorageData.Placed hopper, StorageData.Placed chest) {
        if (chest == null || chest.kind != StorageData.Kind.ENDER_CHEST) return true;
        if (chest.awaitingCode || chest.voidRingChest || hopper == null || hopper.kind != StorageData.Kind.SPEED_HOPPER) return false;
        return hopper.priv == chest.priv && chest.owner != null && chest.owner.equals(hopper.owner);
    }

    static boolean mayUse(StorageData.Placed chest, UUID actor, boolean admin) {
        return admin || chest.owner != null && (chest.owner.equals(actor)
            || !chest.voidRingChest && chest.guests.contains(actor));
    }
}
