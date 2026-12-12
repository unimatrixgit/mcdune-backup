package com.example.dunerealms;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SharedDatabaseTest {
    @TempDir Path temp;
    private Driver driver;
    private Connection owner;
    private PreparedStatement lock, row, update;
    private ResultSet lockResult, profile;
    private SharedDatabase db;
    private Player player;
    private PlayerInventory inventory;
    private Inventory ender;
    private final UUID id = UUID.randomUUID();
    private final Map<UUID, String> factions = new HashMap<>();

    @BeforeEach void prepare() throws Exception {
        Connection schema = mock(Connection.class);
        when(schema.createStatement()).thenReturn(mock(Statement.class));
        PreparedStatement hydrationSchema=mock(PreparedStatement.class);
        ResultSet hydrationColumns=mock(ResultSet.class);
        ResultSetMetaData hydrationMeta=mock(ResultSetMetaData.class);
        when(schema.prepareStatement(anyString())).thenReturn(hydrationSchema);
        when(hydrationSchema.executeQuery()).thenReturn(hydrationColumns);
        when(hydrationColumns.getMetaData()).thenReturn(hydrationMeta);
        when(hydrationMeta.getColumnCount()).thenReturn(1);
        when(hydrationMeta.getColumnName(1)).thenReturn("hydration");
        when(schema.createStatement().executeQuery(anyString())).thenReturn(hydrationColumns);
        owner = mock(Connection.class);
        DatabaseMetaData ownerMeta=mock(DatabaseMetaData.class);
        when(ownerMeta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(owner.getMetaData()).thenReturn(ownerMeta);
        lock = mock(PreparedStatement.class);
        row = mock(PreparedStatement.class);
        update = mock(PreparedStatement.class);
        when(update.getConnection()).thenReturn(owner);
        lockResult = mock(ResultSet.class);
        profile = mock(ResultSet.class);
        when(owner.prepareStatement(anyString())).thenAnswer(call -> {
            String sql = call.getArgument(0);
            if (sql.contains("pg_try_advisory_lock")) return lock;
            if (sql.startsWith("SELECT faction")) return row;
            return update;
        });
        when(lock.executeQuery()).thenReturn(lockResult);
        when(lockResult.next()).thenReturn(true);
        when(lockResult.getBoolean(1)).thenReturn(true);
        when(row.executeQuery()).thenReturn(profile);
        when(profile.next()).thenReturn(true);
        when(profile.getString("faction")).thenReturn("fremen");
        when(profile.getDouble("hydration")).thenReturn(100.0);
        when(update.executeUpdate()).thenReturn(1);
        driver = mock(Driver.class);
        when(driver.acceptsURL("jdbc:dune-test:profiles")).thenReturn(true);
        when(driver.connect(eq("jdbc:dune-test:profiles"), any())).thenReturn(schema, schema, owner);
        DriverManager.registerDriver(driver);
        JavaPlugin plugin = mock(JavaPlugin.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("database.jdbc-url", "jdbc:dune-test:profiles");
        config.set("database.username", "dune");
        config.set("database.password", "test-only");
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getDataFolder()).thenReturn(temp.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        db = new SharedDatabase(plugin);
        player = mock(Player.class);
        inventory = mock(PlayerInventory.class);
        ender = mock(Inventory.class);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getEnderChest()).thenReturn(ender);
        when(inventory.getContents()).thenReturn(new ItemStack[41]);
        when(ender.getContents()).thenReturn(new ItemStack[27]);
        when(ender.getSize()).thenReturn(27);
    }

    @AfterEach void cleanup() throws Exception {
        db.close();
        HydrationProfiles.close();
        DriverManager.deregisterDriver(driver);
    }

    @Test void crossingServersPreservesInsomniaAndSavesVanillaSleepReset() throws Exception {
        when(profile.getObject("rest_ticks",Integer.class)).thenReturn(163289);
        db.loadPlayer(player,factions);
        verify(player).setStatistic(org.bukkit.Statistic.TIME_SINCE_REST,163289);
        when(player.getStatistic(org.bukkit.Statistic.TIME_SINCE_REST)).thenReturn(0);
        db.savePlayer(player,factions);
        verify(update).setInt(11,0);
    }

    @Test void freshSleepOverridesStaleLocalClock() throws Exception {
        when(profile.getObject("rest_ticks",Integer.class)).thenReturn(0);
        db.loadPlayer(player,factions);
        verify(player).setStatistic(org.bukkit.Statistic.TIME_SINCE_REST,0);
    }

    @Test void firstJoinRetainsLocalClock() throws Exception {
        db.loadPlayer(player,factions);
        verify(player,never()).setStatistic(eq(org.bukkit.Statistic.TIME_SINCE_REST),anyInt());
        when(player.getStatistic(org.bukkit.Statistic.TIME_SINCE_REST)).thenReturn(35571);
        db.savePlayer(player,factions);
        verify(update).setInt(11,35571);
    }

    @Test void hydrationIsLoadedAndSavedInsideTheOriginalOwnedAtomicCheckpoint() throws Exception {
        when(profile.getDouble("hydration")).thenReturn(37.25);
        when(profile.getDouble("hydration_reserve")).thenReturn(12.5);
        db.loadPlayer(player,factions);
        db.savePlayer(player,factions);
        verify(update).setDouble(9,37.25);
        verify(update).setDouble(10,12.5);
        verify(update).setObject(12,id);
        verify(owner).prepareStatement(contains("hydration=?,hydration_reserve=?,rest_ticks=? WHERE uuid=?"));
        verify(driver,times(3)).connect(eq("jdbc:dune-test:profiles"),any());
    }

    @Test void invalidHydrationRefusesProfileBeforeOpeningOrApplyingInventory() throws Exception {
        when(profile.getDouble("hydration")).thenReturn(Double.NaN);
        assertThrows(SQLException.class,()->db.loadPlayer(player,factions));
        verify(owner,never()).prepareStatement("UPDATE dune_players SET session_open=TRUE WHERE uuid=?");
        verify(inventory,never()).setContents(any());
    }

    @Test void invalidHydrationReserveRefusesProfileBeforeOpeningOrApplyingInventory() throws Exception {
        when(profile.getDouble("hydration_reserve")).thenReturn(101.0);
        assertThrows(SQLException.class,()->db.loadPlayer(player,factions));
        verify(owner,never()).prepareStatement("UPDATE dune_players SET session_open=TRUE WHERE uuid=?");
        verify(inventory,never()).setContents(any());
    }

    @Test void builderCheckpointRejectsCreativeWritesAndRestoresCommittedInventory() throws Exception {
        db.loadPlayer(player, factions);
        when(owner.getAutoCommit()).thenReturn(true);
        var meta = mock(DatabaseMetaData.class);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(owner.getMetaData()).thenReturn(meta);
        var encoded = org.mockito.ArgumentCaptor.forClass(String.class);
        UUID token = db.freezeBuilderProfile(player, factions);
        assertNotNull(token);
        verify(update, atLeastOnce()).setString(eq(2), encoded.capture());
        var checkpoint = encoded.getValue();
        assertNotNull(checkpoint);
        clearInvocations(update, inventory);
        db.savePlayer(player, factions);
        assertThrows(SQLException.class, () -> db.transaction(player, Map.of(), connection -> fail("creative transaction ran")));
        assertThrows(SQLException.class, () -> db.thawBuilderProfile(player, UUID.randomUUID()));
        verifyNoInteractions(update, inventory);
        when(update.executeQuery()).thenReturn(profile);
        when(profile.getString("inventory")).thenReturn(checkpoint);
        db.thawBuilderProfile(player, token);
        verify(inventory).setContents(any(ItemStack[].class));
        db.savePlayer(player, factions);
        verify(update).setString(eq(2), anyString());
    }

    @Test void quittingBuilderClosesOnlyTheDurableMarker() throws Exception {
        db.loadPlayer(player, factions);
        when(owner.getAutoCommit()).thenReturn(true);
        var meta = mock(DatabaseMetaData.class);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(owner.getMetaData()).thenReturn(meta);
        db.freezeBuilderProfile(player, factions);
        clearInvocations(owner, update, inventory);
        db.releasePlayer(player, factions);
        verify(owner).prepareStatement("UPDATE dune_players SET session_open=FALSE WHERE uuid=? AND session_open=TRUE");
        verify(update).setObject(1, id);
        verify(update, never()).setString(eq(2), anyString());
        verifyNoInteractions(inventory);
        assertFalse(db.isLoaded(id));
    }

    @Test void failedLockNeverLoadsOrSavesLocalItems() throws Exception {
        when(lockResult.getBoolean(1)).thenReturn(false);
        assertThrows(SQLException.class, () -> db.loadPlayer(player, factions));
        db.releasePlayer(player, factions);
        assertFalse(db.isLoaded(id));
        verify(owner).close();
        verify(row, never()).executeQuery();
        verify(update, never()).executeUpdate();
        verifyNoInteractions(inventory, ender);
    }

    @Test void dirtySessionRequiresRecoveryAndDoesNotOverwriteDatabase() throws Exception {
        when(profile.getBoolean("session_open")).thenReturn(true);
        assertThrows(SQLException.class, () -> db.loadPlayer(player, factions));
        clearInvocations(update);
        db.savePlayer(player, factions);
        db.releasePlayer(player, factions);
        verifyNoInteractions(update);
        verify(inventory, never()).setContents(any());
    }

    @Test void malformedInventoryFailsBeforeOpeningSessionOrApplyingItems() throws Exception {
        when(profile.getString("inventory")).thenReturn("not base64!");
        assertThrows(Exception.class, () -> db.loadPlayer(player, factions));
        verify(owner, never()).prepareStatement("UPDATE dune_players SET session_open=TRUE WHERE uuid=?");
        verify(inventory, never()).setContents(any());
        assertFalse(db.isLoaded(id));
    }

    @Test void autosaveUsesOwnedConnectionAndKeepsSessionOpenThenQuitReleases() throws Exception {
        db.loadPlayer(player, factions);
        assertEquals("fremen", factions.get(id));
        assertTrue(db.isLoaded(id));
        db.savePlayer(player, factions);
        verify(update).setBoolean(7, true);
        verify(owner, never()).close();
        db.releasePlayer(player, factions);
        verify(update).setBoolean(7, false);
        verify(owner).close();
        assertFalse(db.isLoaded(id));
        verify(driver, times(3)).connect(anyString(), any()); // Schema + hydration schema + one owned connection only.
    }

    @Test void duplicateLoadOnSameBackendCannotOverwriteSession() throws Exception {
        db.loadPlayer(player, factions);
        assertThrows(SQLException.class, () -> db.loadPlayer(player, factions));
        verify(driver, times(3)).connect(anyString(), any());
        verify(owner, never()).close();
    }

    @Test void savedInventoryAndExperienceReloadTogether() throws Exception {
        db.loadPlayer(player, factions);
        clearInvocations(update);
        when(player.getLevel()).thenReturn(23);
        when(player.getExp()).thenReturn(0.5f);
        when(player.getTotalExperience()).thenReturn(900);
        when(inventory.getHeldItemSlot()).thenReturn(7);
        db.savePlayer(player, factions);
        var inv = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(update).setString(eq(2), inv.capture());
        db.releasePlayer(player, factions);
        when(profile.getString("inventory")).thenReturn(inv.getValue());
        when(profile.getObject("experience_level")).thenReturn(23);
        when(profile.getObject("experience_progress")).thenReturn(0.5f);
        when(profile.getObject("total_experience")).thenReturn(900);
        when(profile.getObject("held_slot")).thenReturn(7);
        db.loadPlayer(player, factions);
        verify(inventory).setContents(new ItemStack[41]);
        verifyNoInteractions(ender);
        verify(player).setLevel(23);
        verify(player).setExp(0.5f);
        verify(player).setTotalExperience(900);
        verify(inventory).setHeldItemSlot(7);
    }

    @Test void warMedalCreditIsAtomicWithSharedProfileAndNeverRepeats() throws Exception {
        db.loadPlayer(player,factions);UUID key=UUID.randomUUID();var receipt=mock(PreparedStatement.class);var lookup=mock(PreparedStatement.class);var result=mock(ResultSet.class);
        when(owner.prepareStatement(startsWith("INSERT INTO dune_war_medal_xp"))).thenReturn(receipt);when(owner.prepareStatement(startsWith("SELECT player_uuid,amount FROM dune_war_medal_xp"))).thenReturn(lookup);
        when(receipt.executeUpdate()).thenReturn(1,0);when(lookup.executeQuery()).thenReturn(result);when(result.next()).thenReturn(true);when(result.getObject("player_uuid")).thenReturn(id);when(result.getInt("amount")).thenReturn(180);
        db.creditWarMedal(player,factions,key,180);db.creditWarMedal(player,factions,key,180);verify(player,times(1)).giveExp(180);verify(owner,times(2)).commit();
    }
    @Test void failedQuitSaveWritesRecoverySnapshotAndClosesOwnership() throws Exception {
        db.loadPlayer(player, factions);
        when(update.executeUpdate()).thenThrow(new SQLException("simulated outage"));
        assertThrows(SQLException.class, () -> db.releasePlayer(player, factions));
        assertFalse(db.isLoaded(id));
        verify(owner).close();
        try (var files = java.nio.file.Files.list(temp.resolve("inventory-recovery"))) {
            Path recovery = files.findFirst().orElseThrow();
            YamlConfiguration saved = YamlConfiguration.loadConfiguration(recovery.toFile());
            assertEquals(id.toString(), saved.getString("uuid"));
            assertNotNull(saved.getString("inventory"));
            assertNull(saved.getString("ender-chest"));
        }
    }
    @Test void tradeAndInventoryCheckpointCommitOnTheOwnedConnection() throws Exception {
        db.loadPlayer(player,factions);clearInvocations(update);
        db.transaction(player,factions,c->assertSame(owner,c));
        verify(update).executeUpdate();verify(owner).commit();verify(owner).setAutoCommit(true);
        assertTrue(db.isLoaded(id));verify(owner,never()).close();
    }
    @Test void failedTradeRollsBackAndRestoresInventoryWithoutReleasingOwnership() throws Exception {
        db.loadPlayer(player,factions);
        assertThrows(IllegalArgumentException.class,()->db.transaction(player,factions,c->{throw new IllegalArgumentException("sold out");}));
        verify(owner).rollback();verify(owner,never()).commit();
        verify(inventory).setContents(new ItemStack[41]);assertTrue(db.isLoaded(id));
    }
    @Test void uncertainCommitQuarantinesPlayerAndCannotPerformAQuitSave() throws Exception {
        db.loadPlayer(player,factions);doThrow(new SQLException("connection lost at commit")).when(owner).commit();
        assertThrows(SQLException.class,()->db.transaction(player,factions,c->{}));
        assertFalse(db.isLoaded(id));verify(owner).close();verify(player).kickPlayer(anyString());
        clearInvocations(update);db.releasePlayer(player,factions);verifyNoInteractions(update);
    }
}
