package com.dunerealms.desert;

import java.nio.file.*;
import java.util.*;
import java.sql.Connection;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class SpiceQuota implements CommandExecutor,Runnable {
    static final long WEEK=604800000L, NOTICE=600000L, BATTLE=900000L;
    static final List<String> HOUSES=List.of("Atreides","Harkonnen","Corrino","Ordos","Fremen");
    private final Plugin core=Bukkit.getPluginManager().getPlugin("DuneCore");
    private final Desert plugin;
    private final Path file;
    private final YamlConfiguration ledger=new YamlConfiguration();
    private int hold;
    private boolean missed;
    static boolean mayChallenge(long now,long due,long week,int paid,int target,String phase){
        return now>=due && paid<target && target>0 && "collecting".equals(phase)
            && now/WEEK==week && now+NOTICE+BATTLE<(week+1)*WEEK;
    }
    static int capture(int held,boolean emperorPresent,boolean contested){
        return emperorPresent&&!contested ? held+1 : 0;
    }

    SpiceQuota(Desert plugin){
        this.plugin=plugin;
        file=plugin.getDataFolder().toPath().resolve("imperial-treasury.yml");
        try{
            Files.createDirectories(file.getParent());
            if(Files.exists(file))ledger.load(file.toFile());
        }catch(Exception e){throw new IllegalStateException("Treasury unreadable",e);}
    }

    private void save() throws Exception {
        Path tmp=file.resolveSibling("treasury.tmp");
        ledger.save(tmp.toFile());
        Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    private String faction(Player p)throws Exception{
        return (String)core.getClass().getMethod("factionOf",Player.class).invoke(core,p);
    }
    private Connection connect()throws Exception{
        Object db=core.getClass().getMethod("sharedDatabase").invoke(core);
        return (Connection)db.getClass().getMethod("connect").invoke(db);
    }
    record Term(long week,String emperor,String house){}
    static Term appointment(YamlConfiguration data,long now){
        long week=now/WEEK;
        String root="appointments.steward.";
        String emp=data.getString(root+"emperor",""),house=data.getString(root+"house","");
        var votes=data.getConfigurationSection("votes.emperor."+week+".tally");
        if(votes==null||!HOUSES.contains(house)||emp.isEmpty()||data.getLong(root+"week",-1)!=week)return null;
        String winner="";int best=0;
        for(String id:votes.getKeys(false)){
            int n=votes.getInt(id);
            if(n>best || n==best && id.compareTo(winner)<0){winner=id;best=n;}
        }
        return best>0&&emp.equals(winner)?new Term(week,emp,house):null;
    }
    private Term current()throws Exception{
        try(var db=connect();var q=db.prepareStatement("SELECT yaml FROM dune_politics WHERE id=1");var r=q.executeQuery()){
            if(!r.next())return null;
            var data=new YamlConfiguration();data.loadFromString(r.getString(1));
            return appointment(data,System.currentTimeMillis());
        }
    }
    private boolean valid(Term term){
        return term!=null&&term.week()==ledger.getLong("week",-1)&&term.emperor().equals(ledger.getString("emperor"))&&term.house().equals(ledger.getString("house"));
    }
    private void announce(String message){
        for(Player p:Bukkit.getOnlinePlayers())p.sendMessage("[Imperial Treasury] "+message);
        plugin.getLogger().info(message);
    }
    static boolean raw(ItemStack item){
        if(item.getType()!=Material.ORANGE_DYE||!item.hasItemMeta())return false;
        var tags=item.getItemMeta().getPersistentDataContainer();
        String engine=tags.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);
        return !tags.has(new NamespacedKey("dunerealms","preview_only"))&&(engine==null||engine.equals("spice"))
            &&"spice".equals(tags.get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING));
    }
    private String progress(){
        return ledger.getString("house")+" • "+ledger.getInt("paid")+"/"+ledger.getInt("target")+" Melange • due "+
            java.time.Instant.ofEpochMilli(ledger.getLong("due"))+" • "+ledger.getString("phase");
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p)||!p.getWorld().getName().equals("arrakis")){sender.sendMessage("Arrakis only.");return true;}
        if(!p.isOnline())return true;
        String before=ledger.saveToString();
        try{
            var term=current();
            if(term==null){p.sendMessage("No active Spice Rights appointment.");return true;}
            boolean emperor=p.getUniqueId().toString().equals(term.emperor());
            long now=System.currentTimeMillis();
            if(args.length==0){
                p.sendMessage(valid(term)?progress():term.house()+" holds Spice Rights. Awaiting an Imperial quota.");
                if(valid(term)&&"war".equals(ledger.getString("phase")))p.sendMessage(battleInfo());
                return true;
            }
            if(args[0].equalsIgnoreCase("decree")&&args.length==3&&emperor){
                if(valid(term)){p.sendMessage("This appointment already has a binding decree.");return true;}
                int amount=Integer.parseInt(args[1]),hours=Integer.parseInt(args[2]);
                long due=now+3600000L*hours;
                if(amount<1||amount>1000000||hours<1||hours>168||due+NOTICE+BATTLE>=(term.week()+1)*WEEK){
                    p.sendMessage("Choose 1–1,000,000 spice and whole hours ending at least 25 minutes before elections.");return true;
                }
                ledger.set("week",term.week());ledger.set("house",term.house());ledger.set("emperor",term.emperor());
                ledger.set("due",due);ledger.set("target",amount);ledger.set("paid",0);ledger.set("phase","collecting");
                ledger.set("battle",null);save();missed=false;hold=0;
                announce("Imperial decree: "+progress()+". Deliver held spice with /spicequota deliver.");
                return true;
            }
            if(!valid(term)){p.sendMessage("No binding quota.");return true;}
            if(args[0].equalsIgnoreCase("deliver")&&args.length==1){
                var item=p.getInventory().getItemInMainHand();
                if(!term.house().equalsIgnoreCase(faction(p))||p.getGameMode()!=GameMode.SURVIVAL||!raw(item)){
                    p.sendMessage("Only the appointed House may deliver held raw Melange in survival.");return true;
                }
                int left=ledger.getInt("target")-ledger.getInt("paid");
                if(now>=ledger.getLong("due")||left<=0||!"collecting".equals(ledger.getString("phase"))){p.sendMessage("Deliveries closed.");return true;}
                int take=Math.min(left,item.getAmount());
                String receipt="receipts."+term.week()+"."+term.house()+"."+p.getUniqueId();
                ledger.set(receipt,ledger.getLong(receipt)+take);
                ledger.set("treasury",ledger.getLong("treasury")+take);
                ledger.set("paid",ledger.getInt("paid")+take);
                if(take==left)ledger.set("phase","fulfilled");
                ItemStack original=item.clone();item.subtract(take);
                try{save();}catch(Exception failure){p.getInventory().setItemInMainHand(original);throw failure;}
                p.sendMessage("Delivered "+take+" spice directly to the Imperial treasury. "+progress());
                if(take==left)announce(term.house()+" fulfilled the spice quota.");
                return true;
            }
            if(args[0].equalsIgnoreCase("war")&&args.length==2&&emperor){
                String next=HOUSES.stream().filter(h->h.equalsIgnoreCase(args[1])).findFirst().orElse(null);
                if(next==null||next.equals(term.house())||p.getGameMode()!=GameMode.SURVIVAL||!p.getWorld().getPVP()||
                   !mayChallenge(now,ledger.getLong("due"),term.week(),ledger.getInt("paid"),ledger.getInt("target"),ledger.getString("phase"))){
                    p.sendMessage("Requires a missed quota, another House and 25 minutes remaining in this term.");return true;
                }
                var loc=p.getLocation();
                if(!p.isOnGround()||!loc.getBlock().getRelative(0,-1,0).getType().isSolid()||
                   loc.distanceSquared(p.getWorld().getSpawnLocation())<128*128||
                   p.getWorld().getHighestBlockYAt(loc)!=loc.getBlockY()-1){
                    p.sendMessage("Choose an open surface at least 128 blocks from spawn.");return true;
                }
                ledger.set("phase","war");ledger.set("battle.start",now+NOTICE);ledger.set("battle.next",next);
                ledger.set("battle.point",loc);save();hold=0;
                announce("The Emperor challenges "+term.house()+" for "+next+". "+battleInfo());return true;
            }
            return false;
        }catch(NumberFormatException e){return false;}
        catch(Exception e){
            try{ledger.loadFromString(before);}catch(Exception ignored){plugin.getServer().getPluginManager().disablePlugin(plugin);}
            plugin.getLogger().severe("Spice quota operation failed: "+e);p.sendMessage("Treasury unavailable.");return true;
        }
    }
    private String battleInfo(){
        var l=ledger.getLocation("battle.point");
        return "Battle at "+l.getBlockX()+", "+l.getBlockY()+", "+l.getBlockZ()+" starts "+java.time.Instant.ofEpochMilli(ledger.getLong("battle.start"))+
            ". Defend within 16 blocks for 15 minutes. The Emperor needs 120 consecutive uncontested seconds.";
    }
    private boolean present(Player player,Location point){
        return player!=null&&!player.isDead()&&player.getGameMode()==GameMode.SURVIVAL&&!player.isFlying()
            &&player.getWorld()==point.getWorld()&&player.getLocation().distanceSquared(point)<=256;
    }
    private void replace()throws Exception{
        try(var db=connect()){
            db.setAutoCommit(false);
            try{
                var data=new YamlConfiguration();
                try(var q=db.prepareStatement("SELECT yaml FROM dune_politics WHERE id=1 FOR UPDATE");var r=q.executeQuery()){
                    if(!r.next())throw new IllegalStateException("Missing political record");
                    data.loadFromString(r.getString(1));
                }
                if(!valid(appointment(data,System.currentTimeMillis())))throw new IllegalStateException("Appointment changed");
                data.set("appointments.steward.house",ledger.getString("battle.next"));
                try(var q=db.prepareStatement("UPDATE dune_politics SET yaml=? WHERE id=1")){
                    q.setString(1,data.saveToString());if(q.executeUpdate()!=1)throw new IllegalStateException("No appointment updated");
                }
                db.commit();
            }catch(Exception e){db.rollback();throw e;}
        }
    }
    public void run(){
        long now=System.currentTimeMillis();
        if(now/WEEK!=ledger.getLong("week",-1))return;
        try{
            if(!missed&&"collecting".equals(ledger.getString("phase"))&&now>=ledger.getLong("due")){
                missed=true;
                if(valid(current()))announce("Quota missed by "+ledger.getString("house")+". The Emperor may declare war on Arrakis with /spicequota war <house>.");
            }
            if(!"war".equals(ledger.getString("phase")))return;
            long start=ledger.getLong("battle.start");
            if(now<start)return;
            if(now>=start+BATTLE){
                ledger.set("phase","defended");save();announce("The defenders retain Spice Rights.");return;
            }
            var point=ledger.getLocation("battle.point");
            var emperor=Bukkit.getPlayer(UUID.fromString(ledger.getString("emperor")));
            boolean contested=false;
            for(Player p:point.getWorld().getPlayers())if(p!=emperor&&present(p,point)&&ledger.getString("house").equalsIgnoreCase(faction(p)))contested=true;
            hold=capture(hold,present(emperor,point),contested);
            if((now-start)/1000%60==0)announce(battleInfo()+" Control: "+hold+"/120.");
            if(hold>=120){
                hold=0;replace();ledger.set("phase","replaced");save();
                announce("Imperial victory! Spice Rights pass to "+ledger.getString("battle.next")+".");
            }
        }catch(Exception e){hold=0;plugin.getLogger().warning("Quota check failed: "+e);}
    }
}
