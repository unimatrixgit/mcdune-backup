package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.data.Orientable;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;

final class TinMigration implements Listener {
    private static final Set<String> WORLDS = Set.of("arrakis","caladan","giedi_prime","kaitain","sigma_draconis_iv");
    private final NamespacedKey done = new NamespacedKey("duneterrain","tin_split_v1");
    private final Set<Chunk> pending = new LinkedHashSet<>();

    TinMigration(DuneTerrain plugin) {
        Bukkit.getPluginManager().registerEvents(this,plugin);
        for (World w : Bukkit.getWorlds()) if (eligible(w))
            for (Chunk c : w.getLoadedChunks()) enqueue(c);
        Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1L,1L);
    }

    static Orientable ore() {
        var data = (Orientable) Material.INFESTED_DEEPSLATE.createBlockData();
        data.setAxis(Axis.X);
        return data;
    }

    private boolean eligible(World w) {
        return w.getEnvironment()==World.Environment.NORMAL && WORLDS.contains(w.getName());
    }

    @EventHandler public void load(ChunkLoadEvent e) {
        if (!eligible(e.getWorld())) return;
        if (e.isNewChunk()) mark(e.getChunk());
        else enqueue(e.getChunk());
    }

    private void mark(Chunk c) {
        c.getPersistentDataContainer().set(done,PersistentDataType.BYTE,(byte)1);
    }

    private void enqueue(Chunk c) {
        if (!c.getPersistentDataContainer().has(done)) pending.add(c);
    }

    private void tick() {
        for (int n=0;n<8 && !pending.isEmpty();n++) {
            var it=pending.iterator();
            Chunk c=it.next();
            it.remove();
            if (!c.isLoaded()) continue;
            if (!c.contains(Material.GILDED_BLACKSTONE.createBlockData())) { mark(c); continue; }
            var snapshot=c.getChunkSnapshot(false,false,false);
            int min=c.getWorld().getMinHeight(), max=Math.min(17,c.getWorld().getMaxHeight()-2);
            for (int y=min+1;y<=max;y++) for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
                if (snapshot.getBlockType(x,y,z)!=Material.GILDED_BLACKSTONE) continue;
                int rock=0;
                for (var face : FACES) {
                    int u=x+face.getModX(),v=z+face.getModZ();
                    if (u<0 || u>15 || v<0 || v>15) continue;
                    Material type=snapshot.getBlockType(u,y+face.getModY(),v);
                    if (type==Material.DEEPSLATE || type==Material.TUFF) rock++;
                }
                if (rock>=2 && c.getBlock(x,y,z).getType()==Material.GILDED_BLACKSTONE)
                    c.getBlock(x,y,z).setBlockData(ore(),false);
            }
            mark(c);
            return;
        }
    }

    private static final org.bukkit.block.BlockFace[] FACES = {
        org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
        org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.EAST,
        org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN
    };
}
