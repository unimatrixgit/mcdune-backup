package com.dunerealms.jarvis;

/** Retired automated notices stay silent; current Guild transport and player messages remain. */
final class LegacyNoticePolicy {
 static boolean blocked(String message){
  if(message==null)return false;
  String plain=message.replaceAll("(?i)§[0-9a-fk-orx]", "").stripLeading();
  return plain.startsWith("[CHOAM]")||plain.startsWith("[Arrakis]")||plain.startsWith("[Spacing Guild] Our Navigators have detected")
      ||plain.startsWith("[Koopkring]")||plain.startsWith("[Vaerkring]");
 }
 private LegacyNoticePolicy(){}
}
