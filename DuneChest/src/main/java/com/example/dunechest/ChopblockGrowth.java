package com.example.dunechest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.block.BlockState;
import org.bukkit.event.world.StructureGrowEvent;

/** Identifies newly grown wood from the native growth event without scanning the surrounding world. */
final class ChopblockGrowth {
    private static final int HORIZONTAL = 12;
    private static final int ABOVE = 40;
    private static final int BELOW = 4;

    private record Species(Set<TreeType> forms, Set<Material> wood) {}

    private static final Map<Material, Species> SPECIES = Map.ofEntries(
        Map.entry(Material.RED_MUSHROOM, new Species(Set.of(TreeType.RED_MUSHROOM),
            Set.of(Material.RED_MUSHROOM_BLOCK, Material.MUSHROOM_STEM))),
        Map.entry(Material.BROWN_MUSHROOM, new Species(Set.of(TreeType.BROWN_MUSHROOM),
            Set.of(Material.BROWN_MUSHROOM_BLOCK, Material.MUSHROOM_STEM))),
        Map.entry(Material.OAK_SAPLING, species(Material.OAK_LOG, TreeType.TREE, TreeType.BIG_TREE, TreeType.SWAMP)),
        Map.entry(Material.SPRUCE_SAPLING, species(Material.SPRUCE_LOG, TreeType.REDWOOD, TreeType.TALL_REDWOOD,
            TreeType.MEGA_REDWOOD, TreeType.MEGA_PINE)),
        Map.entry(Material.BIRCH_SAPLING, species(Material.BIRCH_LOG, TreeType.BIRCH, TreeType.TALL_BIRCH)),
        Map.entry(Material.JUNGLE_SAPLING, species(Material.JUNGLE_LOG, TreeType.JUNGLE, TreeType.SMALL_JUNGLE,
            TreeType.COCOA_TREE, TreeType.JUNGLE_BUSH)),
        Map.entry(Material.ACACIA_SAPLING, species(Material.ACACIA_LOG, TreeType.ACACIA)),
        Map.entry(Material.DARK_OAK_SAPLING, species(Material.DARK_OAK_LOG, TreeType.DARK_OAK)),
        Map.entry(Material.PALE_OAK_SAPLING, species(Material.PALE_OAK_LOG, TreeType.PALE_OAK, TreeType.PALE_OAK_CREAKING)),
        Map.entry(Material.CHERRY_SAPLING, species(Material.CHERRY_LOG, TreeType.CHERRY)),
        Map.entry(Material.MANGROVE_PROPAGULE, new Species(Set.of(TreeType.MANGROVE, TreeType.TALL_MANGROVE),
            Set.of(Material.MANGROVE_LOG, Material.MANGROVE_ROOTS, Material.MUDDY_MANGROVE_ROOTS))),
        Map.entry(Material.AZALEA, species(Material.OAK_LOG, TreeType.AZALEA)),
        Map.entry(Material.FLOWERING_AZALEA, species(Material.OAK_LOG, TreeType.AZALEA)),
        Map.entry(Material.CRIMSON_FUNGUS, species(Material.CRIMSON_STEM, TreeType.CRIMSON_FUNGUS)),
        Map.entry(Material.WARPED_FUNGUS, species(Material.WARPED_STEM, TreeType.WARPED_FUNGUS))
    );

    private ChopblockGrowth() {}

    private static Species species(Material wood, TreeType... forms) {
        return new Species(Set.of(forms), Set.of(wood));
    }

    static boolean matches(Material seed, TreeType form) {
        return planting(seed) && SPECIES.get(seed).forms().contains(form);
    }

    static boolean mushroom(Material type) {
        return type == Material.RED_MUSHROOM || type == Material.BROWN_MUSHROOM;
    }

    static Material yieldType(Material block) {
        if (block == Material.RED_MUSHROOM_BLOCK) return Material.RED_MUSHROOM;
        if (block == Material.BROWN_MUSHROOM_BLOCK) return Material.BROWN_MUSHROOM;
        return block;
    }

    static boolean planting(Material material) {
        return material != null && SPECIES.containsKey(material);
    }

    static boolean vacant(Material seed, Material type) {
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR
            || seed == Material.MANGROVE_PROPAGULE && type == Material.WATER;
    }

    static boolean soil(Material seed, Material soil) {
        if (mushroom(seed)) return soil == Material.PODZOL || soil == Material.MYCELIUM
            || soil == Material.CRIMSON_NYLIUM || soil == Material.WARPED_NYLIUM
            || soil == Material.GRASS_BLOCK || soil == Material.DIRT || soil == Material.COARSE_DIRT
            || soil == Material.ROOTED_DIRT || soil == Material.MOSS_BLOCK;
        if (seed == Material.CRIMSON_FUNGUS) return soil == Material.CRIMSON_NYLIUM;
        if (seed == Material.WARPED_FUNGUS) return soil == Material.WARPED_NYLIUM;
        return switch (soil) {
            case GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, ROOTED_DIRT, MYCELIUM,
                MOSS_BLOCK, PALE_MOSS_BLOCK, MUD, MUDDY_MANGROVE_ROOTS -> true;
            case CLAY -> seed == Material.MANGROVE_PROPAGULE;
            default -> false;
        };
    }

    static boolean foliage(Material seed, Material type) {
        if (!planting(seed) || !type.name().endsWith("_LEAVES")) return false;
        if (seed == Material.AZALEA || seed == Material.FLOWERING_AZALEA)
            return type == Material.AZALEA_LEAVES || type == Material.FLOWERING_AZALEA_LEAVES;
        return type.name().equals(seed.name().replace("_SAPLING", "").replace("_PROPAGULE", "") + "_LEAVES");
    }

    static boolean twoByTwo(Material material) {
        return material == Material.DARK_OAK_SAPLING || material == Material.PALE_OAK_SAPLING;
    }

    static boolean twoByTwo(StructureGrowEvent event) {
        if (GiantTrees.species(event.getLocation().getBlock().getType()) != null) {
            var origin = event.getLocation().getBlock();
            var log = GiantTrees.species(origin.getType()).log();
            return event.getBlocks().stream().filter(b -> b.getY() == origin.getY() && b.getType() == log).count() == 4;
        }
        return switch (event.getSpecies()) {
            case DARK_OAK, PALE_OAK, PALE_OAK_CREAKING, JUNGLE, MEGA_REDWOOD, MEGA_PINE -> true;
            default -> false;
        };
    }

    /** Call during the growth event, before the server applies the proposed block states. */
    static List<BlockState> wood(StructureGrowEvent event, Material sapling) {
        if (event.isCancelled() || !planting(sapling)) return List.of();
        var species = SPECIES.get(sapling);
        if (!species.forms().contains(event.getSpecies())) return List.of();

        var origin = event.getLocation();
        var selected = new ArrayList<BlockState>();
        for (var state : event.getBlocks()) {
            boolean leaf = foliage(sapling, state.getType());
            if (leaf) {
                if (!(state.getBlockData() instanceof org.bukkit.block.data.type.Leaves leaves)
                    || leaves.isPersistent() || state.getBlock().getType().name().endsWith("_LEAVES")) continue;
            } else if (!species.wood().contains(state.getType())) continue;
            long dx = (long) state.getX() - origin.getBlockX();
            long dy = (long) state.getY() - origin.getBlockY();
            long dz = (long) state.getZ() - origin.getBlockZ();
            if (!event.getWorld().equals(state.getWorld()) || Math.abs(dx) > HORIZONTAL || Math.abs(dz) > HORIZONTAL
                || dx * dx + dz * dz > HORIZONTAL * HORIZONTAL || dy < -BELOW || dy > ABOVE) return List.of();
            var previous = state.getBlock().getType();
            if (mushroom(sapling) ? vacant(sapling, previous) || previous == sapling : !alreadyWood(previous))
                selected.add(state);
        }
        return List.copyOf(selected);
    }

    private static boolean alreadyWood(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM") || name.endsWith("_HYPHAE")
            || material == Material.MANGROVE_ROOTS || material == Material.MUDDY_MANGROVE_ROOTS;
    }
}
