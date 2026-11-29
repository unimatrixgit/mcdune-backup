package com.example.duneterrain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HighlandSietchesTest {
    @Test void everyDefaultHighlandHasThreeDistinctSpacedCavesInsideItsFootprint() {
        for(int cx=-10;cx<=10;cx++)for(int cz=-10;cz<=10;cz++) {
            long seed=RockPlateaus.formationSeed(cx,cz);
            var shape=RockPlateaus.shape(seed,RockPlateaus.centerX(cx,300,500),RockPlateaus.centerZ(cz,300,500),RockPlateaus.radius(seed,45,55),.02);
            var sites=HighlandSietches.sites(shape,3,3);assertEquals(3,sites.size(),"region "+cx+","+cz);
            assertEquals(sites,HighlandSietches.sites(shape,3,3));
            assertEquals(3,sites.stream().map(HighlandSietches.Site::cacheId).distinct().count());
            for(var a:sites){assertTrue(shape.depth(a.x(),a.z())>=.25);for(var b:sites)if(a!=b){int dx=a.x()-b.x(),dz=a.z()-b.z();assertTrue(dx*dx+dz*dz>=676);}}
        }
    }
}
