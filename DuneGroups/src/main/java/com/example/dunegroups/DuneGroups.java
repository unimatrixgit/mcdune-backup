package com.example.dunegroups;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

/**
 * Home blocks for JARVIS clans, companies and protected offices. JARVIS stays the source of truth and calls
 * {@link #activate()}, {@link #sync(String)}, {@link #claimCount(String, String)} and {@link #deactivate()} by reflection.
 * Installing the jar alone changes nothing: until JARVIS activates it there are no rules and no cached projection in force.
 */
public final class DuneGroups extends JavaPlugin implements CommandExecutor {
    private final HomeRegistry registry = new HomeRegistry();
    private volatile boolean active;
    private boolean fresh;
    private File cache;
    private Set<String> pvpFreeKinds = Set.of("company", "protected");
    private String pvpFreeMessage = "PvP is disabled on company land.";

    @Override public void onEnable() {
        saveDefaultConfig();
        cache = new File(getDataFolder(), "homes.yml");
        loadConfigValues();
        getServer().getPluginManager().registerEvents(new PvpListener(this), this);
        var cmd = getCommand("dunegroups");
        if (cmd != null) cmd.setExecutor(this);
        getLogger().info("DuneGroups installed and inactive. It starts only when JARVIS uses native.backend: dunegroups.");
    }

    @Override public void onDisable() { deactivate(); }

    private void loadConfigValues() {
        reloadConfig();
        Set<String> kinds = new HashSet<>();
        for (String k : getConfig().getStringList("pvp-free-kinds")) kinds.add(k.toLowerCase(Locale.ROOT));
        pvpFreeKinds = kinds;
        pvpFreeMessage = getConfig().getString("pvp-free-message", pvpFreeMessage);
    }

    boolean active() { return active; }

    /** Starts the rules and loads the last stored projection. Throws if the stored projection is unreadable. */
    public synchronized void activate() {
        if (active) return;
        if (!fresh) throw new IllegalStateException("Waiting for fresh central state");
        active = true;
        getLogger().info("DuneGroups active with " + registry.size() + " home chunk(s).");
    }

    private void readCache() throws IOException {
        if (cache.exists()) {
            try (var in = Files.newBufferedReader(cache.toPath())) {
                Object raw = new Yaml().load(in);
                if (raw instanceof Map<?, ?> m) registry.install(HomeRegistry.fromMap((Map<?, ?>) m.get("chunks")), String.valueOf(m.get("state") == null ? "" : m.get("state")));
            } catch (RuntimeException broken) { throw new IOException("homes.yml is unreadable: " + broken.getMessage(), broken); }
        }
    }

    /** Stops every rule at once and forgets the in-memory projection. The stored file is kept for the next activation. */
    public synchronized void deactivate() {
        if (!active && !fresh && registry.size() == 0) return;
        active = false;
        fresh = false;
        registry.install(Map.of(), "");
        getLogger().info("DuneGroups deactivated; no rules are in force.");
    }

    private void store(Map<String, HomeRegistry.Entry> next, String state) throws IOException {
        Files.createDirectories(cache.toPath().getParent());
        String text = new Yaml().dump(Map.of("state", state, "chunks", HomeRegistry.toMap(next)));
        File tmp = new File(getDataFolder(), "homes.yml.tmp");
        Files.writeString(tmp.toPath(), text);
        try { Files.move(tmp.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException unsupported) { Files.move(tmp.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    }

    private static JsonArray rows(JsonObject o, String field) {
        JsonElement e = o.get(field);
        return e == null || e.isJsonNull() ? null : e.getAsJsonArray();
    }

    /**
     * Payload: {"stateId":"...","clans":[],"companies":[],"offices":[],"unresolved":[{"kind":"clan","id":"..."}]}.
     * Replaces every home chunk atomically. Throws on malformed or conflicting data (the last valid projection stays) and on
     * any storage failure (nothing is swapped in). Returns the number of home chunks now registered.
     */
    public synchronized int sync(String json) throws IOException {
        if (!fresh) readCache();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        Map<String, JsonArray> by = new HashMap<>();
        by.put("clan", rows(o, "clans")); by.put("company", rows(o, "companies")); by.put("protected", rows(o, "offices"));
        List<HomeRegistry.Ref> unresolved = new ArrayList<>();
        if (o.has("unresolved") && o.get("unresolved").isJsonArray())
            for (JsonElement v : o.getAsJsonArray("unresolved")) {
                JsonObject r = v.getAsJsonObject();
                unresolved.add(new HomeRegistry.Ref(r.get("kind").getAsString(), r.get("id").getAsString()));
            }
        String state = o.has("stateId") ? o.get("stateId").getAsString() : "";
        Map<String, HomeRegistry.Entry> next = HomeRegistry.parse(by, unresolved, registry.snapshot());
        if (!next.equals(registry.snapshot()) || !state.equals(registry.stateId())) {
            store(next, state);
            registry.install(next, state);
        }
        fresh = true;
        return registry.size();
    }

    /** Number of home chunks currently owned by this group. Zero proves the old claim is gone. */
    public long claimCount(String kind, String id) { return registry.claimCount(kind, id); }

    HomeRegistry.Entry ownerAt(Location at) {
        if (!active || at == null || at.getWorld() == null) return null;
        return registry.at(at.getWorld().getUID().toString(), Math.floorDiv(at.getBlockX(), 16), Math.floorDiv(at.getBlockZ(), 16));
    }

    boolean pvpFree(Location at) { var e = ownerAt(at); return e != null && pvpFreeKinds.contains(e.kind()); }
    String pvpFreeMessage() { return pvpFreeMessage; }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String sub = a.length == 0 ? "here" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "here" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                var e = ownerAt(p.getLocation());
                s.sendMessage(!active ? "DuneGroups is inactive." : e == null ? "This block is not a home block."
                    : "Home block of " + e.kind() + " " + e.name() + (e.tag().isBlank() ? "" : " [" + e.tag() + "]") + (pvpFree(p.getLocation()) ? " (PvP-free)." : "."));
            }
            case "list" -> { if (!s.hasPermission("dunegroups.admin")) s.sendMessage("No permission."); else s.sendMessage((active ? "Active, " : "Inactive, ") + registry.size() + " home chunk(s)."); }
            case "reload" -> { if (!s.hasPermission("dunegroups.admin")) s.sendMessage("No permission."); else { loadConfigValues(); s.sendMessage("DuneGroups config reloaded."); } }
            default -> s.sendMessage("/dunegroups <here|list|reload>");
        }
        return true;
    }
}
