package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorageAccessTest {
    final UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
    final String key = "caladan;1;2;3";
    StorageData.Placed chest(UUID who, boolean priv) {
        var p = new StorageData.Placed();
        p.owner = who;
        p.kind = StorageData.Kind.ENDER_CHEST;
        p.colors = new int[]{14,0,0};
        p.priv = priv;
        return p;
    }

    @Test void pendingChestRejectsEvenItsOwnersMatchingHopper() {
        var p = chest(owner,true);
        var hopper = new StorageData.Placed();
        hopper.kind = StorageData.Kind.SPEED_HOPPER;
        hopper.owner = owner;
        hopper.priv = true;
        p.awaitingCode = true;
        assertFalse(StorageAccess.connects(hopper,p));
        p.awaitingCode = false;
        assertTrue(StorageAccess.connects(hopper,p));
    }

    @Test void matchingColoursNeverGrantAccess() {
        var shared = chest(owner,false);
        var other = chest(stranger,false);
        assertNotEquals(StorageData.channel(shared), StorageData.channel(other));
        assertNotEquals(StorageData.channel(shared), StorageData.channel(chest(owner,true)));
        assertNotEquals(StorageData.channel(shared), StorageData.channel(chest(null,false)));
        assertFalse(StorageAccess.mayUse(shared,stranger,false));
        shared.guests.add(stranger);
        assertTrue(StorageAccess.mayUse(shared,stranger,false));
        assertNotEquals(StorageData.channel(shared), StorageData.channel(other));
        shared.guests.clear();
        assertFalse(StorageAccess.mayUse(shared,stranger,false));
    }

    @Test void matchOnlyLocalOwnedOutput() {
        var dock = chest(owner,true);
        dock.harvesterOutput = true;
        var blocks = Map.of(key,dock);
        var peer = chest(owner,false);
        assertTrue(StorageAccess.ownedDock(blocks,key,peer,owner,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,"arrakis;1;2;3",peer,owner,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,key,chest(stranger,false),stranger,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,key,peer,owner,new int[]{0,0,14}));
        peer.voidRingChest=true;
        assertFalse(StorageAccess.ownedDock(blocks,key,peer,owner,peer.colors));
    }

    @Test void hopperRequiresMatchingOwnerAndMode() {
        var hopper = chest(owner,true);
        hopper.kind = StorageData.Kind.SPEED_HOPPER;
        for (boolean mode : new boolean[]{true,false}) {
            hopper.priv=mode;
            var target=chest(owner,mode);
            assertTrue(StorageAccess.connects(hopper,target));
            assertFalse(StorageAccess.connects(hopper,chest(stranger,mode)));
            assertFalse(StorageAccess.connects(hopper,chest(owner,!mode)));
            assertFalse(StorageAccess.connects(hopper,chest(null,mode)));
            target.voidRingChest=true;
            assertFalse(StorageAccess.connects(hopper,target));
        }
    }
}
