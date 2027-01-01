package com.example.duneterrain;

import org.bukkit.*;
import org.bukkit.block.Chest;
import org.bukkit.entity.Villager;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.generator.*;
import java.util.*;

/** Rare settlements built from vanilla desert homes. */
final class DesertVillages extends BlockPopulator {
    static final int MIN_SPACING = 7500;
    static final NamespacedKey RESIDENT = new NamespacedKey("dunerealms", "desert-village");
    private final DuneTerrain plugin;
    private final List<List<org.bukkit.block.BlockState>> houses = new ArrayList<>();
    DesertVillages(DuneTerrain plugin) {
        this.plugin=plugin;
        for (int id : new int[]{3,4,5,8}) {
            var key = NamespacedKey.minecraft("village/desert/houses/desert_small_house_" + id);
            var house = Bukkit.getStructureManager().loadStructure(key);
            if (house == null || house.getPalettes().isEmpty()) {
                plugin.getLogger().warning("Missing desert village template " + key);
                houses.clear();
                return;
            }
            houses.add(List.copyOf(house.getPalettes().get(0).getBlocks()));
        }
    }

    static int center(long seed,int coordinate,int spacing,boolean east) {
        // Fixed seed offset per axis keeps neighboring centers at least spacing apart.
        int offset = Math.floorMod(DenseSpice.mix(seed ^ (east ? 31L : 73L)), spacing);
        return Math.floorDiv(coordinate-offset+spacing/2,spacing)*spacing+offset;
    }
    @Override public void populate(WorldInfo world,Random random,int cx,int cz,LimitedRegion r) {
        if(!world.getName().equalsIgnoreCase("arrakis")||!plugin.getConfig().getBoolean("desert-villages.enabled",true))return;
        int spacing=Math.max(MIN_SPACING,plugin.getConfig().getInt("desert-villages.spacing",MIN_SPACING));
        // A complete village fits inside one chunk's population buffer. Only the anchor chunk builds it.
        if (houses.size()!=4) return;
        int x=center(world.getSeed(),cx*16+8,spacing,true);
        int z=center(world.getSeed(),cz*16+8,spacing,false);
        if(Math.floorDiv(x,16)!=cx||Math.floorDiv(z,16)!=cz)return;
        if (nearFortPair(world.getSeed(), cx, cz)) return;
        for(int dx=-16;dx<=16;dx+=8)for(int dz=-16;dz<=16;dz+=8)
            if(!r.isInRegion(x+dx,world.getMinHeight()+1,z+dz))return;
        int y=surfaceY(r,x,z);
        if(y+7>=world.getMaxHeight())return;
        // Avoid mountains and existing rich fields rather than bulldozing their terrain.
        for(int dx=-16;dx<=16;dx+=8)for(int dz=-16;dz<=16;dz+=8)
            {
                int surfaceY = surfaceY(r,x+dx,z+dz);
                Material surface = r.getType(x+dx,surfaceY,z+dz);
                if (Math.abs(surfaceY-y)>8 || (surface!=Material.SAND && surface!=Material.RED_SAND)) return;
            }
        for(int dx=-15;dx<=15;dx++)for(int dz=-15;dz<=15;dz++) {
            int ground=surfaceY(r,x+dx,z+dz);
            for(int h=Math.min(ground,y);h<=y;h++)r.setType(x+dx,h,z+dz,Material.SANDSTONE);
            for(int h=y+1;h<=Math.max(ground,y+6);h++)r.setType(x+dx,h,z+dz,Material.AIR);
            r.setType(x+dx,y,z+dz,Math.abs(dx)<=2||Math.abs(dz)<=2?Material.CUT_SANDSTONE:Material.SAND);
        }
        int index=0;
        for(int oz:new int[]{-10,5})for(int ox:new int[]{-9,5}) {
            for (var block : houses.get(index++)) {
                Material type=block.getType();
                if (type==Material.STRUCTURE_VOID || type==Material.AIR) continue;
                int bx=x+ox+block.getX(), by=y+block.getY(), bz=z+oz+block.getZ();
                if(type==Material.JIGSAW) {
                    if(by==y) r.setType(bx,by,bz,Material.SMOOTH_SANDSTONE);
                    continue;
                }
                r.setBlockData(bx,by,bz,block.getBlockData());
                if (type==Material.CHEST && r.getBlockState(bx,by,bz) instanceof Chest chest) {
                    chest.setLootTable(Bukkit.getLootTable(NamespacedKey.minecraft("chests/village/village_desert_house")));
                    chest.setSeed(DenseSpice.mix(world.getSeed()^bx*31L^bz));
                    chest.update(true,false);
                }
            }
            int front=z+(oz<0?-3:3);
            r.setType(x+ox, y+1, front, index%2==0?Material.BLAST_FURNACE:Material.CARTOGRAPHY_TABLE);
            Location residentAt = new Location(r.getWorld(), x+ox+2.5, y+1, front+.5);
            r.spawn(residentAt, Villager.class, SpawnReason.CUSTOM, villager -> {
                villager.setVillagerType(Villager.Type.DESERT);
                villager.setAdult();
                villager.setPersistent(true);
                villager.setRemoveWhenFarAway(false);
                villager.getPersistentDataContainer().set(RESIDENT, PersistentDataType.STRING, x+","+z);
            });
        }
    }
    private static int surfaceY(LimitedRegion region, int x, int z) {
        int y = region.getHighestBlockYAt(x, z);
        if (!region.isInRegion(x, y, z)) return y-1;
        Material type = region.getType(x, y, z);
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR ? y-1 : y;
    }

    private boolean nearFortPair(long seed, int cx, int cz) {
        var config = plugin.getConfig();
        if (!config.getBoolean("harkonnen-fortress.enabled", true)) return false;
        int spacing = HarkonnenFortress.spacing(config);
        int separation = HarkonnenFortress.separation(config);
        double frequency = HarkonnenFortress.frequency(config);
        for (int x = cx-3; x <= cx+3; x++) for (int z = cz-3; z <= cz+3; z++) {
            if (StructureGrid.outpost(seed, spacing, separation, frequency, x, z) != null
                || StructureGrid.village(seed, spacing, separation, frequency, x, z) != null) return true;
        }
        return false;
    }
}
