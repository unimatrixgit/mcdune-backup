package com.dunerealms.jarvis;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.persistence.PersistentDataType;

final class NativeLeafDecay implements Listener {
    private static final BlockFace[] NEIGHBORS={BlockFace.UP,BlockFace.DOWN,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST};
    private static final int RADIUS=8, WIDTH=RADIUS*2+1, VOLUME=WIDTH*WIDTH*WIDTH;
    private static final NamespacedKey PLACED_LEAVES = new NamespacedKey("dunerealms","player_placed_leaves");
    private final LinkedHashSet<Block> logs=new LinkedHashSet<>();
    private final LinkedHashSet<Block> leaves=new LinkedHashSet<>();
    private final LinkedHashSet<Block> removedPlacements=new LinkedHashSet<>();
    private int offset;
    private record Search(Block block,int distance){}

    NativeLeafDecay(Plugin plugin) {
        Bukkit.getPluginManager().registerEvents(this,plugin);
        Bukkit.getScheduler().runTaskTimer(plugin,this::update,10,1);
    }

    private void removed(Block block){
        if(block.getWorld().getEnvironment()==World.Environment.THE_END)return;
        if(Tag.LOGS.isTagged(block.getType())&&logs.size()<128)logs.add(block);
        if(removedPlacements.size()<1024&&Tag.LEAVES.isTagged(block.getType())&&playerPlaced(block))
            removedPlacements.add(block);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void placed(BlockPlaceEvent event){
        Block block=event.getBlockPlaced();
        if(block.getWorld().getEnvironment()==World.Environment.THE_END)return;
        boolean placed=Tag.LEAVES.isTagged(block.getType());
        if(placed||Tag.LEAVES.isTagged(event.getBlockReplacedState().getType()))markPlacement(block,placed);
    }

    private static int position(Block block){
        return (block.getY()<<8)|((block.getZ()&15)<<4)|(block.getX()&15);
    }

    private static boolean playerPlaced(Block block){
        var data=block.getChunk().getPersistentDataContainer();
        int[] positions=data.get(PLACED_LEAVES,PersistentDataType.INTEGER_ARRAY);
        return positions!=null&&java.util.Arrays.binarySearch(positions,position(block))>=0;
    }

    private static void markPlacement(Block block,boolean placed){
        var data=block.getChunk().getPersistentDataContainer();
        int[] positions=data.getOrDefault(PLACED_LEAVES,PersistentDataType.INTEGER_ARRAY,new int[0]);
        int key=position(block),index=java.util.Arrays.binarySearch(positions,key);
        if(placed&&(index<0)){
            int[] next=java.util.Arrays.copyOf(positions,positions.length+1);
            int insertion=-index-1;
            System.arraycopy(positions,insertion,next,insertion+1,positions.length-insertion);
            next[insertion]=key;
            data.set(PLACED_LEAVES,PersistentDataType.INTEGER_ARRAY,next);
        }else if(!placed&&index>=0){
            if(positions.length==1){data.remove(PLACED_LEAVES);return;}
            int[] next=java.util.Arrays.copyOf(positions,positions.length-1);
            System.arraycopy(positions,index+1,next,index,positions.length-index-1);
            data.set(PLACED_LEAVES,PersistentDataType.INTEGER_ARRAY,next);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent event){removed(event.getBlock());}

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void burned(BlockBurnEvent event){removed(event.getBlock());}

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void explosion(EntityExplodeEvent event){event.blockList().forEach(this::removed);}

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void explosion(BlockExplodeEvent event){event.blockList().forEach(this::removed);}

    private void update(){
        for(int count=0;count<32&&!removedPlacements.isEmpty();count++){
            Block block=removedPlacements.removeFirst();
            if(loaded(block)&&!Tag.LEAVES.isTagged(block.getType()))markPlacement(block,false);
        }
        for(int count=0;count<256&&!logs.isEmpty()&&leaves.size()<1024;count++){
            Block log=logs.getFirst();
            if(!loaded(log)||Tag.LOGS.isTagged(log.getType())){
                logs.removeFirst();offset=0;continue;
            }
            int x=offset%WIDTH-RADIUS,y=offset/WIDTH%WIDTH-RADIUS,z=offset/(WIDTH*WIDTH)-RADIUS;
            Block candidate=log.getRelative(x,y,z);
            if(loaded(candidate)&&Tag.LEAVES.isTagged(candidate.getType()))leaves.add(candidate);
            if(++offset==VOLUME){logs.removeFirst();offset=0;}
        }
        for(int count=0;count<8&&!leaves.isEmpty();count++){
            Block block=leaves.removeFirst();
            if(!loaded(block)||!(block.getBlockData() instanceof Leaves data)||data.isPersistent()||playerPlaced(block)||hasSupport(block))continue;
            data.setDistance(7);
            block.setBlockData(data,false);
            block.randomTick();
        }
    }

    private static boolean loaded(Block block){
        World world=block.getWorld();
        return block.getY()>=world.getMinHeight()&&block.getY()<world.getMaxHeight()
            && world.isChunkLoaded(block.getX()>>4,block.getZ()>>4);
    }

    private static boolean hasSupport(Block start){
        var queue=new ArrayDeque<Search>();
        var seen=new HashSet<Block>();
        queue.add(new Search(start,0));seen.add(start);
        while(!queue.isEmpty()){
            Search node=queue.remove();
            for(BlockFace face:NEIGHBORS){
                Block next=node.block().getRelative(face);
                if(next.getY()<next.getWorld().getMinHeight()||next.getY()>=next.getWorld().getMaxHeight())continue;
                if(!loaded(next)||Tag.LOGS.isTagged(next.getType()))return true;
                if(node.distance()<5&&Tag.LEAVES.isTagged(next.getType())&&seen.add(next))
                    queue.add(new Search(next,node.distance()+1));
            }
        }
        return false;
    }
}
