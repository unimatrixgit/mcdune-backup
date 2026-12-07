package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
class HazelnutPodVisualsTest {
 @Test void podStagesFitNativeCocoaBoundsAndStayOutsideSupport(){
  var block=mock(Block.class);when(block.getLocation()).thenAnswer(call->new Location(null,0,0,0));
  for(int age=0;age<3;age++){
   var size=HazelnutPodVisuals.size(age);assertTrue(size.x<.6f&&size.y<.6f);assertEquals(.05f,size.z);
   for(var face:new BlockFace[]{BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST}){
    var at=HazelnutPodVisuals.position(block,face,age);
    assertTrue(at.getX()>0&&at.getX()<1&&at.getZ()>0&&at.getZ()<1);
    assertEquals((19-2*age)/32d,at.getY());
   }
  }
  assertThrows(IllegalArgumentException.class,()->HazelnutPodVisuals.size(3));
 }
}
