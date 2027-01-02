package com.dunerealms.gui;

import com.google.gson.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.event.ClickEvent;

/** One organisation panel, with separate Clan and Guild/Company presentation. */
final class OrganisationMenus implements Listener {
 private final JavaPlugin plugin;private final HouseBridge bridge;private final Consumer<Player> mentat,travel,house,quests,exchange,spice;
 private final java.util.function.Predicate<Player> artwork;
 private final Set<UUID> busy=new HashSet<>();
 private final List<CookbookCatalog.Recipe> recipes;


 private static final class Panel implements InventoryHolder {
  final UUID owner;final GuiSession gate;final Map<Integer,Runnable> actions=new HashMap<>();final Map<Integer,BedrockForms.Choice> choices=new TreeMap<>();String title;String description="Current organisation keys";boolean artwork;Inventory inventory;
  Panel(Player p){owner=p.getUniqueId();gate=new GuiSession(owner);}
  public Inventory getInventory(){return inventory;}
 }
 OrganisationMenus(JavaPlugin plugin,HouseBridge bridge,Consumer<Player> mentat,Consumer<Player> travel,Consumer<Player> house,Consumer<Player> quests,Consumer<Player> exchange,Consumer<Player> spice,java.util.function.Predicate<Player> artwork){this.plugin=plugin;this.bridge=bridge;this.mentat=mentat;this.travel=travel;this.house=house;this.quests=quests;this.exchange=exchange;this.spice=spice;this.artwork=artwork;this.recipes=CookbookCatalog.load(plugin);Bukkit.getPluginManager().registerEvents(this,plugin);}
 void console(Player p){var panel=panel(p,"Imperial Codex",0);put(panel,7,"Rihla ATM","Deposit cash · Redeem RIA ID · Withdraw cash",Material.GOLD_INGOT,()->{if(!SuppliedMenus.open(p,"atm"))p.sendMessage("The Rihla ATM is temporarily unavailable.");});if(p.getWorld().getName().equals("arrakis"))put(panel,28,"Spice buyers","Spacing Guild · Smuggler · P&O payout",Material.ORANGE_DYE,()->spice.accept(p));put(panel,34,"Exchange","Buy, sell and collect your purchases",Material.CHEST,()->exchange.accept(p));var exchangeIcon=new ItemStack(Material.CHEST);var exchangeMeta=exchangeIcon.getItemMeta();exchangeMeta.displayName(Component.text("Exchange",NamedTextColor.GOLD));exchangeMeta.lore(List.of(Component.text("Buy · Sell · Add held item",NamedTextColor.GRAY)));exchangeIcon.setItemMeta(exchangeMeta);panel.inventory.setItem(34,exchangeIcon);put(panel,31,"Mission journal","Personal Experience and Reputation",Material.WRITABLE_BOOK,()->quests.accept(p));put(panel,4,"Cookbook","Crafting recipes and grades",Material.WRITABLE_BOOK,()->cookbook(p));put(panel,19,"Clan","Your clan and Home Block",Material.GREEN_BANNER,()->open(p,"clans"));put(panel,22,"Company","Your companies and Home Blocks",Material.CYAN_BANNER,()->open(p,"companies"));put(panel,25,"POL","Your current political offices",Material.PURPLE_BANNER,()->open(p,"offices"));put(panel,37,"Your Mentat","Your personal briefing. Indeed.",Material.BOOK,()->mentat.accept(p));put(panel,40,"Spacing Guild","Transport and boarding windows",Material.COMPASS,()->travel.accept(p));put(panel,43,"Your House","Your allegiance and adviser",Material.NETHER_STAR,()->house.accept(p));close(panel,p);show(p,panel);}
 void open(Player p,String kind){
  if(!busy.add(p.getUniqueId()))return;
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject data=null;try{data=bridge.organisations(p.getUniqueId());}catch(Exception ignored){}JsonObject result=data;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{busy.remove(p.getUniqueId());if(!p.isOnline())return;if(result==null){p.sendMessage("Your organisation keys are temporarily unavailable. Please reopen the menu.");return;}if(kind==null)start(p,result);else if("company-home".equals(kind))companyHome(p,result);else choose(p,result,kind);});
  });
 }
 void openHomeNpc(Player p,String kind,String id){
  openHomeNpc(p,kind,id,null);
 }
 void openHomeNpc(Player p,String kind,String id,UUID contact){
  if(!Set.of("clans","companies").contains(kind)||!busy.add(p.getUniqueId()))return;UUID world=p.getWorld().getUID();
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject data=null;try{data=bridge.organisations(p.getUniqueId());}catch(Exception ignored){}JsonObject result=data;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{busy.remove(p.getUniqueId());if(!p.isOnline()||!world.equals(p.getWorld().getUID()))return;if(result!=null&&result.has(kind))for(var item:result.getAsJsonArray(kind)){var row=item.getAsJsonObject();if(row.has("id")&&id.equals(row.get("id").getAsString())){organisation(p,result,kind,row,contact);return;}}p.sendMessage("This organisation contact is available to current authorised members.");});
  });
 }
 void cookbook(Player player){
  var catalogue=RegionalCookbook.get(plugin);
  var panel=panel(player,"Cookbook",false);
  panel.description=recipes.isEmpty()?"The spice recipes are temporarily unavailable.":"Spice cookers, fuel and rails";
  int regionSlot=10;
  for(String region:RegionalCookbook.REGION_ORDER){
   if(!catalogue.available())break;
   put(panel,regionSlot++,RegionalCookbook.REGIONS.get(region),RegionalCookbook.get(plugin).region(region).size()+" cooking recipes",Material.WRITABLE_BOOK,()->regionalCookbook(player,region,0));
  }
  int slot=19;
  for(var recipe:recipes){
   if(recipe.id().equals("stone_burner")&&Bukkit.getRecipe(recipe.key())==null)continue;
   int card=slot++;
   put(panel,card,recipe.name(),recipe.grade()+"\n"+recipe.ingredients(),recipe.material(),
       ()->cookbookRecipe(player,recipe));
   var icon=panel.inventory.getItem(card);
   var meta=icon.getItemMeta();
   if(!recipe.id().equals("stone_burner"))meta.setItemModel(new NamespacedKey("dunerealms","crafting/"+recipe.id()));
   icon.setItemMeta(meta);
   panel.inventory.setItem(card,icon);
  }
  put(panel,45,"Back","Imperial Codex",Material.ARROW,()->console(player));
  put(panel,49,"Web Cookbook","Browse all DuneRealms recipes",Material.BOOK,()->{
   player.closeInventory();
   player.sendMessage(Component.text("Open the full Cookbook",NamedTextColor.GOLD)
       .clickEvent(ClickEvent.openUrl("https://www.dunerealms.com/imperial-recipe-book.html")));
  });
  close(panel,player);show(player,panel);
 }
 private void regionalCookbook(Player player,String region,int page){
  regionalCookbook(player,region,page,false);
 }
 private void regionalCookbook(Player player,String region,int page,boolean cheeseOnly){
  regionalCookbook(player,region,page,cheeseOnly,false);
 }
 private void regionalCookbook(Player player,String region,int page,boolean cheeseOnly,boolean workshopsOnly){
  var panel=panel(player,(workshopsOnly?"Workshops & Tools · ":cheeseOnly?"Cheese · ":"Cookbook · ")+RegionalCookbook.REGIONS.get(region),false);
  var entries=RegionalCookbook.get(plugin).region(region);
  if(workshopsOnly)entries=entries.stream().filter(RegionalCookbook::workshop).toList();
  else if(cheeseOnly)entries=entries.stream().filter(RegionalCookbook::cheese).toList();
  else if(entries.stream().anyMatch(RegionalCookbook::cheese))
   put(panel,4,"Cheese","Cultures, curds and aging recipes",Material.HONEYCOMB,()->regionalCookbook(player,region,0,true));
  if(!cheeseOnly && !workshopsOnly && entries.stream().anyMatch(RegionalCookbook::workshop))
   put(panel,6,"Workshops & Tools","Machines, custom containers and tools",Material.CRAFTING_TABLE,()->regionalCookbook(player,region,0,false,true));
  int perPage=18;
  for(int index=page*perPage;index<Math.min(entries.size(),(page+1)*perPage);index++){
   var recipe=entries.get(index);
   int slot=9+index%perPage;
   put(panel,slot,recipe.name(),recipe.grade()+" · "+RegionalCookbook.operation(recipe.station()),
       recipe.material(),()->regionalRecipe(player,recipe,page,cheeseOnly,workshopsOnly));
   applyRegionalIcon(panel,slot,recipe.model());
  }
  put(panel,45,"Back","Cookbook",Material.ARROW,()->{if(cheeseOnly || workshopsOnly)regionalCookbook(player,region,0);else cookbook(player);});
  if(page>0)put(panel,47,"Previous","Previous recipes",Material.ARROW,()->regionalCookbook(player,region,page-1,cheeseOnly,workshopsOnly));
  if((page+1)*perPage<entries.size())put(panel,53,"Next","More recipes",Material.ARROW,()->regionalCookbook(player,region,page+1,cheeseOnly,workshopsOnly));
  close(panel,player);show(player,panel);
 }
 private void regionalRecipe(Player player,RegionalCookbook.Entry recipe,int page,boolean cheeseOnly,boolean workshopsOnly){
  var panel=panel(player,"Cookbook · "+recipe.name(),false);
  String world=RegionalCookbook.REGIONS.get(recipe.region());
  put(panel,4,RegionalCookbook.operation(recipe.station()),world,Material.CRAFTING_TABLE,null);
  int index=0;
  for(var input:recipe.inputs()){
   int slot=10+index/3*9+index++%3;
   if (input.id().equals("minecraft:air")) continue;
   var local=RegionalCookbook.get(plugin).entry(input.id());
   var id=input.id().replaceFirst("^minecraft:","");
   var material=local!=null?local.material():Material.matchMaterial(id);
   if(material==null)material=switch(id){
    case "spice"->Material.ORANGE_DYE;
    case "spice_paste"->Material.SLIME_BALL;
    case "spice_dough"->Material.WHEAT;
    case "spice_bread"->Material.BREAD;
    case "jerboa_cooked_meat"->Material.COOKED_RABBIT;
    case "chukka_cooked_meat"->Material.COOKED_CHICKEN;
    case "jerboa_raw_meat"->Material.RABBIT;
    default->Material.PAPER;
   };
   String name=local!=null?local.name():id.equals("potion")?"Plain water bottle":id.replace('_',' ');
   int hydration=input.id().startsWith("minecraft:")?RegionalCookbook.get(plugin).rawHydration(id):0;
   put(panel,slot,name,"Quantity: "+input.amount()+(hydration>0?" · Raw hydration +"+hydration:""),material,null);
   if(local!=null)applyRegionalIcon(panel,slot,local.model());
  }
  put(panel,25,recipe.name(),recipe.grade()+"\n"+recipe.lore()+(recipe.effect().isBlank()?"":"\n"+recipe.effect()),
      recipe.material(),null);
  applyRegionalIcon(panel,25,recipe.model());
  put(panel,45,"Back",world+" recipes",Material.ARROW,()->regionalCookbook(player,recipe.region(),page,cheeseOnly,workshopsOnly));
  close(panel,player);player.openInventory(panel.inventory);
  Bukkit.getScheduler().runTaskLater(plugin,panel.gate::expire,2400L);
 }
 private static void applyRegionalIcon(Panel panel,int slot,NamespacedKey model){
  if (model == null) return;
  var icon=panel.inventory.getItem(slot);
  icon.editMeta(meta->meta.setItemModel(model));
  panel.inventory.setItem(slot,icon);
 }
 private void cookbookRecipe(Player player,CookbookCatalog.Recipe recipe){
  var panel=panel(player,"Cookbook · "+recipe.name(),false);
  var nativeRecipe=Bukkit.getRecipe(recipe.key());
  if(nativeRecipe instanceof org.bukkit.inventory.ShapedRecipe shaped){
   var shape=shaped.getShape();
   var ingredients=shaped.getChoiceMap();
   for(int row=0;row<shape.length;row++){
    for(int col=0;col<shape[row].length();col++){
     var choice=ingredients.get(shape[row].charAt(col));
     if(choice!=null)recipeIngredient(panel,10+row*9+col,recipe,choice);
    }
   }
  }else if(nativeRecipe instanceof org.bukkit.inventory.ShapelessRecipe shapeless){
   var ingredients=shapeless.getChoiceList();
   for(int i=0;i<ingredients.size();i++)recipeIngredient(panel,10+i/3*9+i%3,recipe,ingredients.get(i));
  }else{
   put(panel,22,"Recipe unavailable","This server has not registered this recipe.",Material.BARRIER,null);
  }
  if(nativeRecipe!=null){
   put(panel,23,"Produces",recipe.details(),Material.ARROW,null);
   put(panel,25,recipe.name(),recipe.grade()+" · "+nativeRecipe.getResult().getAmount()+" per craft",recipe.material(),null);
   var icon=panel.inventory.getItem(25);
   var meta=icon.getItemMeta();
   if(!recipe.id().equals("stone_burner"))meta.setItemModel(new NamespacedKey("dunerealms","crafting/"+recipe.id()));
   icon.setItemMeta(meta);
   icon.setAmount(nativeRecipe.getResult().getAmount());
   panel.inventory.setItem(25,icon);
  }
  put(panel,45,"Back","Cookbook",Material.ARROW,()->cookbook(player));close(panel,player);
  // Keep the native row and column positions, including repeated ingredients.
  player.openInventory(panel.inventory);
  Bukkit.getScheduler().runTaskLater(plugin,panel.gate::expire,2400L);
 }
 private void recipeIngredient(Panel panel,int slot,CookbookCatalog.Recipe recipe,org.bukkit.inventory.RecipeChoice choice){
  Material material=choice.getItemStack().getType();
  String name=material.name().replace('_',' ').toLowerCase(Locale.ROOT);
  String detail="1 per slot";
  if(material==Material.ORANGE_DYE){
   name="Raw Melange Spice";
   detail="Use genuine raw Melange Spice.";
  }else if(material==Material.COAL&&recipe.id().equals("spice_tender")){
   name="Spice Coal";
  }else if(choice instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice alternatives&&alternatives.getChoices().contains(Material.CHARCOAL)){
   name="Coal or Charcoal";
  }
  put(panel,slot,name,detail,material,null);
  if(name.equals("Spice Coal")){
   var icon=panel.inventory.getItem(slot);
   var meta=icon.getItemMeta();
   meta.setItemModel(new NamespacedKey("dunerealms","crafting/spice_coal"));
   icon.setItemMeta(meta);
   panel.inventory.setItem(slot,icon);
  }
 }
 private void start(Player p,JsonObject data){
  var panel=panel(p,"Your organisations",false);put(panel,19,"Clan","Your clan and Home Block",Material.GREEN_BANNER,()->choose(p,data,"clans"));put(panel,22,"Company","Your companies and Home Blocks",Material.CYAN_BANNER,()->choose(p,data,"companies"));put(panel,25,"POL","Your current political offices",Material.PURPLE_BANNER,()->choose(p,data,"offices"));close(panel,p);show(p,panel);
 }
 static java.util.List<JsonObject> companyHomes(JsonObject data){
  var homes=new java.util.ArrayList<JsonObject>();
  if(data.has("companies"))for(var value:data.getAsJsonArray("companies")){
   var row=value.getAsJsonObject();
   if(row.has("homeBlock") && row.get("homeBlock").isJsonObject())homes.add(row);
  }
  return homes;
 }
 private void companyHome(Player p,JsonObject data){
  var homes=companyHomes(data);
  if(homes.isEmpty()){p.sendMessage("You have no registered company Home Block.");return;}
  if(homes.size()==1){perform(p,"companies",homes.get(0),"travel-home",null);return;}
  companyHomePage(p,homes,0);
 }
 private void companyHomePage(Player p,java.util.List<JsonObject> homes,int offset){
  var panel=panel(p,"Company homes",true);
  for(int i=offset;i<Math.min(offset+36,homes.size());i++){
   var row=homes.get(i);
   put(panel,i-offset,name(row),"Travel to "+row.getAsJsonObject("homeBlock").get("worldName").getAsString(),
       Material.ENDER_PEARL,()->perform(p,"companies",row,"travel-home",null));
  }
  if(offset>0)put(panel,45,"Previous","",Material.ARROW,()->companyHomePage(p,homes,offset-36));
  if(offset+36<homes.size())put(panel,52,"Next","",Material.ARROW,()->companyHomePage(p,homes,offset+36));
  close(panel,p);show(p,panel);
 }
 private void choose(Player p,JsonObject data,String kind){
  var rows=data.getAsJsonArray(kind);if(rows.size()==1){organisation(p,data,kind,rows.get(0).getAsJsonObject());return;}
  var panel=panel(p,kind.equals("clans")?"Your clan":kind.equals("companies")?"Your companies":"Your political offices",!kind.equals("clans"));
  if(rows.isEmpty())put(panel,22,"No current organisation", "Create or join through the existing website flow",Material.WRITABLE_BOOK,()->website(p,kind));
  else for(int i=0;i<Math.min(rows.size(),36);i++){var row=rows.get(i).getAsJsonObject();put(panel,i,name(row),"Open organisation",Material.PAPER,()->organisation(p,data,kind,row));}
  if(kind.equals("clans"))put(panel,49,"World Travel","Open Spacing Guild passage",Material.COMPASS,()->travel.accept(p));
  put(panel,45,"Back","Your organisations",Material.ARROW,()->start(p,data));close(panel,p);show(p,panel);
 }
 private void organisation(Player p,JsonObject data,String kind,JsonObject row){
  organisation(p,data,kind,row,null);
 }
 private void organisation(Player p,JsonObject data,String kind,JsonObject row,UUID contact){
  boolean company=!kind.equals("clans"),manage=row.get("canManage").getAsBoolean();String title=name(row);var panel=panel(p,title,kind.equals("clans")?1:kind.equals("companies")?2:3);
  int count=row.has("members")?row.getAsJsonArray("members").size():1;String role=manage?"Leader / manager":"Member";
  JsonObject home=row.has("homeBlock")&&!row.get("homeBlock").isJsonNull()?row.getAsJsonObject("homeBlock"):null;
  String homeText=home==null?"Not set":home.get("worldName").getAsString();
  put(panel,31,"Manage claims",row.has("usedChunks")?row.get("usedChunks").getAsInt()+" / "+(row.has("claimCapacity")&&!row.get("claimCapacity").isJsonNull()?row.get("claimCapacity").getAsInt():"?")+" chunks · Expand your estate":"View estate and unlocked claim capacity",Material.MAP,()->claims(p,data,kind,row));
  var claimIcon=new ItemStack(Material.MAP);var claimMeta=claimIcon.getItemMeta();claimMeta.displayName(Component.text("Manage claims",NamedTextColor.GOLD));claimMeta.lore(List.of(Component.text("North · East · South · West · All",NamedTextColor.GRAY)));claimIcon.setItemMeta(claimMeta);panel.inventory.setItem(31,claimIcon);
  put(panel,4,title,"Role: "+role+"\nMembers: "+count+"\nHome Block: "+homeText+"",company?Material.CYAN_BANNER:Material.GREEN_BANNER,()->organisation(p,data,kind,row));
  put(panel,19,"Set Home Block",manage?"Register your current planet position\nExisting deed and claim revision are rechecked":"Current organisation management required",manage?Material.GOLD_BLOCK:Material.GRAY_DYE,()->{if(manage)confirmHome(p,data,kind,row);else{p.sendMessage("Current organisation management is required.");organisation(p,data,kind,row);}});
  put(panel,22,"Travel Home",home==null?"Unavailable · no registered game Home Block":kind.equals("companies")?"Travel directly to "+homeText+"\nBoarding windows apply during war": "Registered game Home Block\nBoarding :00–:05, :20–:25, :40–:45\nOrganisation passage · no fare charged",home==null?Material.GRAY_DYE:Material.ENDER_PEARL,()->{if(home!=null)perform(p,kind,row,"travel-home",null);else organisation(p,data,kind,row);});
  put(panel,25,"Members","View current key-linked roster",Material.PLAYER_HEAD,()->members(p,data,kind,row));
  put(panel,37,"MOTD","Read your organisation message",Material.WRITABLE_BOOK,()->motd(p,data,kind,row));
  put(panel,40,"Your Mentat","Your existing personal briefing",Material.BOOK,()->mentat.accept(p));
  put(panel,49,"War report","Home Blocks conquered · Campaign progress\nWar control remains on the website",Material.IRON_SWORD,()->warStatus(p,()->organisation(p,data,kind,row)));
  boolean war=row.has("wars")&&!row.getAsJsonArray("wars").isEmpty();put(panel,43,"War Transport",war?"Deploy for an active war\nShared Imperial boarding windows":"Unavailable · no active clan war",war?Material.CROSSBOW:Material.GRAY_DYE,()->{if(war)wars(p,data,kind,row);else organisation(p,data,kind,row);});
  if(kind.equals("clans"))put(panel,51,"World Travel","Open Spacing Guild passage",Material.COMPASS,()->travel.accept(p));
  if(contact!=null){
   put(panel,47,"Smuggler Navigator","Travel between Home Blocks you own",Material.COMPASS,
       ()->openSmuggler(p,contact,reference(kind.equals("clans")?"clan":"company",row.get("id").getAsString()),
           ()->openHomeNpc(p,kind,row.get("id").getAsString(),contact)));
   if(panel.artwork){
    var item=panel.inventory.getItem(47);var meta=item.getItemMeta();meta.setItemModel(null);item.setItemMeta(meta);
    item.setType(Material.COMPASS);panel.inventory.setItem(47,item);
   }
  }
  put(panel,45,"Back","Your organisations",Material.ARROW,()->start(p,data));close(panel,p);show(p,panel);
 }
 private static JsonObject reference(String kind,String id){
  var result=new JsonObject();result.addProperty("kind",kind);result.addProperty("id",id);return result;
 }
 private void openSmuggler(Player player,UUID contact,JsonObject origin,Runnable back){
  smugglerRequest(player,contact,origin,"home_list",new JsonObject(),list->{
   var destinations=parseHomeDestinations(list);
   smugglerNavigator(player,destinations,0,destination->quoteSmuggler(player,contact,origin,destination,
       ()->openSmuggler(player,contact,origin,back)),back);
  });
 }
 static List<SmugglerDestinations.Destination> parseHomeDestinations(JsonObject list){
   var destinations=new ArrayList<SmugglerDestinations.Destination>();
   for(var entry:list.getAsJsonArray("destinations")){
    var row=entry.getAsJsonObject();
    var kind=SmugglerDestinations.Kind.valueOf(row.get("kind").getAsString().toUpperCase(Locale.ROOT));
    String server=row.get("server").isJsonNull()?null:row.get("server").getAsString();
    String world=GuildRoutes.ALL.stream().filter(route->route.world().equals(server)).map(GuildRoutes.Route::name).findFirst().orElse(server);
    String reason=row.get("available").getAsBoolean()?null:row.get("reason").getAsString();
    destinations.add(new SmugglerDestinations.Destination(row.get("id").getAsString(),kind,row.get("name").getAsString(),world,reason));
   }
   return List.copyOf(destinations);
 }
 private void quoteSmuggler(Player player,UUID contact,JsonObject origin,SmugglerDestinations.Destination destination,Runnable back){
  var target=reference(destination.kind().name().toLowerCase(Locale.ROOT),destination.id());
  var query=new JsonObject();query.add("target",target);
  smugglerRequest(player,contact,origin,"home_quote",query,quote->{
   var view=new SmugglerDestinations.Quote(destination,quote.get("fareMinor").getAsLong(),
       quote.get("affordable").getAsBoolean()?null:"Insufficient available funds in your personal account.");
   var booking=smugglerBooking(target,quote,UUID.randomUUID());
   confirmSmugglerPassage(player,view,()->smugglerRequest(player,contact,origin,"home_board",booking,
       ticket->player.sendMessage("Smuggler passage: "+ticket.get("state").getAsString())),back);
  });
 }
 static JsonObject smugglerBooking(JsonObject target,JsonObject quote,UUID requestId){
  var booking=new JsonObject();booking.add("target",target);
  booking.addProperty("requestId",requestId.toString());booking.addProperty("confirmed",true);
  for(String field:List.of("keyId","version","fareMinor"))booking.add(field,quote.get(field));
  for(String side:List.of("origin","target")){
   var pin=quote.getAsJsonObject(side);
   booking.add(side+"HomeBlockId",pin.get("homeBlockId"));booking.add(side+"Revision",pin.get("claimRevision"));
  }
  return booking;
 }
 private void smugglerRequest(Player player,UUID contact,JsonObject origin,String action,JsonObject fields,Consumer<JsonObject> callback){
  if(!busy.add(player.getUniqueId()))return;
  var request=smugglerFields(origin,action,fields);
  player.closeInventory();
  try{
   requestHomeSmuggler(player,contact,request).whenComplete((response,failure)->Bukkit.getScheduler().runTask(plugin,()->{
    busy.remove(player.getUniqueId());if(!player.isOnline())return;
    if(failure!=null){
     Throwable cause=failure;while(cause.getCause()!=null)cause=cause.getCause();
     player.sendMessage(cause instanceof java.io.IOException?cause.getMessage():"Smuggler Navigator is unavailable. Reopen the contact.");
    }else callback.accept(response);
   }));
  }catch(Exception failure){busy.remove(player.getUniqueId());player.sendMessage("Smuggler Navigator is unavailable.");}
 }
 @SuppressWarnings("unchecked")
 private static java.util.concurrent.CompletableFuture<JsonObject> requestHomeSmuggler(Player player,UUID contact,JsonObject request)
     throws ReflectiveOperationException {
  var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
  if(translator==null||!translator.isEnabled())throw new IllegalStateException("J.A.R.V.I.S. is unavailable.");
  return (java.util.concurrent.CompletableFuture<JsonObject>)translator.getClass()
      .getMethod("homeSmuggler",Player.class,UUID.class,JsonObject.class).invoke(translator,player,contact,request);
 }
 static JsonObject smugglerFields(JsonObject origin,String action,JsonObject fields){
  var request=fields.deepCopy();request.addProperty("action",action);request.add("origin",origin);return request;
 }
 void smugglerNavigator(Player player, List<SmugglerDestinations.Destination> destinations,
                        int pageNumber, Consumer<SmugglerDestinations.Destination> select, Runnable back) {
  var screen = panel(player, "Smuggler Navigator", false);
  var page = SmugglerDestinations.page(destinations, pageNumber);
  int index = 0;
  for (var destination : page.destinations()) {
   String kind = switch (destination.kind()) {
    case CLAN -> "Clan";
    case COMPANY -> "Company";
    case WORLD -> "World";
   };
   String location = destination.world() == null ? "No registered Home Block" : destination.world();
   String details = kind + " · " + location;
   Material icon = switch (destination.kind()) {
    case CLAN -> Material.GREEN_BANNER;
    case COMPANY -> Material.CYAN_BANNER;
    case WORLD -> Material.COMPASS;
   };
   if (destination.available()) {
    put(screen, SmugglerDestinations.slot(index++), destination.name(), details + "\nView fare", icon,
        () -> select.accept(destination));
   } else {
    int slot = SmugglerDestinations.slot(index++);
    put(screen, slot, destination.name(), details + "\n" + destination.unavailableReason(), Material.GRAY_DYE, null);
    screen.choices.put(slot,new BedrockForms.Choice("§8"+destination.name()+" · "+destination.unavailableReason(),details,
        ()->smugglerNavigator(player,destinations,pageNumber,select,back)));
   }
  }
  if (page.destinations().isEmpty()) {
   put(screen, 22, "No destinations", "There are no destinations to display.", Material.MAP,
       () -> smugglerNavigator(player, destinations, pageNumber, select, back));
  }
  if (page.hasPrevious()) put(screen, 47, "Previous page", "Earlier destinations", Material.ARROW,
      () -> smugglerNavigator(player, destinations, pageNumber - 1, select, back));
  if (page.hasNext()) put(screen, 51, "Next page", "More destinations", Material.ARROW,
      () -> smugglerNavigator(player, destinations, pageNumber + 1, select, back));
  put(screen, 45, "Back", "Return to the contact", Material.ARROW, back);
  close(screen, player);
  show(player, screen);
 }
 void confirmSmugglerPassage(Player player, SmugglerDestinations.Quote quote, Runnable board, Runnable back) {
  var screen = panel(player, "Confirm smuggler passage", false);
  var destination = quote.destination();
  put(screen, 22, destination.name(), destination.world() + "\nSmuggler fare: " + quote.fare(), Material.COMPASS, back);
  if (quote.canBoard()) {
   put(screen, 31, "Confirm paid passage", "Reserve the quoted fare. Payment settles on arrival.", Material.LIME_DYE, board);
  } else {
   put(screen, 31, "Passage unavailable", quote.unavailableReason(), Material.GRAY_DYE, null);
   screen.choices.put(31,new BedrockForms.Choice("§8"+quote.unavailableReason(),"Passage unavailable",back));
  }
  put(screen, 45, "Back", "Smuggler Navigator", Material.ARROW, back);
  close(screen, player);
  show(player, screen);
 }
 private void warStatus(Player p,Runnable back){
  var screen=panel(p,"War report",false);JsonObject result;
  try{result=bridge.warReport(p.getUniqueId());}catch(Exception unavailable){p.sendMessage("War reports are temporarily unavailable.");return;}
  var campaigns=result.getAsJsonArray("campaigns");
  if(campaigns==null||campaigns.isEmpty())put(screen,22,"No active deployment","No current roster lease.\nArrange wars through your Clan or POL control panel.",Material.MAP,()->warStatus(p,back));
  else{int slot=9;for(var value:campaigns){var campaign=value.getAsJsonObject();for(var teamValue:campaign.getAsJsonArray("teams")){var team=teamValue.getAsJsonObject();if(slot>43)break;put(screen,slot++,team.get("name").getAsString(),team.get("homeBlocks").getAsInt()+" / "+team.get("totalHomeBlocks").getAsInt()+" Home Blocks\nCampaign control: "+team.get("progressPercent").getAsInt()+"%\nRoster: "+team.get("players").getAsInt()+" / "+team.get("capacity").getAsInt(),Material.FILLED_MAP,()->warStatus(p,back));}}}
  put(screen,45,"Back","Your organisation",Material.ARROW,back);put(screen,49,"Refresh","Read the latest verified campaign report",Material.COMPASS,()->warStatus(p,back));close(screen,p);show(p,screen);
 }
 void warObjective(Player p,JsonObject target,Runnable capture){
  var screen=panel(p,"Home Block deed",false);boolean allowed=target.get("canCapture").getAsBoolean();
  put(screen,4,target.get("name").getAsString(),"Held by: "+target.get("owner").getAsString()+"\nRegistered campaign province",Material.FILLED_MAP,()->warObjective(p,target,capture));
  put(screen,22,allowed?"Capture deed":"Deed secured",allowed?"Take control of this Home Block for your war side.\nYour current roster, position and claim are verified again.":"Only an opposing declared war roster can contest this deed.",allowed?Material.WRITABLE_BOOK:Material.GRAY_DYE,()->{if(allowed)capture.run();else p.closeInventory();});
  put(screen,49,"War report","Verified Home Block totals and campaign control",Material.IRON_SWORD,()->warStatus(p,p::closeInventory));close(screen,p);show(p,screen);
 }
 private void claims(Player p,JsonObject data,String kind,JsonObject row){
  var screen=panel(p,"Estate claims · "+name(row),!kind.equals("clans"));int used=row.has("usedChunks")?row.get("usedChunks").getAsInt():1,capacity=row.has("claimCapacity")&&!row.get("claimCapacity").isJsonNull()?row.get("claimCapacity").getAsInt():0;
  put(screen,4,"Estate capacity",used+" / "+(capacity>0?capacity:"Unavailable")+" chunks\nUses your existing paid claim entitlement\nNo native player claim permissions are granted",Material.MAP,()->claims(p,data,kind,row));
  int width=1,height=1;if(row.has("claimedChunks")&&row.getAsJsonArray("claimedChunks").size()>0){int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;for(var v:row.getAsJsonArray("claimedChunks")){var c=v.getAsJsonObject();int x=c.get("x").getAsInt(),z=c.get("z").getAsInt();minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);}width=maxX-minX+1;height=maxZ-minZ+1;}
  String[] directions={"north","east","south","west","all"};int[] slots={13,23,31,21,22};int[] additions={width,height,width,height,2*width+2*height+4};
  boolean manage=row.get("canManage").getAsBoolean(),home=row.has("homeBlock")&&!row.get("homeBlock").isJsonNull();
  for(int i=0;i<directions.length;i++){String direction=directions[i];int addition=additions[i],next=used+addition;boolean allowed=manage&&home&&capacity>0&&next<=capacity;String blocked=!manage?"Current organisation management required":!home?"Set your Home Block first":capacity==0?"Claim entitlement unavailable":"Needs "+next+" chunks; unlocked limit "+capacity;
   put(screen,slots[i],"Expand "+direction,allowed?"Add "+addition+" adjacent chunks\nResult: "+next+" / "+capacity+"\nReview before applying":blocked,allowed?Material.LIME_DYE:Material.GRAY_DYE,()->{if(!allowed){p.sendMessage("I'm sorry, Dave. I cannot let you do that: "+blocked+".");claims(p,data,kind,row);return;}var confirm=panel(p,"Confirm claim expansion",!kind.equals("clans"));put(confirm,13,"Expand "+direction,"Add "+addition+" chunks around the current estate\nResult: "+next+" / "+capacity+" chunks\nExisting Home Block stays in place\nForeign claims and active wars are checked",Material.MAP,()->claims(p,data,kind,row));put(confirm,30,"Confirm expansion","Use unlocked capacity; no new tier purchase",Material.LIME_DYE,()->perform(p,kind,row,"expand-claim",direction));put(confirm,32,"Cancel","Leave the estate unchanged",Material.ARROW,()->claims(p,data,kind,row));show(p,confirm);});
  }
  put(screen,45,"Back","Organisation",Material.ARROW,()->organisation(p,data,kind,row));show(p,screen);
 }
 private void confirmHome(Player p,JsonObject data,String kind,JsonObject row){var panel=panel(p,"Confirm Home Block",!kind.equals("clans"));var at=p.getLocation();put(panel,13,"Set Home Block here",at.getWorld().getName()+" · "+at.getBlockX()+", "+at.getBlockY()+", "+at.getBlockZ()+"\nOne Home Block chunk\nYour deed is checked on confirmation",Material.GOLD_BLOCK,()->confirmHome(p,data,kind,row));put(panel,30,"Confirm current position","Record this location through JARVIS",Material.LIME_DYE,()->perform(p,kind,row,"set-home",null));put(panel,32,"Cancel","Preserve the registered location",Material.RED_DYE,()->organisation(p,data,kind,row));close(panel,p);show(p,panel);}
 private void wars(Player p,JsonObject data,String kind,JsonObject row){var panel=panel(p,"War deployments",false);int slot=9;for(var value:row.getAsJsonArray("wars")){var war=value.getAsJsonObject();if(slot>=45)break;put(panel,slot++,war.get("targetName").getAsString(),"Active war · deploy during boarding",Material.CROSSBOW,()->perform(p,kind,row,"war-transport",war.get("keyId").getAsString()));}put(panel,45,"Back","Organisation",Material.ARROW,()->organisation(p,data,kind,row));close(panel,p);show(p,panel);}
 private void perform(Player p,String kind,JsonObject row,String action,String war){
  if(!busy.add(p.getUniqueId()))return;var input=new JsonObject();input.addProperty("action",action);input.addProperty("kind",kind.equals("clans")?"clan":kind.equals("companies")?"company":"protected");input.addProperty("id",row.get("id").getAsString());input.add("authorityVersion",row.get("authorityVersion"));input.addProperty("requestId",UUID.randomUUID().toString());
  if(Set.of("set-home","expand-claim").contains(action)){input.addProperty("confirmed",true);input.addProperty("expectedRevision",row.get("claimRevision").getAsInt());}if(war!=null)input.addProperty(action.equals("expand-claim")?"direction":"warKeyId",war);
  p.closeInventory();p.sendMessage("Jarvis executing matrix");
  try{bridge.action(p,input).whenComplete((result,error)->{if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{busy.remove(p.getUniqueId());if(!p.isOnline())return;if(error!=null){Throwable failure=error;while(failure.getCause()!=null)failure=failure.getCause();p.sendMessage(failure instanceof java.io.IOException?failure.getMessage():"Your organisation action could not be confirmed. Reopen the menu.");return;}if(result.has("message"))p.sendMessage(result.get("message").getAsString());if(Set.of("set-home","expand-claim").contains(action))open(p,kind);});});}catch(Exception error){busy.remove(p.getUniqueId());p.sendMessage("The organisation connector is temporarily unavailable.");}
 }
 private void members(Player p,JsonObject data,String kind,JsonObject row){var panel=panel(p,"Members · "+name(row),!kind.equals("clans"));if(row.has("members")){int slot=0;for(var value:row.getAsJsonArray("members")){if(slot>=45)break;var person=value.getAsJsonObject();put(panel,slot++,person.get("name").getAsString(),person.get("role").getAsString(),Material.PLAYER_HEAD,()->members(p,data,kind,row));}}put(panel,45,"Back","Organisation",Material.ARROW,()->organisation(p,data,kind,row));close(panel,p);show(p,panel);}
 private void motd(Player p,JsonObject data,String kind,JsonObject row){String message=row.has("motd")?row.get("motd").getAsString():"";var panel=panel(p,"MOTD · "+name(row),!kind.equals("clans"));put(panel,22,name(row),message.isBlank()?"No message has been published.":message,Material.WRITABLE_BOOK,()->motd(p,data,kind,row));put(panel,45,"Back","Organisation",Material.ARROW,()->organisation(p,data,kind,row));close(panel,p);show(p,panel);}
 private void website(Player p,String kind){p.closeInventory();String url=kind.equals("clans")?"https://clans.dunerealms.com/#clan/clan-overview":kind.equals("companies")?"https://clans.dunerealms.com/#company/company-overview":"https://clans.dunerealms.com/#politics/politics-overview";p.sendMessage(Component.text("Open organisation website →",NamedTextColor.GOLD).clickEvent(ClickEvent.openUrl(url)));}
 private static String name(JsonObject row){return row.get("name").getAsString();}
 private Panel panel(Player p,String title,boolean company){var panel=new Panel(p);panel.title=title;panel.inventory=Bukkit.createInventory(panel,54,Component.text(title,company?NamedTextColor.AQUA:NamedTextColor.GOLD));for(int slot=0;slot<54;slot++)if(slot<9||slot>=45||slot%9==0||slot%9==8){var trim=new ItemStack(company?Material.CYAN_STAINED_GLASS_PANE:Material.GREEN_STAINED_GLASS_PANE);var meta=trim.getItemMeta();meta.displayName(Component.empty());trim.setItemMeta(meta);panel.inventory.setItem(slot,trim);}return panel;}
 private Panel panel(Player p,String title,int screen){if(!artwork.test(p)||BedrockForms.isBedrock(p))return panel(p,title,screen==2);var panel=new Panel(p);panel.title=title;panel.artwork=true;panel.inventory=Bukkit.createInventory(panel,54,Component.text(GuiArtwork.background(0xE340+screen),NamedTextColor.WHITE).font(net.kyori.adventure.key.Key.key("dunerealms:house_selector")));return panel;}
 private void put(Panel panel,int slot,String title,String description,Material material,Runnable action){var item=new ItemStack(panel.artwork?Material.PAPER:material);var meta=item.getItemMeta();meta.displayName(Component.text(title,NamedTextColor.GOLD));meta.lore(Arrays.stream(description.split("\n")).map(line->Component.text(line,NamedTextColor.GRAY)).toList());if(panel.artwork)meta.setItemModel(new NamespacedKey("dunerealms","drgui_transparent"));item.setItemMeta(meta);panel.inventory.setItem(slot,item);if(action==null)return;panel.actions.put(slot,action);if(panel.artwork&&Set.of(19,22,25,37,40,43).contains(slot))for(int alias:new int[]{slot-1,slot+1}){panel.inventory.setItem(alias,item.clone());panel.actions.put(alias,action);}panel.choices.put(slot,new BedrockForms.Choice(title,description,action));}
 private void close(Panel panel,Player p){put(panel,53,"Close","Return to the game",Material.BARRIER,p::closeInventory);}
 private void show(Player p,Panel panel){if(BedrockForms.isBedrock(p)){BedrockForms.show(plugin,p,panel.title,panel.description,List.copyOf(panel.choices.values()));return;}if(MCGUIMenus.show(p,panel.title,panel.description,panel.inventory,panel.actions,panel.gate))return;p.openInventory(panel.inventory);Bukkit.getScheduler().runTaskLater(plugin,panel.gate::expire,2400L);}
 @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Panel panel))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!panel.owner.equals(p.getUniqueId())||e.getClickedInventory()!=panel.inventory||e.getClick()!=ClickType.LEFT)return;var action=panel.actions.get(e.getRawSlot());if(action!=null&&panel.gate.claim(p.getUniqueId()))Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory()==panel.inventory)action.run();});}
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Panel)e.setCancelled(true);}
 @EventHandler public void closed(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Panel panel)panel.gate.expire();}
}
