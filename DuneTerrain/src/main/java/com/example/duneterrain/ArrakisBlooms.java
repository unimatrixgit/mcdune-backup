package com.example.duneterrain;
/** Version 2 generation-only anchors. Legacy cell anchors are validated separately. */
final class ArrakisBlooms {
 static final int DESERT_WELL_RARITY=1000;
 private static final long SALT=0x5350494345424c32L;
 record Anchor(int x,int z){}
 static long mix(long value){value=(value^(value>>>30))*0xBF58476D1CE4E5B9L;value=(value^(value>>>27))*0x94D049BB133111EBL;return value^(value>>>31);}
 static Anchor anchor(long seed,int chunkX,int chunkZ,int rarity){
  if(rarity<1)throw new IllegalArgumentException("Positive attempt rarity required");
  long roll=mix(seed^((long)chunkX*0x9E3779B97F4A7C15L)^((long)chunkZ*0xC2B2AE3D27D4EB4FL)^SALT);
  if(Math.floorMod(roll,rarity)!=0)return null;
  return new Anchor(Math.toIntExact((long)chunkX*16+Math.floorMod(mix(roll+SALT),16)),Math.toIntExact((long)chunkZ*16+Math.floorMod(mix(roll-SALT),16)));
 }
 static boolean matches(long seed,int x,int z,int rarity){var point=anchor(seed,Math.floorDiv(x,16),Math.floorDiv(z,16),rarity);return point!=null&&point.x()==x&&point.z()==z;}
}
