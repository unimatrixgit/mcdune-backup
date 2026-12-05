package com.example.dunelobby;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;

/** Scoped creative workspace on the lobby backend. */
public final class BuilderTransfer implements Listener {
    private static final class VoidTerrain extends org.bukkit.generator.ChunkGenerator {
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateBedrock() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
    }

    private static final String WORLD = "lobby_arrakis";
    private static final String ACCESS = "dune.buildtransfer";
    private final Map<UUID, PermissionAttachment> permissions = new HashMap<>();
    private World builderWorld;
    private final java.util.Set<UUID> returning = new java.util.HashSet<>();

    private final JavaPlugin owner;
    private final Path snapshotDirectory;
    private Command command;

    public BuilderTransfer(JavaPlugin owner, Path snapshotDirectory) {
        this.owner = owner;
        this.snapshotDirectory = snapshotDirectory;
    }

    public void start() {
        var commandMap = Bukkit.getCommandMap();
        if (commandMap.getCommand("buildtransfer") != null) {
            throw new IllegalStateException("A build transfer command is already registered");
        }
        command = new Command("buildtransfer", "Enter or leave the Arrakis build world",
                "/buildtransfer", java.util.List.of()) {
            @Override public boolean execute(CommandSender sender, String label, String[] arguments) {
                if (!testPermission(sender)) return true;
                if (sender instanceof Player player) transfer(player);
                else {
                    World world = loadWorld();
                    sender.sendMessage(world == null ? "Build world unavailable" : "BUILD_WORLD_READY " + world.getKey());
                }
                return true;
            }
        };
        command.setPermission(ACCESS);
        commandMap.register("dunebuilder", command);
        Bukkit.getPluginManager().registerEvents(this, owner);
    }

    public void stop() {
        if (command != null) {
            var commandMap = Bukkit.getCommandMap();
            commandMap.getKnownCommands().remove("buildtransfer", command);
            commandMap.getKnownCommands().remove("dunebuilder:buildtransfer", command);
            command.unregister(commandMap);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (Files.exists(snapshot(player))) recover(player, true);
        }
    }

    private World loadWorld() {
        if (builderWorld != null) return builderWorld;
        Path regions = Bukkit.getWorldContainer().toPath().resolve("lobby_base/dimensions/minecraft/" + WORLD + "/region");
        if (!Files.isDirectory(regions)) return null;
        builderWorld = Bukkit.createWorld(new WorldCreator(WORLD).generator(new VoidTerrain()).generateStructures(false));
        if (builderWorld != null) {
            builderWorld.setPVP(false);
            builderWorld.setSpawnFlags(false, false);
        }
        return builderWorld;
    }

    private boolean inBuilder(World world) {
        return world != null && WORLD.equals(world.getName());
    }

    private Path snapshot(Player player) {
        return snapshotDirectory.resolve(player.getUniqueId() + ".yml");
    }

    private void save(Player player) throws IOException {
        Path target = snapshot(player);
        Files.createDirectories(target.getParent());
        Path pending = target.resolveSibling(target.getFileName() + ".tmp");
        var state = new YamlConfiguration();
        state.set("return", player.getLocation());
        state.set("mode", player.getGameMode().name());
        state.set("inventory", java.util.Arrays.asList(player.getInventory().getContents()));
        state.set("ender", java.util.Arrays.asList(player.getEnderChest().getContents()));
        state.save(pending.toFile());
        Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE);
    }

    private ItemStack[] items(YamlConfiguration state, String key, int length) {
        var list = state.getList(key);
        if (list == null || list.size() != length) throw new IllegalStateException("Invalid saved " + key);
        return list.toArray(ItemStack[]::new);
    }

    private void restore(Player player, boolean travel) throws IOException {
        Path file = snapshot(player);
        if (!Files.exists(file)) return;
        if (BuilderSharedProfiles.restore(player, file, travel, inBuilder(player.getWorld()), returning)) return;
        var state = YamlConfiguration.loadConfiguration(file.toFile());
        Location destination = state.getLocation("return");
        GameMode mode = GameMode.valueOf(state.getString("mode"));
        ItemStack[] inventory = items(state, "inventory", player.getInventory().getSize());
        ItemStack[] ender = items(state, "ender", player.getEnderChest().getSize());
        var attachment = permissions.remove(player.getUniqueId());
        if (attachment != null) player.removeAttachment(attachment);
        player.getInventory().setContents(inventory);
        player.getEnderChest().setContents(ender);
        player.setGameMode(mode);
        player.saveData();
        if (travel && destination != null) {
            returning.add(player.getUniqueId());
            try {
                if (!player.teleport(destination)) return;
            } finally {
                returning.remove(player.getUniqueId());
            }
        }
        if (travel || !inBuilder(player.getWorld())) Files.deleteIfExists(file);
    }

    private void transfer(Player player) {
        try {
            if (Files.exists(snapshot(player))) {
                restore(player, true);
                return;
            }
            if (!BuilderSharedProfiles.allowTransfer(player, snapshot(player))) return;
            World world = loadWorld();
            if (world == null) {
                player.sendMessage("The Arrakis build world is unavailable.");
                return;
            }
            save(player);
            if (!player.teleport(world.getSpawnLocation())) {
                restore(player, false);
                return;
            }
            player.getInventory().clear();
            player.getEnderChest().clear();
            player.setGameMode(GameMode.CREATIVE);
            var attachment = player.addAttachment(owner);
            permissions.put(player.getUniqueId(), attachment);
            attachment.setPermission("worldedit.*", true);
            for (var permission : Bukkit.getPluginManager().getPermissions()) {
                if (permission.getName().startsWith("worldedit.")) attachment.setPermission(permission, true);
            }
        } catch (IOException | RuntimeException error) {
            owner.getLogger().warning("Build transfer failed for " + player.getUniqueId() + ": " + error.getMessage());
            player.sendMessage("Build transfer could not be completed.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void boundary(PlayerTeleportEvent event) {
        if (event.getTo() == null || inBuilder(event.getFrom().getWorld()) == inBuilder(event.getTo().getWorld())) return;
        Player player = event.getPlayer();
        if (inBuilder(event.getTo().getWorld()) && player.hasPermission(ACCESS) && Files.exists(snapshot(player))) return;
        if (inBuilder(event.getFrom().getWorld()) && returning.contains(player.getUniqueId())) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void worldChanged(PlayerChangedWorldEvent event) {
        if (inBuilder(event.getFrom()) && !inBuilder(event.getPlayer().getWorld()) && !returning.contains(event.getPlayer().getUniqueId())) recover(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void join(PlayerJoinEvent event) {
        recover(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void quit(PlayerQuitEvent event) {
        recover(event.getPlayer(), false);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectBuilder(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && inBuilder(player.getWorld())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrictCommands(PlayerCommandPreprocessEvent event) {
        if (!inBuilder(event.getPlayer().getWorld())) return;
        String root = event.getMessage().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (root.equals("/buildtransfer")) return;
        var command = Bukkit.getCommandMap().getCommand(root.substring(1));
        if (command instanceof org.bukkit.command.PluginIdentifiableCommand owned && owned.getPlugin().getName().equals("WorldEdit")
                && !root.endsWith("/world") && !root.endsWith("/worldoverride")) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage("Use /buildtransfer to return from the build world.");
    }

    private void recover(Player player, boolean travel) {
        try {
            restore(player, travel);
        } catch (IOException | RuntimeException error) {
            owner.getLogger().severe("Could not restore builder profile " + player.getUniqueId() + ": " + error.getMessage());
        }
    }
}
