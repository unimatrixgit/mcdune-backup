package com.dunerealms.lobbyaccount;

import static com.dunerealms.lobbyaccount.AccountJournal.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LobbyAccountContractTest {
    private final AccountJournal.Entry request = new AccountJournal.Entry(UUID.randomUUID(), UUID.randomUUID(), ".Bedrock-Name", PENDING);
    private static final String PASSWORD = "TestSecretNeverInReceipt_123";

    @Test void journalSurvivesRestartAndNeverStoresPassword(@TempDir Path temp) throws Exception {
        Path folder = temp.resolve("receipts");
        var first = new AccountJournal(folder);
        assertNull(first.read(request.player()));
        first.write(request);
        var restarted = new AccountJournal(folder);
        assertEquals(request, restarted.read(request.player()));
        restarted.write(request.advance(ACK));
        assertEquals(request.advance(ACK), first.read(request.player()));
        String text = Files.readString(folder.resolve(request.player() + ".receipt"));
        assertFalse(text.contains(PASSWORD));
        assertEquals(4, text.lines().count());
        assertThrows(IOException.class, () -> restarted.write(new AccountJournal.Entry(request.player(), request.request(), "x\ny", PENDING)));
    }

    @Test void aPendingFirstJoinCanBeRecoveredBeforeAnyWorkerRan(@TempDir Path temp) throws Exception {
        UUID player = request.player();
        var first = new AccountJournal(temp.resolve("receipts"));
        var admitted = first.admit(player, request.name());
        var restarted = new AccountJournal(temp.resolve("receipts"));
        assertEquals(admitted, restarted.read(player));
        assertEquals(PENDING, admitted.phase());
        assertEquals(admitted, restarted.admit(player, "Renamed"));
        restarted.write(admitted.advance(ACK));
        assertEquals(admitted.advance(ACK), first.admit(player, request.name()));
    }

    @Test void requestAndAcknowledgementHaveExactWireFields() {
        JsonObject provision = LobbyAccountApi.request(request, false);
        assertEquals(Set.of("action", "schema", "requestId", "uuid", "name"), provision.keySet());
        assertEquals(request.name(), provision.get("name").getAsString());
        JsonObject ack = LobbyAccountApi.request(request.advance(ACK), true);
        assertEquals(Set.of("action", "schema", "requestId", "uuid"), ack.keySet());
        assertEquals(provision.get("requestId"), ack.get("requestId"));
        assertEquals(provision.get("uuid"), ack.get("uuid"));
    }

    @Test void onlyExactBoundCreatedResponseMayExposePassword() throws Exception {
        JsonObject reply = response(false, "created");
        reply.addProperty("username", "bedrock_name");
        reply.addProperty("password", PASSWORD);
        assertEquals(PASSWORD, LobbyAccountApi.parse(reply.toString(), request, false).password());
        assertFalse(LobbyAccountApi.parse(reply.toString(), request, false).toString().contains(PASSWORD));
        reply.addProperty("requestId", UUID.randomUUID().toString());
        assertThrows(IOException.class, () -> LobbyAccountApi.parse(reply.toString(), request, false));
        reply.addProperty("requestId", request.request().toString());
        reply.addProperty("uuid", UUID.randomUUID().toString());
        assertThrows(IOException.class, () -> LobbyAccountApi.parse(reply.toString(), request, false));
    }

    @Test void existingRecoveryAndAcknowledgementDoNotAcceptSecrets() throws Exception {
        for (String state : Set.of("existing", "manual_link_required", "recovery_required", "delivered")) {
            JsonObject reply = response(false, state);
            reply.add("username", JsonNull.INSTANCE);
            assertNull(LobbyAccountApi.parse(reply.toString(), request, false).password());
            reply.addProperty("password", PASSWORD);
            assertThrows(IOException.class, () -> LobbyAccountApi.parse(reply.toString(), request, false));
        }
        assertEquals("delivered", LobbyAccountApi.parse(response(true, "delivered").toString(), request, true).state());
        assertThrows(IOException.class, () -> LobbyAccountApi.parse(response(true, "created").toString(), request, true));
        JsonObject manual = response(false, "manual_link_required");
        manual.addProperty("username", "");
        assertNull(LobbyAccountApi.parse(manual.toString(), request, false).username());
    }

    private JsonObject response(boolean ack, String state) {
        JsonObject reply = LobbyAccountApi.request(request, ack);
        reply.remove("name");
        reply.addProperty("ok", true);
        reply.addProperty("state", state);
        return reply;
    }
}
