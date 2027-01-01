package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.bukkit.Material.*;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.Test;

class GiantTreesTest {
    @org.junit.jupiter.api.Test void mooshroomTrees(){
        for(int h=20;h<=28;h++){
            var tree=Mooshroom.tree(h,true);
            assertEquals(4,tree.stream().filter(c->c.y()==0).count());
            assertEquals(h-1,tree.stream().mapToInt(Mooshroom.Cell::y).max().orElseThrow());
            assertTrue(tree.stream().allMatch(c->c.distance()<=6));
        }
    }
    @Test void matchingPaletteAndSupportedCrown() {
        for (var seed : List.of(OAK_SAPLING, BIRCH_SAPLING, ACACIA_SAPLING, CHERRY_SAPLING, MANGROVE_PROPAGULE)) {
            var species = GiantTrees.species(seed);
            assertTrue(ChopblockGrowth.foliage(seed, species.leaves()));
            assertEquals(species.leaves().name().replace("_LEAVES", "_LOG"), species.log().name());
            for (int h = species.min(); h <= species.max(); h++) {
                var cells = GiantTrees.shape(h);
                var coords = new HashSet<List<Integer>>();
                assertEquals(4*h, cells.stream().filter(c -> c.distance()==0).count());
                assertTrue(cells.size() < 2048);
                for (var cell : cells) {
                    assertTrue(coords.add(List.of(cell.x(),cell.y(),cell.z())));
                    assertTrue(cell.distance() <= 6);
                    if (cell.distance()==0) {
                        assertTrue(cell.x()>=0 && cell.x()<=1 && cell.z()>=0 && cell.z()<=1);
                    } else {
                        assertTrue(cell.y()>0);
                        assertEquals(cell.distance(), Math.max(-cell.x(),cell.x()-1)
                            + Math.max(-cell.z(),cell.z()-1) + Math.max(0,cell.y()-h+1));
                    }
                }
            }
        }
        for (var seed : List.of(SPRUCE_SAPLING, JUNGLE_SAPLING, DARK_OAK_SAPLING, PALE_OAK_SAPLING, AZALEA))
            assertNull(GiantTrees.species(seed));
    }

    @Test void detectAllCornersAndRejectMixedSquares() {
        World world = mock(World.class);
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
        var grid = new Block[4][4];
        for (int x=0;x<4;x++) for (int z=0;z<4;z++) {
            int a=x,b=z;
            var at=grid[x][z]=mock(Block.class);
            when(at.getWorld()).thenReturn(world);
            when(at.getType()).thenReturn(x>0 && x<3 && z>0 && z<3 ? OAK_SAPLING : AIR);
            when(at.getRelative(anyInt(),eq(0),anyInt())).thenAnswer(call ->
                grid[a+(int)call.getArgument(0)][b+(int)call.getArgument(2)]);
        }
        for (int x=1;x<=2;x++) for (int z=1;z<=2;z++)
            assertSame(grid[1][1], GiantTrees.square(grid[x][z], OAK_SAPLING));
        when(grid[2][2].getType()).thenReturn(BIRCH_SAPLING);
        assertNull(GiantTrees.square(grid[1][1], OAK_SAPLING));
    }

    @Test void onlySaplingsAndSticksCanOverflow() {
        var stock = new Chopblock.Slots(mock(org.bukkit.inventory.Inventory.class));
        var cargo = new Chopblock.Slots(mock(org.bukkit.inventory.Inventory.class));
        for (var type : List.of(STICK, SPRUCE_SAPLING, MANGROVE_PROPAGULE, APPLE, OAK_LOG)) {
            var item = mock(org.bukkit.inventory.ItemStack.class);
            when(item.getType()).thenReturn(type);
            when(item.getAmount()).thenReturn(1);
            assertEquals(type != OAK_LOG && type != APPLE, Chopblock.routeLeafDrop(stock, cargo, item));
        }
    }
}
