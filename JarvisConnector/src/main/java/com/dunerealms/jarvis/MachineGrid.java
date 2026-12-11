package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/** Shares a source's five-tick generation budget across connectors and battery charging. */
final class MachineGrid {
    private static final BlockFace[] SIDES = {
        BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    };
    private static final Map<Block, Integer> sourceLimits = new HashMap<>();
    private static final Map<Block, Integer> committed = new HashMap<>();
    private static final Map<Block, Integer> lastServed = new HashMap<>();
    private static final Map<Block, Integer> recovered = new HashMap<>();
    private static int interval = -1;

    private MachineGrid() {}

    private static void refresh() {
        int now = Bukkit.getCurrentTick() / BatBox.POWER_INTERVAL;
        if (now == interval) return;
        interval = now;
        sourceLimits.clear();
        committed.clear();
    }

    private static int sourceAvailable(Block source) {
        if (BatBox.isBatBox(source)) return BatBox.generatorAvailable(source);
        int limit = sourceLimits.computeIfAbsent(source, at -> RenewablePower.sourceLimit(at, BatBox.POWER_INTERVAL));
        return Math.max(0, limit - committed.getOrDefault(source, 0));
    }

    private static int drawSource(Block source, int requested) {
        int remaining = Math.min(requested, sourceAvailable(source));
        if (remaining <= 0) return 0;
        if (BatBox.isBatBox(source)) return BatBox.drawGenerator(source, remaining);
        int drawn = Math.min(remaining, RenewablePower.generatedCharge(source, BatBox.POWER_INTERVAL, remaining));
        if (drawn > 0) committed.merge(source, drawn, Integer::sum);
        return drawn;
    }

    static int availableAt(Block machine) {
        int supply = 0;
        for (var side : SIDES) {
            var connector = machine.getRelative(side);
            if (machine.equals(RenewablePower.connectorTarget(connector)))
                supply = Math.max(supply, available(connector));
        }
        return supply;
    }

    static boolean drawAt(Block machine, int requested) {
        for (var side : SIDES) {
            var connector = machine.getRelative(side);
            if (machine.equals(RenewablePower.connectorTarget(connector)) && draw(connector, requested)) return true;
        }
        return false;
    }

    static int available(Block connector) {
        refresh();
        var grid = PowerGrid.now();
        if (!grid.loaded(connector) || grid.role(connector) != PowerGrid.Role.CONNECTOR) return 0;
        long supply = recovered.getOrDefault(connector, 0);
        for (var source : grid.feeders(connector, PowerGrid.Role.SOURCE)) supply += sourceAvailable(source);
        for (var battery : grid.storagesFeeding(connector)) supply += grid.available(battery);
        return (int) Math.min(supply, Integer.MAX_VALUE);
    }

    static boolean isOn(Block connector) {
        var target = RenewablePower.connectorTarget(connector);
        return target != null && PowerGrid.now().loaded(target) && !target.getType().isAir()
            && (Bukkit.getCurrentTick() - lastServed.getOrDefault(connector, -100) <= BatBox.POWER_INTERVAL
                || available(connector) >= BatBox.POWER_INTERVAL);
    }

    static boolean draw(Block connector, int requested) {
        if (requested <= 0 || available(connector) < requested) return false;
        var grid = PowerGrid.now();
        int reserve = recovered.getOrDefault(connector, 0);
        int fromReserve = Math.min(reserve, requested);
        int remaining = requested - fromReserve;
        int fromSources = 0;
        for (var source : grid.feeders(connector, PowerGrid.Role.SOURCE)) {
            if (remaining == 0) break;
            int amount = drawSource(source, remaining);
            remaining -= amount;
            fromSources += amount;
        }
        var withdrawals = new LinkedHashMap<Block, Integer>();
        for (var battery : grid.storagesFeeding(connector)) {
            if (remaining == 0) break;
            int amount = grid.withdraw(battery, remaining);
            if (amount > 0) withdrawals.put(battery, amount);
            remaining -= amount;
        }
        if (remaining == 0) {
            lastServed.put(connector, Bukkit.getCurrentTick());
            if (reserve == fromReserve) recovered.remove(connector);
            else recovered.put(connector, reserve - fromReserve);
            return true;
        }
        int unreturned = fromSources;
        for (var entry : withdrawals.entrySet())
            unreturned += entry.getValue() - grid.deposit(entry.getKey(), entry.getValue());
        if (unreturned > 0) recovered.merge(connector, unreturned, Integer::sum);
        return false;
    }

    static void chargeBatteries(Set<Block> sources) {
        refresh();
        var grid = PowerGrid.now();
        for (var source : sources) {
            var batteries = new ArrayList<Block>(grid.reaches(source, PowerGrid.Role.STORAGE));
            for (var battery : batteries) {
                int available = sourceAvailable(source);
                if (available == 0) break;
                if (grid.free(battery) <= 0) continue;
                int generated = drawSource(source, Math.min(available, grid.free(battery)));
                if (generated > 0) grid.deposit(battery, generated);
            }
        }
        lastServed.entrySet().removeIf(entry -> Bukkit.getCurrentTick() - entry.getValue() > BatBox.POWER_INTERVAL);
        recovered.keySet().removeIf(at -> grid.loaded(at) && grid.role(at) != PowerGrid.Role.CONNECTOR);
    }
}
