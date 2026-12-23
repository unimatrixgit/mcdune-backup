package com.example.dunerealms;

import java.sql.SQLException;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Commit authenticated cargo first, then consume the world block under the replay guard. */
final class MachineHarvestCycle {
    private final DuneCore core;
    private final MachineHarvest harvest;
    private final MachineDepositRecovery recovery;

    MachineHarvestCycle(DuneCore core, MachineHarvest harvest, MachineDepositRecovery recovery) {
        this.core = core;
        this.harvest = harvest;
        this.recovery = recovery;
    }

    int collect(Player owner, UUID machine, MachineLedger.Position home, MachineRules.Type type, Block target) throws Exception {
        if (!MachineProtection.eligible(owner, target.getWorld()) || !home.world().equals(target.getWorld().getUID())
            || !target.getWorld().isChunkLoaded(home.x() >> 4, home.z() >> 4) || !recovery.ready(target)) return -1;
        Block anchor = target.getWorld().getBlockAt(home.x(), home.y(), home.z());
        var binding = MachineHome.identify(anchor);
        if (binding == null || !binding.machine().equals(machine) || !binding.owner().equals(owner.getUniqueId())) return -1;
        var deposit = harvest.candidate(owner, type, target);
        if (deposit == null || !harvest.confirm(owner, deposit)) return -1;

        // A server thread may commit the row before the next Minecraft save. The chunk
        // acknowledgement at load stops both native break and brush until stale tiles are removed.
        int[] credited = {-1};
        try {
            core.transactNetworkInventory(owner, connection -> {
                try {
                    var before = MachineLedger.lock(connection, machine, owner.getUniqueId());
                    if (before == null || before.kind() != MachineLedger.Kind.HARVESTER || before.type() != type
                        || !before.home().equals(home) || !MachineYardJournal.active(connection, machine)) return;
                    long now = System.currentTimeMillis();
                    var spec = MachineRules.harvester(type, deposit.origin().equals("salusa_secundus"));
                    var next = before.cargo().load(spec, spec.yield(), now);
                    if (next == null) return;
                    if (!MachineLedger.claimDeposit(connection, before, deposit.position(), deposit.origin(), deposit.generation(), spec.yield(), now)) {
                        recovery.recheck(target);
                        return;
                    }
                    MachineLedger.write(connection, before, before.advance(next));
                    credited[0] = next.units();
                } catch (SQLException failure) {
                    throw new IllegalStateException("Machine claim interrupted", failure);
                }
            });
            if (credited[0] < 0) return -1;
            if (!target.getBlockData().equals(deposit.expected()) || !harvest.authentic(target, deposit.origin())
                || !deposit.generation().equals(MachineDepositGeneration.read(target))) {
                recovery.recheck(target);
                return credited[0]; // SQL is authoritative. Never grant the same claim again.
            }
            target.setType(deposit.origin().equals("arrakis") ? Material.SAND : Material.GRAVEL, false);
            return credited[0];
        } catch (Exception uncertain) {
            recovery.recheck(target);
            throw uncertain;
        }
    }
}
