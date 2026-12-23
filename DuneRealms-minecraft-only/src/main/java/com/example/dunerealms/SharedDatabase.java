
package com.example.dunerealms;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.sql.*;
import java.util.*;
import java.util.Base64;

/** PostgreSQL-backed network player state and shared politics state. */
public final class SharedDatabase implements AutoCloseable {
    private final JavaPlugin plugin;
    private final String url, user, password;
    // Main-thread only. A dedicated connection owns the advisory lock until quit.
    private final Map<UUID, Connection> sessions = new HashMap<>();
    private record BuilderLease(UUID token, Connection connection) {}
    private final Map<UUID, BuilderLease> builderLeases = new HashMap<>();

    public SharedDatabase(JavaPlugin plugin) throws SQLException {
        this.plugin = plugin;
        url = plugin.getConfig().getString("database.jdbc-url", "");
        user = plugin.getConfig().getString("database.username", "");
        password = plugin.getConfig().getString("database.password", "");

        if (url.isBlank()) {
            throw new SQLException("database.jdbc-url is required");
        }

        try (Connection c = connect(); Statement s = c.createStatement()) {
            c.setAutoCommit(false);
            s.execute("SELECT pg_advisory_xact_lock(1146441285)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_players (uuid UUID PRIMARY KEY, faction TEXT NOT NULL DEFAULT '', solaris INTEGER NOT NULL DEFAULT 0, inventory TEXT)");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS inventory_view JSONB");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS inventory_updated_at TIMESTAMPTZ");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS experience_level INTEGER");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS experience_progress REAL");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS total_experience INTEGER");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS held_slot INTEGER");
            s.executeUpdate("ALTER TABLE dune_players ADD COLUMN IF NOT EXISTS session_open BOOLEAN NOT NULL DEFAULT FALSE");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_war_medal_xp (key_id UUID PRIMARY KEY,player_uuid UUID NOT NULL,amount INTEGER NOT NULL,credited_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_politics (id INTEGER PRIMARY KEY, yaml TEXT NOT NULL)");
            s.executeUpdate("INSERT INTO dune_politics (id,yaml) VALUES (1,'') ON CONFLICT (id) DO NOTHING");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_arrakis_permits (player UUID PRIMARY KEY, expires_at BIGINT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_bounties (target UUID PRIMARY KEY, world TEXT NOT NULL, reward INTEGER NOT NULL, claimed BOOLEAN NOT NULL DEFAULT FALSE, hunter UUID)");
            c.commit();
        }
        HydrationProfiles.initialize(this);
    }

    public Connection connect() throws SQLException {
        try { Class.forName("org.postgresql.Driver"); }
        catch (ClassNotFoundException ex) { throw new SQLException("PostgreSQL driver unavailable", ex); }
        Properties properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "5");
        properties.setProperty("socketTimeout", "10");
        properties.setProperty("tcpKeepAlive", "true");
        properties.setProperty("ApplicationName", "DuneRealms-Core");
        return DriverManager.getConnection(url, properties);
    }

    public boolean isLoaded(UUID id) { return sessions.containsKey(id); }

    public void loadPlayer(Player p, Map<UUID, String> factions) throws Exception {
        UUID id = p.getUniqueId();
        if (sessions.containsKey(id)) throw new SQLException("Profile already loaded on this backend");
        Connection c = connect();
        boolean retained = false;
        try {
            try (PreparedStatement lock = c.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
                lock.setLong(1, id.getMostSignificantBits() ^ id.getLeastSignificantBits());
                try (ResultSet r = lock.executeQuery()) {
                    if (!r.next() || !r.getBoolean(1))
                        throw new SQLException("Profile is still active on another backend; reconnect shortly");
                }
            }
            try (PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO dune_players(uuid,faction) VALUES (?,?) ON CONFLICT DO NOTHING")) {
                ins.setObject(1, id);
                ins.setString(2, factions.getOrDefault(id, ""));
                ins.executeUpdate();
            }
            ItemStack[] inventory = null;
            String faction;
            Integer level, total, slot;
            Float progress;
            try (PreparedStatement q = c.prepareStatement(
                    "SELECT faction,inventory,experience_level,experience_progress,total_experience,held_slot,session_open,hydration,hydration_reserve,rest_ticks FROM dune_players WHERE uuid=?")) {
                q.setObject(1, id);
                try (ResultSet r = q.executeQuery()) {
                    if (!r.next()) throw new SQLException("Missing network profile");
                    if (r.getBoolean("session_open"))
                        throw new SQLException("Unclean previous session; administrator recovery required");
                    HydrationProfiles.load(p,r);
                    faction = r.getString("faction");
                    String blob = r.getString("inventory");
                    if (blob != null && !blob.isBlank()) inventory = decode(blob);
                    level = (Integer) r.getObject("experience_level");
                    progress = (Float) r.getObject("experience_progress");
                    total = (Integer) r.getObject("total_experience");
                    slot = (Integer) r.getObject("held_slot");
                }
            }
            // Decode and validate everything before changing the player or marking a session open.
            if (inventory != null && inventory.length != p.getInventory().getContents().length)
                throw new IOException("Network inventory has an unexpected slot count");
            if ((level != null && level < 0) || (total != null && total < 0)
                    || (progress != null && (!Float.isFinite(progress) || progress < 0 || progress >= 1))
                    || (slot != null && (slot < 0 || slot > 8)))
                throw new IOException("Network experience or selected slot is invalid");
            try (PreparedStatement q = c.prepareStatement("UPDATE dune_players SET session_open=TRUE WHERE uuid=?")) {
                q.setObject(1, id);
                q.executeUpdate();
            }
            // Keep the durable marker if any application step fails: do not overwrite the profile.
            if (inventory != null) p.getInventory().setContents(inventory);
            if (level != null) p.setLevel(level);
            if (progress != null) p.setExp(progress);
            if (total != null) p.setTotalExperience(total);
            if (slot != null) p.getInventory().setHeldItemSlot(slot);
            factions.put(id, faction);
            sessions.put(id, c);
            retained = true;
        } finally {
            if (!retained) c.close();
        }
    }

    /** Durably checkpoint the survival profile before any Builder inventory changes. */
    public UUID freezeBuilderProfile(Player player, Map<UUID, String> factions) throws Exception {
        UUID id = player.getUniqueId();
        Connection connection = sessions.get(id);
        if (connection == null || connection.isClosed() || !connection.getAutoCommit() || builderLeases.containsKey(id)) {
            throw new SQLException("An owned, unfrozen shared profile is required");
        }
        player.closeInventory();
        writePlayer(player, factions, false);
        UUID token = UUID.randomUUID();
        builderLeases.put(id, new BuilderLease(token, connection));
        return token;
    }

    /** Read the committed survival checkpoint using the same profile-owning connection. */
    public void thawBuilderProfile(Player player, UUID token) throws Exception {
        UUID id = player.getUniqueId();
        BuilderLease lease = builderLeases.get(id);
        Connection connection = sessions.get(id);
        if (lease == null || !lease.token().equals(token) || lease.connection() != connection
                || connection.isClosed() || !connection.getAutoCommit()) {
            throw new SQLException("The Builder checkpoint no longer belongs to this session");
        }
        ItemStack[] inventory;
        int level, total, slot;
        float progress;
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT inventory,experience_level,experience_progress,total_experience,held_slot FROM dune_players WHERE uuid=? AND session_open=TRUE")) {
            bindBuilderUuid(query, connection, id);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Committed Builder checkpoint is missing");
                inventory = decode(row.getString("inventory"));
                level = row.getInt("experience_level");
                progress = row.getFloat("experience_progress");
                total = row.getInt("total_experience");
                slot = row.getInt("held_slot");
            }
        }
        if (inventory.length != player.getInventory().getContents().length || level < 0 || total < 0
                || !Float.isFinite(progress) || progress < 0 || progress >= 1 || slot < 0 || slot > 8) {
            throw new IOException("Invalid committed Builder checkpoint");
        }
        player.getInventory().setContents(inventory);
        player.setLevel(level);
        player.setExp(progress);
        player.setTotalExperience(total);
        player.getInventory().setHeldItemSlot(slot);
        builderLeases.remove(id);
    }

    private static void bindBuilderUuid(PreparedStatement query, Connection connection, UUID id) throws SQLException {
        if (connection.getMetaData().getDatabaseProductName().equalsIgnoreCase("PostgreSQL")) query.setObject(1, id);
        else query.setString(1, id.toString());
    }

    private boolean preserveFrozenBuilderProfile(Player player, Connection connection, boolean release) throws SQLException {
        UUID id = player.getUniqueId();
        BuilderLease lease = builderLeases.get(id);
        if (lease == null) return false;
        if (lease.connection() != connection || connection.isClosed() || !connection.getAutoCommit()) {
            throw new SQLException("The Builder profile connection is no longer owned");
        }
        if (release) {
            // The survival checkpoint is already durable. Never serialize creative inventory on quit.
            try (PreparedStatement query = connection.prepareStatement(
                    "UPDATE dune_players SET session_open=FALSE WHERE uuid=? AND session_open=TRUE")) {
                bindBuilderUuid(query, connection, id);
                if (query.executeUpdate() != 1) throw new SQLException("Could not close the Builder profile checkpoint");
            }
        }
        return true;
    }

    private void requireUnfrozenBuilderProfile(Player player) throws SQLException {
        if (builderLeases.containsKey(player.getUniqueId())) {
            throw new SQLException("Inventory transactions are unavailable in Builder");
        }
    }

    private void forgetBuilderProfile(Player player) {
        builderLeases.remove(player.getUniqueId());
    }

    public void savePlayer(Player p, Map<UUID, String> factions) throws Exception {
        writePlayer(p, factions, false);
    }

    /** Write and clear the durable marker before releasing the lock for the next backend. */
    public void releasePlayer(Player p, Map<UUID, String> factions) throws Exception {
        if (!isLoaded(p.getUniqueId())) return; // A failed load must never save stale local items.
        try {
            p.closeInventory(); // Return cursor and crafting items before the final snapshot.
            writePlayer(p, factions, true);
        } finally {
            forgetBuilderProfile(p);
            HydrationProfiles.forget(p);
            Connection c = sessions.remove(p.getUniqueId());
            if (c != null) c.close();
        }
    }

    private void writePlayer(Player p, Map<UUID, String> factions, boolean release) throws Exception {
        Connection c = sessions.get(p.getUniqueId());
        if (c == null || preserveFrozenBuilderProfile(p, c, release)) return;
        // Never reconnect here: a replacement connection would not own the session lock.
        String inventory = encode(p.getInventory().getContents());
        try (PreparedStatement q = c.prepareStatement(
                "UPDATE dune_players SET faction=?,inventory=?,experience_level=?,experience_progress=?,total_experience=?,held_slot=?,session_open=?,inventory_view=?::jsonb,inventory_updated_at=CURRENT_TIMESTAMP,hydration=?,hydration_reserve=?,rest_ticks=? WHERE uuid=?")) {
            q.setString(1, factions.getOrDefault(p.getUniqueId(), ""));
            q.setString(2, inventory);
            q.setInt(3, p.getLevel());
            q.setFloat(4, p.getExp());
            q.setInt(5, p.getTotalExperience());
            q.setInt(6, p.getInventory().getHeldItemSlot());
            q.setBoolean(7, !release);
            q.setString(8, InventoryWebSnapshot.capture(p));
            q.setObject(9, p.getUniqueId());
            HydrationProfiles.bind(q,p);
            if (q.executeUpdate() != 1) throw new SQLException("Network profile disappeared during save");
        } catch (SQLException ex) {
            try {
                org.bukkit.configuration.file.YamlConfiguration recovery = new org.bukkit.configuration.file.YamlConfiguration();
                recovery.set("uuid", p.getUniqueId().toString());
                recovery.set("captured-at", java.time.Instant.now().toString());
                recovery.set("faction", factions.getOrDefault(p.getUniqueId(), ""));
                recovery.set("inventory", inventory);
                recovery.set("experience-level", p.getLevel());
                recovery.set("experience-progress", p.getExp());
                recovery.set("total-experience", p.getTotalExperience());
                recovery.set("held-slot", p.getInventory().getHeldItemSlot());
                File folder = new File(plugin.getDataFolder(), "inventory-recovery");
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create recovery directory");
                recovery.save(new File(folder, p.getUniqueId() + "-" + System.nanoTime() + ".yml"));
            } catch (IOException recoveryError) { ex.addSuppressed(recoveryError); }
            throw ex;
        }
    }

    /** Exchange SQL and the resulting authoritative inventory checkpoint commit together. */
    public void transaction(Player p, Map<UUID, String> factions, java.util.function.Consumer<Connection> operation) throws Exception {
        Connection c = sessions.get(p.getUniqueId());
        if (c == null) throw new SQLException("A loaded shared network profile is required to trade");
        requireUnfrozenBuilderProfile(p);
        ItemStack[] before = Arrays.stream(p.getInventory().getContents())
                .map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        int priorLevel=p.getLevel(),priorTotal=p.getTotalExperience();float priorProgress=p.getExp();
        boolean committing = false;
        c.setAutoCommit(false);
        try {
            operation.accept(c);
            writePlayer(p, factions, false);
            committing = true;
            c.commit();
        } catch (Exception ex) {
            boolean recovered = false;
            if (!committing) try {
                c.rollback();
                p.getInventory().setContents(before);p.setLevel(priorLevel);p.setExp(priorProgress);p.setTotalExperience(priorTotal);
                recovered = true;
            } catch (Exception rollback) { ex.addSuppressed(rollback); }
            if (!recovered) {
                // Unknown commit result: never perform an ordinary quit save over the evidence.
                sessions.remove(p.getUniqueId());
                try { c.close(); } catch (SQLException close) { ex.addSuppressed(close); }
                p.kickPlayer("Exchange storage interrupted. An administrator must review your network profile.");
            }
            throw ex;
        } finally {
            if (sessions.containsKey(p.getUniqueId())) c.setAutoCommit(true);
        }
    }

    public void creditWarMedal(Player player,Map<UUID,String> factions,UUID key,int amount)throws Exception {
        if(amount<1||amount>1800)throw new IllegalArgumentException("Invalid medal XP amount");
        transaction(player,factions,c->{try(PreparedStatement insert=c.prepareStatement("INSERT INTO dune_war_medal_xp(key_id,player_uuid,amount) VALUES(?,?,?) ON CONFLICT DO NOTHING")){insert.setObject(1,key);insert.setObject(2,player.getUniqueId());insert.setInt(3,amount);if(insert.executeUpdate()==1){player.giveExp(amount);return;}}catch(SQLException e){throw new IllegalStateException(e);}try(PreparedStatement read=c.prepareStatement("SELECT player_uuid,amount FROM dune_war_medal_xp WHERE key_id=?")){read.setObject(1,key);try(ResultSet r=read.executeQuery()){if(!r.next()||!player.getUniqueId().equals(r.getObject("player_uuid"))||r.getInt("amount")!=amount)throw new IllegalStateException("War medal receipt conflict");}}catch(SQLException e){throw new IllegalStateException(e);}});
    }
    @Override public void close() {
        for (Connection c : sessions.values()) try { c.close(); }
        catch (SQLException ex) { plugin.getLogger().warning("Profile connection close failed: " + ex.getMessage()); }
        sessions.clear();
        builderLeases.clear();
    }

    public String loadPolitics() throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "SELECT yaml FROM dune_politics WHERE id=1");
             ResultSet r = q.executeQuery()) {
            return r.next() ? r.getString(1) : "";
        }
    }

    public void savePolitics(String yaml) throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "UPDATE dune_politics SET yaml=? WHERE id=1")) {
            q.setString(1, yaml);
            q.executeUpdate();
        }
    }

    /** Short-lived, single-use authorization for an Emperor-approved arrival. */
    public void issueArrakisPermit(UUID player, long expiresAt)
            throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "INSERT INTO dune_arrakis_permits(player,expires_at) "
                     + "VALUES (?,?) ON CONFLICT(player) "
                     + "DO UPDATE SET expires_at=EXCLUDED.expires_at")) {
            q.setObject(1, player);
            q.setLong(2, expiresAt);
            q.executeUpdate();
        }
    }

    public boolean consumeArrakisPermit(UUID player) throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "DELETE FROM dune_arrakis_permits "
                     + "WHERE player=? AND expires_at>? RETURNING player")) {
            q.setObject(1, player);
            q.setLong(2, System.currentTimeMillis());

            try (ResultSet r = q.executeQuery()) {
                return r.next();
            }
        }
    }

    public void issueBounty(UUID target, String world, int reward)
            throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "INSERT INTO dune_bounties(target,world,reward,claimed,hunter) "
                     + "VALUES(?,?,?,FALSE,NULL) ON CONFLICT(target) "
                     + "DO UPDATE SET world=EXCLUDED.world,"
                     + "reward=EXCLUDED.reward,claimed=FALSE,hunter=NULL")) {
            q.setObject(1, target);
            q.setString(2, world);
            q.setInt(3, reward);
            q.executeUpdate();
        }
    }

    public int claimBounty(UUID target, UUID hunter) throws SQLException {
        try (Connection c = connect();
             PreparedStatement q = c.prepareStatement(
                     "UPDATE dune_bounties SET claimed=TRUE,hunter=? "
                     + "WHERE target=? AND claimed=FALSE RETURNING reward")) {
            q.setObject(1, hunter);
            q.setObject(2, target);

            try (ResultSet r = q.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    private String encode(ItemStack[] items) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        try (BukkitObjectOutputStream out =
                     new BukkitObjectOutputStream(bytes)) {
            out.writeInt(items.length);

            for (ItemStack item : items) {
                out.writeObject(item);
            }
        }

        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private ItemStack[] decode(String str) throws Exception {
        byte[] data = Base64.getDecoder().decode(str);

        try (BukkitObjectInputStream in =
                     new BukkitObjectInputStream(
                             new ByteArrayInputStream(data))) {
            int n = in.readInt();

            if (n < 0 || n > 54) {
                throw new IOException("Invalid inventory length");
            }

            ItemStack[] items = new ItemStack[n];

            for (int i = 0; i < n; i++) {
                items[i] = (ItemStack) in.readObject();
            }

            return items;
        }
    }
}
