package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorageAccessTest {
    final UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
    final String key = "caladan;1;2;3";
    StorageData.Placed chest(UUID who) {
        var p = new StorageData.Placed();
        p.owner = who;
        p.kind = StorageData.Kind.ENDER_CHEST;
        p.colors = new int[]{14,0,0};
        return p;
    }

    @Test void pendingChestRejectsEvenItsOwnersMatchingHopper() {
        var p = chest(owner);
        var hopper = new StorageData.Placed();
        hopper.kind = StorageData.Kind.SPEED_HOPPER;
        hopper.owner = owner;
        p.awaitingCode = true;
        assertFalse(StorageAccess.connects(hopper,p));
        p.awaitingCode = false;
        assertTrue(StorageAccess.connects(hopper,p));
    }

    @Test void matchingColoursNeverGrantAccess() {
        var shared = chest(owner);
        var other = chest(stranger);
        assertNotEquals(StorageData.channel(shared), StorageData.channel(other));
        assertEquals(StorageData.channel(shared), StorageData.channel(chest(owner)));
        assertNotEquals(StorageData.channel(shared), StorageData.channel(chest(null)));
        assertFalse(StorageAccess.mayUse(shared,stranger,false));
        shared.guests.add(stranger);
        assertTrue(StorageAccess.mayUse(shared,stranger,false));
        assertNotEquals(StorageData.channel(shared), StorageData.channel(other));
        shared.guests.clear();
        assertFalse(StorageAccess.mayUse(shared,stranger,false));
    }

    @Test void matchOnlyLocalOwnedOutput() {
        var dock = chest(owner);
        dock.harvesterOutput = true;
        var blocks = Map.of(key,dock);
        var peer = chest(owner);
        assertTrue(StorageAccess.ownedDock(blocks,key,peer,owner,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,"arrakis;1;2;3",peer,owner,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,key,chest(stranger),stranger,peer.colors));
        assertFalse(StorageAccess.ownedDock(blocks,key,peer,owner,new int[]{0,0,14}));
        peer.voidRingChest=true;
        assertFalse(StorageAccess.ownedDock(blocks,key,peer,owner,peer.colors));
    }


    @Test void bothLegacyKeysResolveToOneOwnerChannel() {
        String prefix = StorageData.scoped("arrakis", "");
        String expected = prefix + StorageData.channel(chest(owner));
        assertEquals(expected,StorageData.canonical(prefix+"shared:"+owner+":14-0-0"));
        assertEquals(expected,StorageData.canonical(expected));
        assertNotEquals(expected, StorageData.canonical(prefix+"shared:"+stranger+":14-0-0"));
        assertEquals(prefix+"voidring:"+owner,StorageData.canonical(prefix+"voidring:"+owner));
    }

    @Test void hopperBridgesOwnDockAndDestinationOnly() {
        var hopper = chest(owner);
        hopper.kind = StorageData.Kind.SPEED_HOPPER;
        var source = chest(owner);
        source.harvesterOutput=true;
        var destination = chest(owner);
        destination.colors = new int[]{15,4,13};
        assertTrue(StorageAccess.connects(hopper,source));
        assertTrue(StorageAccess.connects(hopper,destination));
        assertFalse(StorageAccess.connects(hopper,chest(stranger)));
        assertFalse(StorageAccess.connects(hopper,chest(null)));
        destination.voidRingChest=true;
        assertFalse(StorageAccess.connects(hopper,destination));
    }
}
