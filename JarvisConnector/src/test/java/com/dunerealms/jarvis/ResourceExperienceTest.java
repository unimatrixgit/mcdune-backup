package com.dunerealms.jarvis;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResourceExperienceTest {
    @Test void ores() {
        for (int roll : new int[]{1,2}) {
            int coal=ResourceExperience.reward(Material.COAL_ORE,0,roll);
            assertEquals(roll*3,coal);
            assertEquals(6*coal,ResourceExperience.reward(Material.ANCIENT_DEBRIS,0,roll));
            assertEquals(coal,ResourceExperience.reward(TinOre.CARRIER,0,roll));
            for(var ore:Material.values()) if(ore.name().endsWith("_ORE")) {
                assertTrue(ResourceExperience.reward(ore,0,roll)>0);
                assertEquals(12,ResourceExperience.reward(ore,4,roll));
            }
            assertEquals(0,ResourceExperience.reward(Material.STONE,0,roll));
        }
    }
    @Test void breeding() {
        for(int i=0;i<=7;i++) assertEquals(i*4,ResourceExperience.breeding(i));
        assertEquals(Integer.MAX_VALUE,ResourceExperience.breeding(Integer.MAX_VALUE));
    }
}
