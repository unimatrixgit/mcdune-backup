package com.dunerealms.pack;

import com.google.inject.Inject;
import com.dunerealms.ban.Custody;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.player.ServerResourcePackRemoveEvent;
import com.velocitypowered.api.event.player.ServerResourcePackSendEvent;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Dependency;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.player.ResourcePackInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.geysermc.floodgate.api.FloodgateApi;
import org.slf4j.Logger;
import net.kyori.adventure.text.Component;

@Plugin(id = "dunepackproxy", name = "DunePackProxy", version = "1.0.0",
        dependencies = @Dependency(id = "floodgate"))
public final class DunePackProxy {
    private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(PackSessionProof.CHANNEL);
    private final ProxyServer proxy;
    private final Logger logger;
    private final Path directory;
    private final Set<Player> offered = ConcurrentHashMap.newKeySet();
    private ResourcePackInfo pack;
    private byte[] key;
    private String lobby;

    @Inject
    public DunePackProxy(ProxyServer proxy, Logger logger, @DataDirectory Path directory) {
        this.proxy = proxy;
        this.logger = logger;
        this.directory = directory;
    }

    @Subscribe
    public void start(ProxyInitializeEvent event) {
        proxy.getScheduler().buildTask(this,this::enforceCustody).repeat(java.time.Duration.ofSeconds(5)).schedule();
        var settings = new Properties();
        try (var reader = Files.newBufferedReader(directory.resolve("pack.properties"))) {
            settings.load(reader);
            lobby = settings.getProperty("lobby", "lobby");
            if (proxy.getServer(lobby).isEmpty()) throw new IllegalArgumentException("Unknown Lobby backend");
            var url = settings.getProperty("url", "");
            if (!url.matches("https://www\\.dunerealms\\.com/downloads/DuneRealms-Network-[a-f0-9]{40}\\.zip")) {
                throw new IllegalArgumentException("Invalid immutable pack URL");
            }
            byte[] hash = HexFormat.of().parseHex(settings.getProperty("sha1", ""));
            if (hash.length != 20) throw new IllegalArgumentException("Invalid pack checksum");
            key = PackSessionProof.secret(Files.readString(directory.resolve("pack-session.key")));
            var id = UUID.fromString(settings.getProperty("id"));
            if (!PackSessionProof.PACK_ID.equals(id)) throw new IllegalArgumentException("Invalid pack ID");
            pack = proxy.createResourcePackBuilder(url).setId(id)
                    .setHash(hash).setShouldForce(false).build();
        } catch (Exception failure) {
            logger.error("Lobby pack delivery is disabled because its settings could not be verified.", failure);
            return;
        }
        proxy.getChannelRegistrar().register(CHANNEL);
    }

    @Subscribe
    public void joined(ServerPostConnectEvent event) {
        Player player = event.getPlayer();
        if (pack == null || FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId())) return;
        player.getCurrentServer().ifPresent(connection -> {
            if (lobby.equals(connection.getServerInfo().getName()) && offered.add(player)) {
                ResourcePackInfo selected = selectPack(player);
                player.sendResourcePackOffer(selected);
                String version = player.getProtocolVersion().getVersionIntroducedIn();
                if (older(version)) player.sendMessage(Component.text("You can still play on " + version + " with limited visuals and menus. Update to Minecraft Java 26.3 for the full DuneRealms experience."));
                proxy.getScheduler().buildTask(this, () -> {
                    if (player.isActive() && offered.contains(player) && !applied(player, selected)) alert(player, "no load confirmation after 120 seconds");
                }).delay(java.time.Duration.ofSeconds(120)).schedule();
            }
        });
    }

    @Subscribe
    public void disconnected(DisconnectEvent event) {
        offered.remove(event.getPlayer());
        alerted.remove(event.getPlayer());
    }

    @Subscribe
    public void prove(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (pack == null || !(event.getSource() instanceof ServerConnection connection)
                || !(event.getTarget() instanceof Player player) || connection.getPlayer() != player
                || player.getCurrentServer().orElse(null) != connection) return;
        byte[] nonce = event.getData();
        if (!PackSessionProof.validChallenge(nonce)) return;
        connection.sendPluginMessage(CHANNEL, PackSessionProof.response(
                key, player.getUniqueId(), pack.getId(), pack.getHash(), nonce, loaded(player)));
    }

    @Subscribe(order=PostOrder.LAST)
    public EventTask custody(ServerPreConnectEvent event) {
        if(event.getResult().getServer().isEmpty())return null;
        return EventTask.resumeWhenComplete(Custody.query(event.getPlayer().getUniqueId(),null,null).handle((state,error)->{
            if(error!=null)event.setResult(ServerPreConnectEvent.ServerResult.denied());
            else if(custodyTarget(state)!=null){
                var target=proxy.getServer(custodyTarget(state));
                event.setResult(target.map(ServerPreConnectEvent.ServerResult::allowed).orElseGet(ServerPreConnectEvent.ServerResult::denied));
            }
            return null;
        }));
    }

    private final Set<UUID> custodyPending=ConcurrentHashMap.newKeySet();
    private String custodyTarget(Custody state){return state==Custody.RESELECT?lobby:state.backend();}
    private void enforceCustody(){
        for(Player player:proxy.getAllPlayers()){
            UUID id=player.getUniqueId();
            if(!custodyPending.add(id))continue;
            Custody.query(id,null,null).whenComplete((state,error)->{
                custodyPending.remove(id);
                if(error!=null||custodyTarget(state)==null||!player.isActive())return;
                var current=player.getCurrentServer();
                if(current.isEmpty()||current.get().getServerInfo().getName().equals(custodyTarget(state)))return;
                proxy.getServer(custodyTarget(state)).ifPresentOrElse(server->player.createConnectionRequest(server).connect().thenAccept(result->{
                    if(!result.isSuccessful()&&player.isActive()&&player.getCurrentServer().equals(current))player.disconnect(Component.text("Reconnect to your assigned world."));
                }),()->player.disconnect(Component.text("Assigned server unavailable.")));
            });
        }
    }

    @Subscribe
    public void status(com.velocitypowered.api.event.player.PlayerResourcePackStatusEvent event) {
        if (pack == null || !pack.getId().equals(event.getPackId()) || !offered.contains(event.getPlayer())) return;
        String status = event.getStatus().name();
        if (!Set.of("SUCCESSFUL", "ACCEPTED", "DOWNLOADED").contains(status)) alert(event.getPlayer(), status);
    }

    private final Set<Player> alerted = ConcurrentHashMap.newKeySet();
    private void alert(Player player, String reason) {
        if (!alerted.add(player)) return;
        String message = "[Pack] " + player.getUsername() + " on Java " + player.getProtocolVersion().getVersionIntroducedIn() + " - " + reason;
        logger.warn(message);
        proxy.getPlayer("unimatrix999").ifPresent(owner -> owner.sendMessage(Component.text(message)));
    }

    static boolean older(String version) {
        String[] parts = version.split("[.-]");
        try {
            int major = Integer.parseInt(parts[0]);
            return major < 26 || (major == 26 && parts.length > 1 && Integer.parseInt(parts[1]) < 3);
        } catch (NumberFormatException ignored) { return false; }
    }
    @Subscribe
    public void retainOnServerRemoval(ServerResourcePackRemoveEvent event) {
        if (pack != null && offered.contains(event.getServerConnection().getPlayer())
                && (event.getPackId() == null || pack.getId().equals(event.getPackId()))) {
            event.setResult(ResultedEvent.GenericResult.denied());
        }
    }

    @Subscribe
    public void blockDuplicateServerOffer(ServerResourcePackSendEvent event) {
        if (pack != null && pack.getId().equals(event.getReceivedResourcePack().getId())) {
            event.setResult(ResultedEvent.GenericResult.denied());
        }
    }

    private ResourcePackInfo selectPack(Player player) {
        String hash = JavaPackRoute.legacyHash(player.getProtocolVersion().getProtocol());
        if (hash == null) return pack;
        return proxy.createResourcePackBuilder("https://www.dunerealms.com/downloads/DuneRealms-Java121-" + hash + ".zip")
                .setId(pack.getId()).setHash(HexFormat.of().parseHex(hash)).setShouldForce(false).build();
    }

    private boolean loaded(Player player) {
        // Only the pinned network artwork may satisfy the existing signed menu proof.
        return applied(player, pack);
    }

    private boolean applied(Player player, ResourcePackInfo pack) {
        return offered.contains(player) && player.getAppliedResourcePacks().stream().anyMatch(current ->
                current.getOriginalOrigin() == ResourcePackInfo.Origin.PLUGIN_ON_PROXY && pack.getId().equals(current.getId())
                        && pack.getUrl().equals(current.getUrl()) && Arrays.equals(pack.getHash(), current.getHash()));
    }
}