package com.dunerealms.jarvis;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.UUID;
import org.bukkit.inventory.ItemRarity;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DunemarkCashCheckpointTest {
    private static final UUID OWNER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID REQUEST = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final String FIRST = "10000000-0000-0000-0000-000000000003";
    private static final String SECOND = "10000000-0000-0000-0000-000000000004";

    @Test void checkpointBindsEachSerialDenominationOwnerAndDirection() {
        var permit = permit();
        var plan = DunemarkCashCheckpoint.plan(OWNER, REQUEST, "rihla-deposit", permit);
        assertEquals(501, plan.minor());
        assertEquals(UUID.fromString(FIRST), plan.pieces().getFirst().serial());
        assertEquals(ItemRarity.COMMON, plan.pieces().getFirst().denomination().rarity());
        assertEquals(1, plan.pieces().getFirst().denomination().mark());
        assertThrows(IllegalArgumentException.class, () -> DunemarkCashCheckpoint.plan(OWNER, REQUEST, "rihla-withdraw", permit));
        assertThrows(IllegalArgumentException.class, () -> DunemarkCashCheckpoint.plan(REQUEST, OWNER, "rihla-deposit", permit));
    }

    @Test void duplicateSerialCollectorAndChangedMinorUnitsAreRejected() {
        var duplicate = permit();
        duplicate.getAsJsonArray("pieces").add(piece(FIRST, "coin_001"));
        assertThrows(IllegalArgumentException.class, () -> DunemarkCashCheckpoint.plan(OWNER, REQUEST, "rihla-deposit", duplicate));
        var collector = permit();
        collector.getAsJsonArray("pieces").set(0,piece(SECOND, "coin_1dm_gold"));
        assertThrows(IllegalArgumentException.class, () -> DunemarkCashCheckpoint.plan(OWNER, REQUEST, "rihla-deposit", collector));
        var changed = permit();
        changed.addProperty("amountMinor","502");
        assertThrows(IllegalArgumentException.class, () -> DunemarkCashCheckpoint.plan(OWNER, REQUEST, "rihla-deposit", changed));
    }

    private static JsonObject permit() {
        var result = new JsonObject();
        var pieces = new JsonArray();
        pieces.add(piece(SECOND, "note_5"));
        pieces.add(piece(FIRST, "coin_001"));
        result.add("pieces",pieces);
        result.addProperty("amountMinor","501");
        result.addProperty("fingerprint",ExchangeInventory.hash("rihla-deposit\n" + OWNER + "\n" + REQUEST
            + "\n" + FIRST + ":coin_001\n" + SECOND + ":note_5"));
        return result;
    }

    private static JsonObject piece(String serial, String denomination) {
        var result = new JsonObject();
        result.addProperty("serial",serial);
        result.addProperty("denomination",denomination);
        return result;
    }
}
