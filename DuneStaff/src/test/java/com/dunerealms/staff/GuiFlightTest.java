package com.dunerealms.staff;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
class GuiFlightTest {
    @Test void restoreOnlyAuthorizedOnlineStaffInExpectedMode() {
        Player p=mock(Player.class);
        when(p.isOnline()).thenReturn(true);
        when(p.getGameMode()).thenReturn(GameMode.SURVIVAL);
        DuneStaff.restoreStaffFlight(p,GameMode.SURVIVAL);
        when(p.hasPermission("dunestaff.fly")).thenReturn(true);
        DuneStaff.restoreStaffFlight(p,GameMode.ADVENTURE);
        verify(p,never()).setAllowFlight(true);
        DuneStaff.restoreStaffFlight(p,GameMode.SURVIVAL);
        when(p.isOnline()).thenReturn(false);
        DuneStaff.restoreStaffFlight(p,GameMode.SURVIVAL);
        verify(p,times(1)).setAllowFlight(true);
        verify(p,never()).setFlying(true);
    }
}
