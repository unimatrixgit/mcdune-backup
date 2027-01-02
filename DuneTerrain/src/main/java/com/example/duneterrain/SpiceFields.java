package com.example.duneterrain;

import java.util.Random;
import org.bukkit.*;
import org.bukkit.generator.*;

final class SpiceFields extends BlockPopulator {
    final int cap;
    final int[] spacing=new int[3];
    final boolean[] enabled=new boolean[3];

    SpiceFields(DuneTerrain plugin) {
        var ess=Bukkit.getPluginManager().getPlugin("DuneEss");
        cap=limit(ess==null?0:ess.getConfig().getInt("currency.spice-price",15));
        var config=plugin.getConfig();
        for(var tier:SietchLayout.Tier.values()){
            String path="sietches."+tier.key()+".";
            spacing[tier.ordinal()]=Math.max(128,config.getInt(path+"spacing",tier.spacing));
            enabled[tier.ordinal()]=config.getBoolean("sietches.enabled",true)&&config.getBoolean(path+"enabled",true);
        }
    }

    static int limit(int price){return price<=0?0:(int)Math.min(74,10000/(9L*price));}

    boolean field(long seed,int x,int z){
        boolean candidate=DenseSpice.mix(seed^x*341873128712L^z*132897987541L)%65536==0;
        for(var tier:SietchLayout.Tier.values()){
            if(!enabled[tier.ordinal()])continue;
            int n=spacing[tier.ordinal()];
            int u=Math.floorDiv(x*16+8,n),v=Math.floorDiv(z*16+8,n);
            for(int i=u-1;i<=u+1;i++)for(int k=v-1;k<=v+1;k++){
                var a=SietchLayout.cellAnchor(tier,n,i,k);
                int dx=x-(a.x()>>4), dz=z-(a.z()>>4);
                if(Math.abs(dx)<=2&&Math.abs(dz)<=2)return false;
                if(Math.max(Math.abs(dx),Math.abs(dz))>6)continue;
                long hash=DenseSpice.mix(a.id()^seed^tier.salt);
                if((hash&7)!=0)continue;
                int offset=4+(int)((hash>>>4)%3);
                if((hash&64)!=0)offset=-offset;
                int side=(int)((hash>>>9)%7)-3;
                if(((hash&128)==0?dx==offset&&dz==side:dz==offset&&dx==side)
                   && SietchLayout.clear(tier,a,t->spacing[t.ordinal()]))candidate=true;
            }
        }
        return candidate;
    }

    @Override public void populate(WorldInfo world,Random ignored,int x,int z,LimitedRegion area){
        if(cap==0||!"arrakis".equals(world.getName())||!field(world.getSeed(),x,z))return;
        Random r=new Random(world.getSeed()^x*341873128712L^z*132897987541L);
        int target=Math.min(cap,28+r.nextInt(47));
        var spots=new java.util.ArrayList<int[]>();
        for(int i=-6;i<=6;i++)for(int k=-5;k<=5;k++){
            if(i*i+1.55*k*k>28+r.nextInt(11))continue;
            int a=x*16+8+i,b=z*16+8+k;
            int h=area.getHighestBlockYAt(a,b,HeightMap.WORLD_SURFACE);
            if(area.getType(a,h,b)==Material.SAND&&area.getType(a,h-1,b)==Material.SAND)
                spots.add(new int[]{a,h,b});
        }
        java.util.Collections.shuffle(spots,r);
        for(int i=0;i<spots.size();i++){
            int[] p=spots.get(i);
            area.setType(p[0],p[1],p[2],i<target?Material.DRIED_KELP_BLOCK:Material.RED_SAND);
        }
    }
}
