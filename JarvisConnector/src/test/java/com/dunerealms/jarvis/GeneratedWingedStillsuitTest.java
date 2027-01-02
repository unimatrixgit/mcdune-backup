package com.dunerealms.jarvis;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GeneratedWingedStillsuitTest {
 private static final NamespacedKey LEGACY=new NamespacedKey("dunerealms","item");
 private static final NamespacedKey ENGINE=new NamespacedKey("executableitems","ei-id");
 private JsonObject definition(String id,String material,String quality,String mark,String kind){
  var d=JsonParser.parseString("{\"design\":{\"name\":\"Published test item\",\"trim\":null,\"enchantments\":{},\"lore\":[]},\"template\":{\"enchantments\":{}}}").getAsJsonObject();
  var design=d.getAsJsonObject("design");design.addProperty("templateId",id);design.addProperty("quality",quality);design.addProperty("equipmentMark",mark);design.addProperty("itemClass",kind);d.getAsJsonObject("template").addProperty("material",material);return d;
 }
 private ItemDesignPreview builder()throws Exception{return new ItemDesignPreview(new ItemMetadataPolicy(getClass().getResourceAsStream("/item-templates.json")),null);}

 // Execute real issuance/preview/render against a Paper inventory boundary.
 // The supplied chestplate already has the GLIDER capability; tests exercise
 // authority and preservation without bootstrapping Paper's native registries.
 private final class InventoryBoundary implements AutoCloseable {
  final Map<NamespacedKey,Object> tags=new HashMap<>();
  final ItemMeta meta=mock(ItemMeta.class);final PersistentDataContainer pdc=mock(PersistentDataContainer.class);
  final AtomicBoolean glider=new AtomicBoolean(true);
  final org.mockito.MockedStatic<Bukkit> bukkit=mockStatic(Bukkit.class);
  final org.mockito.MockedStatic<EquipmentLoreStyle> stats;
  final org.mockito.MockedConstruction<ItemStack> stacks;
  final org.mockito.MockedStatic<Material> materials;
  InventoryBoundary(Material material)throws Exception{
   var supported=mock(Material.class);when(supported.isItem()).thenReturn(true);
   materials=mockStatic(Material.class,CALLS_REAL_METHODS);materials.when(()->Material.matchMaterial(anyString())).thenReturn(supported);
   bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
   stats=mockStatic(EquipmentLoreStyle.class,CALLS_REAL_METHODS);stats.when(()->EquipmentLoreStyle.stats(any(ItemStack.class))).thenReturn(List.of("Armour +8","Toughness +3","Knockback resist +10%"));
   when(meta.getPersistentDataContainer()).thenReturn(pdc);when(meta.isGlider()).thenAnswer(a->glider.get());
   doAnswer(a->{glider.set(a.getArgument(0));return null;}).when(meta).setGlider(anyBoolean());
   doAnswer(a->{tags.put(a.getArgument(0),a.getArgument(2));return null;}).when(pdc).set(any(),any(),any());
   when(pdc.get(any(),any())).thenAnswer(a->tags.get(a.getArgument(0)));
   when(pdc.has(any(NamespacedKey.class))).thenAnswer(a->tags.containsKey(a.getArgument(0)));
   when(pdc.has(any(NamespacedKey.class),any())).thenAnswer(a->tags.containsKey(a.getArgument(0)));
   when(meta.lore()).thenReturn(List.of());
   stacks=mockConstruction(ItemStack.class,(item,context)->{
    when(item.getType()).thenReturn(material);when(item.getItemMeta()).thenReturn(meta);when(item.hasItemMeta()).thenReturn(true);when(item.getAmount()).thenReturn(1);
   });
  }
  public void close(){stacks.close();stats.close();materials.close();bukkit.close();}
 }
 @Test void publishedHybridGainsOnlySupportedIdentityAndKeepsExistingMetadata()throws Exception{
  try(var nativeInventory=new InventoryBoundary(Material.NETHERITE_CHESTPLATE)){
   ItemOrigin.configure("caladan");
   var item=builder().issue(definition("dr_s1_elytra_merged","netherite_chestplate","mythic","14","flight-equipment"),false);
   var tags=nativeInventory.tags;
   assertEquals("stillsuit",tags.get(LEGACY));assertEquals("dr_s1_elytra_merged",tags.get(ENGINE));
   assertEquals("mythic",tags.get(ItemMetadataOverlay.QUALITY));assertEquals("14",tags.get(ItemMetadataOverlay.MARK));assertEquals("flight-equipment",tags.get(ItemMetadataOverlay.CLASS));assertEquals(ItemMetadataPolicy.VERSION,tags.get(ItemMetadataOverlay.POLICY));
   assertEquals("caladan",tags.get(ItemOrigin.WORLD));assertTrue(nativeInventory.glider.get());assertSame(nativeInventory.meta,item.getItemMeta());
   assertFalse(tags.containsKey(new NamespacedKey("dunerealms","elytra_merge")));assertFalse(tags.containsKey(new NamespacedKey("dunerealms","winged_stillsuit")));
   verify(nativeInventory.meta,never()).setAttributeModifiers(any());verify(nativeInventory.meta,never()).removeEnchant(any());verify(nativeInventory.meta,never()).setItemModel(any());
  }finally{ItemOrigin.configure(null);}
 }
 @Test void previewRemainsUnissuedEvenThoughItShowsGliderCapability()throws Exception{
  try(var nativeInventory=new InventoryBoundary(Material.NETHERITE_CHESTPLATE)){
   UUID uuid=UUID.randomUUID();var player=mock(Player.class);when(player.getUniqueId()).thenReturn(uuid);
   var response=definition("dr_s1_elytra_merged","netherite_chestplate","mythic","14","flight-equipment");response.addProperty("ok",true);response.addProperty("schema",1);response.addProperty("state","draft");response.addProperty("playerUuid",uuid.toString());
   builder().build(player,response,false,false);
   assertTrue(nativeInventory.glider.get());assertEquals((byte)1,nativeInventory.tags.get(new NamespacedKey("dunerealms","preview_only")));assertFalse(nativeInventory.tags.containsKey(LEGACY));
  }
 }
 @Test void ordinaryPublishedElytraAndRegisteredChestplateDoNotGainHybridAuthority()throws Exception{
  for(String[] row:new String[][]{{"dr_s1_elytra_basic","elytra","legendary","13","flight-equipment"},{"dr_s1_legendary_mk14_chestplate","netherite_chestplate","legendary","14","equipment"}}){
   try(var nativeInventory=new InventoryBoundary(Material.valueOf(row[1].toUpperCase(Locale.ROOT)))){
    // Even unrelated metadata presenting GLIDER must not grant hybrid authority.
    nativeInventory.glider.set(true);builder().issue(definition(row[0],row[1],row[2],row[3],row[4]),false);assertFalse(nativeInventory.tags.containsKey(LEGACY));
   }
  }
 }
 @Test void forgedTemplateGradeAndOffThreadIssuanceAreRejected()throws Exception{
  try(var nativeInventory=new InventoryBoundary(Material.NETHERITE_CHESTPLATE)){
   var b=builder();var invalid=definition("dr_s1_elytra_merged","netherite_chestplate","common","1","equipment");
   assertThrows(IllegalArgumentException.class,()->b.issue(invalid,false));assertFalse(nativeInventory.tags.containsKey(LEGACY));
   nativeInventory.bukkit.when(Bukkit::isPrimaryThread).thenReturn(false);
   assertThrows(IllegalStateException.class,()->b.issue(definition("dr_s1_elytra_merged","netherite_chestplate","mythic","14","flight-equipment"),false));
  }
 }
 @Test void absentGliderForeignEnginePreviewOrWrongPhysicalMaterialCannotGainIdentity()throws Exception{
  for(String mismatch:List.of("glider","engine","preview","material")){
   try(var nativeInventory=new InventoryBoundary(mismatch.equals("material")?Material.DIAMOND_CHESTPLATE:Material.NETHERITE_CHESTPLATE)){
    if(mismatch.equals("glider"))nativeInventory.glider.set(false);
    if(mismatch.equals("engine"))when(nativeInventory.pdc.get(eq(ENGINE),eq(PersistentDataType.STRING))).thenReturn("unrelated-item");
    if(mismatch.equals("preview"))nativeInventory.tags.put(new NamespacedKey("dunerealms","preview_only"),(byte)1);
    builder().issue(definition("dr_s1_elytra_merged","netherite_chestplate","mythic","14","flight-equipment"),false);
    assertFalse(nativeInventory.tags.containsKey(LEGACY),mismatch);
   }
  }
 }

 @Test void systemArmorAndKitSupplies()throws Exception{
  var templates=JsonParser.parseReader(new java.io.InputStreamReader(getClass().getResourceAsStream("/item-templates.json"))).getAsJsonObject().getAsJsonObject("templates");
  int checked=0;
  try(var inv=new InventoryBoundary(Material.IRON_HELMET)){
   ItemOrigin.configure("caladan");inv.glider.set(false);
   for(String id:templates.keySet()){
    if(!id.startsWith("guild_suit_")&&!id.startsWith("guild_starter_iv_"))continue;
    var row=templates.getAsJsonObject(id);inv.tags.clear();
    String kind=row.get("itemClass").getAsString();
    var def=definition(id,row.get("material").getAsString(),row.get("quality").getAsString(),row.get("equipmentMark").getAsString(),kind);
    assertNotNull(builder().issue(def,false));
    assertEquals(kind.equals("equipment"),"stillsuit".equals(inv.tags.get(LEGACY)),id);checked++;
   }
  }finally{ItemOrigin.configure(null);}
  assertEquals(38,checked);
 }
}
