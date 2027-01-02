package com.dunerealms.gui;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class PlanetMaterialPolicy {
 static final UUID PACK_ID=UUID.fromString("59f34b30-6a86-5e58-a813-6e776f726c64");
 private PlanetMaterialPolicy(){}
 static String profile(String world,Map<String,String> aliases){return aliases.get(world.toLowerCase(Locale.ROOT));}
 static void validate(String key,String url,String hash){
  if(!key.matches("guild|arrakis|caladan|giedi_prime|giedi_prime_nether|kaitain|sigma_draconis_iv|sigma_draconis_iv_the_end")||
     !url.matches("https://www\\.dunerealms\\.com/downloads/DuneRealms-Materials-"+key+"-v[1-9][0-9]*\\.zip")||
     !hash.matches("[0-9a-f]{40}"))throw new IllegalArgumentException("Invalid material pack pin");
 }
}
