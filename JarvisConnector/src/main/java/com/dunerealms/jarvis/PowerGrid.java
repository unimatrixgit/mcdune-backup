package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;

/**
 * One server tick's view of the power network. Cable routes, block roles and storage levels are worked out once and
 * reused by every generator, BatBox and machine in that tick, so a power update no longer walks the cables and reads
 * the storage blocks again for each of them. Anything that changes the network (placing or breaking a power part)
 * drops the view; it also expires with the tick.
 */
final class PowerGrid implements PowerRouting.Layout<Block> {
    enum Role { NONE, CABLE, SOURCE, TRANSFORMER, STORAGE, BATBOX, CONSUMER }

    private static PowerGrid current;
    private static int currentTick = -1;

    static PowerGrid now() {
        int tick = Bukkit.getCurrentTick();
        if (current == null || currentTick != tick) {
            current = new PowerGrid();
            currentTick = tick;
        }
        return current;
    }

    static void invalidate() { current = null; }

    private final Map<Block, Role> roles = new HashMap<>();
    private final Map<Block, PowerRouting.Dir> fronts = new HashMap<>();
    private final RouteCache<Block> routes = new RouteCache<>(this);
    private final Map<Block, int[]> levels = new HashMap<>();

    Role role(Block block) {
        var role = roles.get(block);
        if (role == null) {
            role = classify(block);
            roles.put(block, role);
        }
        return role;
    }

    private static Role classify(Block block) {
        Material type = block.getType();
        if (type.name().endsWith("COPPER_BARS")) return Role.CABLE;
        if (type == Material.FURNACE && BatBox.isBatBox(block)) return Role.BATBOX;
        if ((type == Material.FURNACE || type == Material.BLAST_FURNACE || type == Material.SMOKER)) {
            return BatBox.isCooker(block) ? Role.CONSUMER : Role.NONE;
        }
        if (type == Material.BARREL || type == Material.DAYLIGHT_DETECTOR) return RenewablePower.role(block);
        return Role.NONE;
    }

    @Override public PowerRouting.Kind kind(Block block) {
        return switch (role(block)) {
            case CABLE -> PowerRouting.Kind.CABLE;
            case SOURCE -> PowerRouting.Kind.SOURCE;
            case TRANSFORMER -> PowerRouting.Kind.RELAY;
            case STORAGE, BATBOX -> PowerRouting.Kind.BUFFER;
            case CONSUMER -> PowerRouting.Kind.CONSUMER;
            case NONE -> PowerRouting.Kind.NONE;
        };
    }

    /** The marked output side of a BatBox, storage box or transformer. */
    @Override public PowerRouting.Dir front(Block block) {
        return fronts.computeIfAbsent(block, at ->
            at.getBlockData() instanceof Directional directional
                ? PowerRouting.Dir.valueOf(directional.getFacing().name()) : PowerRouting.Dir.NORTH);
    }

    @Override public Block step(Block block, PowerRouting.Dir dir) {
        return block.getRelative(BlockFace.valueOf(dir.name()));
    }

    @Override public boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    /** Machines, stores and relays that the power leaving this block can reach. */
    Set<Block> reaches(Block origin) {
        return routes.reaches(origin);
    }

    /** Generators, stores and relays that can feed this block. */
    Set<Block> feeders(Block origin) {
        return routes.feeders(origin);
    }

    Set<Block> feeders(Block origin, Role... wanted) {
        var found = new LinkedHashSet<Block>();
        for (var block : feeders(origin)) for (var role : wanted) if (role(block) == role) found.add(block);
        return found;
    }

    Set<Block> reaches(Block origin, Role... wanted) {
        var found = new LinkedHashSet<Block>();
        for (var block : reaches(origin)) for (var role : wanted) if (role(block) == role) found.add(block);
        return found;
    }

    /** Storage blocks (power storage boxes and transformers) that feed this block. */
    Set<Block> storagesFeeding(Block origin) { return feeders(origin, Role.STORAGE, Role.TRANSFORMER); }

    private int[] level(Block storage) {
        return levels.computeIfAbsent(storage, at -> {
            var level = PowerStorage.level(at);
            return level == null ? new int[] {0, 0} : new int[] {level.capacity(), level.available()};
        });
    }

    int available(Block storage) { return level(storage)[1]; }

    int free(Block storage) { var level = level(storage); return level[0] - level[1]; }

    int deposit(Block storage, int requested) {
        int accepted = PowerStorage.deposit(storage, requested);
        level(storage)[1] += accepted;
        return accepted;
    }

    int withdraw(Block storage, int requested) {
        int drained = PowerStorage.withdraw(storage, requested);
        level(storage)[1] -= drained;
        return drained;
    }
}
