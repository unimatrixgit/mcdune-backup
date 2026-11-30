package dev.nexusstorage;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** The resource pack is bundled inside the jar. It is exported as a zip, can be served by a built-in web server and sent on join. */
final class PackHost implements Listener {
    static final String FILE_NAME = "NexusStorage-ResourcePack.zip";
    private final JavaPlugin plugin; private byte[] zip; private byte[] sha1; private HttpServer server;

    PackHost(JavaPlugin plugin) { this.plugin = plugin; }

    void start() {
        try { zip = buildZip(); sha1 = MessageDigest.getInstance("SHA-1").digest(zip); }
        catch (Exception e) { plugin.getLogger().warning("Could not build the bundled resource pack: " + e.getMessage()); return; }
        try { plugin.getDataFolder().mkdirs(); Files.write(plugin.getDataFolder().toPath().resolve(FILE_NAME), zip); }
        catch (IOException e) { plugin.getLogger().warning("Could not write " + FILE_NAME + ": " + e.getMessage()); }
        var cfg = plugin.getConfig();
        if (cfg.getBoolean("resource-pack.host.enabled", false)) {
            try {
                server = HttpServer.create(new InetSocketAddress(cfg.getString("resource-pack.host.bind", "0.0.0.0"), cfg.getInt("resource-pack.host.port", 8123)), 0);
                server.createContext("/" + FILE_NAME, ex -> {
                    try (ex) {
                        if (!"GET".equals(ex.getRequestMethod()) && !"HEAD".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(405, -1); return; }
                        ex.getResponseHeaders().add("Content-Type", "application/zip");
                        if ("HEAD".equals(ex.getRequestMethod())) { ex.getResponseHeaders().add("Content-Length", String.valueOf(zip.length)); ex.sendResponseHeaders(200, -1); return; }
                        ex.sendResponseHeaders(200, zip.length); ex.getResponseBody().write(zip);
                    }
                });
                server.setExecutor(Executors.newFixedThreadPool(2)); server.start();
                plugin.getLogger().info("Serving the resource pack on port " + cfg.getInt("resource-pack.host.port", 8123));
            } catch (IOException e) { plugin.getLogger().warning("Could not start the pack web server: " + e.getMessage()); }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void stop() { if (server != null) { server.stop(0); server = null; } }

    private byte[] buildZip() throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zos = new ZipOutputStream(out); InputStream idx = plugin.getResource("pack/index.txt")) {
            if (idx == null) throw new IOException("pack index missing");
            for (String line : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String name = line.trim(); if (name.isEmpty()) continue;
                try (InputStream in = plugin.getResource("pack/" + name)) {
                    if (in == null) continue;
                    var entry = new ZipEntry(name); entry.setTime(0L); zos.putNextEntry(entry); in.transferTo(zos); zos.closeEntry();
                }
            }
        }
        return out.toByteArray();
    }

    @EventHandler public void join(PlayerJoinEvent e) {
        var cfg = plugin.getConfig(); String url = cfg.getString("resource-pack.public-url", "");
        if (url == null || url.isBlank() || !cfg.getBoolean("resource-pack.send-on-join", true) || sha1 == null) return;
        Player pl = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (pl.isOnline()) pl.setResourcePack(url, sha1, cfg.getString("resource-pack.prompt", "NexusStorage textures"), cfg.getBoolean("resource-pack.required", false)); }, 20L);
    }
}
