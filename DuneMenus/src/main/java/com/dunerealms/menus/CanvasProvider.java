package com.dunerealms.menus;
import java.util.*;
import java.util.function.IntConsumer;
import org.bukkit.entity.Player;
/** Uses the existing installed MC GUI canvas transport, with the supplied menu definitions. */
final class CanvasProvider implements FullscreenProvider {
 private final DuneMenusPlugin plugin;
 CanvasProvider(DuneMenusPlugin plugin){this.plugin=plugin;}
 public boolean open(Player player,Screen screen,IntConsumer select,Runnable close){
  var services=plugin.getServer().getPluginManager().getPlugin("DunerealmsGUI");
  if(services==null||!services.isEnabled())return false;
  Map<Integer,Runnable> actions=new HashMap<>();for(Card card:screen.cards())actions.put(card.slot(),()->select.accept(card.slot()));
  try{return Boolean.TRUE.equals(services.getClass().getMethod("presentSuppliedMenu",Player.class,String.class,String.class,Map.class,Runnable.class).invoke(services,player,screen.title(),SuppliedDocument.html(screen.id(),screen.title(),screen.subtitle(),screen.cards(),screen.info()),actions,close));}
  catch(ReflectiveOperationException failure){plugin.getLogger().warning("Menu canvas unavailable: "+failure.getClass().getSimpleName());return false;}
 }
}
