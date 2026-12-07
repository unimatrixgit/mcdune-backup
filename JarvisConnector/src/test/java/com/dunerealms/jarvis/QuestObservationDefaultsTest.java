package com.dunerealms.jarvis;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuestObservationDefaultsTest {
 private static final String[] FLAGS={"pol-contract-observations-enabled","fauna-quest-observations-enabled"};

 @Test void existingYamlWithoutKeysEnablesObservationAndRetainsExplicitFalse() throws Exception {
  var live=new YamlConfiguration();
  live.loadFromString("native:\n  server-key: arrakis\n  backend: dunegroups\n");
  for(String flag:FLAGS){
   assertFalse(live.contains(flag));
   assertTrue(QuestObservations.observationsEnabled(live,flag),flag);
   live.set(flag,false);
   assertFalse(QuestObservations.observationsEnabled(live,flag),flag);
   live.set(flag,true);
   assertTrue(QuestObservations.observationsEnabled(live,flag),flag);
  }
  assertEquals("arrakis",live.getString("native.server-key"));
 }

 @Test void shippedConfigurationDeclaresBothDefaults() throws Exception {
  try(var stream=getClass().getResourceAsStream("/config.yml")){
   assertNotNull(stream);
   var yaml=YamlConfiguration.loadConfiguration(new InputStreamReader(stream,StandardCharsets.UTF_8));
   for(String flag:FLAGS)assertTrue(yaml.getBoolean(flag,false),flag);
  }
 }
}
