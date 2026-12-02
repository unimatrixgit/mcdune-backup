package com.dunerealms.gui;

import java.util.UUID;

/** The shared artwork and per-planet material layers use independent pack IDs. */
final class NetworkArtworkPolicy {
 static final UUID PACK_ID=UUID.fromString("a7b5ab7d-d8d8-5b51-b016-71a5f4c00008");
 static final Pack WORLD=new Pack("https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-v6.zip","f86189d72abc0690a08e01b7707998fabd961b8d");
 static final Pack LOBBY=WORLD;
 record Pack(String url,String hash){}
 private NetworkArtworkPolicy(){}
 static Pack select(boolean lobby,String url,String hash){
  Pack fallback=WORLD;
  // Old lobby-only pins are not valid global artwork. Only accept a
  // common immutable release override.
  String pattern="https://www\\.dunerealms\\.com/downloads/DuneRealms-Network-Artwork"+"-v(?:[6-9]|[1-9][0-9]+)\\.zip";
  if(url!=null&&hash!=null&&url.matches(pattern)&&hash.matches("[0-9a-f]{40}"))return new Pack(url,hash);
  return fallback;
 }
}
