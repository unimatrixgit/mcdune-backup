package com.dunerealms.gui;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
/** Native controller/touch input, sharing the exact action session with the Java screens. */
final class BedrockForms {
 record Choice(String label,String description,Runnable action,String imageUrl){Choice(String label,String description,Runnable action){this(label,description,action,null);}}
 static boolean isBedrock(Player player){return Bukkit.getPluginManager().isPluginEnabled("floodgate")&&Floodgate.isPlayer(player);}
 static void show(JavaPlugin plugin,Player player,String title,String content,List<Choice> choices){Floodgate.show(plugin,player,title,content,choices);}
 static void input(JavaPlugin plugin,Player player,String title,String label,String initial,java.util.function.Consumer<String> done){Floodgate.input(plugin,player,title,label,initial,done);}
 private static final class Floodgate {
  static boolean isPlayer(Player p){return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId());}
  static void input(JavaPlugin plugin,Player p,String title,String label,String initial,java.util.function.Consumer<String> done){var world=p.getWorld().getUID();var gate=new GuiSession(p.getUniqueId());Bukkit.getScheduler().runTaskLater(plugin,gate::expire,2400L);var form=org.geysermc.cumulus.form.CustomForm.builder().title(title).input(label,"1.00",initial).closedOrInvalidResultHandler(gate::expire).validResultHandler(result->{String value=result.asInput(0);if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&world.equals(p.getWorld().getUID())&&gate.claim(p.getUniqueId()))done.accept(value);});});org.geysermc.floodgate.api.FloodgateApi.getInstance().sendForm(p.getUniqueId(),form.build());}
  static void show(JavaPlugin plugin,Player p,String title,String content,List<Choice> choices){
   var worldId=p.getWorld().getUID();
   GuiSession gate=new GuiSession(p.getUniqueId());Bukkit.getScheduler().runTaskLater(plugin,gate::expire,2400L);
   var form=org.geysermc.cumulus.form.SimpleForm.builder().title(title).content(content);
   for(Choice choice:choices){String url=choice.imageUrl();if(url!=null&&url.matches("https://www\\.dunerealms\\.com/assets/(seals|gui)/[a-z0-9-]+\\.png"))form.button(choice.label(),org.geysermc.cumulus.util.FormImage.Type.URL,url);else form.button(choice.label());}
   form.closedOrInvalidResultHandler(gate::expire);
   form.validResultHandler(result->{int index=result.clickedButtonId();if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.getWorld().getUID().equals(worldId)&&index>=0&&index<choices.size()&&gate.claim(p.getUniqueId()))choices.get(index).action().run();});});
   org.geysermc.floodgate.api.FloodgateApi.getInstance().sendForm(p.getUniqueId(),form.build());
  }
 }
}
