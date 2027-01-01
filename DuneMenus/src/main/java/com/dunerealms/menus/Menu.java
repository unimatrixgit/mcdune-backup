package com.dunerealms.menus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * One menu definition, three renderers: chest inventory (Java), Floodgate form (Bedrock) and an optional
 * fullscreen provider. Subclasses only describe a layout in draw(). One click does one thing: no confirm screens.
 */
abstract class Menu implements InventoryHolder {
    interface Button { void click(ClickType type); }
    enum Mode { BEDROCK, FULLSCREEN }

    protected final DuneMenusPlugin plugin;
    protected final Player player;
    protected final Menu parent;
    private Inventory inv;
    private final Map<Integer, Button> buttons = new TreeMap<>();
    private Mode mode;
    private boolean active, redrawn, plainLobby;
    private int gen, pending;
    private long presentation;

    Menu(DuneMenusPlugin plugin, Player player, Menu parent) { this.plugin = plugin; this.player = player; this.parent = parent; }

    abstract String id();
    abstract Skin skin();
    abstract String title();
    abstract int rows();
    abstract void draw();
    String subtitle() { return ""; }
    boolean launchNative() { return false; }
    boolean renderWhileLoading() { return false; }
    boolean navigationWhileLoading(int slot) { return false; }

    @Override public Inventory getInventory() { return inv; }
    protected Backend backend() { return plugin.backend(); }

    // ---------------------------------------------------------------- lifecycle
    final void open() {
        if (launchNative()) return;
        if (!available()) return;
        active = true;
        plugin.opened(player, this);
        mode = plugin.modeFor(player);
        plainLobby = false;
        if (inv == null) inv = Bukkit.createInventory(this, rows() * 9, plugin.titleFor(this));
        redraw();
    }

    final void closed() {
        active = false;
        presentation++;
        plugin.closed(player, this);
    }

    /** Leaves the menu system entirely (travel, house choice...). */
    protected void end() { closed(); player.closeInventory(); }

    protected void go(Menu next) {
        if (!next.available()) return;
        closed();
        Bukkit.getScheduler().runTask(plugin, next::open);
    }

    private boolean available() {
        return switch (id()) {
            case "bank", "atm", "withdraw", "deposit", "redeem", "receipt" -> {
                if (plugin.getConfig().getBoolean("rihla.enabled", false)) yield true;
                say(Backend.Result.no("Rihla is currently unavailable in Minecraft."));
                yield false;
            }
            default -> true;
        };
    }

    final void redraw() {
        redrawn = true; gen++; pending = 0;
        inv.clear(); buttons.clear();
        draw();
        if (pending == 0 || renderWhileLoading()) present();
    }

    final void handle(int slot, ClickType type) {
        Button b = buttons.get(slot);
        if (b == null || !active || pending != 0 && !navigationWhileLoading(slot)) return;
        clickFeedback();
        redrawn = false;
        b.click(type);
        if (active && !redrawn && pending == 0) present();   // keep forms/screens alive
    }

    protected void clickFeedback() { player.playSound(player.getLocation(), skin().click(), 0.5f, 1.2f); }

    // ---------------------------------------------------------------- drawing helpers
    protected void backdrop(Material m) { ItemStack p = Ui.pane(m); for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, p); }
    protected void put(int slot, ItemStack item) { if (slot >= 0 && slot < inv.getSize()) inv.setItem(slot, item); }
    protected void put(int slot, ItemStack item, Button b) { put(slot, item); buttons.put(slot, b); }
    protected void back(int slot) { if (parent != null) put(slot, Ui.item(Material.ARROW, "<gray>Back"), t -> go(parent)); }
    protected void say(Backend.Result r) { player.sendMessage(Component.text(r.message(), r.ok() ? net.kyori.adventure.text.format.NamedTextColor.GREEN : net.kyori.adventure.text.format.NamedTextColor.RED)); }

    /** Runs the backend call, continues on the main thread, and ignores answers for a screen that was redrawn or closed. */
    protected <T> void load(CompletableFuture<T> f, Consumer<T> ok) {
        final int g = gen;
        pending++;
        f.whenComplete((value, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (g != gen || !active || !player.isOnline()) return;
            pending--;
            if (err != null) {
                Throwable cause = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                player.sendMessage(Ui.text(cause instanceof Backend.Unavailable
                        ? "<red>J.A.R.V.I.S. could not complete this request. Reopen this menu."
                        : "<red>Something went wrong. Please try again."));
            } else ok.accept(value);
            if (g == gen && pending == 0) present();
        }));
    }

    /** Backend action: tell the player the outcome, then refresh. */
    protected void act(CompletableFuture<Backend.Result> f) { load(f, r -> { say(r); redraw(); }); }

    // ---------------------------------------------------------------- Bedrock / fullscreen
    private static String plain(ItemStack it) {
        var m = it.getItemMeta();
        Component c = m == null ? null : m.displayName();
        return c == null ? "" : PlainTextComponentSerializer.plainText().serialize(c).trim();
    }

    private static List<String> loreOf(ItemStack it) {
        var m = it.getItemMeta();
        List<Component> l = m == null ? null : m.lore();
        List<String> out = new ArrayList<>();
        if (l != null) for (Component c : l) out.add(PlainTextComponentSerializer.plainText().serialize(c).trim());
        return out;
    }

    private List<Card> snapshot() {
        List<Card> out = new ArrayList<>();
        if (routeCards()) {
            for (int slot = 0; slot < inv.getSize(); slot++) {
                ItemStack it = inv.getItem(slot);
                if (disabledRoute(it) && !buttons.containsKey(slot) && !plain(it).isBlank())
                    out.add(new Card(slot, plain(it), loreOf(it), "gray_dye", false));
            }
        }
        for (int slot : buttons.keySet()) {
            ItemStack it = inv.getItem(slot);
            if (it == null || plain(it).isBlank()) continue;
            out.add(new Card(slot, plain(it), loreOf(it), it.getType().name().toLowerCase()));
        }
        if (routeCards()) out.sort(java.util.Comparator.comparingInt(Card::slot));
        return out;
    }

    private List<String> info() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || buttons.containsKey(i) || it.getType().name().endsWith("_PANE") || routeCards() && disabledRoute(it)) continue;
            String n = plain(it);
            if (n.isBlank()) continue;
            List<String> lore = loreOf(it).stream().filter(s -> !s.isBlank()).toList();
            out.add(lore.isEmpty() ? n : n + " — " + String.join(" · ", lore));
        }
        return out;
    }

    private boolean routeCards() { return id().equals("travel") || id().equals("smuggler"); }
    private static boolean disabledRoute(ItemStack item) { return item != null && item.getType()==Material.GRAY_DYE; }

    private void present() {
        if (plainLobby) return; // redraw already updated the inventory
        long shown = ++presentation;
        var world = player.getWorld().getUID();
        java.util.function.IntConsumer select = slot -> {
            if (!active || shown != presentation || !player.isOnline() || !world.equals(player.getWorld().getUID())) return;
            presentation++;
            handle(slot, ClickType.LEFT);
        };
        Runnable close = () -> {
            if (shown == presentation) closed();
        };
        List<Card> cards = snapshot();
        List<String> info = info();
        if (mode == Mode.FULLSCREEN) {

            FullscreenProvider provider = plugin.fullscreen();
            boolean ok = provider != null && provider.open(player,
                    new FullscreenProvider.Screen(id(), title(), subtitle(), cards, info,
                            java.util.Arrays.stream(inv.getContents()).map(i -> i == null ? null : i.clone()).toArray(ItemStack[]::new)),
                    select, close);
            if (ok) return;
            if ("guild_lobby".equals(player.getWorld().getName())) {
                // Invalidate any callbacks from the failed screen. Use the same
                // protected inventory, buttons and backend as the rendered menu.
                long fallback = ++presentation;
                plainLobby = true;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!active || presentation != fallback || !player.isOnline()
                            || !world.equals(player.getWorld().getUID())) return;
                    if (player.openInventory(inv) == null) closed();
                });
                return;
            }
            player.sendMessage(Component.text("The menu artwork is unavailable. Please reconnect after the resource pack loads."));
            closed();
            return;
        }
        Bedrock.show(plugin, player, title(), subtitle(), info, cards, select, close);
    }
}
