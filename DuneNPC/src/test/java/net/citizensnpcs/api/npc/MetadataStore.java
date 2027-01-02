package net.citizensnpcs.api.npc;
public interface MetadataStore {
    Object get(String key);
    void setPersistent(String key, Object value);
}
