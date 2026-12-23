package com.dunerealms.jarvis;

import java.lang.reflect.*;
import java.util.*;

/** Pinned native API calls; reflection keeps native implementation classes out of GUI and our JAR. */
final class NativeReflection {
 static Object callStatic(Class<?> type,String name,Object... args)throws ReflectiveOperationException {
  for(var m:type.getMethods())if(m.getName().equals(name)&&Modifier.isStatic(m.getModifiers())&&matches(m.getParameterTypes(),args))return m.invoke(null,args);
  throw new NoSuchMethodException(type.getName()+"."+name);
 }
 static Object call(Object target,String name,Object... args) throws ReflectiveOperationException {
  for(var m:target.getClass().getMethods())if(m.getName().equals(name)&&matches(m.getParameterTypes(),args))try{return m.invoke(target,args);}catch(InvocationTargetException failure){throw new ReflectiveOperationException(name+" failed: "+failure.getCause().getClass().getSimpleName(),failure.getCause());}
  throw new NoSuchMethodException(target.getClass().getName()+"."+name);
 }
 static Object construct(Class<?> type,Object... args)throws ReflectiveOperationException {
  for(var c:type.getConstructors())if(matches(c.getParameterTypes(),args))return c.newInstance(args);
  throw new NoSuchMethodException(type.getName()+" constructor");
 }
 private static boolean matches(Class<?>[] types,Object[] args){
  if(types.length!=args.length)return false;
  for(int i=0;i<types.length;i++){
   Class<?> t=types[i];if(t.isPrimitive())t=t==int.class?Integer.class:t==double.class?Double.class:t==float.class?Float.class:t==boolean.class?Boolean.class:t==long.class?Long.class:t;
   if(args[i]==null&&types[i].isPrimitive()||args[i]!=null&&!t.isInstance(args[i]))return false;
  }return true;
 }
 static Object result(Object result)throws ReflectiveOperationException {
  if(result.getClass().getSimpleName().equals("Success"))return call(result,"getValue");
  throw new IllegalStateException("Native action was not accepted");
 }
 static Object copyFaction(Object faction,Object plugin,String name,String description,List<Object> members,Object flags)throws ReflectiveOperationException {
  return copyFaction(faction,plugin,name,description,members,flags,call(faction,"getHome"));
 }
 static Object copyFaction(Object faction,Object plugin,String name,String description,List<?> members,Object flags,Object home)throws ReflectiveOperationException {
  Object[] args={plugin,call(faction,"getId"),call(faction,"getVersion"),name,description,members,call(faction,"getInvites"),flags,call(faction,"getPrefix"),home,call(faction,"getBonusPower"),call(faction,"getAutoclaim"),call(faction,"getAutounclaim"),call(faction,"getRoles"),call(faction,"getDefaultPermissionsByName"),call(faction,"getApplications")};
  for(var m:faction.getClass().getMethods())if(m.getName().startsWith("copy-")&&!m.getName().contains("$default")&&matches(m.getParameterTypes(),args))return m.invoke(faction,args);
  throw new NoSuchMethodException("Native faction copy API changed");
 }
 static Object copyPlayerPower(Object player,double power)throws ReflectiveOperationException {
  Object[] args={call(player,"getId"),call(player,"getVersion"),call(player,"getName"),power,power,call(player,"isBypassEnabled"),call(player,"getChatChannel"),power};
  for(var m:player.getClass().getMethods())if(m.getName().startsWith("copy-")&&!m.getName().contains("$default")&&matches(m.getParameterTypes(),args))return m.invoke(player,args);
  throw new NoSuchMethodException("Native player power API changed");
 }
 private NativeReflection(){}
}
