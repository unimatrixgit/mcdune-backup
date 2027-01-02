package com.dunerealms.gui;
/** Exact immutable client-pack pin; supports migration from stacked overlay to one server-owned pack. */
final class MenuPackPolicy {
 static final String UNIFIED_ID="c24c7cf5-a292-539d-971f-a96d8b838162";
 record Pin(String url,String sha1,String sha256,String source,boolean serverOwned){}
 static Pin select(String url,String sha1,String sha256,String source){
  if(url==null||sha1==null||sha256==null||source==null||!source.matches("[a-f0-9]{40}")||!sha1.matches("[a-f0-9]{40}")||!sha256.matches("[a-f0-9]{64}"))return null;
  return url.equals("https://www.dunerealms.com/downloads/DuneRealms-Menu-"+source+".zip")?new Pin(url,sha1,sha256,source,false):null;
 }
 static Pin select(String url,String sha1,String sha256,String source,String delivery,String packId){
  if(!"server".equals(delivery)&&!"proxy".equals(delivery))return select(url,sha1,sha256,source);
  if(url==null||sha1==null||sha256==null||source==null||!source.matches("[a-f0-9]{40}")||!sha1.matches("[a-f0-9]{40}")||!sha256.matches("[a-f0-9]{64}")||!UNIFIED_ID.equals(packId))return null;
  String downloads="https://www.dunerealms.com/downloads/";
  String wild=downloads+"DuneRealms-Wild-"+source;
  boolean published=url.equals(downloads+"DuneRealms-Resources-"+source+".zip")
          ||url.equals(wild+"-arrakis.zip")||url.equals(wild+"-fleet.zip");
  if("proxy".equals(delivery))published=url.equals(downloads+"DuneRealms-Network-"+source+".zip");
  return published?new Pin(url,sha1,sha256,source,true):null;
 }
 static boolean serverMatches(java.util.Properties properties,Pin pin){
  if(pin.url().startsWith("https://www.dunerealms.com/downloads/DuneRealms-Network-")){
   return pin.serverOwned()&&properties.getProperty("resource-pack","").isBlank()
       &&!Boolean.parseBoolean(properties.getProperty("require-resource-pack","false"));
  }
  return pin.serverOwned()&&pin.url().equals(properties.getProperty("resource-pack"))&&pin.sha1().equals(properties.getProperty("resource-pack-sha1"))&&UNIFIED_ID.equals(properties.getProperty("resource-pack-id"))&&"true".equals(properties.getProperty("require-resource-pack"));
 }
}
