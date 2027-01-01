package com.example.duneess;
import com.example.dunegui.PlanetSigils;
import com.example.dunegui.PublicNames;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PlanetNamesTest {
 @Test void newDisplayNamesRetainSavedIdentifiersAndFullCapitalization(){
  assertEquals("Arrakis",PlanetSigils.label("arrakis"));assertEquals("Caladan",PlanetSigils.label("caladan"));
  assertEquals("Giedi Prime",PlanetSigils.label("giedi_prime"));assertEquals("Kaitain",PlanetSigils.label("kaitain"));
  assertEquals("Sigma Draconis IV",PlanetSigils.label("sigma_draconis_iv"));
  assertEquals("arrakis_world_id",PublicNames.text("arrakis_world_id"));
  assertEquals("/duneess travel arrakis",PublicNames.text("/duneess travel arrakis"));
  assertEquals("Arrakis and Caladan",PublicNames.text("Serevan and Pelareth"));
 }
}
