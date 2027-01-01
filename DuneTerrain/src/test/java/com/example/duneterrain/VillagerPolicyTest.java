package com.example.duneterrain;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class VillagerPolicyTest {
 @Test void scope() {
  for(String world:new String[]{"caladan","sigma_draconis_iv","giedi_prime","salusa_secundus"}){
   assertTrue(VillagerPolicy.blocked(world,false));
   assertFalse(VillagerPolicy.blocked(world,true));
  }
  for(String world:new String[]{"arrakis","kaitain","lobby","guild_lobby","sigma_draconis_iv_the_end"})
   assertFalse(VillagerPolicy.blocked(world,false));
 }
}
