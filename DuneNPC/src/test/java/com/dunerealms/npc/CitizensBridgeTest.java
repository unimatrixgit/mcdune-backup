package com.dunerealms.npc;

import java.util.*;
import java.lang.reflect.InvocationTargetException;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.persistence.*;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.*;
import net.citizensnpcs.api.npc.NPC;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CitizensBridgeTest {
    @Test void aPublishedButUnloadedRegistryCannotAcceptMutations() throws Exception {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var manager = mock(PluginManager.class);
            var citizens = mock(JavaPlugin.class);
            var replacement = mock(JavaPlugin.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            when(manager.getPlugin("Citizens")).thenReturn(citizens);
            when(citizens.isEnabled()).thenReturn(true);
            CitizensAPI.registry = mock(NPCRegistry.class);
            var loaded = CitizensBridge.class.getDeclaredField("loadedCitizens");
            loaded.setAccessible(true);
            try {
                assertFalse(CitizensBridge.ready());
                loaded.set(null, citizens);
                assertTrue(CitizensBridge.ready());
                when(manager.getPlugin("Citizens")).thenReturn(replacement);
                assertFalse(CitizensBridge.ready());
            } finally {
                loaded.set(null, null);
                CitizensAPI.registry = null;
            }
        }
    }

    @Test void fixedQuestRoleMatchesMetadataEvenWithLegacySmugglerMarker() throws Exception {
        var marker = new NamespacedKey("dunerealms", "quest_character");
        String stored = "dunecore\\:smuggler=b:1\n" + "dunerealms\\:quest_character=s:esmar_tuek\n";
        assertEquals(true, CitizensBridge.matchesMarker(stored, marker, "esmar_tuek"));
        assertEquals(false, CitizensBridge.matchesMarker(stored, marker, "staban_tuek"));
    }

    @Test void conversionPersistsExistingBackendMarkersBeforeRetiringOldBody() throws Exception {
        conversion(true);
    }

    @Test void blockedCitizensSpawnKeepsTheOriginalFunctionalNpc() throws Exception {
        conversion(false);
    }

    private void conversion(boolean spawn) throws Exception {
        try (var bukkit = mockStatic(Bukkit.class)) {
            PluginManager manager = mock(PluginManager.class);
            JavaPlugin citizens = mock(JavaPlugin.class), owner = mock(JavaPlugin.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            when(manager.getPlugin("Citizens")).thenReturn(citizens);
            when(citizens.isEnabled()).thenReturn(true);
            when(owner.getName()).thenReturn("DuneNPC");
            NPCRegistry registry = mock(NPCRegistry.class);
            NPC npc = mock(NPC.class);
            MetadataStore data = mock(MetadataStore.class);
            Map<String,Object> metadata = new HashMap<>();
            when(data.get(anyString())).thenAnswer(call -> metadata.get(call.getArgument(0)));
            doAnswer(call -> { metadata.put(call.getArgument(0),call.getArgument(1)); return null; }).when(data).setPersistent(anyString(),any());
            when(npc.data()).thenReturn(data);
            when(npc.spawn(any())).thenReturn(spawn);
            when(registry.iterator()).thenAnswer(call -> Collections.<NPC>emptyList().iterator());
            when(registry.createNPC(eq(EntityType.PLAYER),anyString())).thenReturn(npc);
            CitizensAPI.registry = registry;
            LivingEntity old = mock(LivingEntity.class), replacement = mock(LivingEntity.class);
            PersistentDataContainer oldData = mock(PersistentDataContainer.class), newData = mock(PersistentDataContainer.class);
            NamespacedKey role = new NamespacedKey("dunerealms","guild");
            when(old.getPersistentDataContainer()).thenReturn(oldData);
            when(oldData.has(role)).thenReturn(true);
            when(oldData.has(role,PersistentDataType.BYTE)).thenReturn(true);
            when(oldData.get(role,PersistentDataType.BYTE)).thenReturn((byte)1);
            when(oldData.getKeys()).thenReturn(Set.of(role));
            UUID original = UUID.randomUUID();
            when(old.getUniqueId()).thenReturn(original);
            World world = mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID());
            when(old.getWorld()).thenReturn(world);
            when(old.getLocation()).thenReturn(new Location(world,1,70,2));
            when(old.getCustomName()).thenReturn("Vaerkring Navigator");
            when(npc.getEntity()).thenReturn(replacement);
            when(replacement.isValid()).thenReturn(true);
            when(replacement.getPersistentDataContainer()).thenReturn(newData);
            var constructor = CitizensBridge.class.getDeclaredConstructor(JavaPlugin.class,Set.class);
            constructor.setAccessible(true);
            var bridge = constructor.newInstance(owner,Set.of(role));
            var convert = CitizensBridge.class.getDeclaredMethod("convert",LivingEntity.class,Object.class);
            convert.setAccessible(true);
            if (spawn) {
                convert.invoke(bridge,old,registry);
                verify(newData).set(role,PersistentDataType.BYTE,(byte)1);
                verify(newData).set(new NamespacedKey("dunerealms","original_npc_uuid"),PersistentDataType.STRING,original.toString());
                var order = inOrder(registry,old);
                order.verify(registry).saveToStore(); order.verify(old).remove();
                assertEquals(original.toString(),metadata.get("dr-original"));
            } else {
                assertThrows(InvocationTargetException.class,()->convert.invoke(bridge,old,registry));
                verify(old,never()).remove(); verify(npc).destroy();
            }
            CitizensAPI.registry = null;
        }
    }
}
