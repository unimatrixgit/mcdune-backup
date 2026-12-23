package com.example.dunechest;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class TreeRefreshTest {
    @Test void sendOnlyCurrentTreeBlocksInVisibleChunks() {
        var world=mock(World.class);
        var chunk=mock(Chunk.class);
        var visible=mock(Player.class);
        var hidden=mock(Player.class);
        when(chunk.getPlayersSeeingChunk()).thenReturn(List.of(visible,hidden));
        when(visible.isChunkSent(chunk)).thenReturn(true);
        var log=mock(Block.class);
        var gone=mock(Block.class);
        var unloaded=mock(Block.class);
        for (var b: List.of(log,gone,unloaded)) when(b.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0,0)).thenReturn(true);
        when(unloaded.getX()).thenReturn(32);
        when(log.getChunk()).thenReturn(chunk);
        when(log.getType()).thenReturn(Material.OAK_LOG);
        when(gone.getType()).thenReturn(Material.AIR);
        var state=mock(BlockState.class);
        when(log.getState()).thenReturn(state);
        GiantTrees.refresh(List.of(log,gone,unloaded));
        verify(visible).sendBlockChanges(List.of(state));
        verify(hidden,never()).sendBlockChanges(anyCollection());
        verify(unloaded,never()).getChunk();
        verify(gone,never()).getState();
    }
    @Test void allFiveOutletDirections() {
        for(var face:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST,BlockFace.DOWN))
            assertTrue(StorageModule.outlet(face).toUpperCase(java.util.Locale.ROOT).contains(face.name()));
    }
}
