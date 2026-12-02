package com.dunerealms.jarvis;

/** The central-key projection worker. Either the legacy Towny/Medieval Factions worker or the DuneGroups worker. */
interface NativeKeys extends AutoCloseable {
 String status();
 void request();
 @Override void close();
}
