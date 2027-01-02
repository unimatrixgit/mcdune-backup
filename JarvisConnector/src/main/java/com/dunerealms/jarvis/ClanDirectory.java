package com.dunerealms.jarvis;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;

/** What Imperial Raid needs to know about clans. Backed by the central projection, or by MedievalFactions in legacy mode. */
interface ClanDirectory {
 /** Central clan id of the player's clan, or null. */
 String clanOf(UUID player);
 /** Clan display name, or null when the id is unknown. */
 String name(String clanId);
 String idByName(String name);
 List<String> names();
 /** Registered Home Block position, or null when the clan has none or its world is not loaded. */
 Location home(String clanId);
 /** Claim revision of that Home Block, or -1 when the source does not carry one. */
 long homeRevision(String clanId);
}
