package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DragonControllerTest {
 private static class EndDragonFight {}
 private static class WorldHandle {private EndDragonFight dragonFight=new EndDragonFight();private final String unrelated="preserved";}
 @Test void detachOnlyControllerAndRestoreWithoutOverwritingNewerState()throws Exception{
  WorldHandle world=new WorldHandle();Object original=world.dragonFight;var change=DragonController.detach(world);assertNull(world.dragonFight);assertEquals("preserved",world.unrelated);change.restore();assertSame(original,world.dragonFight);
  var second=DragonController.detach(world);world.dragonFight=new EndDragonFight();Object newer=world.dragonFight;second.restore();assertSame(newer,world.dragonFight);
 }
}
