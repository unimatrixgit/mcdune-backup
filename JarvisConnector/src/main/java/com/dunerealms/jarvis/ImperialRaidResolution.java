package com.dunerealms.jarvis;
import java.util.*;
/** Deterministic terminal policy. Payment/quest authority remains central; this emits evidence, not rewards. */
final class ImperialRaidResolution {
 enum Outcome { SUCCESS(1000), FAILURE(100), CANCELLED(0), INTERRUPTED(0), SPAWN_FAILED(0);final int reputationXp;Outcome(int xp){reputationXp=xp;} }
 record Result(UUID orderId,Outcome outcome,long occurredAt){}
 private final UUID orderId;private final long durationMs;private Long startedAt;private Result result;
 ImperialRaidResolution(UUID orderId,long durationMs){this.orderId=Objects.requireNonNull(orderId);if(durationMs<=0||durationMs>3_600_000)throw new IllegalArgumentException("Invalid raid duration");this.durationMs=durationMs;}
 boolean started(long now){if(now<0||startedAt!=null||result!=null)return false;startedAt=now;return true;}
 Optional<Result> tick(long now){if(result==null&&startedAt!=null&&now-startedAt>=durationMs)result=new Result(orderId,Outcome.SUCCESS,startedAt+durationMs);return Optional.ofNullable(result);}
 Optional<Result> commanderDefeated(long now){if(startedAt==null||now<startedAt)return Optional.empty();tick(now);if(result==null)result=new Result(orderId,Outcome.FAILURE,now);return Optional.of(result);}
 Result cancel(long now){if(result==null)result=new Result(orderId,Outcome.CANCELLED,now);return result;}
 Result interrupted(long now){if(result==null)result=new Result(orderId,Outcome.INTERRUPTED,now);return result;}
 /** Only an actual unit death uses this policy. Retreat/despawn/restart must never call it. */
 static List<Integer> deathLoot(boolean commander){int total=commander?1000:25;List<Integer> out=new ArrayList<>();while(total>0){int amount=Math.min(64,total);out.add(amount);total-=amount;}return List.copyOf(out);}
}
