package net.citizensnpcs.api.npc;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
public interface NPCRegistry extends Iterable<NPC> {
    NPC createNPC(EntityType type, String name);
    NPC getNPC(Entity entity);
    void saveToStore();
}
