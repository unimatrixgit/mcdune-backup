package com.dunerealms.jarvis;

/** Monotonic sampling: lag, AFK time and reconnects never manufacture minutes. */
final class ActiveQuestMinute {
 private long last,elapsed,active;
 ActiveQuestMinute(long now){last=now;}
 boolean sample(long now,boolean moving){
  long delta=Math.max(0,Math.min(now-last,2_000_000_000L));last=now;elapsed+=delta;if(moving)active+=delta;
  if(elapsed<60_000_000_000L)return false;
  boolean award=active>=45_000_000_000L;elapsed=0;active=0;return award;
 }
}
