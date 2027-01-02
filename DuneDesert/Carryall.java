package com.dunerealms.desert;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class Carryall implements Listener {
    private static final NamespacedKey KEY=new NamespacedKey("dunerealms","carryall");
    private final Map<HappyGhast,ItemDisplay> active=new HashMap<>();
    static double speed(double vanilla){return vanilla*3;}
    Carryall(Desert plugin){
        Bukkit.getPluginManager().registerEvents(this,plugin);
        plugin.getCommand("carryall").setExecutor((sender,cmd,label,args)->{
            if(!(sender instanceof Player p)||!p.getWorld().getName().equalsIgnoreCase("arrakis")
                ||!(p.getTargetEntity(10) instanceof HappyGhast g)||!g.isAdult()
                ||g.getEquipment().getItem(org.bukkit.inventory.EquipmentSlot.BODY).getType().isAir()){
                sender.sendMessage("Look at a harnessed adult Happy Ghast on Arrakis.");return true;
            }
            g.getPersistentDataContainer().set(KEY,PersistentDataType.BYTE,(byte)1);
            attach(g);p.sendMessage("Carryall ready • 3× flight speed");return true;
        });
        Bukkit.getWorld("arrakis").getEntitiesByClass(HappyGhast.class).forEach(this::attach);
        Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1,1);
    }
    @EventHandler public void load(EntitiesLoadEvent e){
        for(var entity:e.getEntities())if(entity instanceof HappyGhast g)attach(g);
    }
    private Location center(HappyGhast g){
        var pos=g.getLocation().add(0,2,0);pos.setPitch(0);pos.setYaw(pos.getYaw()+180);return pos;
    }
    private void attach(HappyGhast g){
        if(!g.getPersistentDataContainer().has(KEY,PersistentDataType.BYTE)||active.containsKey(g))return;
        var attr=g.getAttribute(Attribute.FLYING_SPEED);
        attr.setBaseValue(speed(attr.getDefaultValue()));
        g.setInvisible(true);
        var icon=new ItemStack(Material.CUT_COPPER);
        icon.editMeta(meta->meta.setItemModel(KEY));
        active.put(g,g.getWorld().spawn(center(g),ItemDisplay.class,m->{
            m.setItemStack(icon);m.setPersistent(false);m.setTeleportDuration(1);
            var t=m.getTransformation();t.getScale().set(4f);m.setTransformation(t);
        }));
    }
    private void tick(){
        var retry=new ArrayList<HappyGhast>();
        active.entrySet().removeIf(entry->{
            var g=entry.getKey();var m=entry.getValue();
            if(!g.isValid()||!m.isValid()||g.getWorld()!=m.getWorld()){
                m.remove();if(g.isValid())retry.add(g);return true;
            }
            var pos=center(g);var old=m.getLocation();
            if(old.distanceSquared(pos)>.0001||old.getYaw()!=pos.getYaw())m.teleport(pos);
            return false;
        });
        retry.forEach(this::attach);
    }
    void close(){active.forEach((g,m)->{m.remove();g.setInvisible(false);});active.clear();}
}
