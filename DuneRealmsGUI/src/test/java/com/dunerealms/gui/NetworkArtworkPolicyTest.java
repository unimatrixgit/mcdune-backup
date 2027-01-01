package com.dunerealms.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NetworkArtworkPolicyTest {
 @Test void worldAndLobbyHaveSameArtworkAndStableNetworkId(){
  assertNotEquals(NetworkArtworkPolicy.PACK_ID,PlanetMaterialPolicy.PACK_ID);
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.select(false,null,null));
  assertEquals(NetworkArtworkPolicy.LOBBY,NetworkArtworkPolicy.select(true,null,null));
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.LOBBY);
 }
 @Test void oldLobbyPackAndOtherScopeCannotBecomeWorldPack(){
  String old="https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-v3.zip";
  String oldHash="39283662019d919c40aa1e855b3a53075303b448";
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.select(false,old,oldHash));
  assertEquals(NetworkArtworkPolicy.LOBBY,NetworkArtworkPolicy.select(true,old,oldHash));
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.select(false,"https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-Lobby-v6.zip","dfa8b458f306f61ecae490d5503924a63cea9a75"));
  assertEquals(NetworkArtworkPolicy.LOBBY,NetworkArtworkPolicy.select(true,NetworkArtworkPolicy.WORLD.url(),NetworkArtworkPolicy.WORLD.hash()));
 }
 @Test void validScopePinCanBeUpdatedButMalformedPinFallsBack(){
  String url="https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-v7.zip";
  String hash="0123456789abcdef0123456789abcdef01234567";
  assertEquals(new NetworkArtworkPolicy.Pack(url,hash),NetworkArtworkPolicy.select(false,url,hash));
  assertEquals(NetworkArtworkPolicy.select(false,url,hash),NetworkArtworkPolicy.select(true,url,hash));
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.select(false,url,"invalid"));
  assertEquals(NetworkArtworkPolicy.WORLD,NetworkArtworkPolicy.select(false,url+"?x=1",hash));
 }
}
