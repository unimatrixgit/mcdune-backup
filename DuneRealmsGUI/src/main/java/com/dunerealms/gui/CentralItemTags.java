package com.dunerealms.gui;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
/** Type-check legacy metadata before reading; Paper throws on a mismatched primitive type. */
final class CentralItemTags {
 static final NamespacedKey ENGINE_ID=new NamespacedKey("executableitems","ei-id"),LEGACY_ID=new NamespacedKey("dunerealms","item"),QUALITY=new NamespacedKey("dunerealms","quality"),MARK=new NamespacedKey("dunerealms","equipment_mark");
 record Values(String nativeId,String quality,String mark){}
 private static String text(PersistentDataContainer data,NamespacedKey key){return data.has(key,PersistentDataType.STRING)?data.get(key,PersistentDataType.STRING):null;}
 static Values read(PersistentDataContainer data){
  String id=text(data,ENGINE_ID);if(id==null)id=text(data,LEGACY_ID);
  String mark=text(data,MARK);
  if(mark==null&&data.has(MARK,PersistentDataType.INTEGER)){Integer number=data.get(MARK,PersistentDataType.INTEGER);if(number!=null)mark=number.toString();}
  return new Values(id,text(data,QUALITY),mark);
 }
}
