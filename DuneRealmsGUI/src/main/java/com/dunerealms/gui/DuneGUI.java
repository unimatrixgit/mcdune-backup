package com.dunerealms.gui;



import com.google.gson.*;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;

/** Lobby presentation only. Character authority and committed keys remain central. */
public final class DuneGUI extends JavaPlugin implements Listener,CommandExecutor {
 public void openOrganisationServices(Player player,String kind,String id){if(!Bukkit.isPrimaryThread()||!player.isOnline())return;organisations.openHomeNpc(player,kind.equals("clan")?"clans":"companies",id);}
 public boolean menuAssetsLoaded(Player player){return MCGUIMenus.assetsLoaded(player);}
 public boolean presentSuppliedMenu(Player player,String title,String html,Map<Integer,Runnable> actions,Runnable close){return MCGUIMenus.showDocument(player,title,html,actions,close);}

 public void warObjective(Player player,JsonObject target,Runnable capture){if(!Bukkit.isPrimaryThread()||!isEnabled())throw new IllegalStateException("Open objectives on the server thread");organisations.warObjective(player,target,capture);}
 private HouseBridge bridge;
 private OrganisationMenus organisations;
 private MCGUIMenus modernMenus;
 private QuestMenus quests;
 private WarMenus warMenus;
 private PolQuestNpc polQuestNpcs;
 public void updateImperialQuestNpc(UUID uuid,String name,String term){if(polQuestNpcs!=null)polQuestNpcs.imperialAppearance(uuid,name,term);}
 public void openNativeQuestContact(Player p,String role){if(polQuestNpcs!=null)polQuestNpcs.nativeContact(p,role);}
 private ExchangeMenus exchange;
 private SpiceMenus spice;
 private ItemPreviewMenu itemPreviews;
 private final Map<UUID,UUID> requests=new HashMap<>();
 private final Map<UUID,JsonObject> records=new HashMap<>();
 private BossBar departure;
 private long warNoticeUntil;
 private static boolean instant(JsonObject q){return q.has("instantTravel")&&q.get("instantTravel").getAsBoolean();}
 private void sendHome(Player p,String destination){
  if(!lobby(p))return;
  fetch(p,null,0,null,data->{
   if(!GuildRoutes.allowed(selection(data),destination)||permit(data)==null)return;
   var request=new JsonObject();request.addProperty("action","quote");
   guildRequest(p,request,q->{
    var route=GuildRoutes.catalog(q).get(destination);
    data.add("guildQuote",q);
    if(!instant(q)||route==null||!route.available()||route.fareMinor()!=0||!quotedDestinations(q).contains(destination)){
     renderTravelMenu(p,data);return;
    }
    bookPassage(p,data,destination);
   });
  });
 }

 private NamespacedKey registrar;
 private PersonalSidebar sidebar;
 private PublicNameplates nameplates;
 private final Map<UUID,DragonController.Detached> detached=new HashMap<>();
 private final Set<UUID> dragonWarnings=new HashSet<>();
 private ExistingGuildService guild;
 private final GuildBookings bookings=new GuildBookings();
 private final Set<UUID> boarding=new HashSet<>();
 private final Set<UUID> guiPackLoaded=new HashSet<>();
 private final Map<UUID,NetworkArtworkPolicy.Pack> offeredGuiPacks=new HashMap<>();
 private NetworkArtworkPolicy.Pack guiPack(Player player){
  boolean inLobby=lobby(player);
  var file=new java.io.File(getDataFolder(),"gui-pack.yml");if(!file.isFile())return NetworkArtworkPolicy.select(inLobby,null,null);
  var data=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
  String prefix="world.";
  return NetworkArtworkPolicy.select(inLobby,data.getString(prefix+"url"),data.getString(prefix+"sha1"));
 }
 private long lastDepartureNotice=-1;
 static final int[] CENTRES={10,13,16,29,33};
 static final String[] IDS={"atreides","harkonnen","corrino","ordos","fremen"};
 private static final Set<String> HOUSE_IDS=Set.of(IDS);
 private static final class Screen implements InventoryHolder {
  final UUID owner,worldId;final GuiSession gate;final Map<Integer,Runnable> actions=new HashMap<>();Inventory inventory;
  Screen(Player player){owner=player.getUniqueId();worldId=player.getWorld().getUID();gate=new GuiSession(owner);}
  public Inventory getInventory(){return inventory;}
 }
 @Override public void onEnable(){
  LobbyMaterialLayer.start(this);
  bridge=new HouseBridge();
  spice=new SpiceMenus(this,bridge,p->organisations.console(p));
  exchange=new ExchangeMenus(this,bridge,p->organisations.console(p),p->guiPackLoaded.contains(p.getUniqueId()));
  quests=new QuestMenus(this,bridge,p->organisations.console(p));warMenus=new WarMenus(this,bridge);
  itemPreviews=new ItemPreviewMenu(this,bridge,p->guiPackLoaded.contains(p.getUniqueId()));
  organisations=new OrganisationMenus(this,bridge,p->fetch(p,null,0,null,data->mentat(p,data)),p->openGuild(p,null),p->fetch(p,null,0,null,data->select(p,data,null)),p->quests.open(p),p->exchange.open(p),p->spice.open(p),p->guiPackLoaded.contains(p.getUniqueId()));
  registrar=new NamespacedKey(this,"house_registrar"); com.dunerealms.npc.CitizensBridge.start(this,registrar,new NamespacedKey("dunerealms","quartermaster"),new NamespacedKey("dunerealms","quest_character"));
  modernMenus=new MCGUIMenus(this);
  var centralSettings=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File(getDataFolder(),"menu-pack.yml"));
  if("server".equals(centralSettings.getString("delivery")))new CentralItemModels(this);

  sidebar=new PersonalSidebar(this);nameplates=new PublicNameplates(this);
  for(String command:List.of("start","spice","sellall","exchange","house","mentat","drgui","drscoreboard","guildtravel","clan","company","polgui"))Objects.requireNonNull(getCommand(command)).setExecutor(this);
  try{guild=new ExistingGuildService(p->spice.open(p),(p,world)->openGuild(p,world),p->exchange.open(p),p->quests.open(p),p->organisations.console(p),p->{if(!sidebar.enabled(p))sidebar.toggle(p);refreshSidebar(p);p.sendMessage("Your central bank balance appears in your personal scoreboard.");});getLogger().info("Spacing Guild lobby entry connected to current House keys and twenty-minute boarding windows.");}catch(RuntimeException unavailable){getLogger().warning("Spacing Guild travel consumer unavailable; no journeys can be booked.");}
  getServer().getPluginManager().registerEvents(this,this);
  departure=Bukkit.createBossBar("Spacing Guild · next Imperial departure",BarColor.YELLOW,BarStyle.SOLID);
  Bukkit.getScheduler().runTaskTimer(this,this::tick,20L,20L);
  Bukkit.getScheduler().runTaskLater(this,this::ensureRegistrar,40L);
  new QuartermasterNpc(this,p->quests.quartermaster(p,()->exchange.open(p),()->exchange.openKits(p)));
  polQuestNpcs=new PolQuestNpc(this,(p,role)->{if(role.key().equals("war_marshal"))warMenus.open(p);else quests.openRole(p,role);});
  Bukkit.getScheduler().runTaskTimer(this,()->{for(Player p:Bukkit.getOnlinePlayers()){removeOldNavigators(p);refreshSidebar(p);}},80L,600L);
  getLogger().info("House selector and Mentat screens enabled; central J.A.R.V.I.S. bridge; no Core/Lobby replacement.");
 }
 @Override public void onDisable(){if(modernMenus!=null)modernMenus.close();if(nameplates!=null)nameplates.close();if(exchange!=null)exchange.close();if(itemPreviews!=null)itemPreviews.close();if(quests!=null)quests.close();requests.clear();records.clear();bookings.clear();boarding.clear();if(guild!=null)guild.close();GuiSession.clear();if(sidebar!=null)sidebar.clear();for(var controller:detached.values())try{controller.restore();}catch(ReflectiveOperationException ignored){}detached.clear();if(departure!=null)departure.removeAll();for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof Screen)p.closeInventory();}
 private boolean lobby(Player p){return p.getWorld().getName().equals("guild_lobby");}
 @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
  if(command.getName().equals("send")){
   if(sender==Bukkit.getConsoleSender()&&args.length==2){
    Player target=Bukkit.getPlayerExact(args[0]);
    if(target!=null)sendHome(target,args[1]);
   }
   return true;
  }
  if(sender instanceof Player player&&ExchangeEntryPoint.matches(command.getName(),args)){exchange.open(player);return true;}
  if(sender instanceof Player supplied&&SuppliedMenus.command(supplied,command.getName(),args))return true;
  if(sender instanceof Player p&&command.getName().equals("sellall")){spice.sellAll(p,args.length==0?"guild":args[0].toLowerCase(Locale.ROOT));return true;}
  if(sender instanceof Player p&&(command.getName().equals("spice")||command.getName().equals("drgui")&&args.length==1&&args[0].equalsIgnoreCase("spice"))){spice.open(p);return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length>0&&args[0].equalsIgnoreCase("previewitem")){try{if(args.length!=3)throw new IllegalArgumentException();int revision=Integer.parseInt(args[2]);if(revision<1||revision>999999)throw new IllegalArgumentException();itemPreviews.open(player,UUID.fromString(args[1]),revision);}catch(IllegalArgumentException invalid){player.sendMessage("Use /drgui previewitem <saved-design-id> <revision>");}return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length==1&&args[0].equalsIgnoreCase("quests")){quests.open(player);return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length==2&&args[0].equalsIgnoreCase("movenpc")){polQuestNpcs.move(player,args[1]);return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length==1&&(args[0].equalsIgnoreCase("lore")||args[0].equalsIgnoreCase("cookbook"))){organisations.cookbook(player);return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length==0){organisations.console(player);return true;}
  if(sender instanceof Player player&&command.getName().equals("drgui")&&args.length==1&&args[0].equalsIgnoreCase("item")){giveCodex(player,true);return true;}
  if(sender instanceof Player member && command.getName().equals("company") && args.length==1 && "home".equalsIgnoreCase(args[0])){
   organisations.open(member,"company-home");
   return true;
  }
  if(sender instanceof Player member&&List.of("clan","company","polgui").contains(command.getName())){organisations.open(member,command.getName().equals("clan")?"clans":command.getName().equals("company")?"companies":"offices");return true;}
  if(!(sender instanceof Player p))return true;
  if(command.getName().equals("rosterkey")){if(args.length!=1)p.sendMessage("Use /rosterkey <team invite code>");else warMenus.accept(p,args[0]);return true;}
  if(command.getName().equals("warmuster")){warMenus.open(p);return true;}
  if(command.getName().equals("start")){quests.starterJournal(p);return true;}
  if(command.getName().equals("drgui")&&args.length==1&&args[0].equalsIgnoreCase("organisations")){organisations.open(p,null);return true;}
  if(command.getName().equals("drgui")&&args.length==1&&args[0].equalsIgnoreCase("pack")){
   p.closeInventory();offerGuiPack(p);
   p.sendMessage("Loading the DuneRealms GUI pack. Reopen your menu after loading.");return true;
  }
  if(command.getName().equals("drscoreboard")||args.length==1&&args[0].equalsIgnoreCase("scoreboard")){toggleSidebar(p);return true;}
  if(command.getName().equals("guildtravel")||args.length==1&&args[0].equalsIgnoreCase("travel")){if(args.length==1&&args[0].equalsIgnoreCase("cancel")){cancelBooking(p);return true;}openGuild(p,null);return true;}
  fetch(p,null,0,null,data->{if(command.getName().equals("mentat")&&selection(data)!=null)mentat(p,data);else select(p,data,null);});return true;
 }
 private void giveCodex(Player p,boolean explain){
  removeOldNavigators(p);
  NamespacedKey itemId=new NamespacedKey("executableitems","ei-id");
  for(ItemStack item:p.getInventory().getContents())if(item!=null&&item.hasItemMeta()&&"dr_imperial_codex".equals(item.getItemMeta().getPersistentDataContainer().get(itemId,PersistentDataType.STRING))){if(explain)p.sendMessage("Your Imperial Codex is already in your inventory.");return;}
  if(p.getInventory().firstEmpty()<0){if(explain)p.sendMessage("Make one inventory slot available, then use /drgui item.");return;}
  try{var item=bridge.menuItem(p);int slot=p.getInventory().firstEmpty();p.getInventory().addItem(item);try{bridge.addedItem(p,item,slot);}catch(Exception eventFailure){getLogger().warning("ExecutableItems inventory hook unavailable: "+eventFailure.getClass().getSimpleName());}if(explain)p.sendMessage("Imperial Codex received. Right-click to open DuneRealms.");}catch(Exception unavailable){if(explain)p.sendMessage("The Imperial Codex item is temporarily unavailable. /drgui still opens your console.");getLogger().warning("Imperial Codex item could not be built: "+unavailable.getClass().getSimpleName());}
 }
 private void removeOldNavigators(Player p){
  var inventory=p.getInventory();for(int slot=0;slot<inventory.getSize();slot++){
   var item=inventory.getItem(slot);if(item==null||!item.hasItemMeta()||(item.getType()!=Material.NETHER_STAR&&item.getType()!=Material.BLAZE_ROD))continue;
   var data=item.getItemMeta().getPersistentDataContainer();for(var key:data.getKeys())if(data.has(key,PersistentDataType.STRING)&&"menu_opener".equals(data.get(key,PersistentDataType.STRING))){inventory.setItem(slot,null);break;}
  }
 }
 private void openGuild(Player p,String requested){if(!lobby(p)){guildReturnMenu(p);return;}fetch(p,null,0,null,data->{String house=selection(data);if(house==null){p.sendMessage("Choose and confirm your House before Guild passage.");select(p,data,null);return;}travelMenu(p,data);});}
 private void guildReturnMenu(Player player){
  String title="Spacing Guild · Return passage";
  String detail="Return to the Guild Lobby to book onward passage.";
  Runnable returnToLobby=()->{
   player.closeInventory();
   try{bridge.returnGuild(player);}
   catch(Exception failure){player.sendMessage("The Guild could not confirm your return. Please retry.");}
  };
  if(BedrockForms.isBedrock(player)){
   BedrockForms.show(this,player,title,detail,List.of(new BedrockForms.Choice("Return to Guild Lobby",detail,returnToLobby)));
   return;
  }
  Screen panel=new Screen(player);
  panel.inventory=Bukkit.createInventory(panel,54,Component.text(title,NamedTextColor.GOLD));
  panel.inventory.setItem(22,icon(player,"Return to Guild Lobby",detail,"drgui_transparent",Material.COMPASS));
  panel.actions.put(22,returnToLobby);
  button(panel,player,45,"Back","Imperial Codex",Material.ARROW,()->organisations.console(player));
  if(MCGUIMenus.show(player,title,detail,panel.inventory,panel.actions,panel.gate))return;
  player.openInventory(panel.inventory);
  expire(panel);
 }
 private static GuildBookings.Permit permit(JsonObject data){String house=selection(data);if(house==null||!data.has("keyId")||data.get("keyId").isJsonNull())return null;try{return new GuildBookings.Permit(house,UUID.fromString(data.get("keyId").getAsString()),data.get("version").getAsInt());}catch(RuntimeException invalid){return null;}}
 private void travelMenu(Player p,JsonObject data){var q=new JsonObject();q.addProperty("action","quote");guildRequest(p,q,quote->{data.add("guildQuote",quote);renderTravelMenu(p,data);});}
 private void guildRequest(Player p,JsonObject input,Consumer<JsonObject> done){UUID id=p.getUniqueId(),world=p.getWorld().getUID();if(!boarding.add(id)){p.sendMessage("J.A.R.V.I.S. is processing your passage.");return;}Bukkit.getScheduler().runTaskAsynchronously(this,()->{JsonObject result=null;String failure=null;try{result=bridge.guild(id,input);}catch(Exception e){failure=e.getMessage();}var response=result;String message=failure;if(!isEnabled())return;Bukkit.getScheduler().runTask(this,()->{if(!boarding.remove(id)||!p.isOnline()||!p.getWorld().getUID().equals(world))return;if(response==null){p.sendMessage(message==null?"The central Guild service is unavailable.":message);return;}done.accept(response);});});}
 private void renderTravelMenu(Player p,JsonObject data){
  String house=selection(data);var home=GuildRoutes.home(house);if(home==null){select(p,data,null);return;}
  var passage = data.getAsJsonObject("guildQuote");
  var eligible = quotedDestinations(passage);
  var catalog = GuildRoutes.catalog(passage);
  var booked=bookings.get(p.getUniqueId());
  warNoticeUntil=instant(passage)?0:Instant.now().getEpochSecond()+1200;
  String detail=instant(passage)?"Travel now. Select an available destination.":"Travel opens at :00, :20 and :40 for five minutes."+(booked==null?"":"\nYour passage is already booked.");
  if(BedrockForms.isBedrock(p)){
   List<BedrockForms.Choice> choices=new ArrayList<>();
   for(var route:GuildRoutes.ALL){
    var offer=catalog.get(route.world());
    String reason=offer==null?guildUnavailable(passage,eligible,route.world()):offer.available()?null:offer.reason();
    String name=offer==null?route.name():offer.name();
    choices.add(new BedrockForms.Choice((reason==null?"§6":"§8")+name+(reason==null?"":" · "+reason),
        reason==null?guildQuoteText(passage,offer)+"\n"+detail:reason,reason==null?()->bookPassage(p,data,route.world()):()->{p.sendMessage(reason);renderTravelMenu(p,data);},
        "https://www.dunerealms.com/assets/gui/guild-world-"+route.world().replace('_','-')+(reason==null?"":"-locked")+"-v1.png"));
   }
   if(booked!=null)choices.add(new BedrockForms.Choice("Cancel booking","No fare has been charged",()->{cancelBooking(p);travelMenu(p,data);}));
   choices.add(new BedrockForms.Choice("Your Mentat","Return to your House adviser",()->mentat(p,data)));
   BedrockForms.show(this,p,"Spacing Guild · Imperial passage",detail,choices);return;
  }
  int own=Arrays.asList(IDS).indexOf(house);Screen screen=screen(p,"Spacing Guild · Imperial passage",0xE330+own);
  for(int i=0;i<GuildRoutes.ALL.size();i++){
   var route=GuildRoutes.ALL.get(i);
   var offer=catalog.get(route.world());
   String reason=offer==null?guildUnavailable(passage,eligible,route.world()):offer.available()?null:offer.reason();
   String name=offer==null?route.name():offer.name();
   int centre=CENTRES[i];
   var item=icon(p,name,reason==null?guildQuoteText(passage,offer)+"\n"+detail:reason,"drgui_transparent",reason==null?Material.ENDER_PEARL:Material.GRAY_DYE);
   if(reason!=null){
    item.setType(Material.GRAY_DYE);
    var meta=item.getItemMeta();meta.setItemModel(null);meta.displayName(Component.text(name,NamedTextColor.GRAY));item.setItemMeta(meta);
   }
   screen.inventory.setItem(centre,item);
   if(reason==null)screen.actions.put(centre,()->bookPassage(p,data,route.world()));
  }
  button(screen,p,45,"Your Mentat","Return to your House adviser",Material.ARROW,()->mentat(p,data));screen.actions.put(46,screen.actions.get(45));
  if(booked!=null){button(screen,p,49,"Cancel booking","No fare is taken for a cancelled booking",Material.BARRIER,()->{cancelBooking(p);travelMenu(p,data);});for(int slot:new int[]{48,50})screen.actions.put(slot,screen.actions.get(49));}
  if(guild!=null&&booked!=null){button(screen,p,53,"Review booked passage",detail,Material.EMERALD,()->bookPassage(p,data));screen.actions.put(52,screen.actions.get(53));}
  if(MCGUIMenus.show(p,"Spacing Guild · Imperial passage","",screen.inventory,screen.actions,screen.gate))return;
  p.openInventory(screen.inventory);expire(screen);
 }
 private static String guildQuoteText(JsonObject quote,GuildRoutes.Offer offer){
  long fare=offer==null?quote.get("fareMinor").getAsLong():offer.fareMinor();
  if(fare==0)return "Free passage";
  String terms=String.format(Locale.ROOT,"Fare %.2f DM, collected after arrival.",fare/100.0);
  if(offer!=null&&offer.bountyMinor()>0)terms+=String.format(Locale.ROOT,"\nArrival bounty %.2f DM",offer.bountyMinor()/100.0)+(offer.reduced()?" · Home Block discount":"");
  return terms;
 }
 private void cancelBooking(Player p){boolean removed=bookings.cancel(p.getUniqueId());removed=boarding.remove(p.getUniqueId())||removed;p.sendMessage(removed?"Guild passage cancelled. No fare was charged.":"You have no pending Guild booking.");}
 private static String guildUnavailable(JsonObject quote,Set<String> eligible,String world){
  if(quote.has("prologueRequired")&&quote.get("prologueRequired").getAsBoolean())return "Complete your House Prologue.";
  if(!eligible.contains(world))return "This route is unavailable under your current Guild passage.";
  if(!quote.get("affordable").getAsBoolean())return "Insufficient available funds in your personal account.";
  return null;
 }
 private static Set<String> quotedDestinations(JsonObject quote){Set<String> worlds=new HashSet<>();if(quote.has("destinations"))for(var value:quote.getAsJsonArray("destinations"))worlds.add(value.getAsString());else worlds.add(quote.get("destination").getAsString());return Set.copyOf(worlds);}
 private void bookPassage(Player p,JsonObject shown){var booked=bookings.get(p.getUniqueId());bookPassage(p,shown,booked==null?GuildRoutes.home(selection(shown)).world():booked.world());}
 private void bookPassage(Player p,JsonObject shown,String destination){
  if(boarding.contains(p.getUniqueId())){p.sendMessage("Guild boarding is already being confirmed.");return;}
  var expected=permit(shown);if(expected==null){p.sendMessage("Confirm your current House key before booking passage.");select(p,shown,selection(shown));return;}
  fetch(p,null,0,null,fresh->{var current=permit(fresh);if(current==null||!current.equals(expected)){p.sendMessage("Your House key changed. Review the current passage.");travelMenu(p,fresh);return;}
   var q=new JsonObject();q.addProperty("action","quote");guildRequest(p,q,quote->{var available=quotedDestinations(quote);var offer=GuildRoutes.catalog(quote).get(destination);
    String reason=offer==null?guildUnavailable(quote,available,destination):offer.available()?null:offer.reason();
    if(reason!=null||!available.contains(destination)){p.sendMessage(reason==null||reason.isBlank()?"That route is no longer available.":reason);return;}
    var home=GuildRoutes.ALL.stream().filter(r->r.world().equals(destination)).findFirst().orElseThrow();
    int fare=offer==null?quote.get("fareMinor").getAsInt():Math.toIntExact(offer.fareMinor());
    var shownQuote=shown.getAsJsonObject("guildQuote");
    var shownOffer=GuildRoutes.catalog(shownQuote).get(destination);
    if(!guildQuoteText(shownQuote,shownOffer).equals(guildQuoteText(quote,offer))){
     p.sendMessage("The Guild changed this fare or arrival bounty. Review the current passage.");
     fresh.add("guildQuote",quote);renderTravelMenu(p,fresh);return;
    }
    if(instant(quote)){
     p.closeInventory();
     board(bookings.immediate(p.getUniqueId(),current,destination,fare,available));
     return;
    }
    var booked=bookings.book(p.getUniqueId(),current,home.world(),fare,Instant.now().getEpochSecond(),quotedDestinations(quote));p.closeInventory();p.sendMessage(Component.text("Passage booked to "+home.name()+". Fare "+String.format(java.util.Locale.ROOT,"%.2f",booked.fare()/100.0)+" DM is reserved at boarding and collected after arrival.",NamedTextColor.GOLD));});
  });
 }
 private void board(GuildBookings.Booking booking){
  Player p=Bukkit.getPlayer(booking.player());if(p==null||!p.isOnline()||!lobby(p)||!boarding.add(booking.player()))return;
  Bukkit.getScheduler().runTaskAsynchronously(this,()->{JsonObject ticket=null;String failure=null;try{var fresh=bridge.request(booking.player(),null,0,null);var current=permit(fresh);if(current==null||!booking.matches(current,booking.fare(),Instant.now().getEpochSecond())||!bridge.worldOnline(booking.world()))throw new IllegalStateException("Your key, boarding window or destination changed. Please rebook.");var q=new JsonObject();q.addProperty("action","board");q.addProperty("requestId",booking.requestId().toString());q.addProperty("keyId",current.keyId().toString());q.addProperty("version",current.version());q.addProperty("fareMinor",booking.fare());q.addProperty("destination",booking.world());ticket=bridge.guild(booking.player(),q);}catch(Exception e){failure=e.getMessage();}var result=ticket;String message=failure;if(!isEnabled())return;Bukkit.getScheduler().runTask(this,()->{if(!boarding.remove(booking.player())||!p.isOnline()||!lobby(p))return;try{if(result==null){p.sendMessage(message==null?"Passage was not confirmed. Any unused reservation expires automatically.":message);return;}p.closeInventory();bridge.dispatchGuild(p,result);}catch(Exception unavailable){p.sendMessage("The transfer was not sent. Your unused fare reservation will expire automatically.");}});});
 }
 private void fetch(Player p,String house,int version,UUID requestId,Consumer<JsonObject> callback){
  UUID owner=p.getUniqueId();if(requests.containsKey(owner)){p.sendMessage("The House register is processing your request.");return;}
  UUID operation=UUID.randomUUID(),worldId=p.getWorld().getUID();requests.put(owner,operation);p.closeInventory();p.sendMessage(Component.text("Jarvis executing matrix",NamedTextColor.GOLD));
  Bukkit.getScheduler().runTaskAsynchronously(this,()->{
   JsonObject result=null;String error=null;
   try{result=bridge.request(owner,house,version,requestId);}catch(Exception unavailable){error=unavailable instanceof java.io.IOException?unavailable.getMessage():"The House register is unavailable. Please retry.";}
   JsonObject received=result;String failure=error;if(!isEnabled())return;
   Bukkit.getScheduler().runTask(this,()->{if(!operation.equals(requests.get(owner)))return;requests.remove(owner);if(!p.isOnline()||!worldId.equals(p.getWorld().getUID()))return;
    if(received==null){p.sendMessage(Component.text(failure,NamedTextColor.RED));return;}
    records.put(owner,received);updateSidebar(p,received);callback.accept(received);
   });
  });
 }
 private void refreshSidebar(Player p){
  UUID owner=p.getUniqueId();if(requests.containsKey(owner))return;UUID operation=UUID.randomUUID();requests.put(owner,operation);
  Bukkit.getScheduler().runTaskAsynchronously(this,()->{JsonObject result=null;try{result=bridge.request(owner,null,0,null);}catch(Exception unavailable){}JsonObject received=result;if(!isEnabled())return;
   Bukkit.getScheduler().runTask(this,()->{if(!operation.equals(requests.get(owner)))return;requests.remove(owner);if(!p.isOnline())return;
    if(received!=null){records.put(owner,received);updateSidebar(p,received);}else{records.remove(owner);sidebar.update(p,null,null);nameplates.update(p,null,null,null);}
   });
  });
 }
 private void updateSidebar(Player p,JsonObject data){String house=selection(data),label=house==null?null:houseName(data,house);sidebar.update(p,data,label);nameplates.update(p,data,house,label);}
 private void toggleSidebar(Player p){sidebar.toggle(p);p.sendMessage(Component.text(sidebar.enabled(p)?"Personal scoreboard enabled.":"Personal scoreboard hidden.",NamedTextColor.GOLD));if(sidebar.enabled(p)){JsonObject data=records.get(p.getUniqueId());if(data!=null)updateSidebar(p,data);refreshSidebar(p);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void organisationContact(org.bukkit.event.player.PlayerInteractEntityEvent event){String marker=event.getRightClicked().getPersistentDataContainer().get(new NamespacedKey("dunerealms","organisation_home_npc"),PersistentDataType.STRING);if(marker==null)return;event.setCancelled(true);if(event.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND)return;String[] parts=marker.split(":",2);if(parts.length!=2||!Set.of("clan","company").contains(parts[0]))return;try{String id=UUID.fromString(parts[1]).toString();organisations.openHomeNpc(event.getPlayer(),parts[0].equals("clan")?"clans":"companies",id,event.getRightClicked().getUniqueId());}catch(IllegalArgumentException ignored){}}
 @EventHandler public void scoreboardCommand(PlayerCommandPreprocessEvent e){String command=e.getMessage().trim();if(command.equalsIgnoreCase("/scoreboard")){e.setCancelled(true);toggleSidebar(e.getPlayer());}}
 @EventHandler(priority=EventPriority.HIGHEST) public void oldNavigator(PlayerInteractEvent e){if(e.getHand()!=EquipmentSlot.HAND||e.getItem()==null||!e.getItem().hasItemMeta()||!e.getAction().isRightClick())return;var data=e.getItem().getItemMeta().getPersistentDataContainer();for(var key:data.getKeys())if(data.has(key,PersistentDataType.STRING)&&"menu_opener".equals(data.get(key,PersistentDataType.STRING))){e.setCancelled(true);if(!SuppliedMenus.open(e.getPlayer(),"hub"))organisations.console(e.getPlayer());return;}}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void legacyTravel(PlayerCommandPreprocessEvent e){String[] args=e.getMessage().substring(1).trim().toLowerCase(Locale.ROOT).split("\\s+");String label=args[0].replaceFirst("^[^:]+:","");if(label.equals("balance")||label.equals("bal")||label.equals("money")){e.setCancelled(true);if(!sidebar.enabled(e.getPlayer()))sidebar.toggle(e.getPlayer());refreshSidebar(e.getPlayer());return;}if(label.equals("exchange")){e.setCancelled(true);exchange.open(e.getPlayer());return;}if(label.equals("server")||label.equals("duneess")&&args.length>1&&args[1].equals("travel")){e.setCancelled(true);if(!SuppliedMenus.open(e.getPlayer(),"travel"))openGuild(e.getPlayer(),null);}}
 private void offerGuiPack(Player p){offerGuiPack(p,true);}
 private void offerGuiPack(Player p,boolean force){
  if(p.isOnline()&&!BedrockForms.isBedrock(p))MCGUIMenus.offerPack(p);
 }
 @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(this,()->{
  Player p=e.getPlayer();if(!p.isOnline())return;
  // Offer once in the play phase too: configuration-phase pack loading may finish
  // before the ordinary Bukkit player status event is available. The hash reuses cache.
  offerGuiPack(p,false);
  if(sidebar.enabled(p))refreshSidebar(p);
 },40L);}
 @EventHandler public void packStatus(PlayerResourcePackStatusEvent e){
  if(!MCGUIMenus.isMenuPack(e.getID()))return;
  getLogger().info("GUI pack status for "+e.getPlayer().getName()+": "+e.getStatus());
  if(e.getStatus()==PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED){e.getPlayer().sendMessage(Component.text("DuneRealms artwork loaded. Reopen your menu.",NamedTextColor.GREEN));return;}
  guiPackLoaded.remove(e.getPlayer().getUniqueId());
  if(Set.of("FAILED_DOWNLOAD","FAILED_RELOAD","INVALID_URL","DECLINED","DISCARDED").contains(e.getStatus().name()))offeredGuiPacks.remove(e.getPlayer().getUniqueId());
 }
 @EventHandler public void world(PlayerChangedWorldEvent e){offerGuiPack(e.getPlayer(),false);bookings.cancel(e.getPlayer().getUniqueId());boarding.remove(e.getPlayer().getUniqueId());sidebar.hide(e.getPlayer());records.remove(e.getPlayer().getUniqueId());if(sidebar.enabled(e.getPlayer()))refreshSidebar(e.getPlayer());}
 static String selection(JsonObject data){if(!data.has("selection")||data.get("selection").isJsonNull())return null;String value=data.get("selection").getAsString();return HOUSE_IDS.contains(value)?value:null;}
 private String houseName(JsonObject data,String id){for(var entry:data.getAsJsonArray("choices")){var h=entry.getAsJsonObject();if(h.get("id").getAsString().equals(id))return h.get("name").getAsString();}throw new IllegalArgumentException("Unknown House");}
 private void select(Player p,JsonObject data,String picked){
  String current=selection(data),chosen=picked!=null?picked:current;
  if(BedrockForms.isBedrock(p)){
   List<BedrockForms.Choice> choices=new ArrayList<>();
   for(var entry:data.getAsJsonArray("choices")){var house=entry.getAsJsonObject();String id=house.get("id").getAsString();if(!HOUSE_IDS.contains(id))continue;
    choices.add(new BedrockForms.Choice(house.get("name").getAsString()+(id.equals(current)?" · Your House":""),"Review and confirm allegiance",()->confirmForm(p,data,id),"https://www.dunerealms.com/assets/seals/"+house.get("seal").getAsString()));
   }
   choices.add(new BedrockForms.Choice(sidebar.enabled(p)?"Hide scoreboard":"Show scoreboard","Personal briefing display",()->{toggleSidebar(p);select(p,data,picked);}));
   if(current!=null)choices.add(new BedrockForms.Choice("World Travel","Open Spacing Guild passage",()->openGuild(p,null)));
   BedrockForms.show(this,p,"Choose your House","Declare your allegiance. Review a House before confirming.",choices);return;
  }
  Screen screen=screen(p,"Choose your House",0xE300+(chosen==null?0:Arrays.asList(IDS).indexOf(chosen)+1));
  for(int i=0;i<IDS.length;i++){String id=IDS[i];int centre=CENTRES[i];boolean selected=id.equals(chosen);
   var item=icon(p,houseName(data,id),selected?"Selected · confirm below":"Click to select this House","drgui_transparent",Material.PAPER);menuArt(item,"house_"+id);
   screen.inventory.setItem(centre,item);
   screen.actions.put(centre,()->select(p,data,id));
  }
  button(screen,p,45,"Close","Return to the lobby",Material.ARROW,p::closeInventory);
  button(screen,p,49,sidebar.enabled(p)?"Hide scoreboard":"Show scoreboard","Toggle your personal briefing",Material.LEVER,()->{toggleSidebar(p);select(p,data,chosen);});
  if(current!=null)button(screen,p,51,"World Travel","Open Spacing Guild passage",Material.COMPASS,()->openGuild(p,null));
  if(chosen!=null)button(screen,p,53,"Confirm "+houseName(data,chosen),"Write your confirmed House key",Material.LIME_DYE,()->confirm(p,data,chosen));
  if(presentHouseCards(screen.inventory,screen.actions,
    ()->MCGUIMenus.show(p,"Choose your House","",screen.inventory,screen.actions,screen.gate)))return;
  p.openInventory(screen.inventory);expire(screen);
 }
 static boolean presentHouseCards(Inventory inventory,Map<Integer,Runnable> actions,java.util.function.BooleanSupplier showCards){
  if(showCards.getAsBoolean())return true;
  // Only the chest fallback needs a multi-slot hit area for each background tile.
  for(int i=0;i<CENTRES.length;i++){
   int centre=CENTRES[i];
   ItemStack item=inventory.getItem(centre);
   Runnable action=actions.get(centre);
   for(int row=i<3?-1:0;row<=1;row++)for(int col=-1;col<=1;col++){
    int slot=centre+row*9+col;
    if(slot==centre)continue;
    inventory.setItem(slot,item.clone());
    actions.put(slot,action);
   }
  }
  for(int slot:new int[]{48,50})actions.put(slot,actions.get(49));
  actions.put(46,actions.get(45));
  if(actions.containsKey(53))actions.put(52,actions.get(53));
  return false;
 }
 private void confirmForm(Player p,JsonObject data,String id){BedrockForms.show(this,p,"Confirm House · "+houseName(data,id),"Confirm your allegiance to "+houseName(data,id)+". This initial selection does not grant an elected office.",List.of(new BedrockForms.Choice("Confirm House","Save through J.A.R.V.I.S.",()->confirm(p,data,id)),new BedrockForms.Choice("Back","Review all five Houses",()->select(p,data,id))));}
 private void confirm(Player p,JsonObject data,String id){
  if(id.equals(selection(data))&&data.has("keyId")&&!data.get("keyId").isJsonNull()){mentat(p,data);return;}
  fetch(p,id,data.get("version").getAsInt(),UUID.randomUUID(),saved->{p.sendMessage(Component.text("House allegiance confirmed in J.A.R.V.I.S.",NamedTextColor.GREEN));
   var home=GuildRoutes.home(id);
   if(lobby(p)&&home!=null&&id.equals(selection(saved)))Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"dunerealmsgui:send "+p.getName()+" "+home.world());
   else mentat(p,saved);});
 }
 public void openNativeMenu(Player player,String id){
  if(!Bukkit.isPrimaryThread()||!player.isOnline())throw new IllegalStateException("Native menus require an online player on the server thread");
  switch(id){case "hub"->organisations.console(player);case "exchange"->exchange.open(player);case "spice"->spice.open(player);case "travel"->openGuild(player,null);case "clan"->organisations.open(player,"clans");case "company"->organisations.open(player,"companies");case "politics"->organisations.open(player,"offices");case "missions"->quests.open(player);case "war"->warMenus.open(player);case "lore","cookbook"->organisations.cookbook(player);case "mentat"->fetch(player,null,0,null,data->mentat(player,data));case "house"->fetch(player,null,0,null,data->select(player,data,selection(data)));case "equipment"->quests.quartermaster(player,()->exchange.open(player),()->exchange.openKits(player));default->throw new IllegalArgumentException("Unknown native menu");}
 }
 public void closeSuppliedMenu(Player player){MCGUIMenus.dismiss(player);}
 public void openExchangeMenu(Player player){if(!Bukkit.isPrimaryThread()||!player.isOnline())throw new IllegalStateException("Exchange entry requires an online player on the server thread");exchange.open(player);}
 private void mentat(Player p,JsonObject data){
  String house=selection(data);if(house==null){select(p,data,null);return;}
  JsonObject mentor=data.getAsJsonObject("mentat");String name=mentor.get("name").getAsString();int index=Arrays.asList(IDS).indexOf(house);
  if(BedrockForms.isBedrock(p)){BedrockForms.show(this,p,"Your Mentat · "+name,houseName(data,house)+"\nYour House briefing is ready.",List.of(new BedrockForms.Choice("Open Mentat Report","Open your website mission journal",()->quests.open(p),"https://www.dunerealms.com/assets/gui/mentat-"+house+"-v1.png"),new BedrockForms.Choice(sidebar.enabled(p)?"Hide scoreboard":"Show scoreboard","Personal briefing display",()->{toggleSidebar(p);mentat(p,data);}),new BedrockForms.Choice("Spacing Guild travel","Book passage to your House world",()->openGuild(p,null))));return;}
  Screen screen=screen(p,"Your Mentat · "+name,0xE310+index);
  var portrait=icon(p,name,houseName(data,house),"drgui_transparent",Material.PLAYER_HEAD);menuArt(portrait,"mentat_"+house);screen.inventory.setItem(13,portrait);
  button(screen,p,38,"Open Mentat Report","Personal level, Reputation and active quests",Material.WRITABLE_BOOK,()->quests.open(p));
  button(screen,p,42,"Spacing Guild travel","Book passage to your House world",Material.COMPASS,()->openGuild(p,null));
  button(screen,p,45,"Your House",houseName(data,house),Material.ARROW,()->select(p,data,house));
  button(screen,p,49,sidebar.enabled(p)?"Hide scoreboard":"Show scoreboard","Toggle your personal briefing",Material.LEVER,()->{toggleSidebar(p);mentat(p,data);});for(int slot:new int[]{48,50})screen.actions.put(slot,screen.actions.get(49));
  for(int slot:new int[]{37,39})screen.actions.put(slot,screen.actions.get(38));for(int slot:new int[]{41,43})screen.actions.put(slot,screen.actions.get(42));screen.actions.put(46,screen.actions.get(45));
  if(MCGUIMenus.show(p,"Your Mentat · "+name,"",screen.inventory,screen.actions,screen.gate))return;
  p.openInventory(screen.inventory);expire(screen);
 }
 private static void menuArt(ItemStack item,String artwork){var meta=item.getItemMeta();meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","menu_art"),PersistentDataType.STRING,artwork);item.setItemMeta(meta);}
 private void report(Player p){p.closeInventory();p.sendMessage(Component.text("Open your Mentat Report →",NamedTextColor.GOLD).clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl("https://clans.dunerealms.com/#quests/quests")));}
 private Screen screen(Player p,String title,int glyph){Screen s=new Screen(p);Component heading=guiPackLoaded.contains(p.getUniqueId())?Component.text(GuiArtwork.background(glyph),NamedTextColor.WHITE).font(Key.key("dunerealms:house_selector")):Component.text(title,NamedTextColor.GOLD);s.inventory=Bukkit.createInventory(s,54,heading);return s;}
 private ItemStack icon(Player p,String title,String description,String model,Material fallback){ItemStack item=new ItemStack(guiPackLoaded.contains(p.getUniqueId())?Material.PAPER:fallback);var meta=item.getItemMeta();meta.displayName(Component.text(title,NamedTextColor.GOLD));meta.lore(List.of(Component.text(description,NamedTextColor.GRAY)));if(guiPackLoaded.contains(p.getUniqueId()))meta.setItemModel(new NamespacedKey("dunerealms",model));item.setItemMeta(meta);return item;}
 private void button(Screen s,Player p,int slot,String title,String description,Material material,Runnable action){s.inventory.setItem(slot,icon(p,title,description,"drgui_transparent",material));s.actions.put(slot,action);}
 private void expire(Screen screen){Bukkit.getScheduler().runTaskLater(this,screen.gate::expire,2400L);}
 @EventHandler public void click(InventoryClickEvent event){if(!(event.getView().getTopInventory().getHolder() instanceof Screen s))return;event.setCancelled(true);
  if(!(event.getWhoClicked() instanceof Player p)||!p.getUniqueId().equals(s.owner)||event.getClickedInventory()!=s.inventory||event.getClick()!=ClickType.LEFT)return;
  Runnable action=s.actions.get(event.getRawSlot());if(action==null||!s.gate.claim(p.getUniqueId()))return;
  Bukkit.getScheduler().runTask(this,()->{if(p.isOnline()&&s.worldId.equals(p.getWorld().getUID())&&p.getOpenInventory().getTopInventory()==s.inventory)action.run();});
 }
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Screen)e.setCancelled(true);}
 @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Screen s)s.gate.expire();}
 @EventHandler public void quit(PlayerQuitEvent e){MCGUIMenus.forget(e.getPlayer().getUniqueId());guiPackLoaded.remove(e.getPlayer().getUniqueId());offeredGuiPacks.remove(e.getPlayer().getUniqueId());bookings.cancel(e.getPlayer().getUniqueId());boarding.remove(e.getPlayer().getUniqueId());requests.remove(e.getPlayer().getUniqueId());records.remove(e.getPlayer().getUniqueId());sidebar.hide(e.getPlayer());departure.removePlayer(e.getPlayer());}
 private void ensureRegistrar(){World world=Bukkit.getWorld("guild_lobby");if(world==null)return;Location at=world.getSpawnLocation().clone().add(2,0,0);at.getChunk().load();
  for(Entity entity:world.getEntities())if(entity.getPersistentDataContainer().has(registrar,PersistentDataType.BYTE))return;
  if(!com.dunerealms.npc.CitizensBridge.ready()||com.dunerealms.npc.CitizensBridge.exists(this,world,registrar,"1"))return;
  com.dunerealms.npc.CitizensBridge.spawnContact(this,at,"§6House Registrar · Choose your House",registrar,"1",true);
 }
 @EventHandler public void npc(PlayerInteractEntityEvent e){if(!e.getRightClicked().getPersistentDataContainer().has(registrar,PersistentDataType.BYTE))return;e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND||!lobby(e.getPlayer()))return;fetch(e.getPlayer(),null,0,null,data->{if(selection(data)!=null)mentat(e.getPlayer(),data);else select(e.getPlayer(),data,null);});}
 private void tick(){
  long seconds=Instant.now().getEpochSecond(),remaining=DepartureWindow.remaining(seconds);var phase=DepartureWindow.phase(seconds);departure.setTitle("Spacing Guild · "+switch(phase){case BOARDING->"Travel open · closes in ";case LAUNCHING->"Launching · ";case WAITING->"Boarding opens in ";}+String.format(Locale.ROOT,"%02d:%02d",remaining/60,remaining%60));departure.setColor(phase==DepartureWindow.Phase.BOARDING?BarColor.GREEN:BarColor.YELLOW);departure.setProgress(DepartureWindow.progress(seconds));
  long now=Instant.now().getEpochSecond();for(var booking:bookings.due(now))board(booking);
  if(now<warNoticeUntil&&((phase==DepartureWindow.Phase.BOARDING&&remaining==300)||(phase==DepartureWindow.Phase.WAITING&&(remaining==300||remaining==60||remaining==10)))&&lastDepartureNotice!=now){lastDepartureNotice=now;for(Player p:Bukkit.getOnlinePlayers())if(lobby(p))p.sendMessage(Component.text(phase==DepartureWindow.Phase.BOARDING?"Spacing Guild · travel is open for five minutes.":"Spacing Guild · boarding opens in "+(remaining>=60?remaining/60+" minute(s).":remaining+" seconds."),NamedTextColor.GOLD));}
  for(World world:Bukkit.getWorlds())if(world.getName().equals("guild_lobby")){var battle=world.getEnderDragonBattle();if(battle!=null){if(battle.getBossBar()!=null){battle.getBossBar().setVisible(false);battle.getBossBar().removeAll();}
   if(!detached.containsKey(world.getUID()))try{Object handle=world.getClass().getMethod("getHandle").invoke(world);detached.put(world.getUID(),DragonController.detach(handle));getLogger().info("Lobby dragon controller detached; native bossbar disabled.");}catch(ReflectiveOperationException|RuntimeException unsupported){if(dragonWarnings.add(world.getUID()))getLogger().warning("Lobby dragon controller could not be detached; native bossbar fallback active.");}
  }}
  for(Player p:Bukkit.getOnlinePlayers())if(lobby(p)&&now<warNoticeUntil){if(!departure.getPlayers().contains(p))departure.addPlayer(p);}else departure.removePlayer(p);
 }
}
