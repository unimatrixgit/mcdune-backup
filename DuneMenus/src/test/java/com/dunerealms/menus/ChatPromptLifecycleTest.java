package com.dunerealms.menus;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.*;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
class ChatPromptLifecycleTest {
 @AfterEach void clear(){ChatPrompt.clear();}
 @Test void answerIsCapturedOnceAndCancelReturnsNull(){
  try(var bukkit=mockStatic(Bukkit.class)){
   var f=new Fixture(bukkit);Consumer<String> done=mock(Consumer.class);
   ChatPrompt.ask(f.player,"RIA ID",done);var event=f.chat("cancel");f.listener.onChat(event);f.run();
   verify(event).setCancelled(true);verify(done).accept(null);verifyNoMoreInteractions(done);
   f.listener.onChat(f.chat("another line"));f.run();verifyNoMoreInteractions(done);
  }
 }
 @Test void replacingPromptSuppressesAlreadyQueuedOldAnswerEvenWithSameCallback(){
  try(var bukkit=mockStatic(Bukkit.class)){
   var f=new Fixture(bukkit);Consumer<String> done=mock(Consumer.class);
   ChatPrompt.ask(f.player,"old",done);f.listener.onChat(f.chat("old reference"));ChatPrompt.ask(f.player,"new",done);f.run();verifyNoInteractions(done);
   f.listener.onChat(f.chat("new reference"));f.run();verify(done).accept("new reference");verifyNoMoreInteractions(done);
  }
 }
 @Test void disableAndWorldChangeCannotReopenTheOldScreen(){
  try(var bukkit=mockStatic(Bukkit.class)){
   var f=new Fixture(bukkit);Consumer<String> done=mock(Consumer.class);
   ChatPrompt.ask(f.player,"RIA",done);f.listener.onChat(f.chat("reference"));ChatPrompt.clear();f.run();verifyNoInteractions(done);
   ChatPrompt.ask(f.player,"RIA",done);f.listener.onChat(f.chat("reference"));when(f.world.getUID()).thenReturn(UUID.randomUUID());f.run();verifyNoInteractions(done);
   ChatPrompt.ask(f.player,"RIA",done);f.listener.onChat(f.chat("reference"));when(f.plugin.isEnabled()).thenReturn(false);f.run();verifyNoInteractions(done);
  }
 }
 private static class Fixture {
  final DuneMenusPlugin plugin=mock(DuneMenusPlugin.class);final Player player=mock(Player.class);final World world=mock(World.class);
  final ChatPrompt listener=new ChatPrompt(plugin);final List<Runnable> queue=new ArrayList<>();
  Fixture(org.mockito.MockedStatic<Bukkit> bukkit){
   when(plugin.isEnabled()).thenReturn(true);when(player.getUniqueId()).thenReturn(UUID.randomUUID());when(player.isOnline()).thenReturn(true);when(player.getWorld()).thenReturn(world);when(world.getUID()).thenReturn(UUID.randomUUID());
   var scheduler=mock(BukkitScheduler.class);bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);doAnswer(c->{queue.add(c.getArgument(1));return null;}).when(scheduler).runTask(eq(plugin),any(Runnable.class));
  }
  AsyncChatEvent chat(String value){var e=mock(AsyncChatEvent.class);when(e.getPlayer()).thenReturn(player);when(e.message()).thenReturn(Component.text(value));return e;}
  void run(){var ready=List.copyOf(queue);queue.clear();ready.forEach(Runnable::run);}
 }
}
