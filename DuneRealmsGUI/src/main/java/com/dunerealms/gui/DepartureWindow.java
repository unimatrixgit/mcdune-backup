package com.dunerealms.gui;
final class DepartureWindow {
 private DepartureWindow(){}
 static final long CYCLE=1200,BOARDING=300,LAUNCH_END=420;
 enum Phase { BOARDING, LAUNCHING, WAITING }
 static Phase phase(long now){long at=Math.floorMod(now,CYCLE);return at<BOARDING?Phase.BOARDING:at<LAUNCH_END?Phase.LAUNCHING:Phase.WAITING;}
 static boolean open(long now){return phase(now)==Phase.BOARDING;}
 static long remaining(long now){long at=Math.floorMod(now,CYCLE);return (at<BOARDING?BOARDING:at<LAUNCH_END?LAUNCH_END:CYCLE)-at;}
 static long nextBoarding(long now){return open(now)?now:now+CYCLE-Math.floorMod(now,CYCLE);}
 static double progress(long now){return remaining(now)/(phase(now)==Phase.BOARDING?(double)BOARDING:phase(now)==Phase.LAUNCHING?120.0:780.0);}
}
