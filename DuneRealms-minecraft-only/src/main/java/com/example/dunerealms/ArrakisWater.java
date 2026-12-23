package com.example.dunerealms;

import org.bukkit.*;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.generator.*;
import java.util.*;

/** Finite, naturally generated Arrakis water caches and two water-trading careers. */
public final class ArrakisWater implements Listener {
    private final DuneCore plugin;
    private final NamespacedKey waterKey;
    private final Map<UUID, String> careers = new HashMap<>();
    private final Economy economy;
    private final Politics politics;
    private final Set<Block> permittedCauldron=new HashSet<>(), permittedSponge=new HashSet<>();
    private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
    ArrakisWater(DuneCore plugin,Economy economy,Politics politics) {
        this.plugin=plugin;this.economy=economy;this.politics=politics;
        waterKey=new NamespacedKey("dunerealms","finite_arrakis_water");
    }
    private boolean arrakis(World w){return w.getName().equalsIgnoreCase("arrakis")||w.getName().equalsIgnoreCase("arrakduin");}
    public static final class SietchPopulator extends BlockPopulator {
        @Override public void populate(WorldInfo world, Random random, int cx,int cz,LimitedRegion region) {
            if(!world.getName().equalsIgnoreCase("arrakis") || random.nextInt(90)!=0)return;
            int x=cx*16+4+random.nextInt(8), z=cz*16+4+random.nextInt(8);
            int y=region.getHighestBlockYAt(x,z);
            if(y<65 || y>world.getMaxHeight()-12 || y-12<world.getMinHeight())return;
            // Stone-brick surface shelter with an underground cavern containing a finite pool.
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)for(int dy=-10;dy<=3;dy++){
                int ax=x+dx,az=z+dz,ay=y+dy;
                if(!region.isInRegion(ax,ay,az))continue;
                boolean cave=dy>=-9 && dy<=-5 && Math.abs(dx)<=3 && Math.abs(dz)<=3;
                if(cave)region.setType(ax,ay,az,dy<=-8?Material.WATER:Material.AIR);
                else if(dy>=0 && dy<=3 && Math.abs(dx)<=3 && Math.abs(dz)<=3) {
                    boolean wall=Math.abs(dx)==3 || Math.abs(dz)==3 || dy==3;
                    region.setType(ax,ay,az,wall?Material.SANDSTONE:Material.AIR);
                }
            }
            // A marked entrance and ladder descending to the water chamber.
            for(int dy=-7;dy<=2;dy++){
                if(region.isInRegion(x,y+dy,z))region.setType(x,y+dy,z,Material.AIR);
                if(region.isInRegion(x+1,y+dy,z))region.setType(x+1,y+dy,z,Material.LADDER);
            }
            if(region.isInRegion(x,y+4,z))region.setType(x,y+4,z,Material.ORANGE_BANNER);
        }
    }
    private boolean tagged(ItemStack i){return i!=null && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(waterKey,PersistentDataType.BYTE);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void onFill(PlayerBucketFillEvent e){
        if(!arrakis(e.getBlockClicked().getWorld()))return;
        if(permittedSponge.contains(e.getBlock()))return;
        if(e.getBucket()==Material.BUCKET&&(e.getBlock().getType()==Material.WATER||e.getBlockClicked().getType()==Material.WATER||e.getBlock().getType()==Material.WATER_CAULDRON||e.getBlockClicked().getType()==Material.WATER_CAULDRON)){e.setCancelled(true);e.getPlayer().sendMessage(ChatColor.RED+"Use a DuneSponge to move an Arrakis water source.");}
    }
    @EventHandler public void onFlow(BlockFromToEvent e){
        if(arrakis(e.getBlock().getWorld()) && e.getBlock().getType()==Material.WATER)e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void onSponge(SpongeAbsorbEvent e){if(arrakis(e.getBlock().getWorld()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void dispense(BlockDispenseEvent event){
        if(!arrakis(event.getBlock().getWorld())||event.getBlock().getType()!=Material.DISPENSER||!(event.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional direction))return;
        Material item=event.getItem().getType(),target=event.getBlock().getRelative(direction.getFacing()).getType();
        if(item==Material.WATER_BUCKET||((item==Material.BUCKET||item==Material.GLASS_BOTTLE)&&target==Material.WATER))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void onPlace(PlayerBucketEmptyEvent e){
        if(!arrakis(e.getBlock().getWorld())||e.getBucket()!=Material.WATER_BUCKET||permittedSponge.contains(e.getBlock()))return;
        if(id(e.getPlayer().getInventory().getItem(e.getHand()),"farmers_bucket",Material.WATER_BUCKET)&&e.getBlock().getType().isAir()){
            e.setItemStack(new ItemStack(Material.AIR));return;
        }
        e.setCancelled(true);e.getPlayer().sendMessage(ChatColor.RED+"Only a Farmer’s Bucket or filled DuneSponge can place water on Arrakis.");
    }
    @EventHandler public void onIce(BlockFormEvent e){if(arrakis(e.getBlock().getWorld()) && (e.getNewState().getType()==Material.ICE || e.getNewState().getType()==Material.SNOW))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void onCauldron(CauldronLevelChangeEvent e){
        if(!arrakis(e.getBlock().getWorld())||permittedCauldron.contains(e.getBlock()))return;
        if(e.getNewState().getType()!=Material.WATER_CAULDRON&&e.getBlock().getType()!=Material.WATER_CAULDRON)return;
        if(e.getReason()!=CauldronLevelChangeEvent.ChangeReason.BOTTLE_EMPTY&&e.getReason()!=CauldronLevelChangeEvent.ChangeReason.BOTTLE_FILL)e.setCancelled(true);
    }
    private static boolean id(ItemStack item,String id,Material type){return item!=null&&item.getType()==type&&item.hasItemMeta()&&id.equals(item.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING));}
    private static boolean source(Block block){return block.getType()==Material.WATER&&block.getBlockData() instanceof Levelled l&&l.getLevel()==0;}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void placed(BlockPlaceEvent event){if(arrakis(event.getBlock().getWorld())&&(id(event.getItemInHand(),"dunesponge",Material.SPONGE)||id(event.getItemInHand(),"dunesponge_filled",Material.WET_SPONGE)))event.setCancelled(true);}
    private boolean changeCauldron(Block block,Player player,int level,CauldronLevelChangeEvent.ChangeReason reason){
        var state=block.getState();state.setType(level==0?Material.CAULDRON:Material.WATER_CAULDRON);
        if(level>0){var data=(Levelled)state.getBlockData();data.setLevel(level);state.setBlockData(data);}
        var event=new CauldronLevelChangeEvent(block,player,reason,state);permittedCauldron.add(block);
        try{Bukkit.getPluginManager().callEvent(event);return !event.isCancelled()&&event.getNewState().update(true,false);}finally{permittedCauldron.remove(block);}
    }
    private static ItemStack build(String id)throws ReflectiveOperationException{
        var score=Bukkit.getPluginManager().getPlugin("SCore");if(score==null||!score.isEnabled())throw new ReflectiveOperationException("SCore unavailable");var loader=score.getClass().getClassLoader();
        Object manager=loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI").getMethod("getExecutableItemsManager").invoke(null);
        var api=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(Optional<?>)api.getMethod("getExecutableItem",String.class).invoke(manager,id);
        if(definition.isEmpty())throw new ReflectiveOperationException("Missing item "+id);
        return (ItemStack)loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface").getMethod("buildItem",int.class,Optional.class,Optional.class).invoke(definition.get(),1,Optional.empty(),Optional.empty());
    }
    private static void exchange(Player player,EquipmentSlot hand,ItemStack input,ItemStack output){
        if(input.getAmount()==1){player.getInventory().setItem(hand,output);return;}
        input.setAmount(input.getAmount()-1);player.getInventory().setItem(hand,input);
        if(output!=null&&!output.isEmpty())for(var remain:player.getInventory().addItem(output).values())player.getWorld().dropItemNaturally(player.getLocation(),remain);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void agriculture(PlayerInteractEvent event){
        Player player=event.getPlayer();if(!arrakis(player.getWorld())||event.getHand()==null||!event.getAction().isRightClick())return;
        if(event.getAction()==Action.RIGHT_CLICK_BLOCK&&event.useInteractedBlock()==Event.Result.DENY)return;
        ItemStack held=player.getInventory().getItem(event.getHand());Block clicked=event.getClickedBlock();if(held==null||held.isEmpty())return;
        try{
         if(clicked!=null&&(clicked.getType()==Material.CAULDRON||clicked.getType()==Material.WATER_CAULDRON)){
          int level=clicked.getBlockData() instanceof Levelled data?data.getLevel():0;
          if(id(held,"jerboa_water_vial",Material.POTION)){
           event.setCancelled(true);if(level==3)return;
           if(!canBuild(player,clicked))return;
           if(!changeCauldron(clicked,player,level+1,CauldronLevelChangeEvent.ChangeReason.BOTTLE_EMPTY))return;
           exchange(player,event.getHand(),held,new ItemStack(Material.GLASS_BOTTLE));return;
          }
          if(held.getType()==Material.BUCKET||held.getType()==Material.WATER_BUCKET){event.setCancelled(true);return;}
         }
         if(held.getType()==Material.GLASS_BOTTLE){var ray=player.rayTraceBlocks(5,FluidCollisionMode.SOURCE_ONLY);if(ray!=null&&ray.getHitBlock()!=null&&source(ray.getHitBlock())){event.setCancelled(true);return;}}
         if(id(held,"dunesponge",Material.SPONGE)){
          event.setCancelled(true);var ray=player.rayTraceBlocks(5,FluidCollisionMode.SOURCE_ONLY);Block water=ray==null?null:ray.getHitBlock();
          if(water==null||!source(water)||!canBuild(player,water))return;
          ItemStack result=build("dunesponge_filled");var permission=new PlayerBucketFillEvent(player,water,water,org.bukkit.block.BlockFace.UP,Material.BUCKET,result,event.getHand());
          permittedSponge.add(water);try{Bukkit.getPluginManager().callEvent(permission);}finally{permittedSponge.remove(water);}if(permission.isCancelled()||!source(water))return;
          water.setType(Material.AIR,false);exchange(player,event.getHand(),held,result);return;
         }
         if(id(held,"dunesponge_filled",Material.WET_SPONGE)&&clicked!=null){
          event.setCancelled(true);Block target=clicked.getRelative(event.getBlockFace());if(!target.getType().isAir()||!canBuild(player,target))return;
          var permission=new PlayerBucketEmptyEvent(player,target,clicked,event.getBlockFace(),Material.WATER_BUCKET,new ItemStack(Material.AIR),event.getHand());
          permittedSponge.add(target);try{Bukkit.getPluginManager().callEvent(permission);}finally{permittedSponge.remove(target);}if(permission.isCancelled()||!target.getType().isAir())return;
          target.setType(Material.WATER,false);exchange(player,event.getHand(),held,null);
         }
        }catch(ReflectiveOperationException failure){plugin.getLogger().warning("Agriculture item unavailable: "+failure.getClass().getSimpleName());}
    }
    /** WorldGuard's native build query is required for manual block transitions. */
    private boolean canBuild(Player player,Block block){
        var wg=Bukkit.getPluginManager().getPlugin("WorldGuard");if(wg==null||!wg.isEnabled())return true;
        try{var loader=wg.getClass().getClassLoader();var adapter=loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter");
         Object location=adapter.getMethod("adapt",Location.class).invoke(null,block.getLocation());
         Object local=wg.getClass().getMethod("wrapPlayer",Player.class).invoke(wg,player);
         Object instance=loader.loadClass("com.sk89q.worldguard.WorldGuard").getMethod("getInstance").invoke(null);
         Object platform=instance.getClass().getMethod("getPlatform").invoke(instance);Object container=platform.getClass().getMethod("getRegionContainer").invoke(platform);Object query=container.getClass().getMethod("createQuery").invoke(container);
         for(var method:query.getClass().getMethods())if(method.getName().equals("testBuild")&&method.getParameterCount()==3&&method.getParameterTypes()[0].isInstance(location)&&method.getParameterTypes()[1].isInstance(local)&&method.getParameterTypes()[2].isArray())return (Boolean)method.invoke(query,location,local,java.lang.reflect.Array.newInstance(method.getParameterTypes()[2].getComponentType(),0));
        }catch(ReflectiveOperationException|RuntimeException failure){plugin.getLogger().warning("Agriculture protection query unavailable: "+failure.getClass().getSimpleName());}return false;
    }
    public void command(Player p,String[] args){
        if(args.length<2){p.sendMessage(ChatColor.AQUA+"/dune water guild|smuggler|sell|status");return;}
        String mode=args[1].toLowerCase(Locale.ROOT);
        if(mode.equals("guild")||mode.equals("smuggler")){
            careers.put(p.getUniqueId(),mode);p.sendMessage(ChatColor.GREEN+"Water career selected: "+mode);return;
        }
        if(mode.equals("status")){p.sendMessage("Water career: "+careers.getOrDefault(p.getUniqueId(),"guild")+". Water is worth half of spice; smuggling pays +45% with local retaliation risk.");return;}
        if(!mode.equals("sell")){p.sendMessage("/dune water guild|smuggler|sell|status");return;}
        int count=0;
        for(ItemStack item:p.getInventory().getStorageContents())if(tagged(item))count+=item.getAmount();
        if(count==0){p.sendMessage(ChatColor.RED+"You have no collected Arrakis water buckets.");return;}
        int spice=plugin.spiceSellPrice();
        int base=Math.max(1,spice/2);
        boolean appointed=politics.isAuthorizedWater(plugin.factionOf(p));
        boolean smuggler=!appointed;
        int gross=(int)Math.round(count*base*(smuggler?1.45:1.0));
        if(smuggler)plugin.reportSmuggling(p,"WATER",gross);
        int levy=politics.levy(p.getUniqueId(),gross);
        for(int i=0;i<p.getInventory().getSize();i++){
            ItemStack item=p.getInventory().getItem(i);
            if(tagged(item))p.getInventory().setItem(i,null);
        }
        economy.depositPlayer(p,gross-levy);
        p.sendMessage(ChatColor.GOLD+"Sold "+count+" water buckets for "+(gross-levy)+" Solaris (Trust levy "+levy+").");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onCollect(PlayerBucketFillEvent e) {
        Player p=e.getPlayer();
        if(!arrakis(p.getWorld())||permittedSponge.contains(e.getBlock()))return;
        if(politics.isAuthorizedWater(plugin.factionOf(p)))return;
        if(e.getBlockClicked().getRelative(e.getBlockFace()).getType()!=Material.WATER)return;
        if(Math.random()>=plugin.getConfig().getDouble("arrakis-water.smuggler-retaliation-chance",0.30))return;
        int spice=plugin.spiceSellPrice();
        int profit=(int)Math.round(Math.max(1,spice/2)*1.45);
        String world=p.getWorld().getName();
        try{
            if(plugin.sharedDatabase()!=null)BountyJobs.issue(plugin.sharedDatabase(),p.getUniqueId(),world,profit);
            else p.sendMessage(ChatColor.RED+"Bounty tracking requires shared database.");
        }catch(Exception ex){plugin.getLogger().warning("Could not issue bounty: "+ex.getMessage());return;}
        for(Player local:p.getWorld().getPlayers())
            local.sendMessage(ChatColor.RED+"WATER SMUGGLER ACTIVE: "+p.getName()+"! Bounty: "+profit+" Solaris. Hunt them down!");
        for(int i=0;i<2;i++){
            Location at=p.getLocation().clone().add((Math.random()-.5)*8,0,(Math.random()-.5)*8);
            try{Husk hostile=p.getWorld().spawn(at,Husk.class);
                hostile.setCustomName(ChatColor.RED+"Angry Local");hostile.setTarget(p);
            }catch(Exception ignored){}
        }
    }
}
