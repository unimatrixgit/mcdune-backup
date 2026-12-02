package com.example.dunegroups;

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
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Home blocks for JARVIS clans and companies. JARVIS stays the source of truth: it calls {@link #sync(String)}.
 * There are no claims, no build protection and no commands that create or edit groups here.
 */
public final class DuneGroups extends JavaPlugin implements CommandExecutor {
    private final HomeRegistry registry = new HomeRegistry();
    private File cache;
    private Set<String> pvpFreeKinds = Set.of("company");
    private String pvpFreeMessage = "PvP is disabled on company land.";

    @Override public void onEnable() {
        saveDefaultConfig();
        cache = new File(getDataFolder(), "homes.yml");
        loadConfigValues();
        loadCache();
        getServer().getPluginManager().registerEvents(new PvpListener(this), this);
        var cmd = getCommand("dunegroups");
        if (cmd != null) cmd.setExecutor(this);
        getLogger().info("DuneGroups ready with " + registry.size() + " cached home chunk(s); waiting for JARVIS.");
    }

    private void loadConfigValues() {
        reloadConfig();
        Set<String> kinds = new HashSet<>();
        for (String k : getConfig().getStringList("pvp-free-kinds")) kinds.add(k.toLowerCase(Locale.ROOT));
        pvpFreeKinds = kinds;
        pvpFreeMessage = getConfig().getString("pvp-free-message", pvpFreeMessage);
    }

    @SuppressWarnings("unchecked")
    private void loadCache() {
        if (!cache.exists()) return;
        try (var in = Files.newBufferedReader(cache.toPath())) {
            Object raw = new Yaml().load(in);
            if (raw instanceof Map<?, ?> m) registry.replace(HomeRegistry.fromMap((Map<String, Object>) m.get("chunks")));
        } catch (IOException | RuntimeException e) { getLogger().warning("Could not read homes.yml: " + e.getMessage()); }
    }

    private void saveCache() {
        try {
            Files.createDirectories(cache.toPath().getParent());
            String text = new Yaml().dump(Map.of("chunks", HomeRegistry.toMap(registry.snapshot())));
            File tmp = new File(getDataFolder(), "homes.yml.tmp");
            Files.writeString(tmp.toPath(), text);
            Files.move(tmp.toPath(), cache.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { getLogger().warning("Could not save homes.yml: " + e.getMessage()); }
    }

    /**
     * Called by JARVIS (by reflection) with {"clans":[...],"companies":[...]}: the central rows. Replaces all home chunks.
     * Returns the number of home chunks now registered.
     */
    public int sync(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        var next = HomeRegistry.parse(o.has("clans") ? o.getAsJsonArray("clans") : null, o.has("companies") ? o.getAsJsonArray("companies") : null);
        if (registry.replace(next)) saveCache();
        return registry.size();
    }

    HomeRegistry.Entry ownerAt(Location at) {
        if (at == null || at.getWorld() == null) return null;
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
                s.sendMessage(e == null ? "This block is not a home block." : "Home block of " + e.kind() + " " + e.name() + (e.tag().isBlank() ? "" : " [" + e.tag() + "]") + (pvpFree(p.getLocation()) ? " (PvP-free)." : "."));
            }
            case "list" -> {
                if (!s.hasPermission("dunegroups.admin")) { s.sendMessage("No permission."); return true; }
                s.sendMessage(registry.size() + " home chunk(s) registered.");
            }
            case "reload" -> {
                if (!s.hasPermission("dunegroups.admin")) { s.sendMessage("No permission."); return true; }
                loadConfigValues(); s.sendMessage("DuneGroups config reloaded.");
            }
            default -> s.sendMessage("/dunegroups <here|list|reload>");
        }
        return true;
    }
}
