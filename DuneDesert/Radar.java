package com.dunerealms.desert;

import java.util.*;
import java.nio.ByteBuffer;
import java.lang.reflect.Method;
import io.netty.channel.*;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class Radar {
    private static final String CHANNEL="dunerealms:radar";
    private static final String FILTER="dune_arrakis_radar";
    private final Plugin core=Bukkit.getPluginManager().getPlugin("DuneCore");
    private final Plugin plugin;
    private final Method faction;
    private final Map<UUID,View> views=new HashMap<>();
    private static final class View extends ChannelOutboundHandlerAdapter {
        volatile Set<UUID> hidden=Set.of();
        Set<UUID> nearby=null;
        int refresh;
        @Override public void write(ChannelHandlerContext ctx,Object msg,ChannelPromise promise)throws Exception{
            if(msg instanceof ClientboundTrackedWaypointPacket w &&
                !"UNTRACK".equals(String.valueOf((Object)w.operation())) &&
                w.waypoint().id().left().filter(hidden::contains).isPresent()){
                promise.trySuccess();return;
            }
            ctx.write(msg,promise);
        }
    }
    Radar(Plugin plugin){
        this.plugin=plugin;
        try{faction=core.getClass().getMethod("factionOf",Player.class);}
        catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin,CHANNEL);
    }
    private boolean fremen(Player player){
        try{return "Fremen".equalsIgnoreCase((String)faction.invoke(core,player));}
        catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
    }
    private static ChannelPipeline pipe(Player player){
        return ((CraftPlayer)player).getHandle().connection.connection.channel.pipeline();
    }
    void join(Player p){
        View view=new View();
        views.put(p.getUniqueId(),view);
        pipe(p).addBefore("packet_handler",FILTER,view);
        refresh();
    }
    void refresh(){
        var world=Bukkit.getWorld("arrakis");
        if(world==null)return;
        Set<UUID> ids=new HashSet<>();
        for(Player p:world.getPlayers())if(fremen(p))ids.add(p.getUniqueId());
        var concealed=Set.copyOf(ids);
        Set<UUID> reveal=new HashSet<>();
        for(Player viewer:Bukkit.getOnlinePlayers()){
            View view=views.get(viewer.getUniqueId());
            if(view==null)continue;
            Set<UUID> next=viewer.getWorld()!=world||ids.contains(viewer.getUniqueId())?Set.of():concealed;
            if(!next.equals(view.hidden)){
                var old=view.hidden;view.hidden=next;
                for(UUID id:old)if(!next.contains(id))reveal.add(id);
                for(UUID id:next)if(!old.contains(id))
                    ((CraftPlayer)viewer).getHandle().connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
            }
            if(!viewer.getListeningPluginChannels().contains(CHANNEL)){view.nearby=null;continue;}
            Set<UUID> nearby=new HashSet<>();
            for(UUID id:next){
                var target=Bukkit.getPlayer(id);
                if(target!=null && target.getTrackedBy().contains(viewer) && viewer.canSee(target))nearby.add(id);
            }
            if(!nearby.equals(view.nearby)||++view.refresh>=10){send(viewer,nearby);view.nearby=nearby;view.refresh=0;}
        }
        for(UUID id:reveal)remake(id);
    }
    private void send(Player viewer,Set<UUID> ids){
        ByteBuffer b=ByteBuffer.allocate(16*ids.size());
        for(UUID id:ids)b.putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
        viewer.sendPluginMessage(plugin,CHANNEL,b.array());
    }
    private void remake(UUID id){
        if(Bukkit.getPlayer(id) instanceof CraftPlayer p){
            var handle=p.getHandle();
            handle.level().getWaypointManager().remakeConnections(handle);
        }
    }
    void quit(Player p){
        if(views.remove(p.getUniqueId())!=null && pipe(p).get(FILTER)!=null)pipe(p).remove(FILTER);
    }
    void close(){
        for(Player player:Bukkit.getOnlinePlayers())quit(player);
        for(Player player:Bukkit.getOnlinePlayers())remake(player.getUniqueId());
    }
}
