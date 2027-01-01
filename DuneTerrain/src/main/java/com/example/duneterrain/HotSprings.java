package com.example.duneterrain;

import java.util.Random;
import org.bukkit.*;
import org.bukkit.generator.*;

/** One candidate per chunk lottery. All edits stay inside the generating chunk. */
final class HotSprings extends BlockPopulator {
    static boolean enabled(String name) {
        return name.equals("sigma_draconis_iv") || name.equals("giedi_prime");
    }

    static boolean candidate(long seed, int x, int z) {
        return Math.max(Math.abs(x),Math.abs(z)) > 12 &&
            new Random(seed ^ 341873128712L*x ^ 132897987541L*z ^ 0x535052494e47L).nextInt(320)==0;
    }

    @Override public void populate(WorldInfo world, Random random, int cx, int cz, LimitedRegion area) {
        if(!enabled(world.getName()) || !candidate(world.getSeed(),cx,cz)) return;
        int x=cx*16+8, z=cz*16+8;
        int y=area.getHighestBlockYAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if(y<world.getMinHeight()+5 || y>world.getMaxHeight()-7) return;
        for(int i=-6;i<=6;i++) for(int k=-6;k<=6;k++) {
            if(i*i+k*k>36) continue;
            int top=area.getHighestBlockYAt(x+i,z+k,HeightMap.WORLD_SURFACE);
            if(Math.abs(top-y)>2) return;
            Material m=area.getType(x+i,top,z+k);
            switch(m) {
                case STONE, GRASS_BLOCK, SNOW, SNOW_BLOCK, DIRT, COARSE_DIRT, PODZOL, GRAVEL,
                     DEEPSLATE, RED_SAND, TERRACOTTA, BASALT, MYCELIUM -> {}
                default -> {return;}
            }
        }
        Material sulfur=Material.matchMaterial("SULFUR");
        if(sulfur==null) return;
        boolean ordos=world.getName().equals("sigma_draconis_iv");
        var caves=ordos ? Registry.BIOME.get(NamespacedKey.minecraft("sulfur_caves")) : null;
        for(int i=-6;i<=6;i++) for(int k=-6;k<=6;k++) {
            int r=i*i+k*k, a=x+i,b=z+k;
            if(r>36) continue;
            boolean pool=(i+2)*(i+2)+k*k<=6;
            boolean lava=(i-3)*(i-3)+k*k<=2;
            boolean jet=i==-2 && k==0;
            for(int h=-3;h<=2;h++) {
                Material m=Material.BASALT;
                if(h>0) m=Material.AIR;
                else if(h==0) m=r>=26 ? Material.BASALT : r>=16 ? Material.CALCITE : sulfur;
                if(pool && h>=-1 && h<=0) m=Material.WATER;
                if(jet && h==-2) m=Material.SOUL_SAND;
                if(lava && h==0) m=Material.LAVA;
                if(h==1 && r>=30 && random.nextInt(4)==0) m=Material.BASALT;
                if(jet && (h==0 || h==-1)) area.setBlockData(a,y+h,b,Bukkit.createBlockData("minecraft:bubble_column[drag=false]"));
                else area.setType(a,y+h,b,m);
            }
            if(caves!=null && r<=16) for(int h=0;h<=4;h++) area.setBiome(a,y+h,b,caves);
        }
    }
}
