package com.example.dunerealms;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

/** Loaded, active refineries refine their own stock without opening an offline player's profile. */
final class MachineRefineryWorker implements AutoCloseable {
    private static final int BATCH = 16;
    private static final int DISCOVERY_BATCH = 128;

    record Site(UUID id, UUID owner, MachineLedger.Position home) {}

    private final DuneCore core;
    private final UUID world;
    private final BukkitTask ticker;
    private String cursor = "";
    private long nextReadAt;
    private boolean running;
    private volatile boolean closed;

    MachineRefineryWorker(DuneCore core, World world) {
        this.core = core;
        this.world = world.getUID();
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 20, 20);
    }

    private void tick() {
        if (closed || running || System.currentTimeMillis() < nextReadAt || Bukkit.getWorld(world) == null) return;
        running = true;
        String after = cursor;
        Bukkit.getScheduler().runTaskAsynchronously(core, () -> discover(after));
    }

    private void discover(String after) {
        List<Site> found;
        try (var connection = core.sharedDatabase().connect()) {
            found = findSites(connection, world, after);
        } catch (SQLException failure) {
            report(failure);
            if (core.isEnabled()) Bukkit.getScheduler().runTask(core, () -> {
                running = false;
                nextReadAt = System.currentTimeMillis() + 10_000;
            });
            return;
        }
        if (core.isEnabled()) Bukkit.getScheduler().runTask(core, () -> loaded(found));
    }

    private void loaded(List<Site> found) {
        if (closed) return;
        World nativeWorld = Bukkit.getWorld(world);
        if (nativeWorld == null || found.isEmpty()) {
            cursor = "";
            running = false;
            return;
        }
        var sites = new ArrayList<Site>();
        int checked = 0;
        for (var site : found) {
            checked++;
            var pos = site.home();
            if (!nativeWorld.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)
                || pos.y() < nativeWorld.getMinHeight() || pos.y() >= nativeWorld.getMaxHeight()) continue;
            var binding = MachineHome.identify(nativeWorld.getBlockAt(pos.x(), pos.y(), pos.z()));
            if (binding != null && binding.machine().equals(site.id()) && binding.owner().equals(site.owner())) sites.add(site);
            if (sites.size() >= BATCH) break;
        }
        cursor = checked == found.size() && found.size() < DISCOVERY_BATCH ? "" : found.get(checked - 1).id().toString();
        if (sites.isEmpty()) {
            running = false;
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(core, () -> advance(sites));
    }

    private void advance(List<Site> sites) {
        try (var connection = core.sharedDatabase().connect()) {
            connection.setAutoCommit(false);
            for (var site : sites) {
                if (closed) break;
                try {
                    var before = MachineLedger.lock(connection, site.id(), site.owner());
                    if (before != null && before.kind() == MachineLedger.Kind.REFINERY && before.home().equals(site.home())
                        && MachineYardJournal.active(connection, site.id())) {
                        var next = before.refinery().advance(MachineRules.refinery(before.type()), 20);
                        if (!next.equals(before.refinery())) MachineLedger.write(connection, before, before.advance(next));
                    }
                    if (closed) {
                        connection.rollback();
                        break;
                    }
                    connection.commit();
                } catch (SQLException failure) {
                    connection.rollback();
                    throw failure;
                }
            }
        } catch (SQLException failure) {
            report(failure);
        } finally {
            if (core.isEnabled()) Bukkit.getScheduler().runTask(core, () -> running = false);
        }
    }

    private static List<Site> findSites(Connection connection, UUID world, String after) throws SQLException {
        try (var query = connection.prepareStatement("SELECT s.id,s.actor_uuid,s.home_x,s.home_y,s.home_z FROM dune_spice_machine_stock s"
            + " JOIN dune_spice_machine_yards y ON y.machine_uuid=s.id AND y.phase='ACTIVE'"
            + " WHERE s.world_uuid=? AND s.kind='REFINERY' AND s.raw_stock>=4 AND s.id>? ORDER BY s.id LIMIT " + DISCOVERY_BATCH)) {
            query.setQueryTimeout(5);
            query.setString(1, world.toString());
            query.setString(2, after);
            try (var rows = query.executeQuery()) {
                var sites = new ArrayList<Site>();
                while (rows.next()) sites.add(new Site(UUID.fromString(rows.getString(1)), UUID.fromString(rows.getString(2)),
                    new MachineLedger.Position(world, rows.getInt(3), rows.getInt(4), rows.getInt(5))));
                return List.copyOf(sites);
            }
        }
    }

    private void report(SQLException error) {
        core.getLogger().warning("Machine refinery stock paused (" + error.getSQLState() + ")");
    }

    @Override public void close() {
        closed = true;
        ticker.cancel();
    }
}
