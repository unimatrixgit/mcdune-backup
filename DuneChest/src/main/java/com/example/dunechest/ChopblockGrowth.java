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

    static boolean planting(Material material) {
        return material != null && SPECIES.containsKey(material);
    }

    static boolean twoByTwo(Material material) {
        return material == Material.DARK_OAK_SAPLING || material == Material.PALE_OAK_SAPLING;
    }

    static boolean twoByTwo(StructureGrowEvent event) {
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
            if (!species.wood().contains(state.getType())) continue;
            long dx = (long) state.getX() - origin.getBlockX();
            long dy = (long) state.getY() - origin.getBlockY();
            long dz = (long) state.getZ() - origin.getBlockZ();
            if (!event.getWorld().equals(state.getWorld()) || Math.abs(dx) > HORIZONTAL || Math.abs(dz) > HORIZONTAL
                || dx * dx + dz * dz > HORIZONTAL * HORIZONTAL || dy < -BELOW || dy > ABOVE) return List.of();
            if (!alreadyWood(state.getBlock().getType())) selected.add(state);
        }
        return List.copyOf(selected);
    }

    private static boolean alreadyWood(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM") || name.endsWith("_HYPHAE")
            || material == Material.MANGROVE_ROOTS || material == Material.MUDDY_MANGROVE_ROOTS;
    }
}
