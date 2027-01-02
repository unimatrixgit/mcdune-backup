package com.dunerealms.desert;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;

final class Deathstill implements Listener {
    private static final NamespacedKey COUNT=new NamespacedKey("dunerealms","deathstill_pouches");
    static final int EACH=(70*60/100)/10/2;
    private final Desert plugin;
    Deathstill(Desert plugin){this.plugin=plugin;}
    private static ItemStack build(String id)throws ReflectiveOperationException{
        var score=Bukkit.getPluginManager().getPlugin("SCore");if(score==null||!score.isEnabled())throw new ReflectiveOperationException("SCore unavailable");var loader=score.getClass().getClassLoader();
        Object manager=loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI").getMethod("getExecutableItemsManager").invoke(null);
        var api=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(Optional<?>)api.getMethod("getExecutableItem",String.class).invoke(manager,id);
        if(definition.isEmpty())throw new ReflectiveOperationException("Missing item "+id);
        return (ItemStack)loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface").getMethod("buildItem",int.class,Optional.class,Optional.class).invoke(definition.get(),1,Optional.empty(),Optional.empty());
    }
    private ItemStack pouch() throws ReflectiveOperationException {
        var sponge=build("dunesponge_filled");
        if(sponge==null || sponge.getType()!=Material.WET_SPONGE || sponge.getMaxStackSize()<EACH)
            throw new IllegalStateException("Check filled DuneSponge bundle weight");
        var pouch=new ItemStack(Material.BROWN_BUNDLE);
        var meta=(BundleMeta)pouch.getItemMeta();
        meta.displayName(Component.text("Deathstill Water Pouch"));
        meta.setItemModel(new NamespacedKey("dunerealms","water_pouch"));
        sponge.setAmount(EACH);
        meta.setItems(List.of(sponge));
        if(meta.getItems().stream().mapToInt(ItemStack::getAmount).sum()!=EACH)
            throw new IllegalStateException("Incomplete pouch");
        pouch.setItemMeta(meta);
        return pouch;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(PlayerDeathEvent event){
        var player=event.getEntity();
        var world=player.getWorld();
        if(!world.getName().equalsIgnoreCase("arrakis") || player.getGameMode()!=GameMode.SURVIVAL)return;
        var pos=player.getLocation().getBlock().getLocation().add(.5,0,.5);
        if(pos.getY()<world.getMinHeight())pos.setY(world.getMinHeight()+1);
        for(int i=0;i<5 && !pos.getBlock().isPassable();i++)pos.add(0,1,0);
        pos.setYaw(0);pos.setPitch(0);
        var grave=world.spawn(pos,Interaction.class,g->{
            g.setInteractionHeight(.85f);g.setInteractionWidth(1.25f);g.setResponsive(true);
            g.getPersistentDataContainer().set(COUNT,PersistentDataType.INTEGER,2);
        });
        var marker=world.spawn(pos,ItemDisplay.class,m->{
            var icon=new ItemStack(Material.CHISELED_SANDSTONE);
            icon.editMeta(meta->meta.setItemModel(new NamespacedKey("dunerealms","deathstill")));
            m.setItemStack(icon);
            m.customName(Component.text("Deathstill • "+player.getName()+" • Right-click"));
            m.setCustomNameVisible(true);
            var t=m.getTransformation();t.getTranslation().y=-.45f;m.setTransformation(t);
        });
        if(!grave.addPassenger(marker))marker.remove();
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void collect(PlayerInteractEntityEvent event){
        if(!(event.getRightClicked() instanceof Interaction grave)||!grave.isValid())return;
        var data=grave.getPersistentDataContainer();
        int remaining=data.getOrDefault(COUNT,PersistentDataType.INTEGER,0);
        if(remaining<1)return;
        event.setCancelled(true);
        var p=event.getPlayer();
        if(event.getHand()!=EquipmentSlot.HAND || p.getGameMode()!=GameMode.SURVIVAL)return;
        if(p.getInventory().firstEmpty()<0){p.sendMessage("Free a slot for a water pouch.");return;}
        try{
            if(!p.getInventory().addItem(pouch()).isEmpty())return;
        }catch(ReflectiveOperationException|RuntimeException ex){
            plugin.getLogger().warning("Deathstill retained its water: "+ex);
            p.sendMessage("Water unavailable. The pouch is still here.");return;
        }
        data.set(COUNT,PersistentDataType.INTEGER,--remaining);
        if(remaining==0){
            grave.getPassengers().stream().filter(ItemDisplay.class::isInstance).forEach(Entity::remove);
            grave.remove();
        }else p.sendMessage("One water pouch remains.");
    }
}
