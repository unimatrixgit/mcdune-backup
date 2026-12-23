package com.dunerealms.gui;
import java.util.UUID;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MenuPackReadinessTest {
 final UUID pack=UUID.fromString(MenuPackPolicy.UNIFIED_ID),player=UUID.randomUUID();
 @Test void configurationSuccessNeedsNoLaterBukkitEvent(){var state=new MenuPackReadiness(pack,true);assertTrue(state.configurationJoined(player,Status.SUCCESSFULLY_LOADED));assertTrue(state.loaded(player));}
 @Test void pendingFailedAndUnknownConfigurationRemainBlocked(){for(Status status:Status.values()){if(status==Status.SUCCESSFULLY_LOADED)continue;var state=new MenuPackReadiness(pack,true);assertFalse(state.configurationJoined(player,status));assertFalse(state.loaded(player));}var state=new MenuPackReadiness(pack,true);assertFalse(state.configurationJoined(player,null));}
 @Test void stackedPackCannotBorrowConfigurationSuccess(){var state=new MenuPackReadiness(pack,false);assertFalse(state.configurationJoined(player,Status.SUCCESSFULLY_LOADED));assertFalse(state.loaded(player));assertTrue(state.status(player,pack,Status.SUCCESSFULLY_LOADED));}
 @Test void laterMatchingFailureOrPendingRevokesReadiness(){var state=new MenuPackReadiness(pack,true);state.configurationJoined(player,Status.SUCCESSFULLY_LOADED);state.status(player,pack,Status.ACCEPTED);assertFalse(state.loaded(player));assertFalse(state.configurationJoined(player,Status.SUCCESSFULLY_LOADED));state.status(player,pack,Status.SUCCESSFULLY_LOADED);assertTrue(state.loaded(player));state.status(player,pack,Status.FAILED_DOWNLOAD);assertFalse(state.loaded(player));}
 @Test void foreignPackCannotSetOrRevokeThisPack(){var state=new MenuPackReadiness(pack,true);assertFalse(state.status(player,UUID.randomUUID(),Status.SUCCESSFULLY_LOADED));assertFalse(state.loaded(player));state.configurationJoined(player,Status.SUCCESSFULLY_LOADED);state.status(player,UUID.randomUUID(),Status.FAILED_DOWNLOAD);assertTrue(state.loaded(player));}
 @Test void backendTransferStartsWithItsOwnConnectionStatus(){var oldBackend=new MenuPackReadiness(pack,true);oldBackend.configurationJoined(player,Status.SUCCESSFULLY_LOADED);oldBackend.forget(player);assertFalse(oldBackend.loaded(player));var nextBackend=new MenuPackReadiness(pack,true);assertFalse(nextBackend.configurationJoined(player,Status.ACCEPTED));nextBackend.status(player,pack,Status.SUCCESSFULLY_LOADED);assertTrue(nextBackend.loaded(player));nextBackend.forget(player);assertTrue(nextBackend.configurationJoined(player,Status.SUCCESSFULLY_LOADED));}
}
