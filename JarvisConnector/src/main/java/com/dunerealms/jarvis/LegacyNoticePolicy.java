package com.dunerealms.jarvis;

/** Retired automated notices stay silent; current Guild transport and player messages remain. */
final class LegacyNoticePolicy {
 static boolean blocked(String message){
  if(message==null)return false;
  String plain=message.replaceAll("(?i)§[0-9a-fk-orx]", "").stripLeading();
  return plain.startsWith("[Koopkring]")||plain.startsWith("[Arrakis]")||plain.startsWith("[Vaerkring]");
 }
 private LegacyNoticePolicy(){}
}
