package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Native contact validation and durable delivery for centrally authorized paid Home Block passages. */
final class HomeSmugglerTransport implements Listener {
    private static final Set<String> WORLDS = Set.of("arrakis", "caladan", "giedi_prime", "kaitain", "sigma_draconis_iv");
    private final JavaPlugin plugin;
    private final SharedGameApi api;
    private final GuildTransport guild;
    private final String server;
    private final Path receipts;
    private final Set<UUID> boarding = new HashSet<>(), arriving = new HashSet<>();

    HomeSmugglerTransport(JavaPlugin plugin, SharedGameApi api, GuildTransport guild, String server) {
        this.plugin = plugin;
        this.api = api;
        this.guild = guild;
        this.server = server.replace('-', '_');
        receipts = plugin.getDataFolder().toPath().resolve("smuggler-home-receipts");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::arrive), 600L, 600L);
    }

    @EventHandler public void join(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> arrive(event.getPlayer()), 40L);
    }

    CompletableFuture<JsonObject> request(Player player, UUID npc, JsonObject shown) {
        if (!Bukkit.isPrimaryThread() || !atContact(player, npc, shown))
            return CompletableFuture.failedFuture(new IOException("Stand beside the registered Home Block contact."));
        String action = shown.get("action").getAsString();
        if (!Set.of("home_list", "home_quote", "home_board").contains(action))
            return CompletableFuture.failedFuture(new IOException("Unknown Home Block passage action."));
        UUID actor = player.getUniqueId(), world = player.getWorld().getUID();
        boolean board = action.equals("home_board");
        if (board && !boarding.add(actor))
            return CompletableFuture.failedFuture(new IOException("Your smuggler passage is already being confirmed."));
        var input = sourceRequest(shown, actor, server, location(player.getLocation(), true));
        var result = new CompletableFuture<JsonObject>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                var response = board ? book(actor, input) : api.guild(input);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (board) boarding.remove(actor);
                    try {
                        if (!player.isOnline() || !world.equals(player.getWorld().getUID()) || !atContact(player, npc, shown))
                            throw new IOException("Return to the Home Block contact to continue.");
                        if (board && "pending".equals(response.get("state").getAsString())) guild.dispatchHome(player, response);
                        result.complete(response);
                    } catch (Exception failure) {
                        result.completeExceptionally(failure);
                    }
                });
            } catch (Exception failure) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (board) boarding.remove(actor);
                    result.completeExceptionally(failure);
                });
            }
        });
        return result;
    }

    static JsonObject sourceRequest(JsonObject shown, UUID actor, String server, JsonObject proof) {
        var input = shown.deepCopy();
        input.addProperty("uuid", actor.toString());
        input.addProperty("sourceWorld", server);
        input.add("sourceLocation", proof);
        return input;
    }

    private JsonObject book(UUID actor, JsonObject input) throws Exception {
        Path file = receipt(actor, "board");
        if (Files.exists(file)) {
            var prior = read(file);
            if (binding(prior).equals(binding(input))) input.add("requestId", prior.get("requestId"));
            else {
                var recorded = api.homeGuild(prior);
                if (!sameId(recorded, prior) || !recorded.has("state")
                    || !Set.of("arrived", "expired", "cancelled", "delivered").contains(recorded.get("state").getAsString()))
                    throw new IOException("Resume your original smuggler booking before starting another passage.");
            }
        }
        write(file, input);
        var ticket = api.guild(input);
        if (!sameId(ticket, input) || !ticket.has("home")) throw new IOException("The booking receipt could not be confirmed.");
        if (!"pending".equals(ticket.get("state").getAsString())) Files.deleteIfExists(file);
        return ticket;
    }

    private static JsonObject binding(JsonObject input) {
        var binding = input.deepCopy();
        binding.remove("sourceLocation");
        binding.remove("requestId");
        return binding;
    }

    private boolean atContact(Player player, UUID npc, JsonObject input) {
        if (!player.isOnline() || player.isDead() || !WORLDS.contains(server)
            || player.getGameMode()!=GameMode.SURVIVAL && player.getGameMode()!=GameMode.ADVENTURE) return false;
        var origin = input.getAsJsonObject("origin");
        String marker = origin.get("kind").getAsString() + ":" + origin.get("id").getAsString();
        return player.getNearbyEntities(5, 3, 5).stream().anyMatch(entity -> entity instanceof LivingEntity
            && entity.getUniqueId().equals(npc) && marker.equals(entity.getPersistentDataContainer()
                .get(OrganisationHomeNpcs.KEY, PersistentDataType.STRING)));
    }

    private void arrive(Player player) {
        UUID actor = player.getUniqueId();
        if (!player.isOnline() || !WORLDS.contains(server) || !arriving.add(actor)) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Path file = receipt(actor, "arrival");
                var saved = Files.exists(file) ? read(file) : null;
                if (saved != null && saved.has("delivery")) {
                    acknowledge(file, saved.getAsJsonObject("delivery"));
                    finish(actor);
                    return;
                }
                var reply = api.guild(message(actor, "home_arrive", null));
                if (!reply.has("ticket")) { finish(actor); return; }
                if (reply.get("ticket").isJsonNull()) {
                    if (expiredPending(saved, System.currentTimeMillis())) Files.deleteIfExists(file);
                    finish(actor);
                    return;
                }
                var ticket = reply.getAsJsonObject("ticket");
                if (!server.equals(ticket.get("destination").getAsString())
                    || saved != null && !sameJourney(saved.getAsJsonObject("ticket"), ticket)
                        && !expiredPending(saved, System.currentTimeMillis())) { finish(actor); return; }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try { land(player, file, ticket); }
                    catch (RuntimeException invalid) { arriving.remove(actor); }
                });
            } catch (Exception failure) { finish(actor); }
        });
    }

    static boolean expiredPending(JsonObject saved, long now) {
        if (saved == null || saved.has("review") || saved.has("delivery")) return false;
        var ticket = saved.getAsJsonObject("ticket");
        return "pending".equals(ticket.get("state").getAsString())
            && (!ticket.has("paid") || !ticket.get("paid").getAsBoolean())
            && ticket.get("expiresAt").getAsLong() <= now;
    }

    private void land(Player player, Path file, JsonObject ticket) {
        UUID actor = player.getUniqueId();
        var home = ticket.getAsJsonObject("home");
        var position = home.getAsJsonObject("position");
        var world = Bukkit.getWorld(UUID.fromString(home.get("worldUuid").getAsString()));
        if (world == null || !player.isOnline()) { arriving.remove(actor); return; }
        int x = position.get("x").getAsInt(), y = position.get("y").getAsInt(), z = position.get("z").getAsInt();
        var landing = new Location(world, x + 0.5, y, z + 0.5);
        world.getChunkAtAsync(Math.floorDiv(x,16), Math.floorDiv(z,16)).whenComplete((chunk,error) ->
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (error != null || !player.isOnline() || !OrganisationTransport.safeLanding(landing)) {
                    arriving.remove(actor);
                    return;
                }
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    try {
                        var saved = new JsonObject();
                        saved.add("ticket", ticket);
                        write(file, saved);
                        var paid = api.homeGuild(message(actor, "home_ready", ticket.get("requestId").getAsString()));
                        if (requiresReview(ticket,paid)) {
                            saved.add("review", paid);
                            write(file, saved);
                            finish(actor);
                            return;
                        }
                        if (confirmedExpired(ticket,paid)) {
                            Files.deleteIfExists(file);
                            finish(actor);
                            return;
                        }
                        if (!paidFor(ticket,paid)) { finish(actor); return; }
                        saved.add("ticket", paid);
                        write(file, saved);
                        Bukkit.getScheduler().runTask(plugin, () -> deliver(player, file, landing, saved));
                    } catch (Exception failure) { finish(actor); }
                });
            }));
    }

    private void deliver(Player player, Path file, Location landing, JsonObject saved) {
        UUID actor = player.getUniqueId();
        if (!player.isOnline() || !OrganisationTransport.safeLanding(landing)) { arriving.remove(actor); return; }
        player.teleportAsync(landing).whenComplete((ok,error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            var actual = player.getLocation();
            if (!Boolean.TRUE.equals(ok) || error != null || !sameBlock(landing,actual)) {
                arriving.remove(actor);
                return;
            }
            var receipt = message(actor, "home_delivered", saved.getAsJsonObject("ticket").get("requestId").getAsString());
            receipt.addProperty("arrivedAt", System.currentTimeMillis());
            receipt.add("arrival", location(actual, false));
            saved.add("delivery", receipt);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try { write(file, saved); acknowledge(file, receipt); }
                catch (Exception failure) { plugin.getLogger().warning("Smuggler arrival receipt awaits acknowledgement."); }
                finally { finish(actor); }
            });
            player.sendMessage("J.A.R.V.I.S. · Smuggler Home Block arrival confirmed.");
        }));
    }

    private void acknowledge(Path file, JsonObject receipt) throws Exception {
        var response = api.guild(receipt);
        if (sameId(response, receipt) && response.has("delivered") && response.get("delivered").getAsBoolean())
            Files.deleteIfExists(file);
    }

    private void finish(UUID actor) { Bukkit.getScheduler().runTask(plugin, () -> arriving.remove(actor)); }

    private JsonObject message(UUID actor, String action, String request) {
        return destinationRequest(actor, server, action, request);
    }

    static JsonObject destinationRequest(UUID actor, String server, String action, String request) {
        var input = new JsonObject();
        input.addProperty("action", action);
        input.addProperty("uuid", actor.toString());
        input.addProperty("server", server);
        if (request != null) input.addProperty("requestId", request);
        return input;
    }

    static JsonObject location(Location location, boolean observed) {
        var proof = new JsonObject();
        proof.addProperty("worldUuid", location.getWorld().getUID().toString());
        var position = new JsonObject();
        position.addProperty("x", location.getBlockX());
        position.addProperty("y", location.getBlockY());
        position.addProperty("z", location.getBlockZ());
        proof.add("position", position);
        if (observed) proof.addProperty("observedAt", System.currentTimeMillis());
        return proof;
    }

    private static boolean sameId(JsonObject a, JsonObject b) {
        return a.has("requestId") && a.get("requestId").equals(b.get("requestId"));
    }

    private static boolean sameJourney(JsonObject a, JsonObject b) {
        return sameId(a,b) && a.has("home") && a.get("home").equals(b.get("home"))
            && a.has("destination") && a.get("destination").equals(b.get("destination"))
            && a.has("fareMinor") && a.get("fareMinor").equals(b.get("fareMinor"));
    }

    static boolean paidFor(JsonObject ticket, JsonObject response) {
        return sameJourney(ticket,response) && flag(response,"paid") && state(response,"arrived");
    }

    static boolean requiresReview(JsonObject ticket, JsonObject response) {
        return sameId(response,ticket) && flag(response,"paid") && flag(response,"needsReview") && state(response,"review");
    }

    static boolean confirmedExpired(JsonObject ticket, JsonObject response) {
        return sameId(response,ticket) && state(ticket,"pending") && !flag(ticket,"paid")
            && state(response,"expired") && flag(response,"cancelled") && !flag(response,"paid");
    }

    private static boolean flag(JsonObject response, String flag) {
        return response.has(flag) && !response.get(flag).isJsonNull() && response.get(flag).getAsBoolean();
    }

    private static boolean state(JsonObject response, String state) {
        return response.has("state") && !response.get("state").isJsonNull() && state.equals(response.get("state").getAsString());
    }

    private static boolean sameBlock(Location a, Location b) {
        return a.getWorld().equals(b.getWorld()) && a.getBlockX()==b.getBlockX()
            && a.getBlockY()==b.getBlockY() && a.getBlockZ()==b.getBlockZ();
    }

    private Path receipt(UUID actor, String kind) { return receipts.resolve(actor + "-" + kind + ".json"); }
    private static JsonObject read(Path path) throws IOException { return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }

    private void write(Path path, JsonObject data) throws IOException {
        Files.createDirectories(receipts);
        Path temporary = Files.createTempFile(receipts, "receipt-", ".tmp");
        try {
            try (var stream = new java.io.FileOutputStream(temporary.toFile())) {
                stream.write(data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                stream.getFD().sync();
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }
}
