package com.example.duneterrain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BrushableBlock;
import org.bukkit.block.TileState;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.loot.LootTable;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

/** Buried native Trail Ruins pieces attached only to a successful abandoned village. */
final class ArrakisTrailRuins {
    private static final String PREFIX = "trail_ruins/";
    private static final int CAP_DEPTH = 8;
    private static final int COMMON_PER_PIECE = 6;
    private static final int RARE_PER_PIECE = 3;
    private static final List<Piece> PIECES = List.of(
        new Piece("tower/tower_1", -2, -2),
        new Piece("buildings/one_room_1", -9, -3),
        new Piece("buildings/one_room_2", 3, -3));

    private record Piece(String name, int dx, int dz) {}
    private record Placed(Structure structure, int x, int y, int z, int width, int height, int depth) {}
    private record Position(int x, int y, int z) {}

    private final List<Structure> templates;
    private final LootTable common;
    private final LootTable rare;

    ArrakisTrailRuins() {
        var manager = Bukkit.getStructureManager();
        var loaded = new ArrayList<Structure>();
        for (var piece : PIECES) {
            var template = manager.loadStructure(NamespacedKey.minecraft(PREFIX + piece.name()), false);
            if (template == null || template.getPaletteCount() == 0) break;
            loaded.add(template);
        }
        templates = List.copyOf(loaded);
        common = Bukkit.getLootTable(NamespacedKey.minecraft("archaeology/trail_ruins_common"));
        rare = Bukkit.getLootTable(NamespacedKey.minecraft("archaeology/trail_ruins_rare"));
    }

    boolean available() {
        return templates.size() == PIECES.size() && common != null && rare != null;
    }

    boolean place(LimitedRegion region, int x, int surface, int z, int minY, long seed) {
        if (!available()) return false;
        int tallest = templates.stream().mapToInt(template -> template.getSize().getBlockY()).max().orElseThrow();
        int bottom = surface - CAP_DEPTH - tallest;
        if (bottom <= minY) return false;

        var planned = new ArrayList<Placed>();
        for (int i = 0; i < templates.size(); i++) {
            var piece = PIECES.get(i);
            var template = templates.get(i);
            var size = template.getSize();
            int left = x + piece.dx(), front = z + piece.dz();
            int width = size.getBlockX(), height = size.getBlockY(), depth = size.getBlockZ();
            if (width <= 0 || depth <= 0 || height <= 0 || width > 16 || depth > 16 || height > 24
                || !region.isInRegion(left, bottom - 1, front)
                || !region.isInRegion(left + width - 1, bottom + height - 1, front + depth - 1)) return false;
            planned.add(new Placed(template, left, bottom, front, width, height, depth));
        }
        for (var piece : planned) {
            for (int dx = 0; dx < piece.width(); dx++) for (int dz = 0; dz < piece.depth(); dz++) {
                if (region.getHighestBlockYAt(piece.x() + dx, piece.z() + dz) < bottom + piece.height() + 2) return false;
                for (int dy = 0; dy < piece.height(); dy++) {
                    if (region.getBlockState(piece.x() + dx, bottom + dy, piece.z() + dz) instanceof TileState) return false;
                }
            }
        }

        var random = new Random(seed);
        for (var piece : planned) {
            piece.structure().place(region, new BlockVector(piece.x(), piece.y(), piece.z()), false,
                StructureRotation.NONE, Mirror.NONE, 0, 1, random);
            addArchaeology(region, piece, random);
        }
        return true;
    }

    private void addArchaeology(LimitedRegion region, Placed piece, Random random) {
        var gravel = new ArrayList<Position>();
        for (int dx = 0; dx < piece.width(); dx++) for (int dy = 0; dy < piece.height(); dy++)
            for (int dz = 0; dz < piece.depth(); dz++) {
                int x = piece.x() + dx, y = piece.y() + dy, z = piece.z() + dz;
                Material type = region.getType(x, y, z);
                if (type == Material.JIGSAW || type == Material.STRUCTURE_BLOCK) {
                    region.setType(x, y, z, Material.COBBLESTONE);
                } else if (type == Material.GRAVEL && region.getType(x, y - 1, z).isSolid()) {
                    gravel.add(new Position(x, y, z));
                }
            }
        Collections.shuffle(gravel, random);
        for (int i = 0; i < Math.min(gravel.size(), RARE_PER_PIECE + COMMON_PER_PIECE); i++) {
            var at = gravel.get(i);
            region.setType(at.x(), at.y(), at.z(), Material.SUSPICIOUS_GRAVEL);
            if (!(region.getBlockState(at.x(), at.y(), at.z()) instanceof BrushableBlock state)) {
                region.setType(at.x(), at.y(), at.z(), Material.GRAVEL);
                continue;
            }
            state.setLootTable(i < RARE_PER_PIECE ? rare : common);
            state.setSeed(random.nextLong());
            region.setBlockState(at.x(), at.y(), at.z(), state);
        }
    }
}
