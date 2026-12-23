package net.citizensnpcs.api.npc;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
public interface NPC {
    MetadataStore data();
    Entity getEntity();
    void setProtected(boolean value);
    boolean isSpawned();
    boolean spawn(Location location);
    void destroy();
}
