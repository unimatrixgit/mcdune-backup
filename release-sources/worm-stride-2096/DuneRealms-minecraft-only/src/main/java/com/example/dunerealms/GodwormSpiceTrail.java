package com.example.dunerealms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;

final class GodwormSpiceTrail implements Listener {
    private static final long SAND_TICKS = 100;
    private static final long SPICE_TICKS = 2400;
    private static final long IDLE_TICKS = 40;

    private static final class Progress {
        long lastMove;
        long sandTicks;
        long spiceTicks;
    }

    private final WormEcology ecology;
    private final Map<UUID, Progress> trails = new HashMap<>();

    GodwormSpiceTrail(DuneCore plugin, WormEcology ecology) {
        this.ecology = ecology;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void walk(PlayerMoveEvent event) {
        var player = event.getPlayer();
        var id = player.getUniqueId();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() != to.getWorld() || !to.getWorld().getName().equals("arrakis")
            || player.getGameMode() != GameMode.SURVIVAL || !GodwormEquipment.wearing(player)) {
            trails.remove(id);
            return;
        }
        if (!player.isOnGround() || player.isInsideVehicle()
            || Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ()) < 0.001) return;
        var world = to.getWorld();
        long now = Bukkit.getCurrentTick();
        var progress = trails.computeIfAbsent(id, ignored -> new Progress());
        long elapsed = now - progress.lastMove;
        if (elapsed < 0 || elapsed > IDLE_TICKS) {
            progress.sandTicks = 0;
            progress.spiceTicks = 0;
        }
        progress.lastMove = now;
        if (elapsed <= 0 || elapsed > IDLE_TICKS
            || !world.isChunkLoaded(to.getBlockX() >> 4, to.getBlockZ() >> 4)) return;
        Block ground = to.clone().subtract(0, 0.01, 0).getBlock();
        Material type = ground.getType();
        if (type == Material.SAND && ground.getRelative(BlockFace.DOWN).getType().isSolid()) {
            progress.sandTicks = Math.min(SAND_TICKS, progress.sandTicks + Math.min(elapsed, 2));
            if (progress.sandTicks == SAND_TICKS && mayChange(ground)
                && MachineDepositGeneration.place(ground, Material.SUSPICIOUS_SAND)) progress.sandTicks = 0;
        } else if (type == Material.SUSPICIOUS_SAND && MachineDepositGeneration.read(ground) != null
            && !ecology.isMakersSpice(ground)) {
            progress.spiceTicks = Math.min(SPICE_TICKS, progress.spiceTicks + Math.min(elapsed, 2));
            if (progress.spiceTicks == SPICE_TICKS && mayChange(ground)) {
                ground.setType(Material.DRIED_KELP_BLOCK, false);
                var key = new NamespacedKey("dunerealms", "spice_at_" + (ground.getX() & 15)
                    + "_" + ground.getY() + "_" + (ground.getZ() & 15));
                ground.getChunk().getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 0);
                progress.spiceTicks = 0;
            }
        }
    }

    private static boolean mayChange(Block block) {
        return block.getWorld().getWorldBorder().isInside(block.getLocation())
            && WormHabitat.unclaimed(block.getWorld(), block.getX(), block.getZ(), block.getX(), block.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) { trails.remove(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void quit(PlayerQuitEvent event) { trails.remove(event.getPlayer().getUniqueId()); }
}
