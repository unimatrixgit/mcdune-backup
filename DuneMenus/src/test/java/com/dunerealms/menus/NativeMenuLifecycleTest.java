package com.dunerealms.menus;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercises actual menu lifecycle without a server, inventory mutations or financial requests. */
class NativeMenuLifecycleTest {
    @Test void retainedActionSeesCurrentInventoryAndGateRemainsAuthoritative() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var f = new Fixture(bukkit);
            JavaPlugin owner = mock(JavaPlugin.class);
            when(owner.isEnabled()).thenReturn(true);
            Inventory original = mock(Inventory.class);
            when(original.getSize()).thenReturn(9);
            when(original.getItem(0)).thenReturn(f.item);
            AtomicBoolean allowed = new AtomicBoolean(false);
            Runnable action = mock(Runnable.class);
            var menu = spy(new LegacyInventoryMenu(f.plugin, owner, f.player, "Navigator", original,
                    Map.of(0, action), allowed::get));
            doNothing().when(menu).clickFeedback();
            when(f.plugin.hasOpenMenu(f.player, menu)).thenReturn(true);
            menu.open();
            menu.handle(0, ClickType.LEFT);
            verifyNoInteractions(action);
            allowed.set(true);
            doAnswer(call -> { assertTrue(menu.matches(original)); return null; }).when(action).run();
            menu.handle(0, ClickType.LEFT);
            verify(action).run();
            assertFalse(menu.matches(mock(Inventory.class)));
            when(f.plugin.hasOpenMenu(f.player, menu)).thenReturn(false);
            menu.handle(0, ClickType.LEFT);
            verifyNoMoreInteractions(action);
            when(f.plugin.hasOpenMenu(f.player, menu)).thenReturn(true);
            when(owner.isEnabled()).thenReturn(false);
            menu.handle(0, ClickType.LEFT);
            verifyNoMoreInteractions(action);
        }
    }

    @Test void navigationSurvivesSlowReadsButActionAndStaleCompletionDoNot() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var f = new Fixture(bukkit);
            var scheduler = mock(BukkitScheduler.class);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            doAnswer(call -> { ((Runnable) call.getArgument(1)).run(); return null; })
                    .when(scheduler).runTask(eq(f.plugin), any(Runnable.class));
            class LoadingMenu extends Menu {
                final CompletableFuture<String> first = new CompletableFuture<>();
                int page, actions, completions;
                LoadingMenu() { super(f.plugin, f.player, null); }
                String id(){return "hub";} Skin skin(){return Skin.GOLD;}
                String title(){return "Loading";} int rows(){return 1;}
                boolean renderWhileLoading(){return true;}
                boolean navigationWhileLoading(int slot){return slot==0;}
                protected void clickFeedback(){}
                void draw(){
                    put(0,f.item,click->{page++;redraw();});
                    put(1,f.item,click->actions++);
                    if(page==0)load(first,value->completions++);
                }
            }
            var menu = new LoadingMenu();
            menu.open();
            verify(f.provider).open(eq(f.player),any(),any(),any());
            menu.handle(1,ClickType.LEFT);
            assertEquals(0,menu.actions);
            menu.handle(0,ClickType.LEFT);
            assertEquals(1,menu.page);
            menu.first.complete("old page");
            assertEquals(0,menu.completions);
            menu.handle(1,ClickType.LEFT);
            assertEquals(1,menu.actions);
            menu.closed();
            menu.handle(1,ClickType.LEFT);
            assertEquals(1,menu.actions);
        }
    }

    @Test void lobbyWithoutArtworkKeepsOneClickableMenuAcrossRedraw() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var f = new Fixture(bukkit);
            when(f.player.getWorld().getName()).thenReturn("guild_lobby");
            when(f.provider.open(any(),any(),any(),any())).thenReturn(false);
            var scheduler = mock(BukkitScheduler.class);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            var tasks = new ArrayList<Runnable>();
            doAnswer(c -> { tasks.add(c.getArgument(1)); return null; })
                .when(scheduler).runTask(eq(f.plugin),any(Runnable.class));
            var view = mock(org.bukkit.inventory.InventoryView.class);
            when(f.player.openInventory(any(Inventory.class))).thenReturn(view);
            class TestMenu extends Menu {
                int clicks;
                TestMenu(){super(f.plugin,f.player,null);}
                String id(){return "house";} Skin skin(){return Skin.HOUSE;}
                String title(){return "Choose";} int rows(){return 1;}
                protected void clickFeedback(){}
                void draw(){put(0,f.item,click->clicks++);}
            }
            var menu = new TestMenu();
            menu.open();
            menu.redraw();
            assertEquals(1,tasks.size());
            tasks.get(0).run();
            verify(f.player).openInventory(menu.getInventory());
            menu.handle(0,ClickType.LEFT);
            assertEquals(1,menu.clicks);
            menu.closed();
            menu.handle(0,ClickType.LEFT);
            assertEquals(1,menu.clicks);
        }
    }

    private static final class Fixture {
        final DuneMenusPlugin plugin=mock(DuneMenusPlugin.class);
        final Player player=mock(Player.class);
        final FullscreenProvider provider=mock(FullscreenProvider.class);
        final ItemStack item=mock(ItemStack.class);
        Fixture(org.mockito.MockedStatic<Bukkit> bukkit){
            var world=mock(World.class);when(world.getUID()).thenReturn(UUID.randomUUID());
            when(player.getWorld()).thenReturn(world);when(player.isOnline()).thenReturn(true);
            when(plugin.modeFor(player)).thenReturn(Menu.Mode.FULLSCREEN);
            when(plugin.titleFor(any(Menu.class))).thenReturn(Component.text("Menu"));
            when(plugin.fullscreen()).thenReturn(provider);when(provider.open(any(),any(),any(),any())).thenReturn(true);
            var meta=mock(ItemMeta.class);when(meta.displayName()).thenReturn(Component.text("Action"));
            when(item.getItemMeta()).thenReturn(meta);when(item.getType()).thenReturn(org.bukkit.Material.PAPER);
            when(item.clone()).thenReturn(item);
            var contents=new HashMap<Integer,ItemStack>();var inventory=mock(Inventory.class);
            when(inventory.getSize()).thenReturn(9);
            doAnswer(c->{contents.clear();return null;}).when(inventory).clear();
            doAnswer(c->{contents.put(c.getArgument(0),c.getArgument(1));return null;}).when(inventory).setItem(anyInt(),any());
            when(inventory.getItem(anyInt())).thenAnswer(c->contents.get(c.getArgument(0)));
            when(inventory.getContents()).thenAnswer(c->{var result=new ItemStack[9];contents.forEach((slot,value)->result[slot]=value);return result;});
            bukkit.when(()->Bukkit.createInventory(any(org.bukkit.inventory.InventoryHolder.class),anyInt(),any(Component.class))).thenReturn(inventory);
        }
    }
}
