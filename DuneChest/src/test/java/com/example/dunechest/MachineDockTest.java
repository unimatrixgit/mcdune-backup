package com.example.dunechest;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MachineDockTest {
    @Test void storageRotatesWithWorkDirection() {
        var directions = new BlockFace[]{BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST};
        for(int i=0;i<4;i++){
            assertEquals(directions[(i+3)%4],MachineDock.side(directions[i],false));
            assertEquals(directions[(i+1)%4],MachineDock.side(directions[i],true));
        }
    }
}
