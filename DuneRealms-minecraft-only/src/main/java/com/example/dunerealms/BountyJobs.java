package com.example.dunerealms;

import java.sql.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Companion quest authority for the existing native bounty and payment system. */
final class BountyJobs {
 private static final NamespacedKey INTERDICTED=new NamespacedKey("dunerealms","last_bounty_interdiction");
 private static boolean schemaReady;
 private static final Map<UUID,Long> checkTimes=new HashMap<>();
 private BountyJobs(){}
 record Acceptance(UUID issue,UUID receipt,long acceptedAt){}
 private static boolean mysql(Connection c)throws SQLException{String product=c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT);return product.contains("mysql")||product.contains("mariadb");}
 private static void nativeUuid(PreparedStatement q,int slot,UUID uuid,boolean mysql)throws SQLException{if(mysql)q.setString(slot,uuid.toString());else q.setObject(slot,uuid);}
 private static synchronized void schema(Connection c)throws SQLException{if(schemaReady)return;try(var s=c.createStatement()){s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_bounty_issues(target VARCHAR(36) PRIMARY KEY,issue_id VARCHAR(36) NOT NULL)");s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_bounty_acceptances(issue_id VARCHAR(36) NOT NULL,hunter VARCHAR(36) NOT NULL,target VARCHAR(36) NOT NULL,accepted_at BIGINT NOT NULL,PRIMARY KEY(issue_id,hunter))");schemaReady=true;}}
 private static void setEpoch(Connection c,UUID target,UUID issue,boolean mysql)throws SQLException{try(var q=c.prepareStatement(mysql?"INSERT INTO dune_bounty_issues(target,issue_id) VALUES(?,?) ON DUPLICATE KEY UPDATE issue_id=VALUES(issue_id)":"INSERT INTO dune_bounty_issues(target,issue_id) VALUES(?,?) ON CONFLICT(target) DO UPDATE SET issue_id=EXCLUDED.issue_id")){q.setString(1,target.toString());q.setString(2,issue.toString());q.executeUpdate();}}
 static void issue(SharedDatabase db,UUID target,String world,int reward)throws SQLException{
  try(var c=db.connect()){boolean mysql=mysql(c);schema(c);c.setAutoCommit(false);try{
   try(var q=c.prepareStatement(mysql?"INSERT INTO dune_bounties(target,world,reward,claimed,hunter) VALUES(?,?,?,FALSE,NULL) ON DUPLICATE KEY UPDATE world=VALUES(world),reward=VALUES(reward),claimed=FALSE,hunter=NULL":"INSERT INTO dune_bounties(target,world,reward,claimed,hunter) VALUES(?,?,?,FALSE,NULL) ON CONFLICT(target) DO UPDATE SET world=EXCLUDED.world,reward=EXCLUDED.reward,claimed=FALSE,hunter=NULL")){nativeUuid(q,1,target,mysql);q.setString(2,world);q.setInt(3,reward);q.executeUpdate();}
   setEpoch(c,target,UUID.randomUUID(),mysql);c.commit();
  }catch(SQLException failure){c.rollback();throw failure;}}
 }
 private static UUID epoch(Connection c,UUID target)throws SQLException{try(var q=c.prepareStatement("SELECT issue_id FROM dune_bounty_issues WHERE target=? FOR UPDATE")){q.setString(1,target.toString());try(var r=q.executeQuery()){return r.next()?UUID.fromString(r.getString(1)):null;}}}
 private static boolean eligible(Player p){return p!=null&&p.isOnline()&&!p.isDead()&&p.getWorld().getName().equalsIgnoreCase("arrakis")&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE);}
 private static Acceptance acceptance(Connection c,UUID issue,UUID hunter)throws SQLException{if(issue==null)return null;try(var q=c.prepareStatement("SELECT accepted_at FROM dune_bounty_acceptances WHERE issue_id=? AND hunter=?")){q.setString(1,issue.toString());q.setString(2,hunter.toString());try(var r=q.executeQuery()){return r.next()?new Acceptance(issue,UUID.nameUUIDFromBytes((issue+":"+hunter).getBytes(StandardCharsets.UTF_8)),r.getLong(1)):null;}}}
 static Acceptance accept(SharedDatabase db,Player hunter,Player target)throws SQLException{
  if(!eligible(hunter)||!eligible(target)||hunter.equals(target))throw new IllegalArgumentException("Choose a different active Arrakis bounty target.");
  try(var c=db.connect()){boolean mysql=mysql(c);schema(c);c.setAutoCommit(false);try{
   try(var q=c.prepareStatement("SELECT world,reward FROM dune_bounties WHERE target=? AND claimed=FALSE FOR UPDATE")){nativeUuid(q,1,target.getUniqueId(),mysql);try(var r=q.executeQuery()){if(!r.next()||!r.getString(1).equalsIgnoreCase("arrakis")||r.getInt(2)<=0)throw new IllegalArgumentException("That bounty is no longer active on Arrakis.");}}
   UUID issue=epoch(c,target.getUniqueId());if(issue==null){issue=UUID.randomUUID();setEpoch(c,target.getUniqueId(),issue,mysql);}Acceptance prior=acceptance(c,issue,hunter.getUniqueId());if(prior!=null){c.commit();return prior;}
   long now=System.currentTimeMillis();try(var q=c.prepareStatement("INSERT INTO dune_bounty_acceptances(issue_id,hunter,target,accepted_at) VALUES(?,?,?,?)")){q.setString(1,issue.toString());q.setString(2,hunter.getUniqueId().toString());q.setString(3,target.getUniqueId().toString());q.setLong(4,now);q.executeUpdate();}c.commit();return new Acceptance(issue,UUID.nameUUIDFromBytes((issue+":"+hunter.getUniqueId()).getBytes(StandardCharsets.UTF_8)),now);
  }catch(SQLException|RuntimeException failure){c.rollback();throw failure;}}
 }
 static Acceptance current(SharedDatabase db,UUID target,UUID hunter,boolean claimed)throws SQLException{
  try(var c=db.connect()){boolean mysql=mysql(c);schema(c);c.setAutoCommit(false);try{
   try(var q=c.prepareStatement("SELECT world,claimed,hunter FROM dune_bounties WHERE target=? FOR UPDATE")){nativeUuid(q,1,target,mysql);try(var r=q.executeQuery()){if(!r.next()||!r.getString(1).equalsIgnoreCase("arrakis")||r.getBoolean(2)!=claimed||(claimed&&!hunter.toString().equalsIgnoreCase(r.getString(3)))){c.commit();return null;}}}
   var a=acceptance(c,epoch(c,target),hunter);c.commit();return a;
  }catch(SQLException failure){c.rollback();throw failure;}}
 }
 static void receipt(Player player,String kind,Acceptance acceptance,long at){if(!eligible(player)||acceptance==null)return;var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");if(translator==null||!translator.isEnabled())return;try{translator.getClass().getMethod("recordBountyActivity",Player.class,String.class,UUID.class,long.class).invoke(translator,player,kind,acceptance.receipt(),at);}catch(ReflectiveOperationException failure){translator.getLogger().warning("Native bounty quest receipt unavailable");}}
 static void interdiction(SharedDatabase db,Player hunter,Player target){if(!eligible(hunter)||!eligible(target)||hunter.equals(target))return;long now=System.currentTimeMillis();UUID pair=UUID.nameUUIDFromBytes((target.getUniqueId()+":"+hunter.getUniqueId()).getBytes(StandardCharsets.UTF_8));if(now-checkTimes.getOrDefault(pair,0L)<2000)return;if(checkTimes.size()>4096)checkTimes.entrySet().removeIf(e->now-e.getValue()>60000);checkTimes.put(pair,now);try{if(current(db,target.getUniqueId(),hunter.getUniqueId(),false)!=null)target.getPersistentDataContainer().set(INTERDICTED,PersistentDataType.LONG,now);}catch(SQLException unavailable){/* No verified accepted bounty, no interdiction credit. */}}
 static void command(SharedDatabase db,Player player,String[] args){
  if(!eligible(player)){player.sendMessage(ChatColor.RED+"Bounty jobs are available on Arrakis in Survival or Adventure mode.");return;}
  try{if(args.length==3&&args[1].equalsIgnoreCase("accept")){Player target=Bukkit.getPlayerExact(args[2]);if(target==null)throw new IllegalArgumentException("Choose an active listed Arrakis target.");Acceptance a=accept(db,player,target);receipt(player,"bounty_accept",a,a.acceptedAt());player.sendMessage(ChatColor.GOLD+"Accepted bounty on "+target.getName()+". Complete the actual native bounty to claim the quest.");return;}
   try(var c=db.connect();var q=c.prepareStatement("SELECT target,reward FROM dune_bounties WHERE claimed=FALSE AND world='arrakis' ORDER BY reward DESC LIMIT 100");var r=q.executeQuery()){player.sendMessage(ChatColor.GOLD+"Active Arrakis bounty jobs:");int count=0;while(r.next()&&count<25){Player target=Bukkit.getPlayer(UUID.fromString(r.getString(1)));if(eligible(target)&&!target.equals(player)){player.sendMessage(ChatColor.YELLOW+target.getName()+" · "+r.getInt(2)+" Solaris · /dune bounty accept "+target.getName());count++;}}if(count==0)player.sendMessage("No active online Arrakis bounties.");}
  }catch(SQLException|IllegalArgumentException failure){player.sendMessage(ChatColor.RED+(failure instanceof IllegalArgumentException?failure.getMessage():"Bounty jobs are temporarily unavailable."));}
 }
}
