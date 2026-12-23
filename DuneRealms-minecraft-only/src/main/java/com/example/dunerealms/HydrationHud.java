package com.example.dunerealms;

import io.netty.channel.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Presentation only. The lock-owned hydration value remains in HydrationProfiles. */
final class HydrationHud {
 static final String BEDROCK_PREFIX="DRHYD:";
 static final String HANDLER="dunerealms_hydration_hud";
 static final Key FONT=Key.key("dunerealms:hydration");
 private static final long MESSAGE_TIME=TimeUnit.SECONDS.toNanos(3);
 private final Map<UUID,Output> outputs=new HashMap<>();
 static boolean supportsVehicle(Entity vehicle){return vehicle==null||vehicle instanceof Boat;}
 private boolean warned;
 private long nextPinCheck;
 private boolean javaAssets,bedrockAssets;

 static int step(double hydration){
  if(!Double.isFinite(hydration)||hydration<0||hydration>100)throw new IllegalArgumentException("Invalid hydration");
  return hydration==0?0:(int)Math.ceil(hydration/5);
 }
 static Component javaBar(double hydration,boolean submerged){
  // Net advance is zero: position the 81px sprite 10px right of screen centre.
  // Two font rows place it above hunger, or above the native air bubbles.
  char glyph=(char)((submerged?0xE820:0xE800)+step(hydration));
  return Component.text("\uE7F0"+glyph+"\uE7F1",NamedTextColor.WHITE).font(FONT);
 }
 static String bedrockBar(double hydration,boolean submerged){return BEDROCK_PREFIX+step(hydration)+(submerged?":air":"");}
 static boolean own(String text){
  if(text==null)return false;
  if(text.equals("\uE7F2"))return true;
  if(text.matches("DRHYD:(?:[0-9]|1[0-9]|20)(?::air)?")||text.equals(BEDROCK_PREFIX+"hide"))return true;
  return text.length()==3&&text.charAt(0)==0xE7F0&&text.charAt(2)==0xE7F1&&
   ((text.charAt(1)>=0xE800&&text.charAt(1)<=0xE814)||(text.charAt(1)>=0xE820&&text.charAt(1)<=0xE834));
 }
 private boolean ready(Player player,boolean bedrock){
  var gui=Bukkit.getPluginManager().getPlugin("DunerealmsGUI");if(gui==null||!gui.isEnabled())return false;
  // A new font/UI is never sent with the old pack. Both flags are source-bound
  // release pins, installed only together with the corresponding client assets.
  if(System.nanoTime()>=nextPinCheck){
   var pins=YamlConfiguration.loadConfiguration(new java.io.File(gui.getDataFolder(),"menu-pack.yml"));
   javaAssets=pins.getInt("hydration-hud-version",0)==1;bedrockAssets=pins.getInt("bedrock-hydration-hud-version",0)==1;
   nextPinCheck=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
  }
  if(!(bedrock?bedrockAssets:javaAssets))return false;
  if(bedrock)return true; // Operator also requires Geyser's mandatory pack handshake.
  try{return Boolean.TRUE.equals(gui.getClass().getMethod("menuAssetsLoaded",Player.class).invoke(gui,player));}
  catch(ReflectiveOperationException|LinkageError failure){return false;}
 }
 private boolean bedrock(Player player){
  try{return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());}
  catch(LinkageError|IllegalStateException unavailable){return false;}
 }
 boolean show(Player player,double hydration){
  boolean bedrock=bedrock(player);
  if(!supportsVehicle(player.getVehicle())||!ready(player,bedrock)){hide(player);return false;}
  Output output=outputs.get(player.getUniqueId());
  if(output==null){
   try{output=attach(player);outputs.put(player.getUniqueId(),output);}
   catch(ReflectiveOperationException|RuntimeException failure){
    if(!warned){warned=true;Bukkit.getLogger().warning("Hydration HUD packet observer unavailable; retaining hydration boss bar");}
    return false;
   }
  }
  if(!output.installed)return false;
  // Observe, never cancel or rewrite, other plugins' action bars. Raid warnings,
  // jukebox messages and similar notices get their full native display interval.
  if(output.suppressed(System.nanoTime()))return true;
  boolean air=player.isUnderWater()||player.getRemainingAir()<player.getMaximumAir();
  player.sendActionBar(bedrock?Component.text(bedrockBar(hydration,air)):javaBar(hydration,air));
  output.lastOwned=true;output.bedrock=bedrock;return true;
 }
 void hide(Player player){
  Output output=outputs.get(player.getUniqueId());
  if(output!=null&&output.lastOwned&&!output.suppressed(System.nanoTime())){
   player.sendActionBar(output.bedrock?Component.text(BEDROCK_PREFIX+"hide"):Component.text("\uE7F2").font(FONT));output.lastOwned=false;
  }
 }
 void forget(Player player){hide(player);Output old=outputs.remove(player.getUniqueId());if(old!=null)old.detach();}
 void close(){for(Output output:outputs.values())output.detach();outputs.clear();}

 private Output attach(Player player)throws ReflectiveOperationException{
  Object handle=player.getClass().getMethod("getHandle").invoke(player);
  Object listener=field(handle,"net.minecraft.server.network.ServerGamePacketListenerImpl");
  Object connection=field(listener,"net.minecraft.network.Connection");
  Channel channel=(Channel)field(connection,"io.netty.channel.Channel");
  Output output=new Output(channel);
  channel.eventLoop().execute(()->{
   if(channel.isActive()&&channel.pipeline().get(HANDLER)==null){channel.pipeline().addBefore("packet_handler",HANDLER,output);output.installed=true;}
  });return output;
 }
 private static Object field(Object owner,String type)throws ReflectiveOperationException{
  for(Class<?> c=owner.getClass();c!=null;c=c.getSuperclass())for(Field f:c.getDeclaredFields())
   if(f.getType().getName().equals(type)){f.setAccessible(true);Object value=f.get(owner);if(value==null)throw new IllegalStateException("Connection not ready");return value;}
  throw new NoSuchFieldException(type);
 }
 static final class Output extends ChannelOutboundHandlerAdapter {
  final Channel channel;
  volatile long externalUntil;
  volatile boolean installed,lastOwned,bedrock;
  Output(Channel channel){this.channel=channel;}
  boolean suppressed(long now){return now<externalUntil;}
  void observe(String text,long now){if(!own(text)){externalUntil=now+MESSAGE_TIME;lastOwned=false;}}
  @Override public void write(ChannelHandlerContext context,Object packet,ChannelPromise promise)throws Exception{
   String name=packet.getClass().getName();
   boolean overlay=name.equals("net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket");
   if(name.equals("net.minecraft.network.protocol.game.ClientboundSystemChatPacket")){
    try{overlay=Boolean.TRUE.equals(packet.getClass().getMethod("overlay").invoke(packet));}catch(ReflectiveOperationException ignored){}
   }
   if(overlay)try{
    Object component=field(packet,"net.minecraft.network.chat.Component");
    String text=(String)Class.forName("net.minecraft.network.chat.Component").getMethod("getString").invoke(component);
    long now=System.nanoTime();
    // Recheck on the actual network event loop as well: a notice may have been
    // queued after the server tick's check but before its hydration packet.
    if(own(text)&&suppressed(now)){io.netty.util.ReferenceCountUtil.release(packet);promise.setSuccess();return;}
    observe(text,now);
   }catch(ReflectiveOperationException failure){externalUntil=System.nanoTime()+MESSAGE_TIME;lastOwned=false;}
   context.write(packet,promise);
  }
  void detach(){channel.eventLoop().execute(()->{if(channel.pipeline().get(HANDLER)==this)channel.pipeline().remove(this);installed=false;});}
 }
}
