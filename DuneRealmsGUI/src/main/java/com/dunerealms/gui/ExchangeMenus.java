package com.dunerealms.gui;
import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import java.math.BigDecimal;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Presentation only. Bank payments stay central; physical items use Core's checkpoint. */
final class ExchangeMenus implements Listener,AutoCloseable {
 private final JavaPlugin plugin;private final HouseBridge bridge;private final Consumer<Player> back;private final Predicate<Player> artwork;
 private final Map<UUID,UUID> pending=new HashMap<>();private final Set<UUID> delivering=new HashSet<>();
 private final Map<UUID,Purchase> retries=new HashMap<>();
 private final Map<UUID,ListingSort> listingSorts=new HashMap<>();
 private final Map<UUID,ListingCategory> listingCategories=new HashMap<>();
 private enum ListingCategory {
  ALL("all","All categories"), EQUIPMENT("equipment","Equipment"), BUILDING("building","Building"), WOOD("wood","Wood"), COLORED("colored","Colored Blocks"), DESIGNER("designer","Designer Blocks"),
  ORES("ores","Ores"), FARMING("farming","Farming"), FOOD("food","Food"),
  DRINKS("drinks","Drinks"), COFFEE("coffee","Coffee"), SEAFOOD("seafood","Seafood"), SPICE("spice","Spice"), MISC("misc","Miscellaneous");
  final String token,label;
  ListingCategory(String token,String label){this.token=token;this.label=label;}
 }
 private enum ListingSort {
  NEWEST("newest","Newest"), OLDEST("oldest","Oldest"),
  MARK_ASC("mk_asc","Mark · Lowest first"), MARK_DESC("mk_desc","Mark · Highest first"),
  RARITY_ASC("rarity_asc","Rarity · Lowest first"), RARITY_DESC("rarity_desc","Rarity · Highest first"),
  PRICE_ASC("price_asc","Unit price · Lowest first"), PRICE_DESC("price_desc","Unit price · Highest first");
  final String token,label;
  ListingSort(String token,String label){this.token=token;this.label=label;}
 }
 private record Draft(ItemStack item,int slot,int amount,long price){Draft quantity(int n){return new Draft(item,slot,n,price);}Draft price(long n){return new Draft(item,slot,amount,n);}}
  record Purchase(JsonObject row,int amount,UUID request,long resalePrice){
  Purchase(JsonObject row,int amount,UUID request){this(row,amount,request,0);}
  Purchase quantity(int n){return new Purchase(row,n,UUID.randomUUID());}
  Purchase resale(long price){return new Purchase(row,amount,request,price);}
 }
 private static final class Panel implements InventoryHolder {
  final UUID owner,world;final GuiSession gate;final Map<Integer,Runnable> actions=new HashMap<>();final List<BedrockForms.Choice> choices=new ArrayList<>();final Inventory inventory;final String title;final boolean artwork;String description="Central bank · J.A.R.V.I.S. Exchange";
  Panel(Player p,String title,boolean artwork,int screen){owner=p.getUniqueId();world=p.getWorld().getUID();gate=new GuiSession(owner);this.title=title;this.artwork=artwork;inventory=Bukkit.createInventory(this,54,artwork?Component.text(ExchangeArtwork.background(screen),NamedTextColor.WHITE).font(net.kyori.adventure.key.Key.key("dunerealms:exchange")):Component.text(title,NamedTextColor.GOLD));}
  public Inventory getInventory(){return inventory;}
 }
 private final java.util.concurrent.ConcurrentMap<UUID,org.bukkit.conversations.Conversation> priceInputs=new java.util.concurrent.ConcurrentHashMap<>();
 ExchangeMenus(JavaPlugin plugin,HouseBridge bridge,Consumer<Player> back,Predicate<Player> artwork){this.plugin=plugin;this.bridge=bridge;this.back=back;this.artwork=artwork;Bukkit.getPluginManager().registerEvents(this,plugin);Bukkit.getScheduler().runTaskTimer(plugin,()->{for(Player p:Bukkit.getOnlinePlayers())deliver(p,false);},80L,1200L);}
 void open(Player p){deliver(p,false);list(p,false,0);}
 void openKits(Player p){deliver(p,false);kits(p,0);}
 private static String money(long value){return BigDecimal.valueOf(value,2).toPlainString()+" DM";}
 static long price(String text){return ExchangePrice.parse(text);}
 private static ItemStack icon(Material material,String title,String... lore){var item=new ItemStack(material);var meta=item.getItemMeta();meta.displayName(Component.text(title,NamedTextColor.GOLD));meta.lore(Arrays.stream(lore).map(s->Component.text(s,NamedTextColor.GRAY)).toList());item.setItemMeta(meta);return item;}
 private Panel panel(Player p,String title){int screen=title.endsWith("Your listings")?1:title.endsWith("Add item")?2:title.endsWith("Confirm purchase")?3:title.endsWith("Withdraw listing")?4:0;var s=new Panel(p,title,artwork.test(p)&&!BedrockForms.isBedrock(p),screen);if(!s.artwork){var pane=icon(Material.GREEN_STAINED_GLASS_PANE," ");for(int i=0;i<54;i++)s.inventory.setItem(i,pane);}return s;}
 private void button(Panel s,int slot,Material material,String title,String description,Runnable action){s.inventory.setItem(slot,icon(material,title,description));s.actions.put(slot,action);s.choices.add(new BedrockForms.Choice(title,description,action));}
 private void show(Player p,Panel s){if(BedrockForms.isBedrock(p)){s.gate.expire();BedrockForms.show(plugin,p,s.title,s.description,s.choices);}else{if(MCGUIMenus.show(p,s.title,s.description,s.inventory,s.actions,s.gate))return;p.openInventory(s.inventory);Bukkit.getScheduler().runTaskLater(plugin,s.gate::expire,2400L);}}
 private void request(Player p,JsonObject input,Consumer<JsonObject> success,Consumer<String> failure){
  UUID id=p.getUniqueId(),world=p.getWorld().getUID();if(pending.containsKey(id)){p.sendMessage("J.A.R.V.I.S. is processing your Exchange action.");return;}UUID token=UUID.randomUUID();pending.put(id,token);p.closeInventory();
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject result=null;String error=null;try{result=bridge.exchange(id,input);}catch(Exception e){error=e.getMessage();}var response=result;String message=error;if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{if(!token.equals(pending.get(id)))return;pending.remove(id);if(!p.isOnline()||!world.equals(p.getWorld().getUID()))return;if(response==null){failure.accept(message==null?"The Exchange is temporarily unavailable.":message);return;}if(response.has("rejectedStatus")){String operation=input.get("action").getAsString();int status=response.get("rejectedStatus").getAsInt();if(Set.of("buy","buy_kit").contains(operation)||"buy_resell".equals(operation)&&Set.of(400,403,409).contains(status))retries.remove(id);failure.accept(response.has("message")?response.get("message").getAsString():"The Exchange rejected this action.");return;}success.accept(response);});});
 }
 private void request(Player p,JsonObject input,Consumer<JsonObject> done){request(p,input,done,p::sendMessage);}
 private JsonObject action(String action){var q=new JsonObject();q.addProperty("action",action);return q;}
 static Component listingName(Component original,String title,boolean own){
  if(original!=null&&!net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(original).isBlank())return original;
  return Component.text(own?"Yours · "+title:title);
 }
 private void filterListings(Player player,boolean mine,int page){
  var panel=panel(player,"Exchange · Categories");
  var current=listingCategories.getOrDefault(player.getUniqueId(),ListingCategory.ALL);
  panel.description="Current category: "+current.label;
  int slot=10;
  for(var category:ListingCategory.values()){
   button(panel,slot++,category==current?Material.LIME_DYE:Material.PAPER,category.label,
       category==current?"Current category":"Show listings in this category",()->{
        listingCategories.put(player.getUniqueId(),category);
        list(player,mine,0);
       });
  }
  button(panel,45,Material.ARROW,"Back","Keep the current category",()->list(player,mine,page));
  show(player,panel);
 }
 private void sortListings(Player player,boolean mine,int page){
  var panel=panel(player,"Exchange · Sort listings");
  var current=listingSorts.getOrDefault(player.getUniqueId(),ListingSort.NEWEST);
  panel.description="Current order: "+current.label;
  int slot=10;
  for(var order:ListingSort.values()){
   button(panel,slot++,order==current?Material.LIME_DYE:Material.PAPER,order.label,
       order==current?"Current order":"Apply to all listings",()->{
        listingSorts.put(player.getUniqueId(),order);
        list(player,mine,0);
       });
  }
  button(panel,45,Material.ARROW,"Back","Keep the current order",()->list(player,mine,page));
  show(player,panel);
 }
 private void list(Player p,boolean mine,int page){var order=listingSorts.getOrDefault(p.getUniqueId(),ListingSort.NEWEST);var category=listingCategories.getOrDefault(p.getUniqueId(),ListingCategory.ALL);var q=action("read");q.addProperty("mine",mine);q.addProperty("page",page);q.addProperty("sort",order.token);q.addProperty("category",category.token);request(p,q,data->{var s=panel(p,mine?"Exchange · Your listings":"Exchange · Buy");button(s,1,Material.EMERALD,"Buy","Browse all available items",()->list(p,false,0));button(s,4,Material.NETHERITE_CHESTPLATE,"Kits","Published organisation stillsuit kits",()->kits(p,0));button(s,7,Material.CHEST,"My listings","Manage your existing listings",()->list(p,true,0));int index=0;for(var value:data.getAsJsonArray("listings")){var row=value.getAsJsonObject();int slot=10+(index/6)*9+index%6;index++;try{var item=bridge.exchangeIcon(row);var meta=item.getItemMeta();String title=row.get("title").getAsString();boolean own=row.get("sellerUuid").getAsString().equalsIgnoreCase(p.getUniqueId().toString());meta.displayName(listingName(meta.displayName(),title,own));List<Component> lore=new ArrayList<>(meta.hasLore()?meta.lore():List.of());lore.add(Component.text(" "));lore.add(Component.text(own?"Your listing · Select to withdraw":"Seller: "+row.get("seller").getAsString(),NamedTextColor.GRAY));lore.add(Component.text(row.get("quantity").getAsInt()+" available · "+money(row.get("priceMinor").getAsLong())+" each",NamedTextColor.GOLD));meta.lore(lore);item.setItemMeta(meta);s.inventory.setItem(slot,item);Runnable pick=()->{if(row.get("sellerUuid").getAsString().equals(p.getUniqueId().toString()))withdraw(p,row);else purchase(p,new Purchase(row,1,UUID.randomUUID()));};s.actions.put(slot,pick);s.choices.add(new BedrockForms.Choice(own?"Yours · "+title:title,money(row.get("priceMinor").getAsLong())+" · "+row.get("quantity").getAsInt()+" available",pick));}catch(Exception unsupported){String title=row.get("title").getAsString();String details=money(row.get("priceMinor").getAsLong())+" each · "+row.get("quantity").getAsInt()+" available";s.inventory.setItem(slot,icon(Material.BARRIER,title,details,"Item preview unavailable."));s.description+="\n"+title+" · "+details+" · Item preview unavailable.";}}
   if(index==0)s.inventory.setItem(22,icon(Material.PAPER,"No listings",category!=ListingCategory.ALL?"No listings in "+category.label+".":mine?"No own listings. Hold an item and choose Sell item.":"Check again after players publish goods."));
   if(page>0)button(s,45,Material.ARROW,"Previous","Page "+page,()->list(p,mine,page-1));if(data.get("hasNext").getAsBoolean())button(s,53,Material.ARROW,"Next","More listings",()->list(p,mine,page+1));button(s,52,Material.BOOKSHELF,"Categories",category.label,()->filterListings(p,mine,page));button(s,47,Material.COMPASS,"Sort listings",order.label,()->sortListings(p,mine,page));button(s,48,Material.BOOK,"Imperial Codex","Return to your services",()->back.accept(p));button(s,49,Material.HOPPER,"Sell item","List the item in your main hand",()->draft(p));button(s,50,Material.CHEST_MINECART,"Collect purchases","Deliver paid items waiting for inventory space",()->{deliver(p,true);list(p,mine,page);});resumeButton(p,s);show(p,s);
  });}
 private void draft(Player p){var item=p.getInventory().getItemInMainHand();if(item.isEmpty()){p.sendMessage("Hold the item you want to sell first.");return;}sell(p,new Draft(item.clone(),p.getInventory().getHeldItemSlot(),Math.min(64,item.getAmount()),100));}
 private void sell(Player p,Draft draft){var s=panel(p,"Exchange · Add item");s.description=draft.item.getType().name()+" · "+draft.amount+" items\n"+money(draft.price)+" per item\nTotal: "+money(draft.price*draft.amount);s.inventory.setItem(13,draft.item.clone());quantityControls(s,Math.min(64,draft.item.getAmount()),draft.amount,draft.price,amount->sell(p,draft.quantity(amount)));button(s,40,Material.GOLD_INGOT,"Edit price · "+money(draft.price)+" each","Total: "+money(draft.price*draft.amount),()->editPrice(p,draft));button(s,45,Material.ARROW,"Back","Return to your listings",()->list(p,true,0));button(s,49,Material.EMERALD,"List "+draft.amount+" · "+money(draft.amount*draft.price),"Confirm at "+money(draft.price)+" each",()->{UUID id=UUID.randomUUID();var q=action("prepare_sale");q.addProperty("requestId",id.toString());q.addProperty("amount",draft.amount);q.addProperty("priceMinor",draft.price);request(p,q,permit->{try{bridge.exchangePublish(p,permit,id,draft.item,draft.slot,draft.amount,draft.price);p.sendMessage("Listing published. Items are held by the Exchange until sold or withdrawn.");list(p,true,0);}catch(Exception e){p.sendMessage(e.getMessage()==null?"The listing was not confirmed.":e.getMessage());}});});show(p,s);}
 private void editPrice(Player p,Draft draft){
  var s=panel(p,"Exchange · Price");s.description=money(draft.price)+" per item · "+draft.amount+" items\nTotal: "+money(draft.price*draft.amount);s.inventory.setItem(13,icon(Material.GOLD_INGOT,"Price: "+money(draft.price),"Per item · total "+money(draft.price*draft.amount)));
  long[] steps={1,100,1000,10000};for(int i=0;i<steps.length;i++){long step=steps[i];button(s,27+i,Material.RED_DYE,"− "+money(step),"Decrease the price per item",()->editPrice(p,draft.price(Math.max(1,draft.price-step))));button(s,32+i,Material.LIME_DYE,"+ "+money(step),"Increase the price per item",()->editPrice(p,draft.price(Math.min(100000000,draft.price+step))));}
  button(s,45,Material.ARROW,"Back to listing","Review the current price before publishing",()->sell(p,draft));button(s,49,Material.EMERALD,"Use price: "+money(draft.price),"Review the listing before publishing",()->sell(p,draft));button(s,53,Material.NAME_TAG,"Type exact price","Optional private text entry",()->typePrice(p,draft));show(p,s);
 }
 private void quantityControls(Panel s,int available,int selected,long unit,IntConsumer choose){
  var selection=new ExchangeQuantity.Selection(available,selected,unit);
  if(available>1)quantityPresets(s,available,choose);
  if(selection.canRemove())button(s,30,Material.RED_DYE,"− 1","Remove one",()->choose.accept(selected-1));
  s.inventory.setItem(31,icon(Material.PAPER,"Quantity: "+selected+" / "+available,money(unit)+" each","Total: "+money(selection.total())));
  if(selection.canAdd())button(s,32,Material.LIME_DYE,"+ 1","Add one",()->choose.accept(selected+1));
 }
 private void quantityPresets(Panel s,int available,IntConsumer choose){int slot=21;for(int amount:ExchangeQuantity.presets(available))button(s,slot++,Material.CHEST,amount==available?"All ("+amount+")":"Set "+amount,"Choose quantity",()->choose.accept(amount));}
 private void typePrice(Player p,Draft draft){
  typePrice(p,"Listing price",BigDecimal.valueOf(draft.price,2).toPlainString(),
      amount->sell(p,draft.price(amount)),()->sell(p,draft));
 }
 private void typePrice(Player p,String title,String initial,LongConsumer onPrice,Runnable onCancel){
  if(BedrockForms.isBedrock(p)){
   BedrockForms.input(plugin,p,title,"Dunemarks per item",initial,text->{
    long amount;
    try{amount=price(text.trim());}
    catch(IllegalArgumentException invalid){p.sendMessage(invalid.getMessage());onCancel.run();return;}
    onPrice.accept(amount);
   });
   return;
  }
  if(p.isConversing()){p.sendMessage("Finish your current text entry first, or type cancel.");return;}
  UUID owner=p.getUniqueId(),world=p.getWorld().getUID();p.closeInventory();
  var prompt=new org.bukkit.conversations.ValidatingPrompt(){
   public String getPromptText(org.bukkit.conversations.ConversationContext context){return "Type the price per item in chat, for example 1.00 DM (enter 1.00). Type cancel to return. Your price is private.";}
   protected boolean isInputValid(org.bukkit.conversations.ConversationContext context,String input){try{price(input.trim());return true;}catch(IllegalArgumentException invalid){return false;}}
   protected String getFailedValidationText(org.bukkit.conversations.ConversationContext context,String input){return "Enter a price from 0.01 to 1000000.00, such as 1.00, or type cancel.";}
   protected org.bukkit.conversations.Prompt acceptValidatedInput(org.bukkit.conversations.ConversationContext context,String input){context.setSessionData("priceMinor",price(input.trim()));return org.bukkit.conversations.Prompt.END_OF_CONVERSATION;}
  };
  var conversation=new org.bukkit.conversations.ConversationFactory(plugin).withModality(true).withLocalEcho(false).withTimeout(120).withEscapeSequence("cancel").withFirstPrompt(prompt).addConversationAbandonedListener(event->{
   priceInputs.computeIfPresent(owner,(id,current)->current.getContext()==event.getContext()?null:current);
   Object value=event.getContext().getSessionData("priceMinor");if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{if(!p.isOnline()||!world.equals(p.getWorld().getUID()))return;if(event.gracefulExit()&&value instanceof Long amount){onPrice.accept(amount);}else{p.sendMessage("Price entry cancelled.");onCancel.run();}});
  }).buildConversation(p);
  priceInputs.put(owner,conversation);conversation.begin();
 }
 static Purchase resume(Purchase requested,Purchase unresolved){return unresolved==null?requested:unresolved;}
 private void resumeButton(Player p,Panel panel){var retry=retries.get(p.getUniqueId());if(retry!=null)button(panel,46,Material.CLOCK,"Resume pending purchase","Retry the original purchase reference; no new order",()->purchase(p,retry));}
 private void purchase(Player p,Purchase purchase){var existing=resume(purchase,retries.get(p.getUniqueId()));if(existing!=purchase){purchase(p,existing);return;}if(purchase.resalePrice>0){confirmResale(p,purchase);return;}if(purchase.row.has("kitsetId")){kitPurchase(p,purchase);return;}var row=purchase.row;var s=panel(p,"Exchange · Confirm purchase");s.description=row.get("title").getAsString()+"\nSeller: "+row.get("seller").getAsString()+"\nQuantity: "+purchase.amount+" · Total: "+money(row.get("priceMinor").getAsLong()*purchase.amount);try{s.inventory.setItem(13,bridge.exchangeIcon(row));}catch(Exception bad){p.sendMessage("This item cannot be delivered by your current version.");return;}if(!retries.containsKey(p.getUniqueId()))quantityControls(s,Math.min(64,row.get("quantity").getAsInt()),purchase.amount,row.get("priceMinor").getAsLong(),amount->purchase(p,purchase.quantity(amount)));
 else s.inventory.setItem(31,icon(Material.PAPER,"Quantity: "+purchase.amount,"Pending purchase · quantity locked"));button(s,45,Material.ARROW,"Back","Return to the Exchange",()->list(p,false,0));if(!retries.containsKey(p.getUniqueId())&&row.get("priceMinor").getAsLong()<100000000)button(s,53,Material.GOLD_INGOT,"Buy and relist","Enter a higher unit price before confirming",()->enterResalePrice(p,purchase));button(s,49,Material.EMERALD,(retries.containsKey(p.getUniqueId())?"Retry purchase · ":"Buy "+purchase.amount+" · ")+money(row.get("priceMinor").getAsLong()*purchase.amount),"Pay from your central personal bank account",()->{retries.put(p.getUniqueId(),purchase);var q=action("buy");q.addProperty("requestId",purchase.request.toString());q.addProperty("listingId",row.get("id").getAsString());q.addProperty("amount",purchase.amount);q.addProperty("priceMinor",row.get("priceMinor").getAsLong());q.addProperty("confirmed",true);request(p,q,receipt->{retries.remove(p.getUniqueId());p.sendMessage("[Exchange] Bought "+purchase.amount+" × "+row.get("title").getAsString()+" for "+money(receipt.get("totalMinor").getAsLong())+".");if(receipt.has("rebateMinor")&&receipt.get("rebateMinor").getAsLong()>0)p.sendMessage("Ordos trade incentive credited: "+money(receipt.get("rebateMinor").getAsLong())+".");deliver(p,true);list(p,false,0);},error->{p.sendMessage(error+" Retry this confirmation with the same purchase reference.");purchase(p,purchase);});});show(p,s);}
 private void enterResalePrice(Player player,Purchase purchase){
  typePrice(player,"Resale unit price","",amount->{
   if(amount<=purchase.row.get("priceMinor").getAsLong()){
    player.sendMessage("Enter a resale price above the purchase price per item.");
    purchase(player,purchase);
    return;
   }
   purchase(player,purchase.resale(amount));
  },()->purchase(player,purchase));
 }
 private void confirmResale(Player player,Purchase purchase){
  var row=purchase.row;
  long price=row.get("priceMinor").getAsLong();
  long cost=price*purchase.amount;
  long gross=purchase.resalePrice*purchase.amount;
  var panel=panel(player,"Exchange · Confirm resale");
  panel.description=row.get("title").getAsString()+" · "+purchase.amount+" items"
      +"\nPay now: "+money(cost)+" · "+money(price)+" each"
      +"\nRelist for "+money(purchase.resalePrice)+" each · "+money(gross)+" gross if all sell";
  panel.inventory.setItem(13,icon(Material.PAPER,row.get("title").getAsString(),
      purchase.amount+" items", "Purchase total: "+money(cost),
      "Resale per item: "+money(purchase.resalePrice), "Gross if sold: "+money(gross)));
  boolean retry=retries.containsKey(player.getUniqueId());
  if(!retry){
   button(panel,40,Material.GOLD_INGOT,"Change resale price","Enter a different price",()->enterResalePrice(player,purchase));
   button(panel,45,Material.ARROW,"Back","Return to the purchase without paying",()->purchase(player,purchase.resale(0)));
  }
  button(panel,49,Material.EMERALD,(retry?"Retry resale · ":"Pay and relist · ")+money(cost),
      "Place the purchased items straight into your listings",()->{
       retries.put(player.getUniqueId(),purchase);
       var request=action("buy_resell");
       request.addProperty("requestId",purchase.request.toString());
       request.addProperty("listingId",row.get("id").getAsString());
       request.addProperty("amount",purchase.amount);
       request.addProperty("priceMinor",price);
       request.addProperty("resalePriceMinor",purchase.resalePrice);
       request.addProperty("confirmed",true);
       request(player,request,receipt->{
        if(!resaleConfirmed(receipt,purchase)){
         player.sendMessage("The resale receipt could not be verified. Retry with the same reference.");
         confirmResale(player,purchase);
         return;
        }
        retries.remove(player.getUniqueId());
        player.sendMessage("[Exchange] Bought "+purchase.amount+" × "+purchase.row.get("title").getAsString()+" for "+money(receipt.get("totalMinor").getAsLong())+". Relisted at "+money(purchase.resalePrice)+" each.");
        list(player,true,0);
       },error->{
        player.sendMessage(error);
        if(retries.containsKey(player.getUniqueId()))confirmResale(player,purchase);
        else list(player,false,0);
       });
      });
  show(player,panel);
 }
 static boolean resaleConfirmed(JsonObject receipt,Purchase purchase){
  try{
   return "buy_resell".equals(receipt.get("action").getAsString())
       && "relisted".equals(receipt.get("state").getAsString())
       && purchase.request.toString().equals(receipt.get("id").getAsString())
       && Long.parseLong(receipt.get("resaleListingId").getAsString())>0
       && Long.parseLong(receipt.get("resalePriceMinor").getAsString())==purchase.resalePrice
       && Integer.parseInt(receipt.get("quantity").getAsString())==purchase.amount
       && Long.parseLong(receipt.get("totalMinor").getAsString())
          ==purchase.row.get("priceMinor").getAsLong()*purchase.amount;
  }catch(NullPointerException|IllegalStateException|UnsupportedOperationException|NumberFormatException invalid){
   return false;
  }
 }
 private void kits(Player p,int page){var q=action("read_kits");q.addProperty("page",page);request(p,q,data->{var s=panel(p,"Exchange · Kits");button(s,1,Material.EMERALD,"Buy items","Browse loose goods",()->list(p,false,0));button(s,4,Material.NETHERITE_CHESTPLATE,"Kits","Published organisation designs",()->kits(p,0));button(s,7,Material.CHEST,"My listings","Manage your existing listings",()->list(p,true,0));int index=0;for(var value:data.getAsJsonArray("listings")){var row=value.getAsJsonObject();int slot=10+(index/6)*9+index%6;index++;String title=row.get("title").getAsString(),description=row.get("seller").getAsString()+" · "+row.get("items").getAsInt()+" items · "+money(row.get("priceMinor").getAsLong());if(row.get("purchaseAvailable").getAsBoolean())button(s,slot,Material.NETHERITE_CHESTPLATE,title,description,()->kitPurchase(p,new Purchase(row.deepCopy(),1,UUID.randomUUID())));else{s.inventory.setItem(slot,icon(Material.GRAY_DYE,title,description,"Organisation banking is unavailable"));s.description+="\n"+title+" · unavailable";}}resumeButton(p,s);if(page>0)button(s,45,Material.ARROW,"Previous","Previous kits",()->kits(p,page-1));button(s,49,Material.ARROW,"Back","Imperial Codex",()->back.accept(p));if(data.get("hasNext").getAsBoolean())button(s,53,Material.ARROW,"Next","More kits",()->kits(p,page+1));show(p,s);});}
 private void kitPurchase(Player p,Purchase purchase){var existing=resume(purchase,retries.get(p.getUniqueId()));if(existing!=purchase){purchase(p,existing);return;}var row=purchase.row;var s=panel(p,"Exchange · Confirm purchase");s.description=row.get("title").getAsString()+"\nOrganisation: "+row.get("seller").getAsString()+"\n"+row.get("items").getAsInt()+" items · "+money(row.get("priceMinor").getAsLong());s.inventory.setItem(13,icon(Material.NETHERITE_CHESTPLATE,row.get("title").getAsString(),row.get("seller").getAsString(),row.get("items").getAsInt()+" items"));button(s,45,Material.ARROW,"Back","Kit catalogue",()->kits(p,0));button(s,49,Material.EMERALD,(retries.containsKey(p.getUniqueId())?"Retry kit · ":"Buy kit · ")+money(row.get("priceMinor").getAsLong()),"Pay personally; proceeds go to the organisation",()->{retries.put(p.getUniqueId(),purchase);var q=action("buy_kit");q.addProperty("requestId",purchase.request.toString());q.addProperty("kitsetId",row.get("kitsetId").getAsString());q.add("listingVersion",row.get("listingVersion"));q.add("priceMinor",row.get("priceMinor"));q.addProperty("confirmed",true);request(p,q,receipt->{retries.remove(p.getUniqueId());p.sendMessage("[Exchange] Bought kit "+row.get("title").getAsString()+" for "+money(receipt.get("totalMinor").getAsLong())+". Delivery follows automatically; make room for the complete kit.");try{bridge.refreshKits(p);}catch(Exception unavailable){p.sendMessage("Your kit remains owed until the next inventory sync.");}kits(p,0);},error->{p.sendMessage(error+" Retry this confirmation with the same reference.");kitPurchase(p,purchase);});});show(p,s);}
 private void withdraw(Player p,JsonObject row){var s=panel(p,"Exchange · Withdraw listing");try{s.inventory.setItem(13,bridge.exchangeIcon(row));}catch(Exception bad){p.sendMessage("This stored item cannot be decoded.");return;}button(s,45,Material.ARROW,"Back","Your listings",()->list(p,true,0));button(s,49,Material.CHEST,"Withdraw "+row.get("quantity").getAsInt()+" items","Return all unsold stock to your inventory",()->{UUID id=UUID.randomUUID();var q=action("prepare_cancel");q.addProperty("requestId",id.toString());request(p,q,permit->{try{int quantity=bridge.exchangeCancel(p,permit,id,Long.parseLong(row.get("id").getAsString()));p.sendMessage("Listing withdrawn. Returned "+quantity+" items.");list(p,true,0);}catch(Exception e){p.sendMessage(e.getMessage()==null?"The listing was not withdrawn.":e.getMessage());}});});show(p,s);}
 private void deliver(Player p,boolean explain){if(!p.isOnline()||!delivering.add(p.getUniqueId()))return;UUID id=p.getUniqueId();var q=action("pending");Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject response=null;try{response=bridge.exchange(id,q);}catch(Exception ignored){}var data=response;if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{delivering.remove(id);if(!p.isOnline())return;if(data==null||!data.has("pending")){if(explain)p.sendMessage("Paid deliveries remain queued. Reopen the Exchange to try again.");return;}if(data.getAsJsonArray("pending").isEmpty()){if(explain)p.sendMessage("No paid items are waiting for delivery.");return;}try{int count=bridge.exchangeDeliver(p);if(explain||count>0)p.sendMessage(count>0?"J.A.R.V.I.S. delivered "+count+" purchased items.":"Make inventory space. Your paid items remain queued.");}catch(Exception unavailable){if(explain)p.sendMessage("Paid items remain queued until your shared inventory is ready.");}});});}
 @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->deliver(e.getPlayer(),false),60L);}
 @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){var holder=e.getView().getTopInventory().getHolder();if(!(holder instanceof Panel s))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!Set.of(ClickType.LEFT,ClickType.RIGHT).contains(e.getClick())||!s.owner.equals(p.getUniqueId())||!s.world.equals(p.getWorld().getUID())||!s.actions.containsKey(e.getRawSlot())||!s.gate.claim(p.getUniqueId()))return;Bukkit.getScheduler().runTask(plugin,s.actions.get(e.getRawSlot()));}
 @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Panel)e.setCancelled(true);}
 @EventHandler public void changeWorld(PlayerChangedWorldEvent e){var conversation=priceInputs.remove(e.getPlayer().getUniqueId());if(conversation!=null)conversation.abandon();}
 @EventHandler public void quit(PlayerQuitEvent e){var conversation=priceInputs.remove(e.getPlayer().getUniqueId());if(conversation!=null)conversation.abandon();pending.remove(e.getPlayer().getUniqueId());delivering.remove(e.getPlayer().getUniqueId());listingSorts.remove(e.getPlayer().getUniqueId());listingCategories.remove(e.getPlayer().getUniqueId());}
 @Override public void close(){for(var conversation:List.copyOf(priceInputs.values()))conversation.abandon();priceInputs.clear();pending.clear();delivering.clear();retries.clear();listingSorts.clear();listingCategories.clear();for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof Panel)p.closeInventory();}
}
