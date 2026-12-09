package com.dunerealms.jarvis;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

final class PowerCables {
    static final int SEGMENT_LIMIT = 20;
    private static final BlockFace[] FACES = {
        BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    };

    private record Step(Block block, int bars) {}

    static Set<Block> endpoints(Block origin, BlockFace reservedFace,
                                Predicate<Block> transformer, Predicate<Block> endpoint) {
        var reachable = new LinkedHashSet<Block>();
        var distances = new HashMap<Block, Integer>();
        var queue = new ArrayDeque<Step>();
        distances.put(origin, 0);
        queue.add(new Step(origin, 0));
        while (!queue.isEmpty()) {
            var step = queue.removeFirst();
            if (distances.get(step.block()) != step.bars()) continue;
            for (var face : FACES) {
                if (step.block().equals(origin) && face == reservedFace) continue;
                var next = step.block().getRelative(face);
                if (next.equals(origin)
                    || !next.getWorld().isChunkLoaded(next.getX() >> 4, next.getZ() >> 4)) continue;
                var material = next.getType();
                boolean cable = copperBars(material) || RenewablePower.insulated(next);
                boolean relay = !cable && transformer.test(next);
                if (cable || relay) {
                    int bars = cable ? step.bars() + 1 : 0;
                    if (bars <= SEGMENT_LIMIT && bars < distances.getOrDefault(next, Integer.MAX_VALUE)) {
                        distances.put(next, bars);
                        queue.addLast(new Step(next, bars));
                    }
                    if (relay && endpoint.test(next)) reachable.add(next);
                } else if (endpoint.test(next)) {
                    reachable.add(next);
                }
            }
        }
        return reachable;
    }

    private static boolean copperBars(Material material) {
        return material.name().endsWith("COPPER_BARS");
    }

    private PowerCables() {}
}
