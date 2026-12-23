package com.dunerealms.jarvis;
/** Bounded mining/loot rules from the supplied design; not a new spawn producer. */
final class SpiceRaiderPolicy {
 static final int MAX_CARRY=6,SCAN_RADIUS=40,SCAN_BUDGET=128;
 static boolean inReach(double dx,double dy,double dz){return dx*dx+dy*dy+dz*dz<=2.6*2.6;}
 static boolean mine(boolean marked,boolean protectedLand,boolean cancelled,int carried){return marked&&!protectedLand&&!cancelled&&carried>=0&&carried<MAX_CARRY;}
 static int deathLoot(int carried){return Math.max(0,Math.min(MAX_CARRY,carried));}
}
