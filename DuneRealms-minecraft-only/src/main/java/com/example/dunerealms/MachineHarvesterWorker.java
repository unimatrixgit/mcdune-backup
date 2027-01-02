package com.example.dunerealms;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Scans opted-in loaded areas in round-robin order, using the online owner's native protection identity. */
final class MachineHarvesterWorker implements AutoCloseable {
    private static final int RADIUS = 12;
    private static final int MAX_ROUTE_STEPS = 8;
    private static final int COLUMNS_PER_STEP = 12;

    private static final class Job {
        final MachineRoutes.Route route;
        int cursor;
        long nextTick;
        long nextDelivery;
        long nextNoise;
        int cargo = -1;
        MachineRig rig;
        Location position;
        MachineLedger.Position target;

        Job(MachineRoutes.Route route) { this.route = route; }
    }

    private final DuneCore core;
    private final MachineHarvestCycle harvest;
    private final MachineStockTransfers transfers;
    private final MachineProtection protection;
    private final MachineWormLinks worms;
    private final HashMap<UUID, Job> routes = new HashMap<>();
    private final ArrayDeque<UUID> queue = new ArrayDeque<>();
    private final BukkitTask ticker;
    private long tick;

    MachineHarvesterWorker(DuneCore core, MachineHarvestCycle harvest, MachineStockTransfers transfers, MachineProtection protection, MachineWormLinks worms) {
        this.core = core;
        this.harvest = harvest;
        this.transfers = transfers;
        this.protection = protection;
        this.worms = worms;
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 1, 1);
    }

    void route(MachineRoutes.Route route) {
        stop(route.machine());
        routes.put(route.machine(), new Job(route));
        queue.addLast(route.machine());
    }

    void stop(UUID route) {
        var job = routes.remove(route);
        if (job != null) {
            queue.remove(route);
            discardRig(job);
        }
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
                advance(job);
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
            discardRig(job);
            return;
        }
        var anchor = world.getBlockAt(route.home().x(), route.home().y(), route.home().z());
        var binding = MachineHome.identify(anchor);
        if (binding == null || !binding.machine().equals(route.machine()) || !binding.owner().equals(route.owner())) {
            discardRig(job);
            return;
        }

        if (job.position == null) {
            if (tick < job.nextTick) return;
            job.cargo = transfers.cargo(owner, route);
            if (job.cargo < 0) {
                stop(route.machine());
                return;
            }
            job.position = anchor.getLocation().add(.5, 1, .5);
            job.rig = new MachineRig(job.position, route.type());
        }
        if (!world.isChunkLoaded(job.position.getBlockX() >> 4, job.position.getBlockZ() >> 4)) {
            discardRig(job);
            return;
        }

        var spec = MachineRules.harvester(route.type(), world.getName().equals("salusa_secundus"));
        if (spec.capacity() - job.cargo < spec.yield()) {
            if (at(job.position, route.home(), 1.4)) {
                if (tick >= job.nextDelivery) {
                    job.nextDelivery = tick + 100;
                    transfers.deliverToRefinery(owner, route, protection);
                    job.cargo = transfers.cargo(owner, route);
                    if (job.cargo < 0) stop(route.machine());
                }
            } else {
                step(job, route.home(), spec);
            }
            renderAndWorms(job, world, owner, spec);
            return;
        }

        if (job.target == null && tick >= job.nextTick) {
            if (route.bounds() != null || at(job.position, route.area(), RADIUS + 1.0)) {
                job.target = find(world, job);
                if (job.target == null) job.nextTick = tick + 10;
            } else {
                step(job, route.area(), spec);
            }
        }
        if (job.target != null) {
            if (!at(job.position, job.target, 1.6)) {
                if (!step(job, job.target, spec)) {
                    job.target = null;
                    job.nextTick = tick + 10;
                }
            } else if (tick >= job.nextTick) {
                var target = job.target;
                job.target = null;
                if (world.isChunkLoaded(target.x() >> 4, target.z() >> 4)) {
                    int cargo = harvest.collect(owner, route.machine(), route.home(), route.type(), world.getBlockAt(target.x(), target.y(), target.z()));
                    if (cargo >= 0) {
                        job.cargo = cargo;
                        job.nextTick = tick + spec.intervalTicks();
                    } else job.nextTick = tick + 10;
                }
            }
        }
        renderAndWorms(job, world, owner, spec);
    }

    private void renderAndWorms(Job job, World world, Player owner, MachineRules.Harvester spec) throws Exception {
        if (job.rig == null || job.position == null) return;
        var route = job.route;
        job.rig.move(job.position, job.cargo / (float) spec.capacity());
        if (tick >= job.nextNoise) {
            job.nextNoise = tick + 100;
            var ground = world.getBlockAt(job.position.getBlockX(), job.position.getBlockY() - 1, job.position.getBlockZ());
            if (!protection.allowed(owner, ground, MachineProtection.Edit.BREAK)) return;
            if (worms.closeEnough(job.position, 2.8) && transfers.swallow(owner, route)) {
                world.playSound(job.position, "entity.generic.eat", 1f, 0.6f);
                owner.sendMessage("A sandworm swallowed your harvester and its cargo.");
                stop(route.machine());
                return;
            }
            if (ThreadLocalRandom.current().nextDouble() < MachineRules.callChance(spec.vibration(), 1.0))
                worms.attract(job.position, 96.0);
        }
    }

    private static boolean step(Job job, MachineLedger.Position goal, MachineRules.Harvester spec) {
        var from = job.position;
        World world = from.getWorld();
        double dx = goal.x() + .5 - from.getX(), dz = goal.z() + .5 - from.getZ();
        double distance = Math.hypot(dx, dz);
        if (distance < .01) return true;
        double step = Math.min(distance, spec.speed() * .75);
        double x = from.getX() + dx / distance * step, z = from.getZ() + dz / distance * step;
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return false;
        int y = world.getHighestBlockYAt(bx, bz) + 1;
        if (Math.abs(y - from.getY()) > 1.2 || y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()
            || !world.getBlockAt(bx, y, bz).getType().isAir() || !world.getBlockAt(bx, y + 1, bz).getType().isAir()
            || world.getBlockAt(bx, y - 1, bz).isLiquid()) return false;
        var next = new Location(world, x, y, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
        if (!world.getWorldBorder().isInside(next)) return false;
        job.position = next;
        return true;
    }

    private static boolean at(Location location, MachineLedger.Position target, double range) {
        double dx = target.x() + .5 - location.getX(), dz = target.z() + .5 - location.getZ();
        return dx * dx + dz * dz <= range * range;
    }

    private static MachineLedger.Position find(World world, Job job) {
        var area = job.route.area();
        var profile = HarvesterWorkArea.spiceProfile(world.getName());
        var bounds = job.route.bounds();
        if (bounds == null) bounds = HarvesterWorkArea.between(profile, area.x() - RADIUS, area.z() - RADIUS,
            area.x() + RADIUS, area.z() + RADIUS);
        else bounds = HarvesterWorkArea.between(profile,bounds.minX(),bounds.minZ(),bounds.maxX(),bounds.maxZ());
        for (int column = 0; column < COLUMNS_PER_STEP; column++) {
            int x = bounds.xAt(job.cursor), z = bounds.zAt(job.cursor);
            int ox = x - area.x(), oz = z - area.z();
            job.cursor = (job.cursor + 1) % bounds.columns();
            if (job.route.bounds() == null && ox * ox + oz * oz > RADIUS * RADIUS) continue;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int top = world.getHighestBlockYAt(x, z);
            for (int y = top; y >= Math.max(world.getMinHeight(), top - 4); y--) {
                var block = world.getBlockAt(x, y, z);
                if (block.getType() == Material.SUSPICIOUS_SAND || block.getType() == Material.SUSPICIOUS_GRAVEL)
                    return new MachineLedger.Position(world.getUID(), x, y, z);
            }
        }
        return null;
    }

    private static void discardRig(Job job) {
        if (job.rig != null) job.rig.close();
        job.rig = null;
        job.position = null;
        job.target = null;
    }
    @Override public void close() {
        ticker.cancel();
        routes.values().forEach(MachineHarvesterWorker::discardRig);
        routes.clear();
        queue.clear();
    }
}
