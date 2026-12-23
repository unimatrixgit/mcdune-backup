package com.example.dunerealms;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

/** Read-only snapshot of a placeable yard. Each subsequent write must revalidate its own snapshot. */
final class MachineYard {
    private MachineYard() {}

    record Cell(int x, int y, int z, BlockData original, BlockData placed) {
        Block block(World world) {
            return world.isChunkLoaded(x >> 4, z >> 4) ? world.getBlockAt(x, y, z) : null;
        }

        Optional<BlockState> beforePlacement(World world) {
            var block = block(world);
            if (block == null || !block.getBlockData().equals(original) || block.getState() instanceof org.bukkit.block.TileState)
                return Optional.empty();
            return Optional.of(block.getState());
        }
    }

    static Optional<List<Cell>> prepare(Player owner, Block home, MachineRules.Type type, int rotation,
                                        MachineProtection protection) {
        World world = home.getWorld();
        if (!MachineProtection.eligible(owner, world) || !MachineRules.allowedIn(type, world.getName(), "arrakis", "salusa_secundus"))
            return Optional.empty();
        var result = new ArrayList<Cell>();
        var seen = new HashSet<MachineLedger.Position>();
        for (var planned : RefineryBlueprint.cells(type)) {
            int[] offset = RefineryBlueprint.rotate(planned.x(), planned.z(), rotation);
            int x = home.getX() + offset[0];
            int y = home.getY() + planned.y();
            int z = home.getZ() + offset[1];
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4))
                return Optional.empty();
            var block = world.getBlockAt(x, y, z);
            if (!protection.allowed(owner, block, MachineProtection.Edit.PLACE) || !canReplace(block, planned.y()))
                return Optional.empty();
            if (!seen.add(new MachineLedger.Position(world.getUID(), x, y, z)))
                throw new IllegalStateException("Duplicate refinery blueprint coordinate");
            result.add(new Cell(x, y, z, block.getBlockData().clone(), planned.material().createBlockData()));
        }
        return Optional.of(List.copyOf(result));
    }

    static Optional<Cell> homeBarrel(Player owner, Block foundation, MachineProtection protection) {
        World world = foundation.getWorld();
        if (!MachineProtection.eligible(owner, world) || !MachineProtection.loaded(foundation)
            || foundation.getY() + 1 >= world.getMaxHeight() || !canReplace(foundation, 0)) return Optional.empty();
        var barrel = foundation.getRelative(0, 1, 0);
        if (!barrel.getType().isAir() || !protection.allowed(owner, barrel, MachineProtection.Edit.PLACE)) return Optional.empty();
        return Optional.of(new Cell(barrel.getX(), barrel.getY(), barrel.getZ(),
            barrel.getBlockData().clone(), Material.BARREL.createBlockData()));
    }
    private static boolean canReplace(Block block, int layer) {
        Material current = block.getType();
        if (layer > 0) return current.isAir();
        return current == Material.SAND || current == Material.RED_SAND || Tag.TERRACOTTA.isTagged(current);
    }
}
