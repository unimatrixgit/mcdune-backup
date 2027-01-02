package com.example.dunechest;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.*;
import org.bukkit.plugin.java.JavaPlugin;

enum BucketStation {
    COLLECT("collector_station","Collector Station",Material.CAULDRON),
    DUMP("dumping_station","Dumping Station",Material.DISPENSER);

    private static final NamespacedKey KIND = new NamespacedKey("dunetekkit","bucket_station");
    private static final Map<Block,Survey> scans = new HashMap<>();
    private final String id;
    final String title;
    final Material ingredient;

    BucketStation(String id,String title,Material ingredient) {
        this.id=id; this.title=title; this.ingredient=ingredient;
    }
    static BucketStation kind(PersistentDataContainer tags) {
        String tag=tags.get(KIND,PersistentDataType.STRING);
        return COLLECT.id.equals(tag)?COLLECT:DUMP.id.equals(tag)?DUMP:null;
    }
    void mark(PersistentDataContainer tags) { tags.set(KIND,PersistentDataType.STRING,id); }
    NamespacedKey model() { return new NamespacedKey("dunerealms","tekkit/"+id); }
    ItemStack item() {
        var item=new ItemStack(Material.BARREL);
        Quarry.tag(item);
        item.editMeta(meta->{
            meta.displayName(Component.text(title));
            meta.setItemModel(model());
            mark(meta.getPersistentDataContainer());
            meta.lore(List.of(Component.text(this==COLLECT?"Full cauldrons: 32 ahead, 15 wide, same level":"Enclosed pit beneath"),
                Component.text("Input right / output left")));
        });
        return item;
    }
    static void register() {
        for(var type:values()){
            var recipe=new ShapedRecipe(new NamespacedKey("dunetekkit",type.id),type.item());
            recipe.shape("IBI","HCH","IRI");
            recipe.setIngredient('I',Material.IRON_INGOT);
            recipe.setIngredient('B',Material.BUCKET);
            recipe.setIngredient('H',Material.HOPPER);
            recipe.setIngredient('C',type.ingredient);
            recipe.setIngredient('R',Material.REDSTONE);
            Bukkit.addRecipe(recipe);
        }
    }
    static void stop() {
        scans.clear(); collectionCursor.clear();
        for(var type:values()) Bukkit.removeRecipe(new NamespacedKey("dunetekkit",type.id));
    }
    static void forget(Block b) { scans.remove(b); collectionCursor.remove(b); }
    static boolean accepts(String world,Material liquid) {
        return liquid==Material.LAVA || liquid==Material.WATER && !world.toLowerCase(Locale.ROOT).startsWith("arrakis");
    }

    private static final Map<Block,Integer> collectionCursor=new HashMap<>();
    static final int WIDTH=15, DEPTH=32, AREA=WIDTH*DEPTH, BUDGET=32;
    static int ahead(int cell) { return 1+cell/WIDTH; }
    static int side(int cell) { return (cell%WIDTH+WIDTH/2)%WIDTH-WIDTH/2; }

    private static Block findFull(Block dock, BlockFace face) {
        World world=dock.getWorld();
        int cell=collectionCursor.getOrDefault(dock,0);
        for(int count=0;count<BUDGET;count++){
            int x=dock.getX()+face.getModX()*ahead(cell)-face.getModZ()*side(cell);
            int z=dock.getZ()+face.getModZ()*ahead(cell)+face.getModX()*side(cell);
            cell=(cell+1)%AREA;
            if(!world.isChunkLoaded(x>>4,z>>4)) continue;
            Block candidate=world.getBlockAt(x,dock.getY(),z);
            Material type=candidate.getType();
            if(type!=Material.LAVA_CAULDRON && !(type==Material.WATER_CAULDRON
                && !world.isUltraWarm() && accepts(world.getName(),Material.WATER)
                && candidate.getBlockData() instanceof Levelled level && level.getLevel()==level.getMaximumLevel())) continue;
            collectionCursor.put(dock,cell);
            return candidate;
        }
        collectionCursor.put(dock,cell);
        return null;
    }

    void work(Barrel b,Player owner,TekkitPower power) {
        if(MachineDock.link(b)==null) return;
        Inventory in=MachineDock.inventory(b,true),out=MachineDock.inventory(b,false);
        if(in==null || out==null || in.equals(out)) return;
        var block=b.getBlock();
        boolean collect=this==COLLECT;
        Block target;
        Material liquid=null;
        if(collect && out.firstEmpty()<0) return;
        int slot=-1;
        for(int i=0;i<in.getSize();i++){
            var stack=in.getItem(i);
            if(stack==null || stack.isEmpty()) continue;
            Material type=stack.getType();
            if(collect){ if(type!=Material.BUCKET) continue; slot=i; break; }
            if(!collect) liquid=type==Material.LAVA_BUCKET?Material.LAVA:type==Material.WATER_BUCKET?Material.WATER:null;
            if(!accepts(block.getWorld().getName(),liquid) || liquid==Material.WATER && block.getWorld().isUltraWarm()) continue;
            slot=i; break;
        }
        if(slot<0) return;
        if(collect){
            target=findFull(block,((Directional)b.getBlockData()).getFacing());
            if(target==null) return;
            liquid=target.getType()==Material.LAVA_CAULDRON?Material.LAVA:Material.WATER;
        }else{
            var survey=scans.get(block);
            if(survey==null || survey.liquid!=liquid) {
                survey=new Survey(block,liquid);
                scans.put(block,survey);
            }
            if(!survey.advance()) return;
            scans.remove(block);
            target=survey.best;
            if(target==null || !placeable(target,liquid)) return;
        }
        if(!block.getWorld().getWorldBorder().isInside(target.getLocation())) return;
        var original=target.getBlockData();
        var input=in.getItem(slot).clone();
        var filled=liquid==Material.WATER?Material.WATER_BUCKET:Material.LAVA_BUCKET;
        var result=new ItemStack(collect?filled:Material.BUCKET);
        if(!MachineOutput.mark(result,block.getWorld())) return;
        if(collect){
            var permit=new PlayerBucketFillEvent(owner,target,target,BlockFace.UP,Material.BUCKET,result.clone(),EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(permit);
            if(permit.isCancelled()) return;
            var state=target.getState();
            state.setType(Material.CAULDRON);
            var change=new CauldronLevelChangeEvent(target,owner,CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL,state);
            Bukkit.getPluginManager().callEvent(change);
            if(change.isCancelled() || change.getNewState().getType()!=Material.CAULDRON) return;
        }else{
            var permit=new PlayerBucketEmptyEvent(owner,target,target.getRelative(BlockFace.UP),BlockFace.DOWN,filled,result.clone(),EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(permit);
            if(permit.isCancelled()) return;
        }
        int dest=out.firstEmpty();
        ItemStack existing=null;
        if(!collect) for(int i=0;i<out.getSize();i++){
            ItemStack stack=out.getItem(i);
            if(stack!=null && stack.isSimilar(result) && stack.getAmount()<stack.getMaxStackSize()){
                dest=i; existing=stack; break;
            }
        }
        if(dest<0 || !input.equals(in.getItem(slot)) || !original.equals(target.getBlockData())
                || !power.draw(block,20)) return;
        in.setItem(slot,input.getAmount()==1?null:input.asQuantity(input.getAmount()-1));
        out.setItem(dest,existing==null?result:existing.asQuantity(existing.getAmount()+1));
        JavaPlugin.getPlugin(DuneChest.class).storage().stationChanged();
        target.setType(collect?Material.CAULDRON:liquid,true);
    }

    private static boolean placeable(Block b,Material fluid) {
        return b.getType().isAir() || b.getType()==fluid && b.getBlockData() instanceof Levelled l && l.getLevel()!=0;
    }
    // Scan only connected space. Reject leaks rather than placing fluids across a chunk boundary.
    private static final class Survey {
        final Block origin;
        final Material liquid;
        final Set<Block> seen=new HashSet<>();
        final ArrayDeque<Block> queue=new ArrayDeque<>();
        Block best;
        Survey(Block b,Material fluid) {
            origin=b; liquid=fluid;
            queue.add(b.getRelative(BlockFace.DOWN));
        }
        boolean advance() {
            for(int i=0;i<512 && !queue.isEmpty();i++){
                var b=queue.remove();
                if(!seen.add(b)) continue;
                if(b.getY()<origin.getWorld().getMinHeight() || !b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)) return reject();
                if(!b.getType().isAir() && b.getType()!=liquid) {
                    if(!b.getType().isSolid() || b.isLiquid() || b.getBoundingBox().getVolume()<.999) return reject();
                    continue;
                }
                if((b.getX()>>4)!=(origin.getX()>>4) || (b.getZ()>>4)!=(origin.getZ()>>4)) return reject();
                if(placeable(b,liquid) && (best==null || b.getY()<best.getY())) best=b;
                for(BlockFace face:List.of(BlockFace.DOWN,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST,BlockFace.UP)){
                    if(face==BlockFace.UP && b.getY()+1>=origin.getY()) continue;
                    if(face==BlockFace.DOWN && b.getY()==b.getWorld().getMinHeight()) return reject();
                    var next=b.getRelative(face);
                    if(!seen.contains(next)) queue.add(next);
                }
            }
            return queue.isEmpty();
        }
        boolean reject() { best=null; return true; }
    }
}
