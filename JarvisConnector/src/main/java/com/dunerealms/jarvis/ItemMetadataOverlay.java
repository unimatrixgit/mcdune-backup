package com.dunerealms.jarvis;

import java.io.IOException;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Adds fields to real ItemStacks. Does not issue items, replace materials or authorise rewards. */
final class ItemMetadataOverlay implements Listener {
 static final NamespacedKey QUALITY=new NamespacedKey("dunerealms","quality"),MARK=new NamespacedKey("dunerealms","equipment_mark"),CLASS=new NamespacedKey("dunerealms","item_class"),POLICY=new NamespacedKey("dunerealms","metadata_policy");
 private static final NamespacedKey ENGINE_ID=new NamespacedKey("executableitems","ei-id"),LEGACY_ID=new NamespacedKey("dunerealms","item");
 private static final NamespacedKey HEADER=new NamespacedKey("dunerealms","metadata_lore_header");
 private final Plugin plugin;
 private final ItemMetadataPolicy policy;
 private final boolean planetItemArtwork;
 private final Map<Material,ItemMetadataPolicy.Grade> nativeGrades=new EnumMap<>(Material.class);
 private final Map<Material,ItemMetadataPolicy.Grade> craftingGrades=new EnumMap<>(Material.class);
 private final Set<UUID> pending=new HashSet<>();
 private boolean crafterRegistered;
 ItemMetadataOverlay(Plugin plugin)throws IOException {
  this.plugin=plugin;planetItemArtwork=plugin.getConfig().getBoolean("central-pack.item-artwork",false);policy=new ItemMetadataPolicy(plugin.getResource("item-templates.json"));
  Bukkit.getPluginManager().registerEvents(this,plugin);
  new SpiceConsumption(plugin);
  for(Player p:Bukkit.getOnlinePlayers())later(p);
 }
 private void later(Player p){if(!pending.add(p.getUniqueId()))return;Bukkit.getScheduler().runTask(plugin,()->{pending.remove(p.getUniqueId());if(p.isOnline()){inventory(p.getInventory());inventory(p.getOpenInventory().getTopInventory());var cursor=p.getItemOnCursor();if(stamp(cursor))p.setItemOnCursor(cursor);}});}
 private void inventory(Inventory inventory){
  var owner=inventory.getHolder();
  if(owner!=null&&!(owner instanceof Entity)&&!(owner instanceof org.bukkit.block.BlockState)&&!(owner instanceof org.bukkit.block.DoubleChest))return;
  for(int slot=0;slot<inventory.getSize();slot++){var item=inventory.getItem(slot);if(stamp(item))inventory.setItem(slot,item);
   if(WeirdingModule.module(item)&&item.getAmount()>1){
    // Historical stacks are split without deleting items or spilling into the world.
    while(item.getAmount()>1){int free=inventory.firstEmpty();if(free<0)break;var single=item.clone();single.setAmount(1);inventory.setItem(free,single);item.setAmount(item.getAmount()-1);}
    inventory.setItem(slot,item);
   }
  }
 }
 // Read the prototype component, including vanilla defaults. The deprecated
 // ItemStack getter delegates to ItemMeta and throws when no override exists.
 private ItemMetadataPolicy.Grade nativeGrade(Material material){return nativeGrades.computeIfAbsent(material,m->{var rarity=new ItemStack(m).getData(io.papermc.paper.datacomponent.DataComponentTypes.RARITY);return policy.nativeGrade(rarity==null?"COMMON":rarity.name());});}
 boolean stamp(ItemStack item){
  boolean changed=stampMetadata(item);
  return SpiceConsumption.makeEdible(item)||changed;
 }
 private boolean stampMetadata(ItemStack item){
  if(item==null||item.isEmpty()||!item.getType().isItem())return false;
  var meta=item.getItemMeta();if(meta==null)return false;var data=meta.getPersistentDataContainer();
  RegionalStackRules.apply(item,meta);
  String engine=data.get(ENGINE_ID,PersistentDataType.STRING),legacy=data.get(LEGACY_ID,PersistentDataType.STRING);
  if(item.getType()==Material.BLAZE_ROD&&data.has(new NamespacedKey("dunecore","admin_rod"),PersistentDataType.BYTE)){item.setAmount(0);return true;}
  // Bind custom art to registered native definitions, never to every vanilla
  // rabbit/potion. Apply during recipe stamping too so furnace outputs stack.
  if(engine!=null){String expected=switch(engine){case "jerboa_raw_meat"->"RABBIT";case "jerboa_cooked_meat"->"COOKED_RABBIT";case "jerboa_hide"->"RABBIT_HIDE";case "jerboa_stew"->"RABBIT_STEW";case "jerboa_water_vial","blood_vial","water_of_life"->"POTION";case "farmers_bucket"->"WATER_BUCKET";case "dunesponge"->"SPONGE";case "dunesponge_filled"->"WET_SPONGE";case "jerboa_egg","chukka_egg"->"EGG";case "chukka_raw_meat"->"CHICKEN";case "chukka_cooked_meat"->"COOKED_CHICKEN";default->null;};if(item.getType().name().equals(expected))meta.setItemModel(new NamespacedKey("dunerealms","ecology/"+engine));}
  if("jerboa_cooked_meat".equals(engine)&&item.getType()==Material.COOKED_RABBIT){var food=meta.getFood();food.setNutrition(6);food.setSaturation(14.4f);food.setCanAlwaysEat(false);meta.setFood(food);}
  if("chukka_cooked_meat".equals(engine)&&item.getType()==Material.COOKED_CHICKEN){var food=meta.getFood();food.setNutrition(6);food.setSaturation(9.2f);food.setCanAlwaysEat(false);meta.setFood(food);}
  if("chukka_raw_meat".equals(engine)&&item.getType()==Material.CHICKEN){var food=meta.getFood();food.setNutrition(2);food.setSaturation(1.2f);food.setCanAlwaysEat(false);meta.setFood(food);}
  if("jerboa_water_vial".equals(engine)&&item.getType()==Material.POTION)meta.setMaxStackSize(16);
  if("jerboa_egg".equals(engine)&&item.getType()==Material.EGG){
   meta.displayName(Component.text("Weirding Module",NamedTextColor.GREEN).decoration(TextDecoration.ITALIC,false));
   meta.setMaxStackSize(1);var cooldown=meta.getUseCooldown();cooldown.setCooldownSeconds(3);cooldown.setCooldownGroup(new NamespacedKey("dunerealms","weirding_module"));meta.setUseCooldown(cooldown);
   var lines=new ArrayList<Component>(meta.lore()==null?List.of():meta.lore());lines.removeIf(l->PlainTextComponentSerializer.plainText().serialize(l).trim().equals("COMMON | MK I"));meta.lore(lines);
  }
  boolean converted="dr_imperial_codex".equals(engine)&&item.getType()==Material.COMPASS;
  if(converted){item.setType(Material.PAPER);meta=item.getItemMeta();data=meta.getPersistentDataContainer();}
  if("dr_imperial_codex".equals(engine))data.set(LEGACY_ID,PersistentDataType.STRING,"menu_opener");
  if(engine!=null&&policy.stillsuit(engine,item.getType().name()))data.set(LEGACY_ID,PersistentDataType.STRING,"stillsuit");
  if(policy.spiceShovel(engine==null?"":engine,item.getType().name())||policy.previousKitShovel(item.getType().name(),data.get(QUALITY,PersistentDataType.STRING),data.get(MARK,PersistentDataType.STRING),data.get(CLASS,PersistentDataType.STRING),data.get(POLICY,PersistentDataType.STRING)))data.set(LEGACY_ID,PersistentDataType.STRING,"shovel");
  if(ExchangeInventory.rawSpice(item)){
   String origin=data.get(ItemOrigin.WORLD,PersistentDataType.STRING);
   meta=new ItemStack(Material.ORANGE_DYE).getItemMeta();data=meta.getPersistentDataContainer();if(origin!=null)data.set(ItemOrigin.WORLD,PersistentDataType.STRING,origin);
   engine=null;legacy="spice";data.set(LEGACY_ID,PersistentDataType.STRING,legacy);
   // Commodity drops must not differ by miner, House or price changes.
   // Preserve Core's spice identity; do not add per-unit serial metadata.
   meta.setMaxStackSize(64);
   meta.setItemModel(new NamespacedKey("dunerealms","spice_common"));
   meta.displayName(Component.text("Melange Spice",NamedTextColor.GREEN).decoration(TextDecoration.ITALIC,false));
   meta.lore(List.of(Component.text("Harvested from the sands of Arrakis.",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,true)));
  }
  if(engine==null&&legacy==null)PlanetItemArtwork.apply(item.getType(),meta,planetItemArtwork);
  var grade=engine==null?null:policy.template(engine,item.getType().name());
  if(grade==null&&"spice".equals(legacy))grade=policy.template("spice",item.getType().name());
  if(grade==null&&engine==null&&legacy==null)grade=policy.materialGrade(item.getType().name());
  if(grade==null&&engine==null&&legacy==null)grade=craftingGrades.get(item.getType());
  if(grade==null&&ItemMetadataPolicy.VERSION.equals(data.get(POLICY,PersistentDataType.STRING))){
   String mark=data.has(MARK,PersistentDataType.STRING)?data.get(MARK,PersistentDataType.STRING):null;
   Integer oldMark=data.has(MARK,PersistentDataType.INTEGER)?data.get(MARK,PersistentDataType.INTEGER):null;
   try{grade=new ItemMetadataPolicy.Grade(data.get(QUALITY,PersistentDataType.STRING),mark!=null?mark:String.valueOf(oldMark),data.get(CLASS,PersistentDataType.STRING));}catch(RuntimeException invalid){/* Unrecognised metadata is never authority. */}
  }
  if(grade==null)grade=nativeGrade(item.getType());
  data.set(QUALITY,PersistentDataType.STRING,grade.quality());data.set(MARK,PersistentDataType.STRING,grade.mark());data.set(CLASS,PersistentDataType.STRING,grade.itemClass());data.set(POLICY,PersistentDataType.STRING,ItemMetadataPolicy.VERSION);
  // Dune frame for custom items that have no tooltip style yet; equipment keeps its per-quality style.
  if(engine!=null&&!meta.hasTooltipStyle())meta.setTooltipStyle(new NamespacedKey("dunerealms","dune"));
  // Existing framed equipment owns its full lore; both views read these same grade fields.
  if(data.has(EquipmentRefits.ORG,PersistentDataType.STRING)||Set.of("dr_mark_upgrade","dr_quality_upgrade").contains(engine==null?"":engine)||engine!=null&&engine.matches("dr_s1_(?:common|uncommon|rare|very_rare|legendary|mythic)_mk[0-9]+_(?:helmet|chestplate|leggings|boots)")){
   ItemOrigin.decorate(meta);if(!converted&&meta.equals(item.getItemMeta()))return false;item.setItemMeta(meta);return true;
  }
  String previous=data.get(HEADER,PersistentDataType.STRING);var lore=new ArrayList<Component>(meta.lore()==null?List.of():meta.lore());
  if(previous!=null&&!lore.isEmpty()&&PlainTextComponentSerializer.plainText().serialize(lore.getFirst()).equals(previous)){lore.removeFirst();if(!lore.isEmpty()&&PlainTextComponentSerializer.plainText().serialize(lore.getFirst()).isBlank())lore.removeFirst();}
  // Native custom definitions already supply their approved rarity / MK line.
  // Stamp their fields without adding a second copy above the designed lore.
  String visible=grade.label();
  if(engine!=null&&lore.stream().anyMatch(line->PlainTextComponentSerializer.plainText().serialize(line).trim().equals(visible))){
   data.remove(HEADER);meta.lore(lore);ItemOrigin.decorate(meta);if(!converted&&meta.equals(item.getItemMeta()))return false;item.setItemMeta(meta);return true;
  }
  String colour=grade.quality().equals("relic")?"&6":EquipmentLoreStyle.colour(grade.quality());
  String shade=grade.quality().equals("relic")?EquipmentLoreStyle.shade("legendary"):EquipmentLoreStyle.shade(grade.quality());
  String[] parts=visible.split(" \\| ",2);
  lore.addFirst(Component.empty());lore.addFirst(LorePanels.LEGACY.deserialize(colour+"&l"+parts[0]+" &r&8| "+shade+"&o"+parts[1]).decoration(TextDecoration.ITALIC,false));
  data.set(HEADER,PersistentDataType.STRING,visible);meta.lore(lore);
  ItemOrigin.decorate(meta);if(!converted&&meta.equals(item.getItemMeta()))return false;item.setItemMeta(meta);return true;
 }
 // Native furnaces compare the recipe result before firing FurnaceSmeltEvent.
 // Give recipes the same stable metadata as their output; retain original recipe
 // ordering so custom exact-input cooking recipes keep their native priority.
 void cookingRecipes(){
  var originals=new ArrayList<CookingRecipe<?>>();var replacements=new ArrayList<CookingRecipe<?>>();boolean changed=false;
  var iterator=Bukkit.recipeIterator();while(iterator.hasNext()){
   var recipe=iterator.next();if(!(recipe instanceof CookingRecipe<?> cooking))continue;
   originals.add(cooking);CookingRecipe<?> replacement=cooking;
   if(cooking instanceof FurnaceRecipe||cooking instanceof SmokingRecipe||cooking instanceof BlastingRecipe||cooking instanceof CampfireRecipe){
    var result=cooking.getResult().clone();
    ItemOrigin.created(result);boolean resultChanged=stamp(result)||!result.equals(cooking.getResult());var input=cooking.getInputChoice();boolean inputChanged=false;
    if(input instanceof RecipeChoice.ExactChoice exact){
     var choices=new LinkedHashSet<ItemStack>();
     for(var choice:exact.getChoices()){
      var stamped=choice.clone();
      inputChanged|=stamp(stamped);
      choices.add(stamped);
      var meta=stamped.getItemMeta();
      if(meta!=null&&meta.getPersistentDataContainer().has(ItemOrigin.WORLD))continue;
      for(String homeworld:PlanetItemArtwork.recipeOrigins()){
       var variant=stamped.clone();
       ItemOrigin.created(variant,homeworld);
       stamp(variant);
       inputChanged|=choices.add(variant);
      }
     }
     if(inputChanged)input=new RecipeChoice.ExactChoice(new ArrayList<>(choices));
    }
    if(resultChanged||inputChanged){replacement=copyCooking(cooking,result,input);changed=true;}
   }
   replacements.add(replacement);
  }
  if(!changed)return;
  try{replaceCooking(originals,replacements);}
  catch(RuntimeException failure){
   try{replaceCooking(originals,originals);}catch(RuntimeException restore){failure.addSuppressed(restore);}
   throw new IllegalStateException("Cannot align native cooking metadata",failure);
  }
  plugin.getLogger().info("Native cooking results aligned with item metadata; custom recipe order retained.");
 }
 private static void replaceCooking(List<CookingRecipe<?>> originals,List<CookingRecipe<?>> replacements){
  for(var recipe:originals)Bukkit.removeRecipe(recipe.getKey());
  for(var recipe:replacements)if(!Bukkit.addRecipe(recipe))throw new IllegalStateException("Cooking recipe rejected: "+recipe.getKey());
 }
 private static CookingRecipe<?> copyCooking(CookingRecipe<?> source,ItemStack result,RecipeChoice input){
  CookingRecipe<?> copy;
  if(source instanceof FurnaceRecipe)copy=new FurnaceRecipe(source.getKey(),result,input,source.getExperience(),source.getCookingTime());
  else if(source instanceof SmokingRecipe)copy=new SmokingRecipe(source.getKey(),result,input,source.getExperience(),source.getCookingTime());
  else if(source instanceof BlastingRecipe)copy=new BlastingRecipe(source.getKey(),result,input,source.getExperience(),source.getCookingTime());
  else if(source instanceof CampfireRecipe)copy=new CampfireRecipe(source.getKey(),result,input,source.getExperience(),source.getCookingTime());
  else throw new IllegalArgumentException("Unsupported native cooking recipe");
  copy.setGroup(source.getGroup());copy.setCategory(source.getCategory());return copy;
 }
 private static Set<String> materials(RecipeChoice choice){
  if(choice instanceof RecipeChoice.MaterialChoice material)return new HashSet<>(material.getChoices().stream().map(Enum::name).toList());
  return Set.of(); // Exact/custom item recipes own their issued metadata.
 }
 private void craftingRecipes(){
  Map<String,Integer> baseline=new HashMap<>(),fixed=new HashMap<>();var recipes=new ArrayList<CraftingGrades.Recipe>();
  for(Material material:Material.values())if(material.isItem()&&!material.isAir()){
   baseline.put(material.name(),Integer.parseInt(nativeGrade(material).mark()));
   var grade=policy.materialGrade(material.name());if(grade!=null&&!grade.mark().equals("infinite"))fixed.put(material.name(),Integer.parseInt(grade.mark()));
  }
  var iterator=Bukkit.recipeIterator();while(iterator.hasNext()){
   var recipe=iterator.next();if(!(recipe instanceof Keyed keyed))continue;
   if(!keyed.getKey().getNamespace().equals("minecraft")&&(!(recipe instanceof StonecuttingRecipe)||recipe.getResult().hasItemMeta()))continue;
   List<RecipeChoice> inputs;
   if(recipe instanceof ShapedRecipe shaped)inputs=new ArrayList<>(shaped.getChoiceMap().values());
   else if(recipe instanceof ShapelessRecipe shapeless)inputs=shapeless.getChoiceList();
   else if(recipe instanceof StonecuttingRecipe stone)inputs=List.of(stone.getInputChoice());
   else if(recipe instanceof SmithingTransformRecipe smith)inputs=List.of(smith.getBase(),smith.getAddition(),smith.getTemplate());
   else continue;
   var choices=inputs.stream().filter(Objects::nonNull).map(ItemMetadataOverlay::materials).toList();
   if(!choices.isEmpty()&&choices.stream().noneMatch(Set::isEmpty))recipes.add(new CraftingGrades.Recipe(recipe.getResult().getType().name(),choices));
  }
  var resolved=CraftingGrades.resolve(baseline,fixed,recipes);craftingGrades.clear();
  resolved.forEach((name,mark)->{if(!fixed.containsKey(name))craftingGrades.put(Material.valueOf(name),new ItemMetadataPolicy.Grade(CraftingGrades.quality(mark),String.valueOf(mark),"resource"));});
 }
 // Regional recipes build their exact ingredient choices at HIGHEST using these grades.
 @EventHandler(priority=EventPriority.HIGH)
 public void prepareCraftingGrades(org.bukkit.event.server.ServerLoadEvent event){
  craftingRecipes();
 }

 @EventHandler(priority=EventPriority.MONITOR)
 public void serverLoaded(org.bukkit.event.server.ServerLoadEvent event){
  registerCrafter();
  cookingRecipes();for(Player p:Bukkit.getOnlinePlayers())later(p);
 }

 private void registerCrafter(){
  if(!crafterRegistered){
   // Recipe-specific listeners may replace the result. Register after plugin enable.
   Bukkit.getPluginManager().registerEvent(CrafterCraftEvent.class,this,EventPriority.HIGHEST,
       (listener,craft)->automatedCraft((CrafterCraftEvent)craft),plugin,true);
   crafterRegistered=true;
   startWorkstationOrigins();
  }
 }
 @EventHandler(priority=EventPriority.MONITOR) public void join(PlayerJoinEvent e){later(e.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR) public void open(InventoryOpenEvent e){if(e.getPlayer() instanceof Player p)later(p);}
 @EventHandler(priority=EventPriority.MONITOR) public void close(InventoryCloseEvent e){if(e.getPlayer() instanceof Player p)later(p);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void click(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player p)later(p);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drag(InventoryDragEvent e){if(e.getWhoClicked() instanceof Player p)later(p);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){later(e.getPlayer());}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spawned(ItemSpawnEvent e){var item=e.getEntity().getItemStack();if(stamp(item))e.getEntity().setItemStack(item);}
 @EventHandler(priority=EventPriority.MONITOR) public void loaded(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent e){
  if(e.getEntity() instanceof Item entity){var stack=entity.getItemStack();if(stack.getType()==Material.ORANGE_DYE&&"spice".equals(stack.getItemMeta().getPersistentDataContainer().get(LEGACY_ID,PersistentDataType.STRING))&&stamp(stack))entity.setItemStack(stack);}
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
 public void filledBottle(org.bukkit.event.player.PlayerInteractEvent e){
  if(e.getItem()!=null&&e.getItem().getType()==Material.GLASS_BOTTLE)later(e.getPlayer());
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void pickup(EntityPickupItemEvent e){if(e.getEntity() instanceof Player p)later(p);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void moved(InventoryMoveItemEvent e){TransferBatch.moved(plugin,e,this::inventory);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void smelt(FurnaceSmeltEvent e){var result=e.getResult().clone();WorkstationOrigins.originAt(result,e);stamp(result);e.setResult(result);}
 @EventHandler(priority=EventPriority.HIGHEST) public void craft(PrepareItemCraftEvent e){var result=e.getInventory().getResult();if(result!=null){result=result.clone();WorkstationOrigins.originAt(result,e);stamp(result);e.getInventory().setResult(result);}}
 private void startWorkstationOrigins(){
  new WorkstationOrigins(plugin,this::createdOutput);
 }

 private void automatedCraft(CrafterCraftEvent event){
  var result=createdOutput(event.getResult(),event.getBlock().getWorld());
  if(result!=null)event.setResult(result);
 }

 private ItemStack createdOutput(ItemStack original,World world){
  if(original==null||original.isEmpty()||world==null)return null;
  var result=original.clone();
  ItemOrigin.created(result,world.getName());
  stamp(result);
  return result;
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void died(EntityDeathEvent e){
  var equipment=e.getEntity().getEquipment();var carried=new ArrayList<ItemStack>();
  if(equipment!=null){carried.addAll(Arrays.asList(equipment.getArmorContents()));carried.add(equipment.getItemInMainHand());carried.add(equipment.getItemInOffHand());}
  for(var item:e.getDrops()){
   // A player's inventory or an equipped/picked-up item is not newly created loot.
   if(!(e.getEntity() instanceof Player)&&carried.stream().noneMatch(old->old!=null&&!old.isEmpty()&&old.isSimilar(item)))ItemOrigin.created(item);
   stamp(item);
  }
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fish(org.bukkit.event.player.PlayerFishEvent e){if(e.getState()==org.bukkit.event.player.PlayerFishEvent.State.CAUGHT_FISH&&e.getCaught() instanceof Item caught){var item=caught.getItemStack();ItemOrigin.created(item);stamp(item);caught.setItemStack(item);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void mined(org.bukkit.event.block.BlockDropItemEvent e){if(e.getBlockState() instanceof org.bukkit.block.Container)return;for(var entity:e.getItems()){var item=entity.getItemStack();ItemOrigin.created(item);stamp(item);entity.setItemStack(item);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void loot(org.bukkit.event.world.LootGenerateEvent e){for(var item:e.getLoot()){ItemOrigin.created(item);stamp(item);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void campfire(org.bukkit.event.block.BlockCookEvent e){var item=e.getResult().clone();WorkstationOrigins.originAt(item,e);stamp(item);e.setResult(item);}
 @EventHandler(priority=EventPriority.HIGHEST) public void smith(org.bukkit.event.inventory.PrepareSmithingEvent e){var item=e.getResult();if(item!=null){item=item.clone();WorkstationOrigins.originAt(item,e);stamp(item);e.setResult(item);}}
 @EventHandler(priority=EventPriority.MONITOR) public void creative(InventoryCreativeEvent e){if(e.getWhoClicked() instanceof Player p)later(p);}
}
