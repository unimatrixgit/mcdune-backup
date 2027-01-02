package com.dunerealms.lobbyaccount;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.Set;

final class LobbyAccountApi implements AutoCloseable {
    private static final URI ENDPOINT = URI.create("https://cp.dunerealms.com/internal/game/lobby-account");
    private static final int MAX_RESPONSE = 4096;
    private static final Set<String> PROVISION_STATES = Set.of(
        "created", "existing", "delivered", "manual_link_required", "recovery_required");

    record Reply(String state, String username, String password) {
        @Override public String toString() { return "Provisioning reply: " + state; }
    }

    static final class Rejected extends IOException {
        Rejected() { super("Provisioning request rejected"); }
    }

    private final Path tokenPath;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER).build();

    LobbyAccountApi(Path tokenPath) { this.tokenPath = tokenPath; }

    void verifyCredential() throws IOException { credential(); }

    Reply send(AccountJournal.Entry entry, boolean ack) throws IOException, InterruptedException {
        return post(entry, ack, request(entry, ack));
    }

    Reply complete(AccountJournal.Entry entry, String staff) throws IOException, InterruptedException {
        var payload = request(entry, false);
        payload.remove("name");
        payload.addProperty("action", "complete");
        payload.addProperty("staff", staff);
        return post(entry, false, payload);
    }

    private Reply post(AccountJournal.Entry entry, boolean ack, JsonObject payload) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(12))
            .header("Authorization", "Bearer " + credential())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var stream = response.body()) {
            if (response.statusCode() == 403 || response.statusCode() == 409) throw new Rejected();
            if (response.statusCode() != 200 && response.statusCode() != 201) throw unavailable();
            byte[] body = stream.readNBytes(MAX_RESPONSE + 1);
            if (body.length > MAX_RESPONSE) throw unavailable();
            return parse(new String(body, StandardCharsets.UTF_8), entry, ack, payload.get("action").getAsString());
        }
    }

    static JsonObject request(AccountJournal.Entry entry, boolean ack) {
        var payload = new JsonObject();
        payload.addProperty("schema", 1);
        payload.addProperty("action", ack ? "ack" : "provision");
        payload.addProperty("requestId", entry.request().toString());
        payload.addProperty("uuid", entry.player().toString());
        if (!ack) payload.addProperty("name", entry.name());
        return payload;
    }

    static Reply parse(String body, AccountJournal.Entry entry, boolean ack) throws IOException {
        return parse(body, entry, ack, ack ? "ack" : "provision");
    }

    static Reply parse(String body, AccountJournal.Entry entry, boolean ack, String expected) throws IOException {
        try {
            JsonObject data = JsonParser.parseString(body).getAsJsonObject();
            if (!data.getAsJsonPrimitive("ok").isBoolean() || !data.get("ok").getAsBoolean()
                    || !data.getAsJsonPrimitive("schema").isNumber() || !data.get("schema").getAsString().equals("1")
                    || !expected.equals(string(data, "action"))
                    || !entry.request().toString().equals(string(data, "requestId"))
                    || !entry.player().toString().equals(string(data, "uuid"))) throw unavailable();
            String state = string(data, "state");
            if (ack ? !"delivered".equals(state) : state == null || !PROVISION_STATES.contains(state)) throw unavailable();
            if ("complete".equals(expected) && !Set.of("created", "existing").contains(state)) throw unavailable();
            String username = string(data, "username");
            String password = string(data, "password");
            if ("manual_link_required".equals(state) && "".equals(username)) username = null;
            if (username != null && !username.matches("[a-z0-9_]{1,64}")) throw unavailable();
            if ("created".equals(state)) {
                if (username == null || password == null || !password.matches("[!-~]{20,128}")) throw unavailable();
            } else if (data.has("password")) {
                throw unavailable();
            }
            return new Reply(state, username, password);
        } catch (RuntimeException invalid) {
            throw unavailable();
        }
    }

    private static String string(JsonObject data, String key) {
        var value = data.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private String credential() throws IOException {
        if (!Files.isRegularFile(tokenPath, LinkOption.NOFOLLOW_LINKS) || Files.size(tokenPath) > 1024
                || !Files.getPosixFilePermissions(tokenPath).equals(PosixFilePermissions.fromString("rw-------")))
            throw unavailable();
        String token = Files.readString(tokenPath, StandardCharsets.US_ASCII).strip();
        if (!token.matches("[A-Za-z0-9._~+/-]{32,512}={0,2}")) throw unavailable();
        return token;
    }

    private static IOException unavailable() { return new IOException("Provisioning service unavailable"); }

    @Override public void close() { http.shutdownNow(); }
}
