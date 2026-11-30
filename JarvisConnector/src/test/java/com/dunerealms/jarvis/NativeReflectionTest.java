package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeReflectionTest {
 public static class Position {public final float yaw;public Position(double x,float yaw){this.yaw=yaw;}}
 @Test void nativePositionConstructorsAcceptFloatOrientation()throws Exception{var position=(Position)NativeReflection.construct(Position.class,8.5,0f);assertEquals(0f,position.yaw);assertThrows(NoSuchMethodException.class,()->NativeReflection.construct(Position.class,8.5,null));}
}
