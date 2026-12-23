package com.example.duneterrain;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PlanetReliefTest {
    @Test void shieldWallSurroundsTheOriginalSpawnBasin() {
        assertEquals(RockPlateaus.terrain(160,-100,.02),RockPlateaus.dunes(160,-100,.02));
        for (int angle=0;angle<360;angle+=5) {
            double peak=0, previous=0;
            for (int r=2000;r<=2900;r++) {
                double x=r*Math.cos(Math.toRadians(angle)), z=r*Math.sin(Math.toRadians(angle));
                double n=RockPlateaus.dunes(x,z,.02);
                if (r>2000) assertTrue(Math.abs(n-previous)<.3);
                previous=n;
                peak=Math.max(peak,n);
            }
            assertTrue(peak>3.7);
        }
    }

    @Test void faultCutsStayAboveDeepOreLayers() {
        int bottom=320,top=0;
        for(int x=-5000;x<=5000;x+=16) for(int z=-5000;z<=5000;z+=48) {
            int h=SalusaTerrain.height(884711,x,z);
            bottom=Math.min(bottom,h);
            top=Math.max(top,h);
        }
        assertTrue(bottom>3 && bottom<44 && top>134);
    }
}
