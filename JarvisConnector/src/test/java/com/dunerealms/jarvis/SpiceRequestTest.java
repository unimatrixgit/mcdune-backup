package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpiceRequestTest {
    private final UUID player = UUID.randomUUID();

    @Test void onlyLightCanBePreparedOnKaitain() {
        var q = new JsonObject();
        q.addProperty("action","prepare");
        assertThrows(IllegalArgumentException.class, () -> SpiceRequest.bind("kaitain",player,q));
        q.addProperty("channel","light");
        var bound = SpiceRequest.bind("kaitain",player,q);
        assertEquals("kaitain",bound.get("server").getAsString());
        assertEquals(player.toString(),bound.get("uuid").getAsString());
        assertFalse(q.has("server"));
        for (String server : new String[]{"arrakis","caladan","salusa_secundus"})
            assertThrows(IllegalArgumentException.class, () -> SpiceRequest.bind(server,player,q));
        for (String channel : new String[]{"guild","smuggler"}) {
            q.addProperty("channel",channel);
            assertThrows(IllegalArgumentException.class, () -> SpiceRequest.bind("kaitain",player,q));
            assertEquals(channel, SpiceRequest.bind("arrakis",player,q).get("channel").getAsString());
        }
    }

    @Test void paymentRecoveryUsesServerIdentityWithoutAChannel() {
        for (String action : new String[]{"read","pending","settle"}) {
            var q = new JsonObject();
            q.addProperty("action",action);
            for (String key : new String[]{"uuid","server"}) {
                var bound = SpiceRequest.bind("kaitain",player,q);
                bound.remove(key.equals("uuid") ? "server" : "uuid");
                assertThrows(IllegalArgumentException.class, () -> SpiceRequest.bind("kaitain",player,bound));
            }
        }
    }
}