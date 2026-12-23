package com.example.duneterrain;
import static org.junit.jupiter.api.Assertions.*;import org.junit.jupiter.api.Test;
class StarterRepairDropsTest {
 @Test void onlyTheFourSelectedNativeWorldMobPairsDropParts(){assertEquals("starter-tool-fitting-v1",StarterRepairDrops.drop("caladan","DROWNED"));assertEquals("starter-binding-patch-v1",StarterRepairDrops.drop("kaitain","COW"));assertEquals("starter-calibration-piece-v1",StarterRepairDrops.drop("giedi_prime","PIGLIN"));assertEquals("starter-calibration-piece-v1",StarterRepairDrops.drop("giedi_prime_nether","PIGLIN"));assertEquals("starter-repair-plate-v1",StarterRepairDrops.drop("sigma_draconis_iv","SKELETON"));for(String world:new String[]{"arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv"})assertNull(StarterRepairDrops.drop(world,"PLAYER"));assertNull(StarterRepairDrops.drop("arrakis","DROWNED"));assertNull(StarterRepairDrops.drop("caladan","PIGLIN"));}
}
