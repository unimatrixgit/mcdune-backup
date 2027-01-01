package com.dunerealms.jarvis;
import java.lang.reflect.Proxy;
import java.util.Set;
import org.bukkit.event.*;
import org.bukkit.plugin.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class TerrainAuthorityTest {
 private Plugin plugin(String name){return (Plugin)Proxy.newProxyInstance(Plugin.class.getClassLoader(),new Class<?>[]{Plugin.class},(p,m,a)->switch(m.getName()){case "getName"->name;case "isEnabled"->true;case "hashCode"->System.identityHashCode(p);case "equals"->p==a[0];default->null;});}
 @Test void removesOnlyNativeHandlersAndKeepsWorldGuardAndJarvis(){
  var handlers=new HandlerList();
  for(String name:Set.of("Towny","MedievalFactions","WorldGuard","JarvisTranslator","DuneTerrain"))handlers.register(new RegisteredListener(new Listener(){},(l,e)->{},EventPriority.NORMAL,plugin(name),false));
  assertEquals(2,TerrainAuthority.detach(handlers));
  assertEquals(Set.of("WorldGuard","JarvisTranslator","DuneTerrain"),java.util.Arrays.stream(handlers.getRegisteredListeners()).map(r->r.getPlugin().getName()).collect(java.util.stream.Collectors.toSet()));
  assertEquals(0,TerrainAuthority.detach(handlers));
  handlers.unregisterAll();
 }
 @Test void allEventSurfacesExistOnSupportedPaper()throws Exception{
  var field=TerrainAuthority.class.getDeclaredField("EVENTS");field.setAccessible(true);
  for(Object event:(Set<?>)field.get(null))assertInstanceOf(HandlerList.class,Class.forName("org.bukkit.event."+event).getMethod("getHandlerList").invoke(null));
 }
}
