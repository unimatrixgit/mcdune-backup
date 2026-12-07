package com.example.dunerealms;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Scans opted-in loaded areas in round-robin order, using the online owner's native protection identity. */
final class MachineHarvesterWorker implements AutoCloseable {
    private static final int RADIUS = 12;
    private static final int WIDTH = RADIUS * 2 + 1;
    private static final int MAX_ROUTE_STEPS = 8;
    private static final int COLUMNS_PER_STEP = 12;

    private static final class Job {
        final MachineRoutes.Route route;
        int cursor;
        long nextTick;
        long nextDelivery;

        Job(MachineRoutes.Route route) { this.route = route; }
    }

    private final DuneCore core;
    private final MachineHarvestCycle harvest;
    private final MachineStockTransfers transfers;
    private final MachineProtection protection;
    private final HashMap<UUID, Job> routes = new HashMap<>();
    private final ArrayDeque<UUID> queue = new ArrayDeque<>();
    private final BukkitTask ticker;
    private long tick;

    MachineHarvesterWorker(DuneCore core, MachineHarvestCycle harvest, MachineStockTransfers transfers, MachineProtection protection) {
        this.core = core;
        this.harvest = harvest;
        this.transfers = transfers;
        this.protection = protection;
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 1, 1);
    }

    void route(MachineRoutes.Route route) {
        stop(route.machine());
        routes.put(route.machine(), new Job(route));
        queue.addLast(route.machine());
    }

    void stop(UUID route) {
        if (routes.remove(route) != null) queue.remove(route);
    }

    void pauseOwner(UUID owner) {
        routes.values().stream().filter(job -> job.route.owner().equals(owner))
            .map(job -> job.route.machine()).toList().forEach(this::stop);
    }

    private void tick() {
        tick++;
        int steps = Math.min(MAX_ROUTE_STEPS, queue.size());
        for (int i = 0; i < steps; i++) {
            UUID next = queue.removeFirst();
            Job job = routes.get(next);
            if (job == null) continue;
            try {
                if (tick >= job.nextTick) advance(job);
            } catch (Exception failure) {
                job.nextTick = tick + 200;
                core.getLogger().warning("Harvester paused after a storage or permission failure");
            } finally {
                if (routes.get(next) == job) queue.addLast(next);
            }
        }
    }

    private void advance(Job job) throws Exception {
        var route = job.route;
        World world = Bukkit.getWorld(route.home().world());
        Player owner = world == null ? null : MachineProtection.owner(route.owner(), world);
        if (owner == null || !world.isChunkLoaded(route.home().x() >> 4, route.home().z() >> 4)) {
            job.nextTick = tick + 100;
            return;
        }
        if (route.refinery() != null && tick >= job.nextDelivery) {
            job.nextDelivery = tick + 100;
            transfers.deliverToRefinery(owner, route, protection);
        }
        var area = route.area();
        for (int column = 0; column < COLUMNS_PER_STEP; column++) {
            int ox = job.cursor / WIDTH - RADIUS, oz = job.cursor % WIDTH - RADIUS;
            job.cursor = (job.cursor + 1) % (WIDTH * WIDTH);
            if (ox * ox + oz * oz > RADIUS * RADIUS) continue;
            int x = area.x() + ox, z = area.z() + oz;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int top = world.getHighestBlockYAt(x, z);
            for (int y = top; y >= Math.max(world.getMinHeight(), top - 4); y--) {
                var block = world.getBlockAt(x, y, z);
                if (block.getType() != Material.SUSPICIOUS_SAND && block.getType() != Material.SUSPICIOUS_GRAVEL) continue;
                if (harvest.collect(owner, route.machine(), route.home(), route.type(), block)) {
                    job.nextTick = tick + MachineRules.harvester(route.type(), world.getName().equals("salusa_secundus")).intervalTicks();
                    return;
                }
            }
        }
        job.nextTick = tick + 10;
    }

    @Override public void close() {
        ticker.cancel();
        routes.clear();
        queue.clear();
    }
}
