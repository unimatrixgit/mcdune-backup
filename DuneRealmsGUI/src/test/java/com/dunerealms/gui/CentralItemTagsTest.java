package com.dunerealms.gui;
import java.lang.reflect.Proxy;
import java.util.*;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CentralItemTagsTest {
 private PersistentDataContainer container(Map<NamespacedKey,Object> values){
  return (PersistentDataContainer)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{PersistentDataContainer.class},(proxy,method,args)->{
   Object value=values.get(args[0]);
   if(method.getName().equals("has"))return args.length==1?value!=null:((PersistentDataType<?,?>)args[1]).getPrimitiveType().isInstance(value);
   if(method.getName().equals("get")){if(value!=null&&!((PersistentDataType<?,?>)args[1]).getPrimitiveType().isInstance(value))throw new IllegalArgumentException("Stored primitive differs");return value;}
   throw new AssertionError("Read-only metadata expected: "+method.getName());
  });
 }
 @Test void integerMarkDoesNotAttemptAnInvalidStringRead(){var values=new HashMap<NamespacedKey,Object>();values.put(CentralItemTags.MARK,3);values.put(CentralItemTags.QUALITY,"uncommon");var tags=CentralItemTags.read(container(values));assertEquals("3",tags.mark());assertEquals("dunerealms:equipment/uncommon_mk3_helmet",CentralItemModelPolicy.resolve("NETHERITE_HELMET",null,tags.quality(),tags.mark(),tags.nativeId()));assertEquals(3,values.get(CentralItemTags.MARK));}
 @Test void stringMarkAndLegacyIdentityArePreserved(){var values=Map.<NamespacedKey,Object>of(CentralItemTags.MARK,"6",CentralItemTags.QUALITY,"rare",CentralItemTags.LEGACY_ID,"spice");var tags=CentralItemTags.read(container(values));assertEquals("6",tags.mark());assertEquals("rare",tags.quality());assertEquals("spice",tags.nativeId());}
 @Test void unrelatedOrMalformedPrimitiveTypesAreIgnoredWithoutMutation(){var values=Map.<NamespacedKey,Object>of(CentralItemTags.MARK,1.5,CentralItemTags.QUALITY,4,CentralItemTags.ENGINE_ID,new byte[]{1});var tags=CentralItemTags.read(container(values));assertNull(tags.mark());assertNull(tags.quality());assertNull(tags.nativeId());assertEquals(3,values.size());}
}
