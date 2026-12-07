package com.example.dunerealms;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Reserves the exact site and consumes the crate within the same owned-player transaction. */
final class MachineDeployment {
    record Reservation(MachineLedger.Stock stock, MachineYardJournal.Plan yard) {
        MachineHome.Binding binding() { return new MachineHome.Binding(stock.id(), stock.owner()); }
    }

    private final DuneCore core;
    private final MachineSupplies supplies;
    private final MachineProtection protection;

    MachineDeployment(DuneCore core, MachineSupplies supplies, MachineProtection protection) {
        this.core = core;
        this.supplies = supplies;
        this.protection = protection;
    }

    Optional<Reservation> deploy(Player owner, Block foundation, int rotation) throws Exception {
        var world = foundation.getWorld();
        if (!MachineProtection.eligible(owner, world) || owner.getLocation().distanceSquared(foundation.getLocation()) > 36)
            return Optional.empty();
        ItemStack held = owner.getInventory().getItemInMainHand();
        var crate = supplies.parse(held);
        if (crate == null || !MachineRules.allowedIn(crate.type(), world.getName(), "arrakis", "salusa_secundus"))
            return Optional.empty();

        var anchor = MachineYard.homeBarrel(owner, foundation, protection).orElse(null);
        if (anchor == null) return Optional.empty();
        var cells = new ArrayList<MachineYard.Cell>();
        if (crate.kind() == MachineLedger.Kind.REFINERY) {
            var yard = MachineYard.prepare(owner, foundation, crate.type(), rotation, protection);
            if (yard.isEmpty()) return Optional.empty();
            cells.addAll(yard.get());
        }
        // The authoritative home is exposed only after the rest of the yard is laid down.
        cells.add(anchor);
        UUID id = UUID.randomUUID();
        var home = new MachineLedger.Position(world.getUID(), anchor.x(), anchor.y(), anchor.z());
        var stock = new MachineLedger.Stock(id, owner.getUniqueId(), crate.kind(), crate.type(), home, 0,
            new MachineRules.Cargo(0, 0, new MachineRules.HourlyCap(System.currentTimeMillis(), 0)),
            new MachineRules.RefineryStock(0, 0, 0, 0));
        var plan = new MachineYardJournal.Plan(id, MachineYardJournal.Phase.BUILDING, cells);

        core.transactNetworkInventory(owner, connection -> {
            try {
                var inHand = owner.getInventory().getItemInMainHand();
                if (!inHand.isSimilar(held) || inHand.getAmount() != held.getAmount())
                    throw new IllegalStateException("The selected machine crate changed");
                MachineLedger.create(connection, stock);
                MachineYardJournal.create(connection, plan);
                owner.getInventory().setItemInMainHand(inHand.getAmount() == 1 ? null : inHand.asQuantity(inHand.getAmount() - 1));
            } catch (SQLException failure) {
                throw new IllegalStateException("Could not reserve machine site", failure);
            }
        });
        return Optional.of(new Reservation(stock, plan));
    }
}
