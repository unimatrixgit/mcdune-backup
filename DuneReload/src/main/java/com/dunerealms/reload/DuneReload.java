package com.dunerealms.reload;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.file.Files;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.zip.ZipFile;

public final class DuneReload extends JavaPlugin implements Listener {
    // Dedicated additive layer. Never remove the network's required pack.
    static final UUID ID = UUID.fromString("df4a1409-96f2-4c28-9c50-7fbe5d718d8b");
    record Layer(String url, String sha256, String sha1) {}
    private Layer active, previous;
    private boolean busy;
    private final Map<String,Runnable> hooks = new HashMap<>();

    public void onEnable() {
        saveDefaultConfig();
        Bukkit.getPluginManager().registerEvents(this,this);
        active = read("active");
        previous = read("previous");
    }
    private Layer read(String key) {
        String url=getConfig().getString(key+".url","");
        if(url.isEmpty())return null;
        return checked(url,getConfig().getString(key+".sha256",""),getConfig().getString(key+".sha1",""));
    }
    static Layer checked(String url,String sha256,String sha1) {
        if(!url.matches("https://www[.]dunerealms[.]com/downloads/DuneRealms-[A-Za-z0-9_-]+-[a-f0-9]{40}[.]zip")
                || !sha256.matches("[a-f0-9]{64}") || !sha1.matches("[a-f0-9]{40}"))
            throw new IllegalArgumentException("Expected a versioned DuneRealms pack with both hashes");
        return new Layer(url,sha256,sha1);
    }
    public void register(org.bukkit.plugin.Plugin owner,Runnable update) {
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException();
        hooks.put(owner.getName().toLowerCase(Locale.ROOT),()->{
            if(!owner.isEnabled())throw new IllegalStateException("Plugin offline");
            update.run();
        });
    }
    @EventHandler public void disabled(org.bukkit.event.server.PluginDisableEvent e){
        hooks.remove(e.getPlugin().getName().toLowerCase(Locale.ROOT));
    }
    private void offer(Player p) {
        if(!p.isOnline() || p.getUniqueId().getMostSignificantBits()==0 || p.getName().startsWith("."))return;
        if(active!=null)p.addResourcePack(ID,active.url(),HexFormat.of().parseHex(active.sha1()),"DuneRealms visual update",false);
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(this,()->offer(e.getPlayer()),80L);
    }
    @EventHandler public void status(PlayerResourcePackStatusEvent e) {
        if(ID.equals(e.getID()))getLogger().info(e.getPlayer().getName()+" pack "+e.getStatus());
    }
    private static void verify(Layer layer) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(layer.url())).timeout(Duration.ofSeconds(30)).GET().build();
        var temp=Files.createTempFile("dune-layer-", ".zip");
        try(var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
            var response=client.send(request,HttpResponse.BodyHandlers.ofFile(temp));
            if(response.statusCode()!=200 || Files.size(temp)>64*1024*1024)throw new IllegalArgumentException("Download failed or too large");
            byte[] data=Files.readAllBytes(temp);
            for(String algo:List.of("SHA-256","SHA-1")){
                String digest=HexFormat.of().formatHex(java.security.MessageDigest.getInstance(algo).digest(data));
                if(!digest.equals(algo.equals("SHA-1")?layer.sha1():layer.sha256()))throw new IllegalArgumentException("Pack hash mismatch");
            }
            try(ZipFile zip=new ZipFile(temp.toFile())){
                if(zip.getEntry("pack.mcmeta")==null || zip.stream().noneMatch(e->e.getName().startsWith("assets/")))
                    throw new IllegalArgumentException("Invalid pack");
            }
        }finally{Files.deleteIfExists(temp);}
    }
    private void put(String key,Layer layer){
        getConfig().set(key,null);
        if(layer==null)return;
        getConfig().set(key+".url",layer.url());
        getConfig().set(key+".sha256",layer.sha256());
        getConfig().set(key+".sha1",layer.sha1());
    }
    private void apply(Layer layer,CommandSender sender){
        previous=active; active=layer;
        put("previous",previous);put("active",active);saveConfig();
        for(Player p:Bukkit.getOnlinePlayers()){
            if(active==null)p.removeResourcePack(ID);else offer(p);
        }
        getLogger().info(sender.getName()+" selected "+active);
        sender.sendMessage("Layer changed. Check client results in the server log.");
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof ConsoleCommandSender) && !sender.hasPermission("dunerealms.reload"))return true;
        if(args.length==0 || args[0].equals("status")){
            sender.sendMessage("Active "+active+" | Previous "+previous+" | Hooks "+hooks.keySet()+" | Busy "+busy);
            return true;
        }
        if(busy){sender.sendMessage("Pack verification in progress.");return true;}
        try{
            if(args[0].equals("refresh")){
                if(active!=null)Bukkit.getOnlinePlayers().forEach(this::offer);
                sender.sendMessage(active==null?"No active layer.":"Layer offered again.");return true;
            }
            if(args[0].equals("settings") && args.length==2){
                Runnable hook=hooks.get(args[1].toLowerCase(Locale.ROOT));
                if(hook==null)sender.sendMessage("No live update hook registered.");
                else {hook.run();sender.sendMessage("Settings refreshed.");}
                return true;
            }
            if(!List.of("apply","rollback").contains(args[0]))return false;
            boolean rollback=args[0].equals("rollback");
            if (!rollback) reloadConfig();
            Layer next=rollback?previous:read("candidate");
            if(next==null && rollback && active!=null){apply(null,sender);return true;}
            if(next==null || next.equals(active)){sender.sendMessage("No different layer available.");return true;}
            busy=true;
            Bukkit.getScheduler().runTaskAsynchronously(this,()->{
                try{
                    verify(next);
                    Bukkit.getScheduler().runTask(this,()->{busy=false;
                        if(sender instanceof Player player && (!player.isOnline() || !player.hasPermission("dunerealms.reload")))return;
                        apply(next,sender);});
                }catch(Exception e){
                    Bukkit.getScheduler().runTask(this,()->{busy=false;sender.sendMessage("Layer unchanged. "+e.getMessage());});
                }
            });
        }catch(RuntimeException e){sender.sendMessage("Update failed. "+e.getMessage());}
        return true;
    }
}