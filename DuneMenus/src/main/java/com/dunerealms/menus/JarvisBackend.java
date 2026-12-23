package com.dunerealms.menus;

import com.dunerealms.jarvis.DunemarkDenomination;
import com.dunerealms.jarvis.JarvisTranslator;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import org.bukkit.inventory.ItemStack;

final class JarvisBackend implements Backend, Listener {
    private final DuneMenusPlugin plugin;
    private final JarvisTranslator jarvis;
    private final Set<UUID> pending = new HashSet<>();
    private final Map<UUID,RihlaSend> rihlaSends = new HashMap<>();
    private final Map<UUID, Purchase> retries = new HashMap<>();
    private final Set<UUID> instantQuotes = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<UUID,UUID> guildBookings = new HashMap<>();
    private final Map<UUID,RefitPermit> refitPermits = new HashMap<>();
    private final Map<UUID,WarDraft> warDrafts = new HashMap<>();

    private record RihlaSend(UUID recipient, long minor, UUID reference) {}
    private record Purchase(Listing offer, int amount, UUID reference) {}
    private record RefitPermit(UUID quoteId, UUID world, JsonObject request, JsonObject plan, long deadline) {}
    private record WarDraft(UUID token, JsonObject snapshot, List<String> selected) {}
    @FunctionalInterface private interface Call<T> {
        T run() throws Exception;
    }

    private JarvisBackend(DuneMenusPlugin plugin, JarvisTranslator jarvis) {
        this.plugin = plugin;
        this.jarvis = jarvis;
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    static Backend create(DuneMenusPlugin plugin) {
        var bridge = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (bridge instanceof JarvisTranslator jarvis && jarvis.isEnabled()) return new JarvisBackend(plugin, jarvis);
        plugin.getLogger().warning("J.A.R.V.I.S. is unavailable. Menu actions are disabled.");
        return new Backend() {};
    }

    private <T> CompletableFuture<T> remote(Player player, Call<T> call) {
        if (!Bukkit.isPrimaryThread() || !player.isOnline() || !jarvis.isEnabled())
            return CompletableFuture.failedFuture(new Unavailable());
        UUID world = player.getWorld().getUID();
        var future = new CompletableFuture<T>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                T value = call.run();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && world.equals(player.getWorld().getUID())) future.complete(value);
                    else future.completeExceptionally(new Unavailable());
                });
            } catch (Exception failure) {
                Bukkit.getScheduler().runTask(plugin, () -> future.completeExceptionally(failure));
            }
        });
        return future;
    }

    private CompletableFuture<Result> once(Player player, Call<CompletableFuture<Result>> callback) {
        UUID id = player.getUniqueId();
        if (!pending.add(id)) return CompletableFuture.completedFuture(Result.no("J.A.R.V.I.S. is processing your action."));
        try {
            return callback.run().whenComplete((value, error) -> pending.remove(id));
        } catch (Exception failure) {
            pending.remove(id);
            return CompletableFuture.failedFuture(failure);
        }
    }

    @Override public CompletableFuture<Issued> atmCreateRia(Player player,List<DunemarkDenomination> pieces) {
        var request=action("cash_prepare");
        request.addProperty("direction","deposit");
        try {
            request.add("pieces",jarvis.rihlaDepositPieces(player,pieces));
        } catch(IllegalArgumentException missing) {
            // Allow recovery before checking the inventory again. A prior attempt may already have removed the pieces.
            request.addProperty("localError",missing.getMessage());
        }
        return cashAction(player,request).thenApply(row->{
            String voucher=number(row,"voucher");
            var result=cashResult(row);
            return new Issued(result.ok()&&!voucher.isEmpty(),result.message(),voucher,result.receipt());
        });
    }

    @Override public CompletableFuture<Result> bankWithdraw(Player player,List<DunemarkDenomination> pieces) {
        var request=action("cash_prepare");
        request.addProperty("direction","withdraw");
        request.add("pieces",denominations(pieces));
        return cashAction(player,request).thenApply(JarvisBackend::cashResult);
    }

    @Override public CompletableFuture<String> atmRecentDeposit(Player player) {
        UUID actor=player.getUniqueId();
        return remote(player,()->number(accepted(jarvis.requestRihla(actor,action("cash_recent_deposit"))),"voucher"));
    }

    @Override public CompletableFuture<Voucher> atmLookup(Player player,String code) {
        UUID actor=player.getUniqueId();
        return remote(player,()->{
            var request=action("cash_lookup");
            request.addProperty("voucher",code);
            var row=accepted(jarvis.requestRihla(actor,request));
            String voucher=number(row,"voucher");
            if(!voucher.equals(code))throw new IOException("Rihla voucher changed.");
            return new Voucher(voucher,money(row,"amountMinor"),"Dunemark cash");
        });
    }

    @Override public CompletableFuture<Result> atmRedeem(Player player,Voucher voucher,boolean toBank) {
        if(toBank){
            UUID actor=player.getUniqueId();
            return once(player,()->remote(player,()->{
                var request=action("cash_redeem_bank");
                request.addProperty("voucher",voucher.riaId());
                request.addProperty("requestId",UUID.randomUUID().toString());
                var row=accepted(jarvis.requestRihla(actor,request));
                long amount=money(row,"amountMinor");
                return new Result(true,"Credited "+Ui.dm(amount)+" to your Postbank account.",new CashReceipt(amount,voucher.riaId(),false));
            }));
        }
        var pieces=change(voucher.amountMinor());
        if(pieces.isEmpty())return CompletableFuture.completedFuture(Result.no("This voucher does not fit in one inventory."));
        var request=action("cash_redeem_cash");
        request.addProperty("direction","withdraw");
        request.addProperty("voucher",voucher.riaId());
        request.add("pieces",denominations(pieces));
        return cashAction(player,request).thenApply(JarvisBackend::cashResult);
    }

    private CompletableFuture<JsonObject> cashAction(Player player,JsonObject request) {
        UUID actor=player.getUniqueId();
        if(!pending.add(actor))return CompletableFuture.failedFuture(new IOException("Your earlier Rihla action is still processing."));
        return remote(player,()->{
            var prior=accepted(jarvis.requestRihla(actor,action("cash_pending")));
            if(yes(prior,"pending"))return prior;
            if(request.has("localError"))return request;
            request.addProperty("requestId",UUID.randomUUID().toString());
            return accepted(jarvis.requestRihla(actor,request));
        }).thenCompose(permit->{
            if(permit.has("localError"))return CompletableFuture.completedFuture(permit);
            if(permit.has("action")){
                try {
                    jarvis.checkpointRihlaCash(player,permit);
                } catch(Exception failure){
                    // A committed proof can survive a disconnection or an uncertain native response.
                }
            }
            return remote(player,()->{
                var settle=action("cash_settle");
                settle.addProperty("requestId",text(permit,"requestId"));
                var result=accepted(jarvis.requestRihla(actor,settle));
                if(yes(permit,"pending"))result.addProperty("recovered",true);
                return result;
            });
        }).whenComplete((value,error)->pending.remove(actor));
    }

    private static JsonArray denominations(List<DunemarkDenomination> pieces) {
        var result=new JsonArray();
        for(var piece:pieces)result.add(piece.id());
        return result;
    }

    static List<DunemarkDenomination> change(long minor) {
        var all=java.util.Arrays.stream(DunemarkDenomination.values()).filter(DunemarkDenomination::isCirculating)
            .sorted(java.util.Comparator.comparingLong(DunemarkDenomination::faceMinor).reversed()).toList();
        var result=new ArrayList<DunemarkDenomination>();
        for(var denomination:all){
            long count=minor/denomination.faceMinor();
            if(count>36-result.size())return List.of();
            for(long i=0;i<count;i++)result.add(denomination);
            minor%=denomination.faceMinor();
        }
        return List.copyOf(result);
    }

    static Result cashResult(JsonObject result) {
        if(result.has("localError"))return Result.no(text(result,"localError"));
        if(text(result,"state").equals("aborted"))return Result.no("The previous unfinished Rihla cash action was released. Select your cash again.");
        if(!text(result,"state").equals("committed"))return Result.no("Rihla cash was not settled.");
        String voucher=number(result,"voucher");
        String prefix=yes(result,"recovered")?"Previous Rihla cash action recovered · ":"Rihla cash settled · ";
        long amount=money(result,"amountMinor");
        return new Result(true,prefix+Ui.dm(amount)+(voucher.isEmpty()?".":" · "+voucher+"."),new CashReceipt(amount,voucher,yes(result,"recovered")));
    }

    private static String number(JsonObject row,String key){
        String value=text(row,key);
        return value.matches("RIA-[A-F0-9]{32}")?value:"";
    }

    @Override public CompletableFuture<Long> balance(Player player) {
        return bankAccount(player).thenApply(account -> {
            if(account.postbankAvailableMinor()==null)throw new Unavailable();
            return account.postbankAvailableMinor();
        });
    }

    @Override public CompletableFuture<Account> bankAccount(Player player) {
        UUID actor=player.getUniqueId();
        return remote(player,()->{
            var state=accepted(jarvis.requestRihla(actor,action("read")));
            return new Account(text(state,"accountNo"),text(state,"availableMinor").isBlank()?null:money(state,"availableMinor"),
                money(state,"reservedMinor"),money(state,"collectableMinor"));
        });
    }

    @Override public CompletableFuture<List<Transfer>> bankTransfers(Player player) {
        UUID actor=player.getUniqueId();
        return remote(player,()->{
            var state=accepted(jarvis.requestRihla(actor,action("read")));
            var history=new ArrayList<Transfer>();
            for(var value:array(state,"transfers")){
                var row=value.getAsJsonObject();
                if(!text(row,"state").equals("created"))continue;
                var direction=switch(text(row,"direction")){
                    case "sent" -> "OUT";
                    case "received" -> "IN";
                    default -> throw new IOException("Invalid Rihla transfer direction.");
                };
                var date=Instant.ofEpochMilli(row.get("createdAt").getAsLong()).toString().substring(0,10);
                history.add(new Transfer(text(row,"number"),direction,display(row,"counterparty"),
                    money(row,"amountMinor"),money(row,"taxMinor"),date));
            }
            return List.copyOf(history);
        });
    }

    @Override public CompletableFuture<Result> bankSend(Player player,UUID recipient,long amountMinor) {
        UUID actor=player.getUniqueId();
        if(amountMinor<=0||amountMinor>Long.MAX_VALUE/10)return CompletableFuture.completedFuture(Result.no("Invalid Rihla amount."));
        return once(player,()->{
            RihlaSend request=rihlaSends.computeIfAbsent(actor,id->new RihlaSend(recipient,amountMinor,UUID.randomUUID()));
            if(!request.recipient().equals(recipient)||request.minor()!=amountMinor)
                return CompletableFuture.completedFuture(Result.no("Retry the previous Rihla amount and recipient first."));
            return remote(player,()->{
                var quote=action("quote");
                quote.addProperty("recipientUuid",recipient.toString());
                quote.addProperty("amount",java.math.BigDecimal.valueOf(amountMinor,2).toPlainString());
                var terms=jarvis.requestRihla(actor,quote);
                if(terms.has("rejectedStatus"))return Result.no(reason(terms));
                if(money(terms,"amountMinor")!=amountMinor||money(terms,"taxMinor")!=Rihla.tax(amountMinor)||
                    money(terms,"totalMinor")!=Rihla.total(amountMinor))
                    return Result.no("The centrally quoted terms changed. Reopen the Rihla menu.");
                var submit=quote.deepCopy();
                submit.addProperty("action","create");
                submit.addProperty("requestId",request.reference().toString());
                submit.addProperty("quoteReference",text(terms,"quoteReference"));
                var response=jarvis.requestRihla(actor,submit);
                if(response.has("rejectedStatus"))return Result.no(reason(response));
                return Result.yes("Rihla transfer "+text(response,"number")+" · "+text(response,"state")+".");
            }).thenApply(result->{
                rihlaSends.remove(actor,request);
                return result;
            });
        });
    }

    @Override public CompletableFuture<Result> bankCancel(Player player,String number) {
        return rihlaTransfer(player,"cancel",number);
    }

    @Override public CompletableFuture<Result> bankCollect(Player player,String number) {
        return rihlaTransfer(player,number==null?"collectAll":"collect",number);
    }

    private CompletableFuture<Result> rihlaTransfer(Player player,String operation,String number) {
        UUID actor=player.getUniqueId();
        return once(player,()->remote(player,()->{
            var request=action(operation);
            if(number!=null)request.addProperty("number",number);
            var response=jarvis.requestRihla(actor,request);
            if(response.has("rejectedStatus"))return Result.no(reason(response));
            if(operation.equals("collectAll")){
                int collected=response.get("collected").getAsInt(),failed=response.get("failed").getAsInt();
                return new Result(failed==0,"Collected "+collected+" Rihla transfer(s)."+
                    (failed>0?" "+failed+" could not be settled.":"")+(yes(response,"hasMore")?" More transfers are waiting.":""));
            }
            return Result.yes("Rihla transfer "+text(response,"number")+" · "+text(response,"state")+".");
        }));
    }

    private static long money(JsonObject data,String key) {
        return Long.parseLong(text(data,key));
    }

    @Override public List<ItemStack> loreArchive() {
        return List.of(
            loreSample("MENU", Material.COMPASS, "Imperial Codex", Map.of("Service","DuneRealms")),
            loreSample("EQUIPMENT", Material.IRON_SWORD, "Equipment", Map.of("Grade","From the issued equipment key")),
            loreSample("KIT", Material.CHEST, "Equipment seal", Map.of("Contents","From the registered kit")),
            loreSample("COMPONENT", Material.AMETHYST_SHARD, "Crafting component", Map.of("Recipe","From the crafting definition")),
            loreSample("TICKET", Material.PAPER, "Guild passage", Map.of("Route","From the issued passage")),
            loreSample("CASH", Material.GOLD_NUGGET, "Dunemark", Map.of("Value","From the verified cash denomination")),
            loreSample("RIHLA", Material.WRITABLE_BOOK, "Rihla transfer", Map.of("Amount","From the private transfer record")),
            loreSample("DEED", Material.MAP, "Registered deed", Map.of("Holder","From current deed authority")),
            loreSample("QUEST", Material.BOOK, "Mission instrument", Map.of("Progress","From verified events"))
        );
    }

    private ItemStack loreSample(String kind, Material material, String name, Map<String,String> facts) {
        return jarvis.formatItemLore(new ItemStack(material),kind,name,"Design preview. Not a redeemable instrument.",facts,null,null);
    }

    @Override public Result claimCodex(Player player) {
        var inventory=player.getInventory();
        for(var item:inventory.getContents()){
            if(MenuListener.isCodex(item))return Result.yes("Your Imperial Codex is already in your inventory.");
        }
        int slot=inventory.firstEmpty();
        if(slot<0)return Result.no("Make room for the Imperial Codex first.");
        try{
            var item=jarvis.menuItem(player);
            inventory.setItem(slot,item);
            try{jarvis.announceItemInventory(player,item,slot);}
            catch(ReflectiveOperationException unavailable){plugin.getLogger().warning("Imperial Codex item-engine notification unavailable.");}
            return Result.yes("Imperial Codex received. Right-click to open the menu.");
        }catch(ReflectiveOperationException|RuntimeException unavailable){
            return Result.no("The Imperial Codex is temporarily unavailable. Use /dm.");
        }
    }

    @Override public CompletableFuture<String> mentat(Player player) {
        UUID owner=player.getUniqueId();
        return remote(player,()->{
            var briefing=accepted(jarvis.requestHouse(owner,null,0,null));
            if(text(briefing,"selection").isBlank())return "";
            var adviser=briefing.getAsJsonObject("mentat");
            return adviser==null?"":display(adviser,"name");
        });
    }

    @Override public CompletableFuture<ItemStack> savedItem(Player player, UUID id, int revision) {
        UUID owner=player.getUniqueId();
        plugin.requestPackStatus(player);
        return remote(player,()->accepted(jarvis.requestItemPreview(owner,id,revision)))
            .thenApply(view->jarvis.buildItemPreview(player,view,plugin.itemCardPackLoaded(player)));
    }

    @Override public boolean inGuildLobby(Player player) { return guildLobby(player); }

    @Override public Result returnToGuild(Player player) {
        if (guildLobby(player)) return Result.no("You are already in the Guild lobby.");
        jarvis.returnGuild(player);
        return Result.yes("Guild return requested.");
    }

    @Override public CompletableFuture<List<World>> worlds(Player player) {
        if (!guildLobby(player)) return CompletableFuture.failedFuture(new Unavailable());
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var house = accepted(jarvis.requestHouse(owner,null,0,null));
            var quote = accepted(jarvis.requestGuild(owner,action("quote")));
            if(yes(quote,"instantTravel"))instantQuotes.add(owner);else instantQuotes.remove(owner);
            var worlds = new ArrayList<World>();
            String key = text(house,"keyId");
            int version = house.has("version") && !house.get("version").isJsonNull() ? house.get("version").getAsInt() : 0;
            var allowed = new HashSet<String>();
            for (var destination : array(quote,"destinations")) allowed.add(destination.getAsString());
            var catalog = new HashMap<String, JsonObject>();
            for (var route : array(quote,"routes")) if (route.isJsonObject()) {
                var row = route.getAsJsonObject();
                catalog.putIfAbsent(text(row,"server"), row);
            }
            for (var route : List.of(Map.entry("caladan","Kaladam"), Map.entry("giedi_prime","Giedermark"),
                    Map.entry("kaitain","Kaiterhof"), Map.entry("sigma_draconis_iv","Sigmadraken IV"),
                    Map.entry("arrakis","Arrakduin"))) {
                String id = route.getKey();
                var offer = catalog.get(id);
                String unavailable = yes(quote,"prologueRequired") ? "Complete your House Prologue"
                    : key.isBlank() || version <= 0 ? "Confirm your current House key"
                    : offer != null && !yes(offer,"available") ? text(offer,"reason")
                    : offer == null && !allowed.contains(id) ? "This route is unavailable under your current Guild passage"
                    : !yes(quote,"affordable") ? "Insufficient available funds in your personal account"
                    : !jarvis.worldOnline(id) ? "This world is currently offline" : null;
                if (unavailable!=null && unavailable.isBlank()) unavailable="Passage unavailable";
                String name=offer!=null&&!text(offer,"name").isBlank()?text(offer,"name"):route.getValue();
                long fare=offer!=null&&offer.has("fareMinor")?offer.get("fareMinor").getAsLong():quote.get("fareMinor").getAsLong();
                String tagline = unavailable != null ? unavailable
                    : offer != null && offer.has("bountyMinor") ? "Unsanctioned arrival: " + Ui.dm(offer.get("bountyMinor").getAsLong()) + " bounty" + (yes(offer,"reduced") ? " (clan/company discount)" : "")
                    : offer != null && yes(offer,"free") ? "Free passage" : "Imperial Guild passage";
                worlds.add(new World(id, name, tagline,
                    Material.COMPASS, -1, unavailable == null, fare, key, version));
            }
            return List.copyOf(worlds);
        });
    }

    @Override public CompletableFuture<Result> book(Player player, World destination) {
        UUID owner = player.getUniqueId();
        UUID reference = UUID.randomUUID();
        if (!guildLobby(player) || !destination.up() || guildBookings.putIfAbsent(owner,reference) != null)
            return CompletableFuture.completedFuture(Result.no("Passage is unavailable or you already have a booking."));
        long now = Instant.now().getEpochSecond();
        long cycle = Math.floorMod(now,1200);
        boolean instant=instantQuotes.remove(owner);
        long departure = instant || cycle < 300 ? now : now + 1200 - cycle;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!reference.equals(guildBookings.get(owner))) return;
            if (!guildLobby(player) || !instant && (Math.floorMod(Instant.now().getEpochSecond(),1200) >= 300 ||
                Math.floorDiv(Instant.now().getEpochSecond(),1200) != Math.floorDiv(departure,1200))) {
                guildBookings.remove(owner,reference);
                if (player.isOnline()) player.sendMessage("Guild boarding expired or you left the Guild.");
                return;
            }
            var query = action("board");
            query.addProperty("destination",destination.id());
            query.addProperty("fareMinor",destination.fareMinor());
            query.addProperty("keyId",destination.keyId());
            query.addProperty("version",destination.version());
            query.addProperty("requestId",reference.toString());
            remote(player, () -> {
                if (!jarvis.worldOnline(destination.id())) throw new IOException("Destination unavailable.");
                return accepted(jarvis.requestGuild(owner,query));
            }).whenComplete((ticket,error) -> {
                if (!guildBookings.remove(owner,reference) || !guildLobby(player)) return;
                if (error != null) { player.sendMessage("Guild passage could not be confirmed. Request a fresh fare."); return; }
                try { jarvis.dispatchGuild(player,ticket); }
                catch (Exception failure) { player.sendMessage("Passage was not dispatched. Unused reservations expire."); }
            });
        },Math.max(1,(departure-now)*20));
        return CompletableFuture.completedFuture(Result.yes(instant?"Departing now. Fare is collected after arrival.":"Passage booked. Fare is collected after arrival."));
    }

    @EventHandler public void leaveGuild(PlayerChangedWorldEvent event) {
        guildBookings.remove(event.getPlayer().getUniqueId());
        refitPermits.remove(event.getPlayer().getUniqueId());
        warDrafts.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler public void disconnect(PlayerQuitEvent event) {
        guildBookings.remove(event.getPlayer().getUniqueId());
        refitPermits.remove(event.getPlayer().getUniqueId());
        warDrafts.remove(event.getPlayer().getUniqueId());
    }

    private static boolean guildLobby(Player player) {
        return player.isOnline() && player.getWorld().getName().equals("guild_lobby");
    }

    @Override public CompletableFuture<Spice> spice(Player player) {
        if (!arrakis(player)) return CompletableFuture.failedFuture(new Unavailable());
        int guild = jarvis.spiceCount(player,"guild"), smuggler = jarvis.spiceCount(player,"smuggler");
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var settings = accepted(jarvis.requestSpice(owner,action("read")));
            var pendingSales = accepted(jarvis.requestSpice(owner,action("pending")));
            boolean account = yes(settings,"hasAccount");
            return new Spice(guild,guild,smuggler,account&&guild>0,
                account&&smuggler>0&&yes(settings,"smugglerEnabled"),array(pendingSales,"pending").size());
        });
    }

    @Override public CompletableFuture<Result> sellSpice(Player player, String channel, int shownCount) {
        return once(player, () -> {
            if (!arrakis(player) || !Set.of("guild","smuggler").contains(channel) || shownCount < 1 ||
                jarvis.spiceCount(player,channel) != shownCount)
                return CompletableFuture.completedFuture(Result.no("Your spice inventory or buyer changed."));
            UUID owner = player.getUniqueId(), reference = UUID.randomUUID();
            var query = action("prepare");
            query.addProperty("requestId",reference.toString());
            query.addProperty("channel",channel);
            query.addProperty("amount",shownCount);
            query.addProperty("confirmed",true);
            return remote(player, () -> accepted(jarvis.requestSpice(owner,query))).thenCompose(permit -> {
                if (!arrakis(player) || jarvis.spiceCount(player,channel) != shownCount)
                    return CompletableFuture.completedFuture(Result.no("Your spice inventory changed. Reopen the menu."));
                try { jarvis.sellSpice(player,permit); }
                catch (Exception failure) { return CompletableFuture.completedFuture(Result.no("Spice sale was not confirmed.")); }
                return remote(player, () -> {
                    var receipt = settleSpice(owner,reference.toString());
                    return Result.yes("Sold "+receipt.get("amount").getAsInt()+" Melange Spice. P&O paid "+
                        Ui.dm(receipt.get("netMinor").getAsLong())+".");
                });
            });
        });
    }

    @Override public CompletableFuture<Result> collectSpice(Player player) {
        if (!arrakis(player)) return CompletableFuture.failedFuture(new Unavailable());
        UUID owner = player.getUniqueId();
        return once(player, () -> remote(player, () -> {
            var rows = array(accepted(jarvis.requestSpice(owner,action("pending"))),"pending");
            for (var row : rows) settleSpice(owner,row.getAsString());
            return Result.yes(rows.isEmpty() ? "No spice payments are waiting." : "Pending spice payments processed.");
        }));
    }

    private JsonObject settleSpice(UUID owner, String reference) throws Exception {
        var query = action("settle");
        query.addProperty("requestId",reference);
        return accepted(jarvis.requestSpice(owner,query));
    }

    private static boolean arrakis(Player player) {
        return player.isOnline() && player.getWorld().getName().equals("arrakis") &&
            player.getWorld().getEnvironment() == org.bukkit.World.Environment.NORMAL;
    }

    @Override public CompletableFuture<Page> listings(Player player, String tab, int page) {
        if (!Set.of("buy", "kits", "mine").contains(tab) || page < 0)
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Exchange page."));
        var input = action(tab.equals("kits") ? "read_kits" : "read");
        input.addProperty("page", page);
        if (!tab.equals("kits")) input.addProperty("mine", tab.equals("mine"));
        UUID id = player.getUniqueId();
        return remote(player, () -> accepted(jarvis.requestExchange(id, input))).thenApply(data -> {
            var items = new ArrayList<Listing>();
            for (var entry : array(data, "listings")) {
                var row = entry.getAsJsonObject();
                boolean kit = tab.equals("kits");
                try {
                    var item = kit ? Material.NETHERITE_CHESTPLATE : jarvis.exchangeIcon(row).getType();
                    items.add(new Listing(text(row, kit ? "kitsetId" : "id"), display(row,"title"), item, display(row,"seller"),
                        row.get("priceMinor").getAsLong(), kit ? 1 : row.get("quantity").getAsInt(),
                        kit ? row.get("listingVersion").getAsInt() : null, !kit || yes(row,"purchaseAvailable")));
                } catch (RuntimeException invalid) {
                    plugin.getLogger().warning("Skipped an unsupported Exchange listing");
                }
            }
            return new Page(List.copyOf(items), yes(data,"hasNext"));
        });
    }

    @Override public CompletableFuture<Result> buy(Player player, Listing offer, int quantity) {
        UUID id = player.getUniqueId();
        return once(player, () -> {
            if (!offer.purchasable() || quantity < 1 || quantity > offer.quantity() || offer.priceMinor() < 1)
                return CompletableFuture.completedFuture(Result.no("This offer is unavailable."));
            var purchase = retries.computeIfAbsent(id, ignored -> new Purchase(offer, quantity, UUID.randomUUID()));
            if (!purchase.offer().equals(offer) || purchase.amount() != quantity)
                return CompletableFuture.completedFuture(Result.no("Retry the same listing and quantity before starting a new purchase."));
            var query = purchaseRequest(offer, quantity, purchase.reference());
            return remote(player, () -> jarvis.requestExchange(id, query)).thenApply(response -> {
                retries.remove(id);
                if (response.has("rejectedStatus")) return Result.no(reason(response));
                try {
                    if (offer.kitVersion() == null) jarvis.exchangeDeliver(player);
                    else jarvis.refreshKits(player);
                } catch (Exception unavailable) {
                    return Result.yes("Purchase paid. Delivery remains queued.");
                }
                return Result.yes("Purchase paid.");
            });
        });
    }

    @Override public CompletableFuture<Result> sell(Player player, ItemStack expected, int slot, long priceMinor) {
        return once(player, () -> {
            var held = expected.clone();
            if (held.isEmpty() || slot != player.getInventory().getHeldItemSlot() ||
                !held.equals(player.getInventory().getItemInMainHand()) || priceMinor < 1 || priceMinor > 100_000_000)
                return CompletableFuture.completedFuture(Result.no("Hold a valid listing item and choose a valid price."));
            int amount = Math.min(64, held.getAmount());
            UUID owner = player.getUniqueId(), reference = UUID.randomUUID();
            var query = action("prepare_sale");
            query.addProperty("requestId", reference.toString());
            query.addProperty("amount", amount);
            query.addProperty("priceMinor", priceMinor);
            return remote(player, () -> accepted(jarvis.requestExchange(owner, query))).thenApply(permit -> {
                try {
                    jarvis.exchangePublish(player, permit, reference, held, slot, amount, priceMinor);
                    return Result.yes("Listing published.");
                } catch (Exception failure) {
                    return Result.no("The listing was not confirmed.");
                }
            });
        });
    }

    @Override public CompletableFuture<Result> withdraw(Player player, Listing offer) {
        return once(player, () -> {
            if (offer.kitVersion() != null || !offer.id().matches("[1-9][0-9]{0,18}"))
                return CompletableFuture.completedFuture(Result.no("This listing cannot be withdrawn here."));
            long id = Long.parseLong(offer.id());
            UUID owner = player.getUniqueId(), reference = UUID.randomUUID();
            var query = action("prepare_cancel");
            query.addProperty("requestId", reference.toString());
            return remote(player, () -> accepted(jarvis.requestExchange(owner, query))).thenApply(permit -> {
                try {
                    return Result.yes("Returned " + jarvis.exchangeCancel(player, permit, reference, id) + " items.");
                } catch (Exception failure) {
                    return Result.no("Withdrawal was not confirmed.");
                }
            });
        });
    }

    @Override public CompletableFuture<Result> collectPurchases(Player player) {
        return once(player, () -> CompletableFuture.completedFuture(
            Result.yes("Collected " + jarvis.exchangeDeliver(player) + " items.")));
    }

    @Override public CompletableFuture<List<Mission>> missions(Player player) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var result = new ArrayList<Mission>();
            for (String kind : List.of("personal","pol")) for (var entry : quests(owner,kind)) {
                var row = entry.getAsJsonObject();
                boolean claim = yes(row,"canClaim") && !websiteOnly(row);
                String current = text(row,"state");
                String state = claim || current.equals("active") ? "ACTIVE" :
                    Set.of("completed","claimed").contains(current) ? "DONE" : canStart(row) ? "AVAILABLE" : "ACTIVE";
                long target = row.has("target") ? row.get("target").getAsLong() : 0;
                long progress = row.has("progress") ? row.get("progress").getAsLong() : 0;
                int percent = target <= 0 ? 0 : (int)Math.max(0, Math.min(100, Math.round(progress * 100d / target)));
                result.add(new Mission(kind+":"+text(row,"id"), display(row,"title"), Material.WRITABLE_BOOK,
                    state, percent, claim, display(row,"objective"), revision(row), kind.equals("pol") ? turnIn(row) : null));
            }
            return List.copyOf(result);
        });
    }

    static TurnIn turnIn(JsonObject row) {
        String state=text(row,"state");
        if(websiteOnly(row)||yes(row,"canClaim")||state.equals("claimed")||!(yes(row,"canStart")||state.equals("active")))return null;
        var supply=row.get("supply");
        if(supply!=null&&supply.isJsonObject()){
            var requirement=supply.getAsJsonObject();
            String role=text(requirement,"role"), item=text(requirement,"item");
            if(role.isBlank()||item.isBlank()||!requirement.has("quantity"))return null;
            int quantity=requirement.get("quantity").getAsInt();
            if(quantity<1)return null;
            return new TurnIn("prepare_pol_supply",role,item,display(requirement,"label"),quantity);
        }
        String metric=text(row,"metric");
        if(Set.of("pol-jerboa-meat-25","pol-jerboa-meat-50").contains(metric))
            return new TurnIn("prepare_husbandry_turnin","shadout_mapes",metric,"cooked Jerboa meat",0);
        return null;
    }

    @Override public CompletableFuture<Result> missionTurnIn(Player player, Mission mission) {
        TurnIn shown=mission.turnIn();
        if(shown==null||!mission.id().startsWith("pol:"))return CompletableFuture.completedFuture(Result.no("This turn-in is unavailable."));
        UUID owner=player.getUniqueId();
        return once(player,()->{
            UUID npc;
            try { npc=jarvis.questCharacterNpc(player,shown.role()); }
            catch(RuntimeException failure){return CompletableFuture.completedFuture(Result.no("Stand near the assigned mission contact."));}
            String id=mission.id().substring(4);
            return remote(player,()->{
                for(var entry:quests(owner,"pol")){
                    var row=entry.getAsJsonObject();
                    if(!id.equals(text(row,"id")))continue;
                    if(!shown.equals(turnIn(row))||!java.util.Objects.equals(mission.revision(),revision(row)))
                        throw new IOException("The mission changed. Reopen your journal.");
                    var request=action(shown.action());
                    request.addProperty("kind","pol");
                    request.addProperty("definitionId",id);
                    request.addProperty("npcUuid",npc.toString());
                    request.addProperty("confirmed",true);
                    request.addProperty("requestId",UUID.randomUUID().toString());
                    return accepted(jarvis.requestQuests(owner,request));
                }
                throw new IOException("The mission is no longer available.");
            }).thenApply(permit->{
                try {
                    if(!npc.equals(jarvis.questCharacterNpc(player,shown.role())))
                        return Result.no("Return to the original mission contact.");
                    if(shown.action().equals("prepare_husbandry_turnin"))jarvis.husbandryTurnin(player,permit);
                    else {
                        if(!shown.role().equals(text(permit,"role"))||!shown.metric().equals(text(permit,"item"))
                            ||permit.get("quantity").getAsInt()!=shown.quantity())
                            return Result.no("Mission supplies changed. Reopen your journal.");
                        jarvis.polSupplyTurnin(player,permit);
                    }
                    return Result.yes("Turn-in recorded.");
                }catch(Exception failure){
                    return Result.no(failure.getMessage()==null?"The turn-in could not be recorded.":failure.getMessage());
                }
            });
        });
    }

    @Override public CompletableFuture<Result> missionAction(Player player, Mission mission, boolean claim) {
        UUID owner = player.getUniqueId();
        return once(player, () -> remote(player, () -> {
            String[] key = mission.id().split(":", 2);
            if (key.length != 2 || !Set.of("personal","pol").contains(key[0])) return Result.no("Invalid mission.");
            for (var entry : quests(owner,key[0])) {
                var row = entry.getAsJsonObject();
                if (!key[1].equals(text(row,"id"))) continue;
                if (websiteOnly(row) || (claim ? !yes(row,"canClaim") : !canStart(row)))
                    return Result.no("That mission action is unavailable.");
                var query = action(claim ? "claim" : "start");
                query.addProperty("kind",key[0]);
                query.addProperty("definitionId",key[1]);
                query.addProperty("confirmed",true);
                query.addProperty("requestId",UUID.randomUUID().toString());
                if (claim) {
                    if (mission.revision() == null || !mission.revision().equals(revision(row)))
                        return Result.no("Mission progress changed. Reopen the journal.");
                    query.addProperty("revision",mission.revision());
                }
                accepted(jarvis.requestQuests(owner,query));
                return Result.yes(claim ? "Verified quest reward recorded." : "Mission accepted.");
            }
            return Result.no("That mission is no longer available.");
        }));
    }

    @Override public CompletableFuture<War> war(Player player) {
        UUID owner=player.getUniqueId();
        return remote(player,()->{
            var rows=array(accepted(jarvis.requestWarMuster(owner,action("read"))),"wars");
            if(rows.size()!=1)throw new IOException("This menu requires exactly one current war.");
            return rows.get(0).getAsJsonObject();
        }).thenApply(row->{
            var prior=warDrafts.get(owner);
            var selected=new ArrayList<String>();
            UUID token=UUID.randomUUID();
            if(prior!=null && sameWarRevision(prior.snapshot(),row)){
                selected.addAll(prior.selected());
                token=prior.token();
            }else{
                for(var entry:array(row,"selected"))if(selected.size()<8)
                    selected.add(entry.isJsonNull()?"":entry.getAsString());
                while(selected.size()<8)selected.add("");
            }
            var roster=new ArrayList<String>();
            for(String playerId:selected){
                var member=warCandidate(row,playerId);
                roster.add(member==null?"":display(member,"name"));
            }
            var status=new ArrayList<String>();
            for(var entry:array(row,"teams")){
                var team=entry.getAsJsonObject();
                status.add(display(team,"name")+" · "+text(team,"count")+" / "+text(team,"capacity"));
            }
            warDrafts.put(owner,new WarDraft(token,row.deepCopy(),selected));
            return new War(display(row,"title"),List.copyOf(roster),List.copyOf(status),
                yes(row,"canLaunch"),yes(row,"editable"),token);
        });
    }

    @Override public CompletableFuture<List<Member>> warCandidates(Player player, War war){
        var draft=currentWar(player,war);
        if(draft==null||!yes(draft.snapshot(),"editable"))return CompletableFuture.failedFuture(new Unavailable());
        var result=new ArrayList<Member>();
        for(var entry:array(draft.snapshot(),"candidates")){
            var row=entry.getAsJsonObject();
            try{
                result.add(new Member(UUID.fromString(text(row,"uuid")),display(row,"name"),
                    yes(row,"guest")?"Accepted guest":"Clan or client member"));
            }catch(IllegalArgumentException ignored){}
        }
        return CompletableFuture.completedFuture(List.copyOf(result));
    }

    @Override public CompletableFuture<Result> warAssign(Player player, War war, int slot, UUID candidate){
        var draft=currentWar(player,war);
        if(draft==null||!yes(draft.snapshot(),"editable")||slot<0||slot>=8)
            return CompletableFuture.completedFuture(Result.no("Roster editing is unavailable."));
        String id=candidate==null?"":candidate.toString();
        if(!id.isEmpty()&&(warCandidate(draft.snapshot(),id)==null||
            draft.selected().contains(id)&&!id.equals(draft.selected().get(slot))))
            return CompletableFuture.completedFuture(Result.no("Choose a current eligible person who is not already assigned."));
        draft.selected().set(slot,id);
        return CompletableFuture.completedFuture(Result.yes("Draft updated."));
    }

    @Override public CompletableFuture<Result> warSave(Player player, War war){return writeWar(player,war,"save");}
    @Override public CompletableFuture<Result> warLaunch(Player player, War war){return writeWar(player,war,"launch");}

    private CompletableFuture<Result> writeWar(Player player, War war, String verb){
        UUID owner=player.getUniqueId();
        return once(player,()->{
            var draft=currentWar(player,war);
            if(draft==null||!yes(draft.snapshot(),verb.equals("save")?"editable":"canLaunch"))
                return CompletableFuture.completedFuture(Result.no("The war or your authority changed."));
            var row=draft.snapshot();
            var query=action(verb);
            query.add("warId",row.get("warId"));
            query.add("revision",row.get("revision"));
            query.add("party",row.getAsJsonObject("party").deepCopy());
            query.addProperty("requestId",UUID.randomUUID().toString());
            if(verb.equals("save")){
                var selected=new JsonArray();
                for(String member:draft.selected())if(!member.isEmpty())selected.add(member);
                query.add("players",selected);
            }
            return remote(player,()->accepted(jarvis.requestWarMuster(owner,query))).thenApply(receipt->{
                warDrafts.remove(owner,draft);
                return Result.yes(verb.equals("save")?"Roster saved to the website.":"War launched.");
            });
        });
    }

    private WarDraft currentWar(Player player, War war){
        var draft=warDrafts.get(player.getUniqueId());
        return draft!=null&&draft.token().equals(war.draftId())?draft:null;
    }

    private static boolean sameWarRevision(JsonObject a, JsonObject b){
        return text(a,"warId").equals(text(b,"warId")) && text(a,"revision").equals(text(b,"revision")) &&
            java.util.Objects.equals(a.get("party"),b.get("party"));
    }

    private static JsonObject warCandidate(JsonObject war,String id){
        if(id.isEmpty())return null;
        for(var entry:array(war,"candidates")){
            var row=entry.getAsJsonObject();
            if(id.equals(text(row,"uuid")))return row;
        }
        return null;
    }

    @Override public CompletableFuture<List<Decision>> decisions(Player player) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> array(accepted(jarvis.requestPoliticalDecisions(owner,action("read"))),"decisions"))
            .thenApply(rows -> {
                var available = new ArrayList<Decision>();
                for (var entry:rows) {
                    var row=entry.getAsJsonObject();
                    String fee=text(row,"feeMinor"),role=text(row,"npcRole");
                    String account=decisionAccount(row);
                    String cost=fee.matches("[0-9]{1,15}")?Ui.dm(Long.parseLong(fee)):"Unavailable";
                    String funding="";
                    if (account!=null&&!account.isBlank()) {
                        for(var entryAccount:array(row,"accounts")) {
                            var accountRow=entryAccount.getAsJsonObject();
                            if(account.equals(text(accountRow,"id")))funding=" · "+display(accountRow,"name");
                        }
                    }
                    var dialogue=row.has("dialogue")&&row.get("dialogue").isJsonObject()?row.getAsJsonObject("dialogue"):null;
                    String effect=dialogue==null?"":display(dialogue,"introduction");
                    available.add(new Decision(text(row,"id"),display(row,"title"),Material.WRITABLE_BOOK,cost+funding,effect,
                        account!=null && nearDecisionContact(player,role),role,account,fee));
                }
                return List.copyOf(available);
            });
    }

    @Override public CompletableFuture<Result> enact(Player player, Decision selection) {
        UUID owner=player.getUniqueId();
        return once(player,()->{
            if(!selection.allowed()||!nearDecisionContact(player,selection.npcRole()))
                return CompletableFuture.completedFuture(Result.no("Return to the authorised political contact."));
            var read=action("read");
            read.addProperty("npcRole",selection.npcRole());
            return remote(player,()->array(accepted(jarvis.requestPoliticalDecisions(owner,read)),"decisions")).thenCompose(rows->{
                for(var entry:rows){
                    var row=entry.getAsJsonObject();
                    if(!selection.id().equals(text(row,"id")))continue;
                    if(!selection.feeMinor().equals(text(row,"feeMinor"))||
                        !java.util.Objects.equals(selection.sourceAccount(),decisionAccount(row))||
                        !nearDecisionContact(player,selection.npcRole()))break;
                    var query=action("execute");
                    query.addProperty("npcRole",selection.npcRole());
                    query.addProperty("decisionId",selection.id());
                    query.addProperty("requestId",UUID.randomUUID().toString());
                    query.addProperty("confirmed",true);
                    if(!selection.sourceAccount().isBlank())query.addProperty("sourceAccount",selection.sourceAccount());
                    return remote(player,()->{
                        var receipt=accepted(jarvis.requestPoliticalDecisions(owner,query));
                        return Result.yes("Decision recorded · "+text(receipt,"keyId"));
                    });
                }
                return CompletableFuture.completedFuture(Result.no("Decision terms changed. Reopen the menu."));
            });
        });
    }

    private boolean nearDecisionContact(Player player, String role) {
        try { return !role.isBlank() && jarvis.questCharacterNpc(player,role)!=null; }
        catch(RuntimeException unavailable){return false;}
    }

    static String decisionAccount(JsonObject row) {
        if(text(row,"kind").equals("website")||row.has("parameters"))return null;
        if(row.has("fundingRequired")&&!yes(row,"fundingRequired"))return "";
        String fee=text(row,"feeMinor");
        if(!fee.matches("[0-9]{1,15}"))return null;
        long amount=Long.parseLong(fee);
        String selected=null;
        for(var entry:array(row,"accounts")){
            var account=entry.getAsJsonObject();
            String available=text(account,"availableMinor");
            if(!available.matches("[0-9]{1,18}")||Long.parseLong(available)<amount)continue;
            String id=text(account,"id");
            if(id.isBlank()||selected!=null)return null;
            selected=id;
        }
        return selected;
    }

    @Override public CompletableFuture<List<Org>> organisations(Player player, String kind) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var rows = new ArrayList<Org>();
            for (var entry : organisationRows(owner,kind)) rows.add(displayOrganisation(entry.getAsJsonObject()));
            return List.copyOf(rows);
        });
    }

    @Override public CompletableFuture<Org> org(Player player, String kind, String id) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> displayOrganisation(organisation(owner,kind,id)));
    }

    private static Org displayOrganisation(JsonObject row) {
        return new Org(display(row,"name"),yes(row,"canManage")?"Leader / manager":"Member",
            array(row,"members").size(),null,text(row,"id"),text(row,"authorityVersion"),warKey(row));
    }

    @Override public CompletableFuture<List<Member>> members(Player player, String kind, String organisationId) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var result = new ArrayList<Member>();
            for (var entry : array(organisation(owner,kind,organisationId),"members")) {
                var member = entry.getAsJsonObject();
                String linked = text(member,"uuid");
                if (linked.isBlank()) linked = text(member,"minecraftUuid");
                UUID id;
                try { id = UUID.fromString(linked); }
                catch (IllegalArgumentException invalid) { continue; }
                result.add(new Member(id,display(member,"name"),display(member,"role")));
            }
            return List.copyOf(result);
        });
    }

    @Override public CompletableFuture<Result> orgAction(Player player, String kind, String action, Org shown) {
        if (shown == null || !Set.of("home","claims","wars","war-transport","motd","vault","allies","invite","transactions","roles").contains(action))
            return CompletableFuture.failedFuture(new Unavailable());
        UUID owner = player.getUniqueId();
        return once(player, () -> remote(player, () -> organisation(owner,kind,shown.id())).thenCompose(row -> {
            if (!matchesOrganisation(shown, row) ||
                (action.equals("war-transport") && !shown.warKey().equals(warKey(row)))) {
                return CompletableFuture.completedFuture(Result.no("Organisation details changed. Reopen this menu."));
            }
            if (Set.of("vault","allies","invite","transactions","roles").contains(action)) {
                String url="https://clans.dunerealms.com/#"+(kind.equals("clan")?"clan/clan-overview":"company/company-overview");
                player.sendMessage(net.kyori.adventure.text.Component.text("Open "+action+" on the organisation website →")
                    .clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl(url)));
                return CompletableFuture.completedFuture(Result.yes("This organisation service is managed on the website."));
            }
            if (action.equals("motd")) {
                String message=text(row,"motd");
                return CompletableFuture.completedFuture(Result.yes(message.isBlank()?"No organisation message has been set.":message));
            }
            if (action.equals("claims")) {
                return CompletableFuture.completedFuture(Result.yes("Estate capacity: "+
                    (text(row,"claimCapacity").isBlank()?"unavailable":text(row,"claimCapacity")+" chunks")+"."));
            }
            var wars = array(row,"wars");
            if (action.equals("wars")) {
                var names = new ArrayList<String>();
                for (var entry : wars) names.add(text(entry.getAsJsonObject(),"targetName"));
                return CompletableFuture.completedFuture(Result.yes(names.isEmpty()?"No current deployments.":String.join(", ",names)));
            }
            if (action.equals("war-transport") && warKey(row).isBlank())
                return CompletableFuture.completedFuture(Result.no("Exactly one current deployment is required for this menu."));
            var query = action(action.equals("home")?"travel-home":"war-transport");
            query.addProperty("kind",kind);
            query.add("id",row.get("id"));
            query.add("authorityVersion",row.get("authorityVersion"));
            query.addProperty("requestId",UUID.randomUUID().toString());
            if (action.equals("war-transport")) query.add("warKeyId",wars.get(0).getAsJsonObject().get("keyId"));
            return jarvis.organisationAction(player,query).thenApply(response ->
                response.has("rejectedStatus") ? Result.no(reason(response)) :
                Result.yes(text(response,"message").isBlank()?"Organisation passage requested.":text(response,"message")));
        }));
    }

    static boolean matchesOrganisation(Org shown, JsonObject row) {
        return shown != null && !shown.id().isBlank() && !shown.revision().isBlank()
            && shown.id().equals(text(row,"id")) && shown.revision().equals(text(row,"authorityVersion"));
    }

    private static String warKey(JsonObject row) {
        var wars = array(row,"wars");
        return wars.size() == 1 ? text(wars.get(0).getAsJsonObject(),"keyId") : "";
    }

    private JsonObject organisation(UUID owner, String kind, String id) throws Exception {
        return selectOrganisation(organisationRows(owner,kind),id);
    }

    static JsonObject selectOrganisation(JsonArray rows, String id) throws IOException {
        for (var entry : rows) {
            var row = entry.getAsJsonObject();
            if (!id.isBlank() && text(row,"id").equals(id)) return row;
        }
        throw new IOException("Your organisation membership changed.");
    }

    private JsonArray organisationRows(UUID owner, String kind) throws Exception {
        String key = switch(kind) {
            case "clan" -> "clans";
            case "company" -> "companies";
            default -> throw new Unavailable();
        };
        return array(accepted(jarvis.requestOrganisations(owner)),key);
    }

    @Override public CompletableFuture<Refit> refitQuote(Player player) {
        UUID owner = player.getUniqueId(), world = player.getWorld().getUID(), npc;
        JsonObject snapshot;
        try {
            snapshot = jarvis.refitSnapshot(player);
            npc = jarvis.starterNpc(player);
        } catch (RuntimeException noItemOrNpc) {
            return CompletableFuture.completedFuture(new Refit(false,"Original equipment",Material.ANVIL,
                List.of(),"Hold your eligible original near Gurney.",null));
        }
        var held = player.getInventory().getItemInMainHand();
        Material material = held.getType();
        String name = held.hasItemMeta() && held.getItemMeta().hasDisplayName()
            ? MiniMessage.miniMessage().escapeTags(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(held.getItemMeta().displayName())) : material.name().replace('_',' ');
        return remote(player, () -> {
            var list = action("read_refits");
            list.addProperty("kind","pol");
            var owners = array(accepted(jarvis.requestQuests(owner,list)),"owners");
            if (owners.size()!=1) return null;
            var ownerRecord = owners.get(0).getAsJsonObject();
            var selected = new JsonObject();
            selected.add("kind",ownerRecord.get("kind"));
            selected.add("id",ownerRecord.get("id"));
            var input = action("prepare_refit");
            input.addProperty("kind","pol");
            input.add("owner",selected);
            input.add("snapshot",snapshot);
            input.addProperty("npcUuid",npc.toString());
            input.addProperty("requestId",UUID.randomUUID().toString());
            input.addProperty("confirmed",true);
            var permit = accepted(jarvis.requestQuests(owner,input));
            return Map.entry(input,permit.getAsJsonObject("plan"));
        }).thenApply(quote -> {
            if (quote==null) return new Refit(false,name,material,List.of(),
                "Exactly one authorised workshop is required by this menu.",null);
            var plan = quote.getValue();
            var costs = new ArrayList<String>();
            for(var token : array(plan.getAsJsonObject("consume"),"templates"))
                costs.add("1 "+display(token.getAsJsonObject(),"id").replace("dr_","").replace('_',' '));
            var output=plan.getAsJsonObject("output");
            String note="MK "+display(output,"equipmentMark")+" · "+display(output,"quality").replace('_',' ')+" · valid for 30 seconds";
            UUID ref=UUID.randomUUID();
            refitPermits.put(owner,new RefitPermit(ref,world,quote.getKey(),plan.deepCopy(),System.nanoTime()+30_000_000_000L));
            return new Refit(true,name,material,List.copyOf(costs),note,ref);
        });
    }

    @Override public CompletableFuture<Result> refit(Player player, Refit quote) {
        UUID owner=player.getUniqueId();
        return once(player, () -> {
            var permit=refitPermits.get(owner);
            if(permit==null||!permit.quoteId().equals(quote.quoteId())||
                !permit.world().equals(player.getWorld().getUID())||System.nanoTime()-permit.deadline()>=0||
                !matchesRefit(player,permit))
                return CompletableFuture.completedFuture(Result.no("Refit quote expired or the original item changed."));
            refitPermits.remove(owner,permit);
            return remote(player,()->accepted(jarvis.requestQuests(owner,permit.request()))).thenApply(issued->{
                if(System.nanoTime()-permit.deadline()>=0||!matchesRefit(player,permit)||
                    !permit.plan().equals(issued.get("plan")))
                    return Result.no("Hold the same original near Gurney and request a new refit.");
                try {
                    return jarvis.refitEquipment(player,issued)?Result.yes("Original equipment upgraded."):
                        Result.no("This refit was already processed.");
                }catch(Exception failure){return Result.no("The refit was not confirmed.");}
            });
        });
    }

    private boolean matchesRefit(Player player, RefitPermit permit) {
        try {
            return permit.request().get("snapshot").equals(jarvis.refitSnapshot(player))&&
                text(permit.request(),"npcUuid").equals(jarvis.starterNpc(player).toString());
        }catch(RuntimeException unavailable){return false;}
    }

    @Override public CompletableFuture<List<House>> houses(Player player) {
        UUID owner = player.getUniqueId();
        return remote(player, () -> {
            var data = accepted(jarvis.requestHouse(owner, null, 0, null));
            var choices = new ArrayList<House>();
            for (var entry : array(data,"choices")) {
                var house = entry.getAsJsonObject();
                String id = text(house,"id");
                Material banner = switch (id) {
                    case "atreides" -> Material.GREEN_BANNER;
                    case "corrino" -> Material.YELLOW_BANNER;
                    case "fremen" -> Material.ORANGE_BANNER;
                    case "harkonnen" -> Material.RED_BANNER;
                    case "ordos" -> Material.CYAN_BANNER;
                    default -> null;
                };
                if (banner != null) choices.add(new House(id,display(house,"name"),display(house,"motto"),
                    banner,data.get("version").getAsInt()));
            }
            return List.copyOf(choices);
        });
    }

    @Override public CompletableFuture<Result> chooseHouse(Player player, House choice) {
        UUID owner = player.getUniqueId();
        return once(player, () -> remote(player, () -> {
            accepted(jarvis.requestHouse(owner,choice.id(),choice.version(),UUID.randomUUID()));
            return Result.yes("House allegiance saved in J.A.R.V.I.S.");
        }).thenApply(result->{
            String home=switch(choice.id()){
                case "atreides" -> "caladan"; case "harkonnen" -> "giedi_prime";
                case "corrino" -> "kaitain"; case "ordos" -> "sigma_draconis_iv";
                case "fremen" -> "arrakis"; default -> null;
            };
            if(home!=null && guildLobby(player))Bukkit.getScheduler().runTask(plugin,()->{
                if(player.isOnline()&&guildLobby(player))Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"dunerealmsgui:send "+player.getName()+" "+home);
            });
            return result;
        }));
    }

    private JsonArray quests(UUID owner, String kind) throws Exception {
        var query = action("read");
        query.addProperty("kind",kind);
        return array(accepted(jarvis.requestQuests(owner,query)),"quests");
    }

    private static Long revision(JsonObject row) {
        return row.has("revision")&&!row.get("revision").isJsonNull() ? row.get("revision").getAsLong() : null;
    }

    static JsonObject purchaseRequest(Listing offer, int quantity, UUID reference) {
        var query = action(offer.kitVersion() == null ? "buy" : "buy_kit");
        query.addProperty("requestId", reference.toString());
        query.addProperty("priceMinor", offer.priceMinor());
        query.addProperty("confirmed", true);
        if (offer.kitVersion() == null) {
            query.addProperty("listingId", offer.id());
            query.addProperty("amount", quantity);
        } else {
            query.addProperty("kitsetId", offer.id());
            query.addProperty("listingVersion", offer.kitVersion());
        }
        return query;
    }

    static boolean canStart(JsonObject row) {
        return !websiteOnly(row) && yes(row,"canStart") && !yes(row,"canClaim") &&
            !Set.of("active","completed","claimed").contains(text(row,"state")) &&
            (!row.has("cooldownUntil") || row.get("cooldownUntil").isJsonNull() ||
                row.get("cooldownUntil").getAsLong() <= System.currentTimeMillis());
    }

    private static boolean websiteOnly(JsonObject row) {
        if (!row.has("executionRequirements") || !row.get("executionRequirements").isJsonObject()) return false;
        var requirements = row.getAsJsonObject("executionRequirements");
        return yes(requirements,"website") && !yes(requirements,"minecraft");
    }

    private static JsonObject action(String name) {
        var input = new JsonObject();
        input.addProperty("action",name);
        return input;
    }

    private static JsonObject accepted(JsonObject response) throws IOException {
        if (response == null || response.has("rejectedStatus") || (response.has("ok") && !yes(response,"ok")))
            throw new IOException(reason(response));
        return response;
    }

    private static String reason(JsonObject response) {
        String message = response == null ? "" : text(response,"message");
        return message.isBlank() ? "J.A.R.V.I.S. rejected the request." : message;
    }

    private static JsonArray array(JsonObject row, String key) {
        return row.has(key) && row.get(key).isJsonArray() ? row.getAsJsonArray(key) : new JsonArray();
    }

    private static String text(JsonObject row, String key) {
        return row.has(key) && !row.get(key).isJsonNull() ? row.get(key).getAsString() : "";
    }

    private static String display(JsonObject row, String key) {
        return MiniMessage.miniMessage().escapeTags(text(row,key));
    }

    private static boolean yes(JsonObject row, String key) {
        return row.has(key) && !row.get(key).isJsonNull() && row.get(key).getAsBoolean();
    }
}
