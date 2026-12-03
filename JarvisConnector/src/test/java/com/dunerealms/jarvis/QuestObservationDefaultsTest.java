package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The shipped defaults must keep quest observations on, otherwise dozens of quests silently cannot complete. */
class QuestObservationDefaultsTest {
 private static String config()throws IOException{
  try(var in=QuestObservationDefaultsTest.class.getResourceAsStream("/config.yml")){assertNotNull(in,"config.yml must ship in the jar");return new String(in.readAllBytes(),StandardCharsets.UTF_8);}
 }
 private static boolean on(String text,String key){
  for(String line:text.split("\\R"))if(line.stripLeading().startsWith(key+":"))return line.substring(line.indexOf(':')+1).strip().equals("true");
  return false;
 }
 @Test void contractAndFaunaObservationsShipEnabled()throws IOException{
  String text=config();assertTrue(on(text,"pol-contract-observations-enabled"));assertTrue(on(text,"fauna-quest-observations-enabled"));
 }
 @Test void everyObservationKeyUsedInCodeHasAShippedDefault()throws IOException{
  String text=config();for(String key:new String[]{"pol-contract-observations-enabled","fauna-quest-observations-enabled"})assertTrue(text.contains(key+":"),key);
 }
}
