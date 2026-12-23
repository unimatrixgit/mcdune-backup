package com.example.dunerealms;

import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Applies a persistent BUILDING/RETIRING plan only while its actual owner can authorize each edit. */
final class MachineYardWorker implements AutoCloseable {
    private static final int CELLS_PER_TICK = 12;
    private static final int MAX_PENDING = 32;

    private static final class Job {
        final MachineDeployment.Reservation reservation;
        int cursor;

        Job(MachineDeployment.Reservation reservation) { this.reservation = reservation; }
        boolean retiring() {
            return reservation.yard().phase() == MachineYardJournal.Phase.RETIRING
                || reservation.yard().phase() == MachineYardJournal.Phase.CLEARING_LOST;
        }
    }

    private final DuneCore core;
    private final MachineYardApply nativeEdits;
    private final MachineSupplies supplies;
    private final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private final Set<UUID> scheduled = new HashSet<>();
    private final BukkitTask ticker;

    MachineYardWorker(DuneCore core, MachineProtection protection, MachineSupplies supplies) {
        this.core = core;
        this.nativeEdits = new MachineYardApply(protection);
        this.supplies = supplies;
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 1, 1);
    }

    boolean enqueue(MachineDeployment.Reservation reservation) {
        UUID id = reservation.stock().id();
        if (reservation.yard().phase() == MachineYardJournal.Phase.ACTIVE || reservation.yard().phase() == MachineYardJournal.Phase.LOST || jobs.size() >= MAX_PENDING || !scheduled.add(id)) return false;
        jobs.addLast(new Job(reservation));
        return true;
    }

    boolean resume(Player owner, UUID id, boolean retire) throws Exception {
        if (!eligibleProfileWorld(owner)) return false;
        var found = new MachineDeployment.Reservation[1];
        core.transactNetworkInventory(owner, connection -> {
            try {
                var stock = MachineLedger.lock(connection, id, owner.getUniqueId());
                if (stock == null || !near(owner, stock.home())) return;
                var plan = MachineYardJournal.lock(connection, stock);
                if (plan == null) return;
                if (retire && plan.phase() != MachineYardJournal.Phase.RETIRING && plan.phase() != MachineYardJournal.Phase.CLEARING_LOST) {
                    if (stock.cargo().units() != 0 || stock.refinery().raw() != 0 || stock.refinery().refined() != 0 || stock.refinery().water() != 0)
                        throw new IllegalStateException("Withdraw all machine stock before retiring it");
                    if (scheduled.contains(id)) throw new IllegalStateException("Wait for the current site operation to pause or finish");
                    var next = plan.phase() == MachineYardJournal.Phase.LOST ? MachineYardJournal.Phase.CLEARING_LOST : MachineYardJournal.Phase.RETIRING;
                    MachineYardJournal.phase(connection, plan, next);
                    plan = new MachineYardJournal.Plan(plan.machine(), next, plan.cells());
                }
                found[0] = new MachineDeployment.Reservation(stock, plan);
            } catch (SQLException failure) {
                throw new IllegalStateException("Machine site could not be resumed", failure);
            }
        });
        return found[0] != null && enqueue(found[0]);
    }

    boolean recoverHome(Player owner, UUID id) throws Exception {
        if (!eligibleProfileWorld(owner)) return false;
        var found = new MachineDeployment.Reservation[1];
        core.transactNetworkInventory(owner, connection -> {
            try {
                var stock = MachineLedger.lock(connection, id, owner.getUniqueId());
                if (stock == null || !near(owner, stock.home())) return;
                var plan = MachineYardJournal.lock(connection, stock);
                if (plan != null && plan.phase() == MachineYardJournal.Phase.ACTIVE)
                    found[0] = new MachineDeployment.Reservation(stock, plan);
            } catch (SQLException failure) {
                throw new IllegalStateException("Machine home could not be located", failure);
            }
        });
        var reservation = found[0];
        if (reservation == null) return false;
        var home = reservation.stock().home();
        var cell = reservation.yard().cells().stream().filter(c -> c.x() == home.x() && c.y() == home.y() && c.z() == home.z())
            .findFirst().orElseThrow(() -> new IllegalStateException("Machine site has no recorded home cell"));
        if (!cell.original().getMaterial().isAir() || cell.placed().getMaterial() != org.bukkit.Material.BARREL) return false;
        // A missing physical block must match the exact pre-placement state. A foreign block is not erased.
        var block = cell.block(owner.getWorld());
        if (block == null || !block.getBlockData().equals(cell.original())) return false;
        var crate = supplies.crate(reservation.stock().kind(), reservation.stock().type());
        return nativeEdits.restoreMissingHome(owner, cell, reservation.binding(), crate) == MachineYardApply.Result.DONE;
    }
    private void tick() {
        int remaining = CELLS_PER_TICK;
        while (remaining > 0 && !jobs.isEmpty()) {
            Job job = jobs.removeFirst();
            var reservation = job.reservation;
            var world = Bukkit.getWorld(reservation.stock().home().world());
            Player owner = world == null ? null : MachineProtection.owner(reservation.stock().owner(), world);
            if (owner == null || !near(owner, reservation.stock().home())) {
                scheduled.remove(reservation.stock().id());
                remaining--;
                continue;
            }

            var cells = reservation.yard().cells();
            int index = job.retiring() ? cells.size() - job.cursor - 1 : job.cursor;
            var cell = cells.get(index);
            var result = job.retiring()
                ? nativeEdits.restore(owner, cell, reservation.binding())
                : nativeEdits.place(owner, cell, reservation.binding(), supplies.crate(reservation.stock().kind(), reservation.stock().type()));
            remaining--;

            if (result != MachineYardApply.Result.DONE && !(job.retiring() && result == MachineYardApply.Result.EDITED)) {
                scheduled.remove(reservation.stock().id());
                owner.sendMessage("Machine site paused at " + cell.x() + ", " + cell.y() + ", " + cell.z() + ". Resume when the site is clear and loaded.");
                continue;
            }
            if (++job.cursor < cells.size()) {
                jobs.addLast(job);
                continue;
            }
            scheduled.remove(reservation.stock().id());
            finish(owner, job);
        }
    }

    private void finish(Player owner, Job job) {
        UUID id = job.reservation.stock().id();
        try {
            // Complete the native save before making the site usable or returning its crate.
            owner.getWorld().save();
            core.transactNetworkInventory(owner, connection -> {
                try {
                    var current = MachineLedger.lock(connection, id, owner.getUniqueId());
                    if (current == null || !near(owner, current.home())) throw new IllegalStateException("Machine site moved");
                    var plan = MachineYardJournal.lock(connection, current);
                    if (plan == null || plan.phase() != job.reservation.yard().phase())
                        throw new IllegalStateException("Machine phase changed");
                    if (job.retiring()) {
                        if (plan.phase() != MachineYardJournal.Phase.CLEARING_LOST) {
                            var crate = supplies.crate(current.kind(), current.type());
                            if (!owner.getInventory().addItem(crate).isEmpty()) throw new IllegalStateException("Free an inventory slot for the machine crate");
                        }
                        MachineRoutes.remove(connection, id);
                        MachineYardJournal.remove(connection, plan);
                        MachineLedger.removeEmpty(connection, current);
                    } else {
                        MachineYardJournal.phase(connection, plan, MachineYardJournal.Phase.ACTIVE);
                    }
                } catch (SQLException failure) {
                    throw new IllegalStateException("Machine site checkpoint failed", failure);
                }
            });
            if (job.reservation.yard().phase() == MachineYardJournal.Phase.CLEARING_LOST) owner.sendMessage("Lost harvester site cleared.");
            else owner.sendMessage(job.retiring() ? "Machine retired. Your crate was returned." : "Machine ready.");
        } catch (Exception failure) {
            owner.sendMessage("Machine site needs to be resumed. Its construction state is saved.");
        }
    }

    private static boolean eligibleProfileWorld(Player owner) {
        return MachineProtection.eligible(owner, owner.getWorld())
            && (owner.getWorld().getName().equals("arrakis") || owner.getWorld().getName().equals("salusa_secundus"));
    }

    private static boolean near(Player owner, MachineLedger.Position home) {
        var location = owner.getLocation();
        if (!location.getWorld().getUID().equals(home.world())) return false;
        double dx = location.getX() - home.x(), dy = location.getY() - home.y(), dz = location.getZ() - home.z();
        return dx * dx + dy * dy + dz * dz <= 64 * 64;
    }

    @Override public void close() {
        ticker.cancel();
        jobs.clear();
        scheduled.clear();
    }
}
