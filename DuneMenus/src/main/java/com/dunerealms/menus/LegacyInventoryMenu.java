package com.dunerealms.menus;
import java.util.*;import java.util.function.BooleanSupplier;
import org.bukkit.entity.Player;import org.bukkit.inventory.Inventory;import org.bukkit.plugin.java.JavaPlugin;
/** Exact adapter for retained Core/Ess NativeMenus. Their gate and callbacks remain authoritative. */
final class LegacyInventoryMenu extends Menu {
 private final JavaPlugin owner;private final Inventory model;private final String heading,note;private final Map<Integer,Runnable> actions;private final BooleanSupplier gate;private final UUID world;
 LegacyInventoryMenu(DuneMenusPlugin plugin,JavaPlugin owner,Player player,String title,Inventory model,Map<Integer,Runnable> actions,BooleanSupplier gate){this(plugin,owner,player,title,"",model,actions,gate);}
 LegacyInventoryMenu(DuneMenusPlugin plugin,JavaPlugin owner,Player player,String title,String description,Inventory model,Map<Integer,Runnable> actions,BooleanSupplier gate){super(plugin,player,null);note=description;this.owner=owner;this.model=model;heading=title;this.actions=Map.copyOf(actions);this.gate=gate;world=player.getWorld().getUID();}
 boolean matches(Inventory expected){return model==expected&&owner.isEnabled()&&player.isOnline()&&world.equals(player.getWorld().getUID())&&plugin.hasOpenMenu(player,this);}
 void finish(){end();plugin.closeNativePresentation(player);}
 String id(){return ServiceSection.of(heading);}Skin skin(){return Skin.GOLD;}String title(){return heading;}String subtitle(){return note;}int rows(){return Math.max(1,Math.min(6,(model.getSize()+8)/9));}
 void draw(){for(int slot=0;slot<model.getSize()&&slot<54;slot++){var item=model.getItem(slot);if(item==null)continue;var action=actions.get(slot);if(action==null)put(slot,item.clone());else put(slot,item.clone(),click->{if(matches(model)&&gate.getAsBoolean())action.run();});}}
}
