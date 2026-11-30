package com.dunerealms.jarvis;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeActionsTest {
 private final UUID actor=UUID.randomUUID();
 @Test void onlyValidActorKeyDispatches() {
  var commands=new ArrayList<String>();
  var actions=new NativeActions(Runnable::run,Runnable::run,c->{commands.add(c);return true;});
  actions.register("kit.issue","native:give",(u,k)->k.equals("valid")?new NativeActions.Verified(u,List.of(List.of(u.toString(),"item","1"))):null);
  assertEquals(NativeActions.Result.REJECTED,actions.execute(actor,"kit.issue","denied").join());
  assertTrue(commands.isEmpty());
  assertEquals(NativeActions.Result.COMPLETED,actions.execute(actor,"kit.issue","valid").join());
  assertEquals(List.of("native:give "+actor+" item 1"),commands);
 }
 @Test void wrongActorAndInjectedArgumentsAreRejected() {
  var actions=new NativeActions(Runnable::run,Runnable::run,c->{fail("Must not execute");return true;});
  actions.register("wrong.actor","native:give",(u,k)->new NativeActions.Verified(UUID.randomUUID(),List.of(List.of("item"))));
  actions.register("bad.args","native:give",(u,k)->new NativeActions.Verified(u,List.of(List.of("item\nop player"))));
  assertEquals(NativeActions.Result.REJECTED,actions.execute(actor,"wrong.actor","key").join());
  assertEquals(NativeActions.Result.REJECTED,actions.execute(actor,"bad.args","key").join());
  assertThrows(IllegalArgumentException.class,()->actions.register("bad.root","op player",(u,k)->null));
 }
 @Test void shutdownPreventsQueuedExecution() {
  var queue=new ArrayList<Runnable>();
  var actions=new NativeActions(Runnable::run,queue::add,c->{fail("Must not execute");return true;});
  actions.register("kit.issue","native:give",(u,k)->new NativeActions.Verified(u,List.of(List.of("item"))));
  var result=actions.execute(actor,"kit.issue","key");
  actions.close();queue.getFirst().run();
  assertEquals(NativeActions.Result.UNAVAILABLE,result.join());
 }
 @Test void partialFailureDoesNotRetry() {
  var commands=new ArrayList<String>();
  var actions=new NativeActions(Runnable::run,Runnable::run,c->{commands.add(c);return commands.size()==1;});
  actions.register("kit.issue","native:give",(u,k)->new NativeActions.Verified(u,List.of(List.of("a"),List.of("b"),List.of("c"))));
  assertEquals(NativeActions.Result.PARTIAL,actions.execute(actor,"kit.issue","key").join());
  assertEquals(List.of("native:give a","native:give b"),commands);
 }
}
