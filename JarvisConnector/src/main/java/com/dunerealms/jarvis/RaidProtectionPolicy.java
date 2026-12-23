package com.dunerealms.jarvis;
import java.util.*;

/** Local interpretation of verified region reads; central still owns clan raid eligibility. */
final class RaidProtectionPolicy {
 static boolean mining(int regions,boolean buildAllowed){return regions==0&&buildAllowed;}
 static boolean spawn(Collection<String> regions,String targetClan,boolean mobsAllowed,boolean peaceful){
  if(!mobsAllowed||peaceful)return false;String prefix=NativeWorldGuard.prefix("clan",targetClan)+"_c_";
  return regions.stream().allMatch(id->id.startsWith(prefix));
 }
}
