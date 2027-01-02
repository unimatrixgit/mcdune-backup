package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.io.File;
import java.util.Objects;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.BroadcastMessageEvent;

/** Shared central API and server-owned native action translation. Never grants player permissions. */
public final class JarvisTranslator extends JavaPlugin implements Listener {
    public boolean drawTekkitBatteryAt(org.bukkit.block.Block battery, int ticks) {
        return isEnabled() && Bukkit.isPrimaryThread() && ticks > 0 && ticks <= 200 && BatBox.drawAttached(battery, ticks);
    }

    /** A regional item (cream, milk bottle...) for a machine in another plugin; null when this server lacks it. */
    public org.bukkit.inventory.ItemStack regionalItem(String id, org.bukkit.World world) {
        return isEnabled() && Bukkit.isPrimaryThread() && id != null && world != null ? RegionalCooking.create(id, world.getName()) : null;
    }

    /** Draw straight from a Reactor, Fusion or Cold Fusion core touching the machine; true only if the full amount was supplied. */
    public boolean drawAdjacentCore(org.bukkit.block.Block machine, int ticks) {
        return isEnabled() && Bukkit.isPrimaryThread() && ticks > 0 && ticks <= 200 && RenewablePower.drawAdjacentCore(machine, ticks);
    }

    public boolean breedOrdosDeer(org.bukkit.entity.Horse a, org.bukkit.entity.Horse b) {
        return isEnabled() && Bukkit.isPrimaryThread() && OrdosDeer.breedPair(a, b);
    }

    public boolean drawTekkitPower(org.bukkit.block.Block machine, int ticks) {
        return isEnabled() && Bukkit.isPrimaryThread() && ticks > 0 && ticks <= 200 && BatBox.draw(machine, ticks);
    }
    public java.util.List<org.bukkit.inventory.ItemStack> orchardYields(org.bukkit.block.Block pod) {
        return isEnabled() && Bukkit.isPrimaryThread() ? HazelnutPods.orchardYields(this, pod) : null;
    }
    public org.bukkit.inventory.ItemStack orchardYield(org.bukkit.block.Block pod) {
        return isEnabled() && Bukkit.isPrimaryThread() ? HazelnutPods.orchardYield(this, pod) : null;
    }

    public void withConfirmedSpiceHarvest(org.bukkit.event.block.BlockBreakEvent original,Runnable reward){
        if(questObservations==null)reward.run();
        else questObservations.confirmedSpiceHarvest(original,reward);
    }
    public int hydrationRestoration(org.bukkit.inventory.ItemStack item){
        return RegionalCooking.hydrationRestoration(item);
    }
    public org.bukkit.inventory.ItemStack ixianCropHarvest(org.bukkit.block.Block target,
            org.bukkit.inventory.ItemStack seed, boolean replant) {
        var drops = ixianCropDrops(target, seed, replant);
        return drops == null ? null : drops.getFirst();
    }
    public java.util.List<org.bukkit.inventory.ItemStack> ixianCropDrops(org.bukkit.block.Block target,
            org.bukkit.inventory.ItemStack seed, boolean replant) {
        return RegionalCrops.ixianHarvest(this, target, seed, replant);
    }
    /** State of a regional crop right after an Ixian in-place replant, or null if no regional crop stands there. */
    public org.bukkit.block.data.BlockData ixianCropReplantState(org.bukkit.block.Block target) {
        return RegionalCrops.replantState(target);
    }
    private SharedGameApi api;
    private NativeActions actions;
    private NativeKeys nativeKeys;
    private WarCampaignWorker warCampaigns;
    private ImperialRaidWorker imperialRaids;
    private SpiceRaiderMining spiceRaiderMining;
    public JsonObject requestWarMuster(UUID player,JsonObject input)throws Exception{if(input.has("uuid")||input.has("server"))throw new IllegalArgumentException("War muster identity is server-owned");var q=input.deepCopy();q.addProperty("uuid",player.toString());q.addProperty("server",serverKey);return api.warMuster(q);}
    public JsonObject warReport(UUID player){if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Read war reports on the server thread");if(warCampaigns!=null)return warCampaigns.report(player);var result=new JsonObject();result.addProperty("ok",true);result.add("campaigns",new com.google.gson.JsonArray());return result;}
    private OrganisationTransport transport;
    private HomeSmugglerTransport homeSmuggler;
    public CompletableFuture<JsonObject> homeSmuggler(org.bukkit.entity.Player player, UUID contact, JsonObject input){
        if(homeSmuggler==null)return CompletableFuture.failedFuture(new IllegalStateException("Smuggler Navigator is unavailable."));
        return homeSmuggler.request(player,contact,input);
    }
    private GuildTransport guildTransport;
    private ExchangeInventory exchangeInventory;
    private QuestObservations questObservations;
    private SpiceRefiner spiceRefiner;
    private StarterKitFlow starterKit;
    private EquipmentRefits refits;
    public JsonObject refitSnapshot(org.bukkit.entity.Player player){return refits.snapshot(player);}
    public boolean refitEquipment(org.bukkit.entity.Player player,JsonObject permission)throws Exception{return refits.execute(player,permission);}
    public UUID starterNpc(org.bukkit.entity.Player player){return starterKit.nearby(player);}
    public UUID questCharacterNpc(org.bukkit.entity.Player player,String role){return starterKit.questCharacter(player,role);}
    public JsonObject requestPoliticalDecisions(UUID player,JsonObject input)throws Exception{var request=input.deepCopy();request.addProperty("uuid",player.toString());return api.decisions(request);}
    public void starterKit(org.bukkit.entity.Player player,JsonObject permit)throws Exception{starterKit.execute(player,permit);}
    public void husbandryTurnin(org.bukkit.entity.Player player,JsonObject permit)throws Exception{starterKit.meatTurnin(player,permit);}
    public void polSupplyTurnin(org.bukkit.entity.Player player,JsonObject permit)throws Exception{starterKit.supplyTurnin(player,permit);}
    public void polCargo(org.bukkit.entity.Player player,JsonObject permit)throws Exception{starterKit.cargo(player,permit);}
    public UUID refinerNpc(org.bukkit.entity.Player player){return spiceRefiner.nearby(player);}
    public void refineSpice(org.bukkit.entity.Player player,JsonObject permit)throws Exception{spiceRefiner.execute(player,permit);}
    private ItemMetadataOverlay itemMetadata;
    private SpiceBlocks spiceBlocks;
    private Crysknife crysknife;
    public org.bukkit.inventory.ItemStack issueMakerTooth(){
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Create items on the server thread");
        return crysknife==null?null:crysknife.tooth();
    }
    public org.bukkit.inventory.ItemStack compressedSpice(org.bukkit.inventory.ItemStack raw){return spiceBlocks.compress(raw);}
    public void markCreatedItem(org.bukkit.inventory.ItemStack item){if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Create items on the server thread");ItemOrigin.created(item);itemMetadata.stamp(item);}
    public void markCreatedItem(org.bukkit.inventory.ItemStack item, org.bukkit.World world) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Create items on the server thread");
        ItemOrigin.created(item, world.getName());
        itemMetadata.stamp(item);
    }
    public int spiceCount(org.bukkit.entity.Player p){return exchangeInventory.spiceCount(p);}
    public int spiceCount(org.bukkit.entity.Player p,String channel){return exchangeInventory.spiceCount(p,channel);}
    public void sellSpice(org.bukkit.entity.Player p,JsonObject permit)throws Exception{exchangeInventory.sellSpice(p,permit);}
    public java.util.List<UUID> spiceReceipts(org.bukkit.entity.Player p)throws Exception{return exchangeInventory.spiceReceipts(p);}
    public JsonObject requestSpice(UUID player, JsonObject input) throws Exception {
        return api.spice(SpiceRequest.bind(serverKey, player, input));
    }
    private NativeKitGrant kitGrants;
    public void recoverPaidFlight(org.bukkit.entity.Player player){try{for(var receipt:exchangeInventory.paidFlightReceipts(player))questObservations.paidElytra(player,receipt);}catch(Exception failure){getLogger().warning("Paid flight receipts remain available for retry.");}}
    public void refreshKits(org.bukkit.entity.Player player){if(!Bukkit.isPrimaryThread()||!player.isOnline())throw new IllegalStateException("Player unavailable");kitGrants.refresh(player);}
    public void houseMentorIntroduction(org.bukkit.entity.Player player,String role){if(!Set.of("thufir_hawat","piter_de_vries","hasimir_fenring","roma_atani","stilgar").contains(role))throw new IllegalArgumentException("Unknown House Mentat");starterKit.questCharacter(player,role);questObservations.houseMentorIntroduction(player,role);}
    public void smugglerIntroduction(org.bukkit.entity.Player player){spiceRefiner.introduce(player);}
    public void recordSmugglerDelivery(org.bukkit.entity.Player player,UUID eventId,String commodity,int amount,int distance,boolean opposed,UUID source,UUID destination,long startedAt){questObservations.smugglerDelivery(player,eventId,commodity,amount,distance,opposed,source,destination,startedAt);}
    public void recordBountyActivity(org.bukkit.entity.Player player,String kind,UUID source,long occurredAt){questObservations.bounty(player,kind,source,occurredAt);}
    public void recordFaunaActivity(org.bukkit.entity.Player player,String species,String action,org.bukkit.entity.LivingEntity animal){if(QuestObservations.observationsEnabled(getConfig(),"fauna-quest-observations-enabled"))questObservations.fauna(player,species,action,animal);}
    public boolean recordHusbandryActivity(org.bukkit.entity.Player player,String kind,UUID source,int quantity){return questObservations.husbandry(player,kind,source,quantity);}
    public void citizenIntroduction(org.bukkit.entity.Player player){questObservations.introduce(player);}
        public JsonObject requestExchange(UUID player,JsonObject input)throws Exception{if(!isEnabled()||player==null||input==null||input.has("uuid"))throw new IllegalArgumentException("Invalid Exchange request");var request=input.deepCopy();request.addProperty("uuid",player.toString());var response=api.exchange(request);if(response.has("rejectedStatus"))return response;if(!player.toString().equals(response.get("playerUuid").getAsString())||response.get("schema").getAsInt()!=1)throw new IllegalStateException("Invalid Exchange response");return response;}
    public org.bukkit.inventory.ItemStack exchangeIcon(JsonObject row){return exchangeInventory.icon(row);}
    public long exchangePublish(org.bukkit.entity.Player p,JsonObject permit,UUID request,org.bukkit.inventory.ItemStack expected,int slot,int amount,long price)throws Exception{return exchangeInventory.publish(p,permit,request,expected,slot,amount,price,serverKey);}
    public int exchangeCancel(org.bukkit.entity.Player p,JsonObject permit,UUID request,long id)throws Exception{return exchangeInventory.cancel(p,permit,request,id);}
    public int exchangeDeliver(org.bukkit.entity.Player p)throws Exception{var delivered=exchangeInventory.deliver(p);recoverPaidFlight(p);return delivered;}
    public com.google.gson.JsonArray rihlaDepositPieces(org.bukkit.entity.Player player, java.util.List<DunemarkDenomination> denominations) {
        var available=new java.util.ArrayList<DunemarkCashCheckpoint.Piece>();
        for(var item:player.getInventory().getStorageContents()){
            var piece=DunemarkCashCheckpoint.evidence(item);
            if(piece!=null)available.add(piece);
        }
        var result=new com.google.gson.JsonArray();
        for(var denomination:denominations){
            var match=available.stream().filter(piece->piece.denomination()==denomination).findFirst()
                .orElseThrow(()->new IllegalArgumentException("You do not have all of the selected Solaris pieces."));
            available.remove(match);
            var entry=new JsonObject();
            entry.addProperty("serial",match.serial().toString());
            entry.addProperty("denomination",denomination.id());
            result.add(entry);
        }
        return result;
    }

    public void checkpointRihlaCash(org.bukkit.entity.Player player, JsonObject permit) throws Exception {
        exchangeInventory.checkpointDunemarkCash(player,permit);
    }

    public JsonObject requestRihla(UUID player, JsonObject input) throws Exception {
        if(input.has("uuid")||input.has("server"))throw new IllegalArgumentException("Rihla identity and server are server-owned");
        var query=input.deepCopy();
        query.addProperty("uuid",player.toString());
        String action=query.get("action").getAsString();
        if(action.startsWith("cash_")&&!Set.of("cash_lookup","cash_recent_deposit").contains(action))query.addProperty("server",serverKey);
        return api.rihla(query);
    }

    public JsonObject requestGuild(UUID player,JsonObject input)throws Exception{return api.guild(guildPayload(player,input,serverKey));}
    static JsonObject guildPayload(UUID player,JsonObject input,String source){
        if(input.has("uuid")||input.has("sourceWorld"))throw new IllegalArgumentException("Guild identity and source are server-owned");
        var q=input.deepCopy();q.addProperty("uuid",player.toString());
        if(Set.of("quote","board","smuggler_quote","smuggler_board","smuggler_return").contains(q.get("action").getAsString()))
            q.addProperty("sourceWorld",source.replace('-','_'));
        return q;
    }
    public void returnGuild(org.bukkit.entity.Player player){guildTransport.returnToGuild(player);}
    public void dispatchGuild(org.bukkit.entity.Player player,JsonObject ticket)throws Exception{
        if(ticket.has("smuggler")&&ticket.get("smuggler").getAsBoolean())starterKit.questCharacter(player,"esmar_tuek");
        guildTransport.dispatch(player,ticket);
    }
    public void returnSmuggler(org.bukkit.entity.Player player){starterKit.questCharacter(player,"esmar_tuek");guildTransport.returnToGuild(player,true);}
    public String requestHome(UUID player,String input)throws Exception{
        if(!isEnabled()||input==null||input.length()>1024)throw new IllegalStateException("Home bridge unavailable");
        var q=com.google.gson.JsonParser.parseString(input).getAsJsonObject();
        if(q.has("uuid")||q.has("server"))throw new IllegalArgumentException("Home identity is server-owned");
        q.addProperty("uuid",player.toString());q.addProperty("server",serverKey);return api.home(q).toString();
    }
    private String serverKey;
    private ItemDesignPreview itemPreview;
    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this,this);
        new EquipmentLoreStyle(this);
        new WoodcuttingSupport(this);
        new NetherAccess(this);
        new CraftedFlight(this);
        new Ornithopters(this);
        Sandstorms.start(this);

        GoldenBuilding.start(this);
        CaneHarvestOrigins.start(this);
        WorldDefaults.start(this);
        TerrainAuthority.start(this);
        serverKey=getConfig().getString("native.server-key",getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName().replace('_','-'));
        ItemOrigin.configure(serverKey);
        try { itemMetadata=new ItemMetadataOverlay(this);exchangeInventory=new ExchangeInventory(item->itemMetadata.stamp(item),serverKey);itemPreview=new ItemDesignPreview(new ItemMetadataPolicy(getResource("item-templates.json")),new ItemCardArt(getResource("item-card-glyphs.json"))); }
        catch (java.io.IOException invalid) { throw new IllegalStateException("Shared item metadata catalogue is unavailable",invalid); }
        spiceBlocks=new SpiceBlocks(this,item->itemMetadata.stamp(item));
        if ("arrakis".equals(serverKey)) crysknife = new Crysknife(this);
        if(!serverKey.equals("lobby")){
            var survivalRecipes=new SurvivalFoodRecipes(this,itemMetadata);
            new ArrakisBrewing(this,itemMetadata,survivalRecipes);
        }
        new WeirdingModule(this,itemMetadata);
        api = new SharedGameApi(new File(getDataFolder().getParentFile(), "DuneEss/website-bridge.yml"));
        serverKey=getConfig().getString("native.server-key",getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName().replace('_','-'));
        kitGrants=new NativeKitGrant(this,exchangeInventory,itemPreview,serverKey,api);
        exchangeInventory.configureHQ(itemPreview,new File(getDataFolder().getParentFile(),"DuneEss/website-bridge.yml"));
        ItemRedeemCommand.register(this,api,kitGrants);
        questObservations=new QuestObservations(this,api,serverKey);
        LetoQuestRewards.register(this,api,exchangeInventory,serverKey);
        new FlightObservations(this,questObservations,serverKey);
        ElytraAnvil.register(this, exchangeInventory, questObservations, serverKey);
        if(!serverKey.equals("lobby"))WingedStillsuitRepair.start(this,exchangeInventory);
        new HusbandryObservations(this,questObservations,serverKey);
        spiceRefiner=new SpiceRefiner(this,exchangeInventory,questObservations,serverKey);
        starterKit=new StarterKitFlow(this,exchangeInventory,itemPreview,questObservations,serverKey);
        try{refits=new EquipmentRefits(exchangeInventory,itemMetadata,starterKit,new ItemMetadataPolicy(getResource("item-templates.json")),serverKey);}catch(java.io.IOException failure){throw new IllegalStateException("Refit template catalogue unavailable",failure);}
        transport=new OrganisationTransport(this,api,serverKey);
        guildTransport=new GuildTransport(this,api,serverKey);
        homeSmuggler=new HomeSmugglerTransport(this,api,guildTransport,serverKey);
        actions = new NativeActions(work -> Bukkit.getScheduler().runTaskAsynchronously(this, work),
            work -> Bukkit.getScheduler().runTask(this, work),
            command -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
        Objects.requireNonNull(getCommand("jarvistranslator")).setExecutor((sender, command, label, args) -> {
            if(args.length==1&&args[0].equalsIgnoreCase("refresh-kits")){
                if(sender instanceof org.bukkit.command.ConsoleCommandSender)Bukkit.getOnlinePlayers().forEach(kitGrants::refresh);else sender.sendMessage("Gift refresh is server-console only.");return true;
            }
            if(args.length==2&&args[0].equalsIgnoreCase("grant-kit")){
                if(!(sender instanceof org.bukkit.command.ConsoleCommandSender)){sender.sendMessage("Kit grants are server-console only.");return true;}
                try{sender.sendMessage("J.A.R.V.I.S. kit grant "+kitGrants.execute(UUID.fromString(args[1])));}catch(Exception failure){sender.sendMessage("J.A.R.V.I.S. kit grant retained: "+failure.getMessage());}return true;
            }
            if(args.length==1&&args[0].equalsIgnoreCase("sync")&&nativeKeys!=null)nativeKeys.request();
            sender.sendMessage("J.A.R.V.I.S. shared website API; native execution leaves player permissions unchanged.");
            if(nativeKeys!=null)sender.sendMessage(nativeKeys.status());
            return true;
        });
        // native.backend: "legacy" keeps Towny and Medieval Factions. "dunegroups" replaces both and fails closed.
        if("dunegroups".equalsIgnoreCase(getConfig().getString("native.backend","legacy"))){
            try {nativeKeys=new DuneGroupsKeyWorker(this,api);}
            catch(Exception unavailable){getLogger().severe("native.backend dunegroups failed ("+unavailable.getClass().getSimpleName()+": "+unavailable.getMessage()+"). Stopping JARVIS instead of running without Home Block and WorldGuard projection.");getServer().getPluginManager().disablePlugin(this);return;}
        } else {
            var groupsPlugin=Bukkit.getPluginManager().getPlugin("DuneGroups");   // rollback: its rules must not stay in force
            if(groupsPlugin!=null)try{groupsPlugin.getClass().getMethod("deactivate").invoke(groupsPlugin);}catch(ReflectiveOperationException ignored){}
            try {nativeKeys=new NativeKeyWorker(this,api);}catch(ReflectiveOperationException|RuntimeException unavailable){getLogger().warning("Native clan adapter unavailable: "+unavailable.getClass().getSimpleName());}
        }
        if(!serverKey.equals("lobby"))try{warCampaigns=new WarCampaignWorker(this,api,serverKey);}catch(Exception unavailable){getLogger().warning("War roster projection unavailable: "+unavailable.getClass().getSimpleName());}
        if(!serverKey.equals("lobby"))try{imperialRaids=new ImperialRaidWorker(this,api,serverKey,item->itemMetadata.stamp(item),nativeKeys!=null&&nativeKeys.clans()!=null?nativeKeys.clans():new FactionClanDirectory(Bukkit.getPluginManager().getPlugin("MedievalFactions")));}catch(Exception unavailable){getLogger().warning("Imperial raids unavailable: "+unavailable.getClass().getSimpleName());}
        if(serverKey.equals("arrakis"))try{spiceRaiderMining=new SpiceRaiderMining(this,item->itemMetadata.stamp(item));}catch(Exception unavailable){getLogger().warning("Spice-raider mining unavailable: "+unavailable.getClass().getSimpleName());}
        if(imperialRaids==null&&getCommand("clanraid")!=null)getCommand("clanraid").setExecutor((sender,command,label,args)->{sender.sendMessage("Imperial raids require the target planet and the current clan-bank service. No new order was submitted.");return true;});
        java.util.Objects.requireNonNull(getCommand("capturedeed")).setExecutor((sender,command,label,args)->{
            if(!(sender instanceof org.bukkit.entity.Player player)){sender.sendMessage("Use this command in game.");return true;}
            if(args.length!=0){player.sendMessage("Look at the deed and use /capturedeed.");return true;}
            if(warCampaigns==null){player.sendMessage("War objectives are unavailable on this server.");return true;}
            warCampaigns.captureTarget(player);
            return true;
        });
        getLogger().info("Shared website API enabled. Native actions execute as server console after domain key validation; no player wildcard permissions.");
    }
    public void research(org.bukkit.entity.Player p,JsonObject permit)throws Exception {starterKit.research(p,permit);}
    public JsonObject requestQuests(UUID player,JsonObject input)throws Exception {
        if(!isEnabled()||player==null||input==null||input.has("uuid"))throw new IllegalStateException("Invalid quest request");
        var request=input.deepCopy();request.addProperty("uuid",player.toString());if(Set.of("prepare_refine","prepare_starter","prepare_research","prepare_refit","prepare_husbandry_turnin","prepare_pol_supply","prepare_pol_cargo","cargo_partner").contains(request.get("action").getAsString()))request.addProperty("server",serverKey);return api.quests(request);
    }
    public JsonObject requestItemPreview(UUID player,UUID id,int revision)throws Exception {
        if(!isEnabled()||player==null||id==null||revision<1||revision>999999)throw new IllegalArgumentException("Choose a saved item revision");
        var data=new JsonObject();data.addProperty("action","preview");data.addProperty("uuid",player.toString());data.addProperty("id",id.toString());data.addProperty("revision",revision);return api.itemPreview(data);
    }
    public org.bukkit.inventory.ItemStack buildItemPreview(org.bukkit.entity.Player player,JsonObject data,boolean panels){return itemPreview.build(player,data,panels,getConfig().getBoolean("item-card-banners-enabled",false));}
    public JsonObject requestHouse(UUID player, String faction, int version, UUID requestId) throws Exception {
        if (!isEnabled()) throw new IllegalStateException("Translator unavailable");
        return api.requestHouse(player, faction, version, requestId);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void legacyNotice(BroadcastMessageEvent event){
        if(LegacyNoticePolicy.blocked(event.getMessage()))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void nativeCommand(PlayerCommandPreprocessEvent event){
        if(!NativeCommandPolicy.blocked(event.getMessage()))return;
        event.setCancelled(true);event.getPlayer().sendMessage("Use your DuneRealms organisation menu or website for this action. J.A.R.V.I.S. validates the organisation key.");
    }
    public boolean worldOnline(String world) throws Exception {
        if (!isEnabled()) return false;
        return api.worldOnline(world);
    }
    /** Build through the installed item engine, preserving its native ID and metadata. */
    public org.bukkit.inventory.ItemStack menuItem(org.bukkit.entity.Player player)throws ReflectiveOperationException {
        if(!Bukkit.isPrimaryThread()||!isEnabled())throw new IllegalStateException("Build items on the server thread");
        var score=Bukkit.getPluginManager().getPlugin("SCore");var items=Bukkit.getPluginManager().getPlugin("ExecutableItems");
        if(score==null||items==null||!score.isEnabled()||!items.isEnabled())throw new IllegalStateException("ExecutableItems is unavailable");
        var apiClass=score.getClass().getClassLoader().loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI");
        var loader=score.getClass().getClassLoader();var manager=apiClass.getMethod("getExecutableItemsManager").invoke(null);
        var managerAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(java.util.Optional<?>)managerAPI.getMethod("getExecutableItem",String.class).invoke(manager,"dr_imperial_codex");
        if(definition.isEmpty())throw new IllegalStateException("The Imperial Codex item definition is unavailable");
        var itemAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface");var item=(org.bukkit.inventory.ItemStack)itemAPI.getMethod("buildItem",int.class,java.util.Optional.class,java.util.Optional.class).invoke(definition.get(),1,java.util.Optional.empty(),java.util.Optional.of(player));
        var meta=item.getItemMeta();meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey("dunerealms","item"),org.bukkit.persistence.PersistentDataType.STRING,"menu_opener");item.setItemMeta(meta);return item;
    }
    public void announceItemInventory(org.bukkit.entity.Player player,org.bukkit.inventory.ItemStack item,int slot)throws ReflectiveOperationException{
        var score=Bukkit.getPluginManager().getPlugin("SCore");var type=score.getClass().getClassLoader().loadClass("com.ssomar.score.api.executableitems.events.AddItemInPlayerInventoryEvent");
        var event=(org.bukkit.event.Event)NativeReflection.construct(type,player,item,slot);Bukkit.getPluginManager().callEvent(event);
    }
    /** Uniform display adapter for items already built by ExecutableItems. No issuance. */
    public org.bukkit.inventory.ItemStack formatItemLore(org.bukkit.inventory.ItemStack original,String kind,String title,String story,java.util.Map<String,String> facts,String action,String reference){
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Format items on the server thread");
        var card=ItemLoreCard.render(ItemLoreCard.Kind.valueOf(kind),title,story,facts,action,reference);
        var item=original.clone();var meta=item.getItemMeta();meta.displayName(LorePanels.LEGACY.deserialize(card.name()));
        meta.lore(card.lore().stream().map(LorePanels.LEGACY::deserialize).toList());if(!meta.hasTooltipStyle())meta.setTooltipStyle(new org.bukkit.NamespacedKey("dunerealms","dune"));item.setItemMeta(meta);return item;
    }
    /** Authority is resolved centrally with the same current deeds used by the website. */
    public JsonObject requestOrganisations(UUID player)throws Exception {
        var q=new JsonObject();q.addProperty("action","list");q.addProperty("uuid",player.toString());return api.organisation(q);
    }
    public JsonObject requestOrganisationBranding(UUID player,String kind,UUID id)throws Exception {
        var request=new JsonObject();
        request.addProperty("action","branding");
        request.addProperty("uuid",player.toString());
        request.addProperty("kind",kind);
        request.addProperty("id",id.toString());
        return api.organisationBranding(request);
    }
    public CompletableFuture<JsonObject> organisationAction(org.bukkit.entity.Player player,JsonObject shown){
        if(!Bukkit.isPrimaryThread()||!isEnabled()||!player.isOnline())return CompletableFuture.failedFuture(new IllegalStateException("Player unavailable"));
        var input=shown.deepCopy();input.addProperty("uuid",player.getUniqueId().toString());
        if(java.util.Set.of("set-home","expand-claim").contains(input.get("action").getAsString())){
            var at=player.getLocation();var location=new JsonObject();location.addProperty("server",serverKey);location.addProperty("worldUuid",at.getWorld().getUID().toString());location.addProperty("worldName",at.getWorld().getName());
            var position=new JsonObject();position.addProperty("x",at.getBlockX());position.addProperty("y",at.getBlockY());position.addProperty("z",at.getBlockZ());location.add("position",position);input.add("location",location);
        }
        var result=new CompletableFuture<JsonObject>();Bukkit.getScheduler().runTaskAsynchronously(this,()->{try{var response=api.organisation(input);Bukkit.getScheduler().runTask(this,()->{if(response.has("destination"))transport.dispatch(player,response);if(nativeKeys!=null&&java.util.Set.of("set-home","expand-claim").contains(input.get("action").getAsString()))nativeKeys.request();result.complete(response);});}catch(Exception failure){result.completeExceptionally(failure);}});return result;
    }
    /** Server plugins register fixed command roots and their central domain validator; never a player-facing command runner. */
    public void registerNativeAction(String action, String nativeCommand, NativeActions.KeyResolver resolver) {
        if (!Bukkit.isPrimaryThread() || !isEnabled()) throw new IllegalStateException("Register adapters on the server thread");
        if (Bukkit.getPluginCommand(nativeCommand) == null) throw new IllegalArgumentException("Native plugin command unavailable");
        actions.register(action, nativeCommand, resolver);
    }
    /** Hidden CI-owned pluginkey registration; native command ownership is pinned. */
    public void registerPluginKey(PluginKey mapping,NativeActions.FieldResolver resolver){
        if(!Bukkit.isPrimaryThread()||!isEnabled())throw new IllegalStateException("Register mappings on the server thread");
        var nativePlugin=Bukkit.getPluginManager().getPlugin(mapping.plugin());
        var command=Bukkit.getPluginCommand(mapping.command());
        if(nativePlugin==null||!nativePlugin.isEnabled()||!nativePlugin.getDescription().getVersion().equals(mapping.version())||command==null||command.getPlugin()!=nativePlugin)throw new IllegalArgumentException("Pinned native plugin or command is unavailable");
        actions.register(mapping,resolver);
    }
    public CompletableFuture<NativeActions.Result> executeKey(UUID actor, String action, String keyReference) {
        if (!isEnabled()) return CompletableFuture.completedFuture(NativeActions.Result.UNAVAILABLE);
        return actions.execute(actor, action, keyReference);
    }
    @Override public void onDisable() { if(crysknife!=null){crysknife.close();crysknife=null;}if(imperialRaids!=null)imperialRaids.close();if(spiceRaiderMining!=null)spiceRaiderMining.close();if(warCampaigns!=null)warCampaigns.close();if(questObservations!=null)questObservations.close();if(nativeKeys!=null)nativeKeys.close();if (actions != null) actions.close(); if (api != null) api.close(); }
}

