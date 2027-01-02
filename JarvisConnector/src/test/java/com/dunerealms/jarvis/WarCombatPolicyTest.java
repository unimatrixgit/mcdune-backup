package com.dunerealms.jarvis;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class WarCombatPolicyTest {
 @Test void outsidersAreIsolatedInBothDirectionsAndOpposingRosterMembersCanFight(){
  UUID a=UUID.randomUUID(),b=UUID.randomUUID(),outsider=UUID.randomUUID(),war=UUID.randomUUID(),world=UUID.randomUUID();
  var map=Map.of(a,new WarCombatPolicy.Member(war,"blue",100,Set.of(world)),b,new WarCombatPolicy.Member(war,"red",100,Set.of(world)));
  assertEquals(WarCombatPolicy.Decision.ALLOW,WarCombatPolicy.decide(map,a,b,world,1));
  assertEquals(WarCombatPolicy.Decision.DENY,WarCombatPolicy.decide(map,a,outsider,world,1));
  assertEquals(WarCombatPolicy.Decision.DENY,WarCombatPolicy.decide(map,outsider,a,world,1));
  assertEquals(WarCombatPolicy.Decision.DENY,WarCombatPolicy.decide(map,a,b,UUID.randomUUID(),1));
  assertEquals(WarCombatPolicy.Decision.DEFAULT,WarCombatPolicy.decide(map,a,b,world,100));
 }
 @Test void alliesAndUnrelatedWarsNeverBecomeOpponents(){
  UUID a=UUID.randomUUID(),b=UUID.randomUUID(),war=UUID.randomUUID(),world=UUID.randomUUID();
  var allies=Map.of(a,new WarCombatPolicy.Member(war,"blue",100,Set.of(world)),b,new WarCombatPolicy.Member(war,"blue",100,Set.of(world)));
  assertEquals(WarCombatPolicy.Decision.DENY,WarCombatPolicy.decide(allies,a,b,world,1));
  var different=Map.of(a,new WarCombatPolicy.Member(war,"blue",100,Set.of(world)),b,new WarCombatPolicy.Member(UUID.randomUUID(),"red",100,Set.of(world)));
  assertEquals(WarCombatPolicy.Decision.DENY,WarCombatPolicy.decide(different,a,b,world,1));
 }
}
