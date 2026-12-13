package com.example.dunechest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.MangrovePropagule;
import org.bukkit.event.world.StructureGrowEvent;

/** Replace only the proposed growth. Paper retains the final cancellation and placement decision. */
final class GiantTrees {
    record Species(Material log, Material leaves, int min, int max) {}
    record Cell(int x, int y, int z, int distance) {}
    private static final Map<Material, Species> TYPES = Map.of(
        Material.OAK_SAPLING, new Species(Material.OAK_LOG, Material.OAK_LEAVES, 18, 28),
        Material.BIRCH_SAPLING, new Species(Material.BIRCH_LOG, Material.BIRCH_LEAVES, 22, 32),
        Material.CHERRY_SAPLING, new Species(Material.CHERRY_LOG, Material.CHERRY_LEAVES, 16, 24),
        Material.ACACIA_SAPLING, new Species(Material.ACACIA_LOG, Material.ACACIA_LEAVES, 17, 25),
        Material.MANGROVE_PROPAGULE, new Species(Material.MANGROVE_LOG, Material.MANGROVE_LEAVES, 18, 26));

    static Species species(Material seed) { return TYPES.get(seed); }

    // Distance from the closest of the four trunk columns. Keep leaves within natural support.
    static List<Cell> shape(int height) {
        var cells = new ArrayList<Cell>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x <= 1; x++) for (int z = 0; z <= 1; z++)
                cells.add(new Cell(x, y, z, 0));
        }
        int[] tiers = {0, 1, 2, 1, 2, 3, 2, 3, 4, 2, 3, 4, 3, 4};
        for (int i = 0; i < tiers.length; i++) {
            int radius = tiers[i];
            for (int x = -radius; x <= radius + 1; x++) for (int z = -radius; z <= radius + 1; z++) {
                int dx = Math.max(-x, x - 1), dz = Math.max(-z, z - 1);
                if (i > 0 && dx + dz == 0 || dx * dx + dz * dz > radius * radius + 1) continue;
                cells.add(new Cell(x, height - i, z, Math.max(1, dx + dz)));
            }
        }
        return cells;
    }

    private static boolean loaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4);
    }

    private static boolean planted(Block b, Material seed) {
        return loaded(b) && b.getType() == seed
            && (!(b.getBlockData() instanceof MangrovePropagule p) || !p.isHanging());
    }

    static Block square(Block origin, Material seed) {
        for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) {
            var base = origin.getRelative(x, 0, z);
            if (planted(base, seed) && planted(base.getRelative(1, 0, 0), seed)
                && planted(base.getRelative(0, 0, 1), seed) && planted(base.getRelative(1, 0, 1), seed))
                return base;
        }
        return null;
    }

    // Growth can span several client chunks. Only send actual post-event state to current viewers.
    static void refresh(List<Block> positions) {
        var batches = new java.util.HashMap<org.bukkit.Chunk, List<BlockState>>();
        for (var block : positions) {
            if (!loaded(block)) continue;
            var state = block.getBlockData();
            if (!(state instanceof Leaves) && !block.getType().name().endsWith("_LOG")) continue;
            batches.computeIfAbsent(block.getChunk(), ignored -> new ArrayList<>()).add(block.getState());
        }
        batches.forEach((chunk, states) -> {
            for (var player : chunk.getPlayersSeeingChunk())
                if (player.isChunkSent(chunk)) player.sendBlockChanges(states);
        });
    }

    static boolean grow(StructureGrowEvent event) {
        var origin = event.getLocation().getBlock();
        var seed = origin.getType();
        var type = species(seed);
        if (type == null || !ChopblockGrowth.matches(seed, event.getSpecies()) || event.getBlocks().isEmpty()) return false;
        var base = square(origin, seed);
        if (base == null) return false;
        int height = ThreadLocalRandom.current().nextInt(type.min(), type.max() + 1);
        var proposed = new ArrayList<BlockState>();
        if (base.getY() + height >= base.getWorld().getMaxHeight()) {
            event.setCancelled(true);
            return false;
        }
        for (var cell : shape(height)) {
            var at = base.getRelative(cell.x(), cell.y(), cell.z());
            if (!loaded(at) || (cell.y() == 0 ? !planted(at, seed) : !at.getType().isAir())) {
                event.setCancelled(true);
                return false;
            }
            var state = at.getState();
            if (cell.distance() == 0) state.setType(type.log());
            else {
                var leaves = (Leaves) type.leaves().createBlockData();
                leaves.setPersistent(false);
                leaves.setDistance(cell.distance());
                state.setBlockData(leaves);
            }
            proposed.add(state);
        }
        event.getBlocks().clear();
        event.getBlocks().addAll(proposed);
        return true;
    }
}
