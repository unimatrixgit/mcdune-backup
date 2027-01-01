package com.dunerealms.jarvis;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Levelled;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class IndustrialUpgrade implements Listener {
    private static final NamespacedKey BOOST=new NamespacedKey("dunerealms","industrial_overclocker");
    private static final NamespacedKey FRAME=new NamespacedKey("dunerealms","industrial_machine_block");
    private final Plugin plugin;
    IndustrialUpgrade(Plugin plugin){
        this.plugin=plugin;
        var frame=new ShapedRecipe(FRAME,frame());
        frame.shape("ITI","TNT","ITI");
        frame.setIngredient('I',Material.IRON_BLOCK);
        frame.setIngredient('T',Material.COPPER_BLOCK);
        frame.setIngredient('N',Material.NETHERITE_INGOT);
        Bukkit.addRecipe(frame);
        var module=new ShapedRecipe(BOOST,module());
        module.shape("DCD","RMR","DCD");
        module.setIngredient('D',Material.DIAMOND);
        module.setIngredient('R',Material.REDSTONE_BLOCK);
        module.setIngredient('C',Material.BLUE_ICE);
        module.setIngredient('M',new RecipeChoice.ExactChoice(frame()));
        Bukkit.addRecipe(module);
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    static ItemStack frame(){return component(Material.IRON_BLOCK,FRAME,"Industrial Machine Block");}
    static ItemStack module(){return component(Material.REPEATER,BOOST,"Industrial Overclocker · 2×");}
    private static ItemStack component(Material base,NamespacedKey key,String label){
        var result=new ItemStack(base);
        result.editMeta(m->{
            m.setItemName(label);
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
        });
        return result;
    }
    private static boolean tagged(ItemStack item,NamespacedKey k){
        return item!=null&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(k,PersistentDataType.BYTE);
    }
    static int speed(int ticks,boolean active){return active?Math.max(1,Math.ceilDiv(ticks,2)):ticks;}
    static int duration(Furnace furnace,int ticks){
        return speed(ticks,furnace.getPersistentDataContainer().has(BOOST,PersistentDataType.BYTE));
    }
    private static NamespacedKey position(Block b){
        return new NamespacedKey("dunerealms","composter_boost_"+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));
    }
    @EventHandler(ignoreCancelled=true)
    public void noPlacement(BlockPlaceEvent event){
        if(tagged(event.getItemInHand(),FRAME)||tagged(event.getItemInHand(),BOOST))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void upgrade(PlayerInteractEvent event){
        Block b=event.getClickedBlock();
        if(event.getHand()!=EquipmentSlot.HAND||event.getAction()!=Action.RIGHT_CLICK_BLOCK||
           b==null||!tagged(event.getItem(),BOOST))return;
        event.setCancelled(true);
        var player=event.getPlayer();
        if(!player.isSneaking()||!player.getWorld().getWorldBorder().isInside(b.getLocation())){
            player.sendMessage("Sneak and right-click a Macerator, Electric Furnace, Electric Blast Furnace or Composter.");return;
        }
        var state=b.getState();
        boolean compost=state.getType()==Material.COMPOSTER;
        if(!compost && !(state instanceof Furnace f && (FoodWorkshops.heavyPower(f)
            || (f.getType()==Material.FURNACE||f.getType()==Material.BLAST_FURNACE)&&BatBox.electric(f))))return;
        var auth=new org.bukkit.event.block.BlockCanBuildEvent(b,player,b.getBlockData(),true,EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(auth);
        if(!auth.isBuildable())return;
        var key=compost?position(b):BOOST;
        var data=compost?b.getChunk().getPersistentDataContainer():((Furnace)state).getPersistentDataContainer();
        if(data.has(key)){player.sendMessage("Already upgraded.");return;}
        data.set(key,PersistentDataType.BYTE,(byte)1);
        if(!compost&&!state.update(false,false))return;
        if(player.getGameMode()!=GameMode.CREATIVE)event.getItem().subtract(1);
        player.sendMessage("Industrial overclocker installed · 2×");
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void compost(io.papermc.paper.event.block.CompostItemEvent e){
        Block b=e.getBlock();
        if(!e.willRaiseLevel()||!b.getChunk().getPersistentDataContainer().has(position(b)))return;
        int old=((Levelled)b.getBlockData()).getLevel();
        if(old>=6)return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||b.getType()!=Material.COMPOSTER
                ||!b.getChunk().getPersistentDataContainer().has(position(b)))return;
            var state=(Levelled)b.getBlockData();
            if(state.getLevel()!=old+1)return;
            state.setLevel(old==5?8:old+2);
            b.setBlockData(state,true);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void recover(BlockBreakEvent e){
        var b=e.getBlock();
        boolean compost=b.getType()==Material.COMPOSTER;
        if(compost?!b.getChunk().getPersistentDataContainer().has(position(b)):
           !(b.getState(false) instanceof Furnace f && f.getPersistentDataContainer().has(BOOST)))return;
        var type=b.getType();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(e.isCancelled()||!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||b.getType()==type)return;
            if(compost)b.getChunk().getPersistentDataContainer().remove(position(b));
            if(e.getPlayer().getGameMode()==GameMode.SURVIVAL)b.getWorld().dropItemNaturally(b.getLocation(),module());
        });
    }
}
