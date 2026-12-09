package com.example.duneterrain;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.type.CreakingHeart;
import org.bukkit.generator.ChunkGenerator.ChunkData;

final class RetainedCreakingTree {
    private RetainedCreakingTree() {}
    static void place(ChunkData data, int x, int h, int z, long seed, int gx, int gz, Biome biome, Material log) {
        if (biome != Biome.PALE_GARDEN || log != Material.PALE_OAK_LOG) return;
        long key = seed ^ gx * 0x9e3779b97f4a7c15L ^ gz * 0xc2b2ae3d27d4eb4fL;
        if (mix(key) % 4 != 0) return;
        var heart = (CreakingHeart) Material.CREAKING_HEART.createBlockData();
        heart.setAxis(Axis.Y);
        heart.setNatural(true);
        data.setBlock(x, h + 2, z, heart);
    }
    private static long mix(long v) {
        v = (v ^ (v >>> 30)) * 0xbf58476d1ce4e5b9L;
        v = (v ^ (v >>> 27)) * 0x94d049bb133111ebL;
        return v ^ (v >>> 31);
    }
}
