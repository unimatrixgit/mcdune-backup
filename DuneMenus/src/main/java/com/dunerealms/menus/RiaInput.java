package com.dunerealms.menus;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.view.AnvilView;

/** Native client text entry: no chat capture, world block or transferable input item. */
final class RiaInput implements Listener {
    private record Entry(AnvilView view, UUID world, Consumer<String> done) {}
    private final DuneMenusPlugin plugin;
    private final Map<UUID,Entry> entries=new HashMap<>();
    RiaInput(DuneMenusPlugin plugin){this.plugin=plugin;}
    static String normalize(String text){
        if(text==null)return null;
        String value=text.strip().toUpperCase(java.util.Locale.ROOT);
        return value.matches("RIA-[A-F0-9]{32}")?value:null;
    }
    void ask(Player player,Consumer<String> done){
        var view=MenuType.ANVIL.builder().title(Ui.text("<gold>Rihla · Enter RIA ID")).checkReachable(false).build(player);
        view.getTopInventory().setItem(0,Ui.item(Material.PAPER,"RIA-"));
        entries.put(player.getUniqueId(),new Entry(view,player.getWorld().getUID(),done));
        player.openInventory(view);
    }
    @EventHandler public void prepare(PrepareAnvilEvent event){
        if(!(event.getView().getPlayer() instanceof Player player))return;
        Entry entry=entries.get(player.getUniqueId());
        if(entry==null||entry.view()!=event.getView())return;
        String value=normalize(entry.view().getRenameText());
        entry.view().setRepairCost(0);entry.view().setRepairItemCountCost(0);
        event.setResult(Ui.item(value==null?Material.BARRIER:Material.PAPER,
                value==null?"<gray>Enter the complete RIA ID":"<gold>Look up RIA ID"));
    }
    @EventHandler public void click(InventoryClickEvent event){
        if(!(event.getWhoClicked() instanceof Player player))return;
        Entry entry=entries.get(player.getUniqueId());
        if(entry==null||entry.view()!=event.getView())return;
        event.setCancelled(true);
        if(event.getRawSlot()!=2)return;
        String value=normalize(entry.view().getRenameText());
        if(value!=null)finish(player,entry,value);
    }
    @EventHandler public void drag(InventoryDragEvent event){
        Entry entry=entries.get(event.getWhoClicked().getUniqueId());
        if(entry!=null&&entry.view()==event.getView())event.setCancelled(true);
    }
    @EventHandler public void closed(InventoryCloseEvent event){
        if(!(event.getPlayer() instanceof Player player))return;
        Entry entry=entries.get(player.getUniqueId());
        if(entry==null||entry.view()!=event.getView())return;
        if(event.getReason()==InventoryCloseEvent.Reason.PLAYER)finish(player,entry,null);
        else {entries.remove(player.getUniqueId(),entry);entry.view().getTopInventory().clear();}
    }
    private void finish(Player player,Entry entry,String value){
        if(!entries.remove(player.getUniqueId(),entry))return;
        entry.view().getTopInventory().clear();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||!entry.world().equals(player.getWorld().getUID()))return;
            if(player.getOpenInventory()==entry.view())player.closeInventory();
            entry.done().accept(value);
        });
    }
    @EventHandler public void quit(PlayerQuitEvent event){Entry entry=entries.remove(event.getPlayer().getUniqueId());if(entry!=null)entry.view().getTopInventory().clear();}
    void close(){var closing=java.util.List.copyOf(entries.values());entries.clear();for(Entry entry:closing){entry.view().getTopInventory().clear();entry.view().close();}}
}
