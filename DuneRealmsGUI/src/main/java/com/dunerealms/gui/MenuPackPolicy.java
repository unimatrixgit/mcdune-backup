package com.dunerealms.gui;
/** Immutable built menu overlay. Server-owned world packs are never selected or replaced here. */
final class MenuPackPolicy {
 record Pin(String url,String sha1,String sha256,String source){}
 static Pin select(String url,String sha1,String sha256,String source){
  if(url==null||sha1==null||sha256==null||source==null||!source.matches("[a-f0-9]{40}")||!sha1.matches("[a-f0-9]{40}")||!sha256.matches("[a-f0-9]{64}"))return null;
  return url.equals("https://www.dunerealms.com/downloads/DuneRealms-Menu-"+source+".zip")?new Pin(url,sha1,sha256,source):null;
 }
}
