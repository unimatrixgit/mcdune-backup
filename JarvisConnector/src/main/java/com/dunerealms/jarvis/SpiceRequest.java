package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.util.UUID;

final class SpiceRequest {
    private SpiceRequest() {}

    // Salusa runs on Kaitain. ExchangeInventory checks the actual world before counting and debit.
    static JsonObject bind(String server, UUID player, JsonObject input) {
        if (input.has("uuid") || input.has("server"))
            throw new IllegalArgumentException("Invalid spice request identity.");
        boolean kaitain = "kaitain".equals(server);
        if (!kaitain && !"arrakis".equals(server))
            throw new IllegalArgumentException("Spice sales are available on Arrakis and Salusa Secundus.");
        if (input.has("channel") || "prepare".equals(input.get("action").getAsString())) {
            String channel = input.has("channel") ? input.get("channel").getAsString() : "";
            if (!(kaitain ? "light".equals(channel) : "guild".equals(channel) || "smuggler".equals(channel)))
                throw new IllegalArgumentException("Wrong spice buyer for this world.");
        }
        var request = input.deepCopy();
        request.addProperty("uuid", player.toString());
        request.addProperty("server", server);
        return request;
    }
}