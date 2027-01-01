package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Arrakis-only seams. Chunk provenance keeps imported gold ore ordinary. */
final class DeepSpice implements Listener {
    private static final NamespacedKey KEY = new NamespacedKey("dunerealms","deep_spice");
    private static final Material ORE = Material.DEEPSLATE_GOLD_ORE;
    static void start(Plugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new DeepSpice(),plugin);
    }

    static int height(int minY, double roll) {
        return OreHeights.choose(Material.DIAMOND_ORE,minY+1,16,roll);
    }

    private static int pos(Block b) {
        return (b.getY()<<8) | ((b.getX()&15)<<4) | (b.getZ()&15);
    }

    @EventHandler public void populate(ChunkPopulateEvent e) {
        World w=e.getWorld();
        if (!"arrakis".equals(w.getName()) || w.getEnvironment()!=World.Environment.NORMAL) return;
        Chunk c=e.getChunk();
        var data=c.getPersistentDataContainer();
        if (data.has(KEY)) return;
        Random r=new Random(w.getSeed() ^ 341873128712L*c.getX() ^ 132897987541L*c.getZ() ^ 0x5350494345L);
        int[] positions=new int[10];
        int n=0;
        for(int i=0;i<2;i++) {
            int x=1+r.nextInt(14), z=1+r.nextInt(14), y=height(w.getMinHeight(),r.nextDouble());
            for(int j=0;j<5;j++) {
                int level=Math.clamp(y+r.nextInt(3)-1,w.getMinHeight()+1,16);
                Block b=c.getBlock(x+r.nextInt(3)-1,level,z+r.nextInt(3)-1);
                if (b.getType()!=Material.STONE && b.getType()!=Material.DEEPSLATE && b.getType()!=Material.TUFF) continue;
                b.setType(ORE,false);
                positions[n++]=pos(b);
            }
        }
        if(n>0)data.set(KEY,PersistentDataType.INTEGER_ARRAY,Arrays.copyOf(positions,n));
    }

    private static boolean marked(Block b, boolean remove) {
        if(!"arrakis".equals(b.getWorld().getName()) || b.getY()>16)return false;
        var data=b.getChunk().getPersistentDataContainer();
        int[] keys=data.get(KEY,PersistentDataType.INTEGER_ARRAY);
        if(keys==null)return false;
        for(int i=0;i<keys.length;i++) if(keys[i]==pos(b)) {
            if(remove) {
                keys[i]=keys[keys.length-1];
                if(keys.length==1)data.remove(KEY);
                else data.set(KEY,PersistentDataType.INTEGER_ARRAY,Arrays.copyOf(keys,keys.length-1));
            }
            return true;
        }
        return false;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void place(BlockPlaceEvent e) {
        if(e.getBlockPlaced().getType()==ORE)marked(e.getBlockPlaced(),true);
    }
    private static boolean protectedOre(Block b) {return b.getType()==ORE && marked(b,false);}
    @EventHandler(ignoreCancelled=true) public void push(BlockPistonExtendEvent e) {
        if(e.getBlocks().stream().anyMatch(DeepSpice::protectedOre))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void pull(BlockPistonRetractEvent e) {
        if(e.getBlocks().stream().anyMatch(DeepSpice::protectedOre))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void blast(BlockExplodeEvent e){e.blockList().removeIf(DeepSpice::protectedOre);}
    @EventHandler(ignoreCancelled=true) public void blastEntity(org.bukkit.event.entity.EntityExplodeEvent e){e.blockList().removeIf(DeepSpice::protectedOre);}

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void mine(BlockDropItemEvent e) {
        if(e.getBlockState().getType()!=ORE || !marked(e.getBlock(),true))return;
        if(e.getItems().isEmpty() || e.getPlayer().getGameMode()==GameMode.CREATIVE){e.getItems().clear();return;}
        var core=Bukkit.getPluginManager().getPlugin("DuneCore");
        try {
            if(core==null || !core.isEnabled())throw new IllegalStateException("Missing DuneCore");
            var spice=(ItemStack)core.getClass().getMethod("createMinedSpice",Player.class,int.class,Location.class)
                    .invoke(core,e.getPlayer(),1,e.getBlock().getLocation());
            e.getItems().get(0).setItemStack(spice);
            e.getItems().subList(1,e.getItems().size()).clear();
        } catch(ReflectiveOperationException | RuntimeException ex) {
            e.getItems().clear();
            Bukkit.getLogger().severe("Arrakis deep spice drop failed: "+ex);
        }
    }
}