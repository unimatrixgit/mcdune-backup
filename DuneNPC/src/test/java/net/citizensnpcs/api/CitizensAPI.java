package net.citizensnpcs.api;
/** Test-only API boundary; never included in the plugin JAR. */
public final class CitizensAPI {
    public static net.citizensnpcs.api.npc.NPCRegistry registry;
    public static net.citizensnpcs.api.npc.NPCRegistry getNPCRegistry() { return registry; }
}
