package com.example.dunerealms;
import java.util.*;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WormTransportTest {
 @Test void fifteenGuestSeatsLeaveOneNativeDriverAndRotateWithTheBody(){
  assertEquals(16,WormTransport.MAX_RIDERS);var positions=new ArrayList<Location>();for(int i=0;i<15;i++)positions.add(new Location(null,0,65,i*.725,0,0));var seen=new HashSet<String>();
  for(int i=0;i<15;i++){var at=WormTransport.seatPosition(positions,i);assertTrue(seen.add(at.getX()+":"+at.getZ()));assertEquals(65.7,at.getY(),.0001);}
  positions.forEach(at->at.setYaw(90));var left=WormTransport.seatPosition(positions,0);var right=WormTransport.seatPosition(positions,1);assertEquals(left.getX(),right.getX(),.0001);assertEquals(.64,right.getZ()-left.getZ(),.0001);
 }
}
