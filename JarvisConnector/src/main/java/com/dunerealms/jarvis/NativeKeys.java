package com.dunerealms.jarvis;

/** The central-key projection worker: the legacy Towny/Medieval Factions worker or the DuneGroups worker. */
interface NativeKeys extends AutoCloseable {
 String status();
 void request();
 /** Clan lookups backed by the central projection, or null when this worker has none (legacy). */
 default ClanDirectory clans(){return null;}
 @Override void close();
}
