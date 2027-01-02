package com.example.duneess;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;

final class DuneCommands implements TabExecutor {
    private static final Map<String, String> ROUTES = Map.ofEntries(
        Map.entry("home", "duneess:home"), Map.entry("sethome", "duneess:sethome"),
        Map.entry("homes", "duneess:homes"), Map.entry("delhome", "duneess:delhome"),
        Map.entry("spawn", "duneess:spawn"), Map.entry("server", "duneess:server"),
        Map.entry("tpa", "duneess:tpa"), Map.entry("tpaccept", "duneess:tpaccept"),
        Map.entry("tpdeny", "duneess:tpdeny"), Map.entry("essentials", "duneess:essentials"),
        Map.entry("link", "duneess:linkwebsite"), Map.entry("linkwebsite", "duneess:linkwebsite"),
        Map.entry("communitycode", "duneess:communitycode"),
        Map.entry("box", "duneess:box"), Map.entry("condense", "duneess:condense"), Map.entry("fix", "duneess:fix"),
        Map.entry("pay", "jarvistranslator:pay"), Map.entry("invite", "jarvistranslator:invite"),
        Map.entry("accept", "jarvistranslator:accept"), Map.entry("join", "jarvistranslator:join"),
        Map.entry("leave", "jarvistranslator:leave"), Map.entry("redeem", "jarvistranslator:redeem"),
        Map.entry("jarvis", "jarvistranslator:jarvistranslator"),
        Map.entry("faction", "dunerealmsgui:house"), Map.entry("house", "dunerealmsgui:house"),
        Map.entry("start", "dunerealmsgui:start"), Map.entry("mentat", "dunerealmsgui:mentat"),
        Map.entry("exchange", "dunerealmsgui:exchange"), Map.entry("spice", "dunerealmsgui:spice"),
        Map.entry("sell", "dunerealmsgui:sellall"), Map.entry("sellall", "dunerealmsgui:sellall"),
        Map.entry("clan", "dunerealmsgui:clan"),
        Map.entry("company", "dunerealmsgui:company"), Map.entry("office", "dunerealmsgui:polgui"),
        Map.entry("scoreboard", "dunerealmsgui:drscoreboard"), Map.entry("menu", "dunerealmsgui:drgui"),
        Map.entry("guildtravel", "dunerealmsgui:guildtravel"), Map.entry("warmuster", "dunerealmsgui:warmuster"),
        Map.entry("rosterkey", "dunerealmsgui:rosterkey"), Map.entry("lobby", "dunelobby:lobby"),
        Map.entry("lobbyadmin", "dunelobby:dunelobby"), Map.entry("npc", "dunenpc:dunenpc"),
        Map.entry("protect", "duneprotect:duneprotect"), Map.entry("ban", "duneban:duneban"),
        Map.entry("unban", "duneban:duneunban"));

    private static final List<String> CORE = List.of("admin", "adminitem", "summon", "choose",
        "smuggle", "bounty", "npcadmin", "elytra", "kit", "politics", "trust", "water",
        "gui", "guireload", "menuitem", "serverjobs", "job", "guildnpc", "givespice");
    private static final List<String> ESSENTIALS = List.of("balance", "travel", "help");
    private static final List<String> ESSENTIALS_ADMIN = List.of("solari", "teleport", "spicebloom");
    private static final List<String> CLAN_ACTIONS = List.of("invite", "accept", "join", "leave");
    private static final List<String> STAFF = List.of("admin", "adminitem", "summon", "npcadmin",
        "guireload", "guildnpc", "givespice", "lobbyadmin", "npc", "protect", "ban", "unban",
        "jarvis", "box", "condense", "fix");

    private final DuneEss plugin;

    private record Route(String target, String[] args, String label) {}

    static void register(DuneEss plugin) {
        var router = new DuneCommands(plugin);
        var command = Objects.requireNonNull(plugin.getCommand("dune"));
        command.setExecutor(router);
        command.setTabCompleter(router);
    }

    private DuneCommands(DuneEss plugin) { this.plugin = plugin; }

    private static Route route(String[] args) {
        String root = args[0].toLowerCase(Locale.ROOT);
        if (root.equals("clan") && args.length > 1 && CLAN_ACTIONS.contains(args[1].toLowerCase(Locale.ROOT))) {
            return new Route(ROUTES.get(args[1].toLowerCase(Locale.ROOT)), Arrays.copyOfRange(args, 2, args.length), "dune clan " + args[1]);
        }
        if (ESSENTIALS.contains(root) || (root.equals("admin") && args.length > 1
            && ESSENTIALS_ADMIN.contains(args[1].toLowerCase(Locale.ROOT)))) {
            return new Route("duneess:duneess", args, "dune");
        }
        if (CORE.contains(root)) return new Route("dunecore:dune", args, "dune");
        String target = ROUTES.get(root);
        return target == null ? null : new Route(target, Arrays.copyOfRange(args, 1, args.length), "dune " + root);
    }

    private PluginCommand target(Route route) {
        if (route == null) return null;
        PluginCommand target = plugin.getServer().getPluginCommand(route.target());
        return target != null && target.getPlugin().isEnabled() ? target : null;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("help"))) {
            help(sender);
            return true;
        }
        Route route = route(args);
        if (route == null) {
            sender.sendMessage("Unknown Dune command. Use /dune help.");
            return true;
        }
        PluginCommand target = target(route);
        if (target == null) {
            sender.sendMessage("This Dune command is unavailable on this server.");
            return true;
        }
        target.execute(sender, route.label(), route.args());
        return true;
    }

    private boolean available(CommandSender sender, String name) {
        PluginCommand target = target(route(new String[]{name}));
        return target != null && target.testPermissionSilent(sender);
    }

    private void help(CommandSender sender) {
        sender.sendMessage("DuneRealms commands · /dune <action>");
        if (available(sender, "pay")) sender.sendMessage("/dune pay <player> <amount> <description>");
        if (available(sender, "invite")) sender.sendMessage("/dune clan invite <player> · /dune clan join [tag] · /dune clan leave");
        helpLine(sender, "Homes and travel", "home", "sethome", "homes", "delhome", "spawn", "tpa", "tpaccept", "tpdeny", "travel", "lobby");
        helpLine(sender, "Clans and House", "clan", "invite", "accept", "join", "leave", "company", "faction", "mentat", "office");
        helpLine(sender, "Bank and trade", "pay", "balance", "exchange", "spice", "sellall");
        helpLine(sender, "Quests and wars", "start", "bounty", "warmuster", "rosterkey", "scoreboard", "menu");
        helpLine(sender, "Account and services", "link", "redeem", "communitycode", "guildtravel", "essentials", "server");
        helpLine(sender, "Arrakis and politics", "smuggle", "elytra", "kit", "politics", "trust", "water", "job", "serverjobs");
        if (sender.hasPermission("dune.admin")) helpLine(sender, "Staff", STAFF.toArray(String[]::new));
    }

    private void helpLine(CommandSender sender, String name, String... commands) {
        var visible = Arrays.stream(commands).filter(action -> available(sender, action)).toList();
        if (!visible.isEmpty()) sender.sendMessage(name + " · " + String.join(", ", visible));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length <= 1) {
            String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            return java.util.stream.Stream.concat(java.util.stream.Stream.of("help"),
                java.util.stream.Stream.concat(ROUTES.keySet().stream(), java.util.stream.Stream.concat(CORE.stream(), ESSENTIALS.stream())))
                .distinct().filter(name -> name.startsWith(prefix))
                .filter(name -> !STAFF.contains(name) || sender.hasPermission("dune.admin"))
                .filter(name -> name.equals("help") || available(sender, name)).sorted().toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("clan")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return CLAN_ACTIONS.stream().filter(action -> action.startsWith(prefix) && available(sender, action)).toList();
        }
        Route route = route(args);
        PluginCommand target = target(route);
        if (target == null || !target.testPermissionSilent(sender)) return List.of();
        return target.tabComplete(sender, route.label(), route.args());
    }
}
