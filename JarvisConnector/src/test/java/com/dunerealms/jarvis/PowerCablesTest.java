package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PowerCablesTest {
    @Test
    void transformerCanStorePowerAndRelayItOnTheSamePath() {
        var line = new Line();
        var battery = line.put(0, Material.FURNACE);
        var transformer = line.put(1, Material.BARREL);
        var solar = line.put(2, Material.DAYLIGHT_DETECTOR);
        var endpoints = java.util.Set.of(transformer, solar);
        assertEquals(endpoints, PowerCables.endpoints(battery, BlockFace.UP, transformer::equals, endpoints::contains));
    }

    @Test
    void copperSegmentsReachTwentyBarsAndTransformerStartsAnotherSegment() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Material.getMaterial("COPPER_BARS") != null);
        var line = new Line();
        var battery = line.put(0, Material.FURNACE);
        for (int x = 1; x <= 20; x++) line.put(x, Material.getMaterial("COPPER_BARS"));
        var endpoint = line.put(22, Material.DAYLIGHT_DETECTOR);
        line.put(21, Material.getMaterial("WAXED_OXIDIZED_COPPER_BARS"));
        assertTrue(PowerCables.endpoints(battery, BlockFace.UP, block -> false, endpoint::equals).isEmpty());

        var transformer = line.put(21, Material.BARREL);
        assertEquals(java.util.Set.of(endpoint),
            PowerCables.endpoints(battery, BlockFace.UP, transformer::equals, endpoint::equals));
    }

    @Test
    void ironBarsDoNotCarryPowerAndUnloadedChunksAreSkipped() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Material.getMaterial("COPPER_BARS") != null);
        var line = new Line();
        var battery = line.put(14, Material.FURNACE);
        var endpoint = line.put(16, Material.DAYLIGHT_DETECTOR);
        line.put(15, Material.IRON_BARS);
        assertTrue(PowerCables.endpoints(battery, BlockFace.UP, block -> false, endpoint::equals).isEmpty());
        line.put(15, Material.getMaterial("COPPER_BARS"));
        when(line.world.isChunkLoaded(1, 0)).thenReturn(false);
        assertTrue(PowerCables.endpoints(battery, BlockFace.UP, block -> false, endpoint::equals).isEmpty());
    }

    private record Pos(int x, int y, int z) {
        Pos step(BlockFace face) { return new Pos(x + face.getModX(), y + face.getModY(), z + face.getModZ()); }
    }

    private static final class Line {
        final World world = mock(World.class);
        private final Map<Pos, Block> blocks = new HashMap<>();

        Line() { when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true); }

        Block put(int x, Material material) {
            var block = at(new Pos(x, 0, 0));
            when(block.getType()).thenReturn(material);
            return block;
        }

        private Block at(Pos at) {
            return blocks.computeIfAbsent(at, key -> {
                var block = mock(Block.class);
                when(block.getType()).thenReturn(Material.AIR);
                when(block.getX()).thenReturn(key.x());
                when(block.getZ()).thenReturn(key.z());
                when(block.getWorld()).thenReturn(world);
                when(block.getRelative(any(BlockFace.class))).thenAnswer(call -> at(key.step(call.getArgument(0))));
                return block;
            });
        }
    }
}
