package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

final class RegionalFoodAcquisition implements Listener {
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<UUID,Milk> milking=new HashMap<>();
    private record Milk(MushroomCow source,EquipmentSlot hand) {}

    RegionalFoodAcquisition(Plugin plugin,RegionalCooking cooking){
        this.plugin=plugin;
        this.cooking=cooking;
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    private static boolean mooshroomWorld(World world){
        return world.getEnvironment()==World.Environment.NORMAL&&java.util.Set.of("kaitain","sigma_draconis_iv").contains(world.getName());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(EntityDeathEvent event){
        var entity=event.getEntity();
        if(entity.hasMetadata("NPC"))return;
        World world=entity.getWorld();
        String id;
        Material raw,cooked;
        if(entity instanceof MushroomCow&&mooshroomWorld(world)){
            id="mooshroom_cuts";raw=Material.BEEF;cooked=Material.COOKED_BEEF;
        }else if(entity.getType()==EntityType.HOGLIN&&world.getEnvironment()==World.Environment.NETHER
                  &&world.getName().equals("giedi_prime_nether")){
            id="hoglin_cuts";raw=Material.PORKCHOP;cooked=Material.COOKED_PORKCHOP;
        }else return;
        var drops=event.getDrops();
        var replaced=new ArrayList<ItemStack>();
        for(ItemStack item:drops){
            if(item.getType()!=raw&&item.getType()!=cooked){replaced.add(item);continue;}
            var product=cooking.item(id,world.getName());
            product.setAmount(item.getAmount());
            replaced.add(product);
        }
        drops.clear();drops.addAll(replaced);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void beginMilk(PlayerInteractEntityEvent event){
        if(!(event.getRightClicked() instanceof MushroomCow source)||!source.isAdult()
            ||source.hasMetadata("NPC")||!mooshroomWorld(source.getWorld())
            ||event.getPlayer().getInventory().getItem(event.getHand()).getType()!=Material.BUCKET)return;
        UUID player=event.getPlayer().getUniqueId();
        var intent=new Milk(source,event.getHand());
        milking.put(player,intent);
        Bukkit.getScheduler().runTask(plugin,()->milking.remove(player,intent));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fillMilk(PlayerBucketFillEvent event){
        if(event.getItemStack()==null||event.getItemStack().getType()!=Material.MILK_BUCKET)return;
        var intent=milking.remove(event.getPlayer().getUniqueId());
        if(intent==null||intent.hand()!=event.getHand()||!intent.source().isValid()
            ||!intent.source().getLocation().getBlock().equals(event.getBlockClicked()))return;
        event.setItemStack(cooking.item("mooshroom_milk",intent.source().getWorld().getName()));
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void forage(LeavesDecayEvent event){
        var block=event.getBlock();World world=block.getWorld();
        if(!world.getName().equals("caladan")||world.getEnvironment()!=World.Environment.NORMAL
            ||!(block.getBlockData() instanceof Leaves leaves)||leaves.isPersistent()
            ||block.getType()!=Material.OAK_LEAVES&&block.getType()!=Material.BIRCH_LEAVES
            ||ThreadLocalRandom.current().nextDouble()>=.02)return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!event.isCancelled()&&world.isChunkLoaded(block.getX()>>4,block.getZ()>>4)&&block.getType().isAir())
                world.dropItemNaturally(block.getLocation().add(.5,.5,.5),cooking.item("hazelnuts"));
        });
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void consumed(PlayerItemConsumeEvent event){
        var data=event.getItem().getItemMeta().getPersistentDataContainer();
        String id=data.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
        if(id==null||!id.equals(data.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING)))return;
        var row=cooking.product(id);
        if(row==null||row.serving()==null||row.serving().intoxicationChance()==0)return;
        if(cooking.ingredientVariants(id).stream().noneMatch(prototype->prototype.isSimilar(event.getItem())))return;
        Player player=event.getPlayer();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||event.isCancelled()||!survivalWorld(player)
                ||ThreadLocalRandom.current().nextInt(100)>=row.serving().intoxicationChance())return;
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA,row.serving().intoxicationSeconds()*20,0));
        });
    }

    private static boolean survivalWorld(Player player){
        if(player.getGameMode()!=GameMode.SURVIVAL&&player.getGameMode()!=GameMode.ADVENTURE)return false;
        String name=player.getWorld().getName();
        return ItemOrigin.label(name)!=null&&!name.startsWith("lobby")&&!name.equals("guild_lobby");
    }
}
