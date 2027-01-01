package com.example.dunerealms;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persistent machine stock. Call from the existing owned-profile transaction, never from a second connection. */
final class MachineLedger {
    private static final String STOCK = "dune_spice_machine_stock";
    private static final String DEPOSITS = "dune_spice_machine_deposits";

    enum Kind { HARVESTER, REFINERY }

    record ConfirmedClaim(Position position, String origin, String generation) {}

    record Position(UUID world, int x, int y, int z) {
        Position {
            if (world == null || Math.abs((long)x) > 30_000_000L || Math.abs((long)z) > 30_000_000L
                || y < -2048 || y > 2048) throw new IllegalArgumentException("Invalid machine position");
        }
    }

    record Stock(UUID id, UUID owner, Kind kind, MachineRules.Type type, Position home, long revision,
                 MachineRules.Cargo cargo, MachineRules.RefineryStock refinery) {
        Stock {
            if (id == null || owner == null || kind == null || type == null || home == null || revision < 0
                || cargo == null || refinery == null) throw new IllegalArgumentException("Invalid machine record");
            if (kind == Kind.HARVESTER && (refinery.raw() != 0 || refinery.refined() != 0 || refinery.water() != 0 || refinery.progress() != 0))
                throw new IllegalArgumentException("Harvester contains refinery stock");
            if (kind == Kind.REFINERY && (cargo.units() != 0 || cargo.harvested() != 0 || cargo.cap().used() != 0))
                throw new IllegalArgumentException("Refinery contains harvester cargo");
        }

        Stock advance(MachineRules.Cargo next) {
            return new Stock(id, owner, kind, type, home, Math.incrementExact(revision), next, refinery);
        }

        Stock advance(MachineRules.RefineryStock next) {
            return new Stock(id, owner, kind, type, home, Math.incrementExact(revision), cargo, next);
        }
    }

    private MachineLedger() {}

    /** Use the standard schema connection, outside any player inventory transaction. */
    static void migrate(Connection connection) throws SQLException {
        if (!connection.getAutoCommit()) throw new SQLException("Machine schema requires the startup migration connection");
        boolean postgres = postgres(connection);
        String engine = postgres ? "" : " ENGINE=InnoDB";
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + STOCK + " ("
                + "id CHAR(36) NOT NULL PRIMARY KEY, actor_uuid CHAR(36) NOT NULL, kind VARCHAR(16) NOT NULL,"
                + "machine_type VARCHAR(16) NOT NULL, world_uuid CHAR(36) NOT NULL, home_x INT NOT NULL,"
                + "home_y INT NOT NULL, home_z INT NOT NULL, revision BIGINT NOT NULL,"
                + "cargo INT NOT NULL, wear INT NOT NULL, hour_since BIGINT NOT NULL, hour_used INT NOT NULL,"
                + "raw_stock INT NOT NULL, refined_stock INT NOT NULL, water_stock INT NOT NULL, progress_ticks INT NOT NULL,"
                + (postgres ? "" : "INDEX dune_machine_actor_idx (actor_uuid), ")
                + "UNIQUE (world_uuid,home_x,home_y,home_z))" + engine);
            if (postgres) statement.executeUpdate("CREATE INDEX IF NOT EXISTS dune_machine_actor_idx ON " + STOCK + " (actor_uuid)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + DEPOSITS + " ("
                + "world_uuid CHAR(36) NOT NULL, block_x INT NOT NULL, block_y INT NOT NULL, block_z INT NOT NULL,"
                + "chunk_x INT NOT NULL, chunk_z INT NOT NULL, machine_uuid CHAR(36) NOT NULL,"
                + "actor_uuid CHAR(36) NOT NULL, native_origin VARCHAR(20) NOT NULL,"
                + "generation VARCHAR(36) NOT NULL, yield_units INT NOT NULL, confirmed BIGINT NOT NULL,"
                + (postgres ? "" : "INDEX dune_machine_deposit_chunk_idx (world_uuid,chunk_x,chunk_z), ")
                + "PRIMARY KEY (world_uuid,block_x,block_y,block_z,generation))" + engine);
            if (postgres) statement.executeUpdate("CREATE INDEX IF NOT EXISTS dune_machine_deposit_chunk_idx ON "
                + DEPOSITS + " (world_uuid,chunk_x,chunk_z)");
        }
    }

    static void create(Connection connection, Stock stock) throws SQLException {
        if (stock.revision() != 0) throw new IllegalArgumentException("Initial machine version must be zero");
        try (var statement = prepare(connection, "INSERT INTO " + STOCK
                + " (id,actor_uuid,kind,machine_type,world_uuid,home_x,home_y,home_z,revision,cargo,wear,hour_since,hour_used,"
                + "raw_stock,refined_stock,water_stock,progress_ticks) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            statement.setString(1, stock.id().toString());
            statement.setString(2, stock.owner().toString());
            statement.setString(3, stock.kind().name());
            statement.setString(4, stock.type().name());
            bindPosition(statement, 5, stock.home());
            statement.setLong(9, stock.revision());
            bindContents(statement, 10, stock);
            if (statement.executeUpdate() != 1) throw new SQLException("Machine creation failed");
        }
    }

    static Stock lock(Connection connection, UUID id, UUID owner) throws SQLException {
        try (var statement = prepare(connection, "SELECT * FROM " + STOCK + " WHERE id=? AND actor_uuid=? FOR UPDATE")) {
            statement.setString(1, id.toString());
            statement.setString(2, owner.toString());
            try (var row = statement.executeQuery()) {
                if (!row.next()) return null;
                Position home = new Position(UUID.fromString(row.getString("world_uuid")), row.getInt("home_x"),
                    row.getInt("home_y"), row.getInt("home_z"));
                var cap = new MachineRules.HourlyCap(row.getLong("hour_since"), row.getInt("hour_used"));
                var cargo = new MachineRules.Cargo(row.getInt("cargo"), row.getInt("wear"), cap);
                var refinery = new MachineRules.RefineryStock(row.getInt("raw_stock"), row.getInt("refined_stock"),
                    row.getInt("water_stock"), row.getInt("progress_ticks"));
                return new Stock(id, owner, Kind.valueOf(row.getString("kind")), MachineRules.Type.valueOf(row.getString("machine_type")),
                    home, row.getLong("revision"), cargo, refinery);
            }
        }
    }

    static void write(Connection connection, Stock before, Stock after) throws SQLException {
        if (!before.id().equals(after.id()) || !before.owner().equals(after.owner()) || before.kind() != after.kind()
            || before.type() != after.type() || !before.home().equals(after.home())
            || after.revision() != Math.incrementExact(before.revision())) throw new IllegalArgumentException("Invalid machine transition");
        try (var statement = prepare(connection, "UPDATE " + STOCK
                + " SET cargo=?,wear=?,hour_since=?,hour_used=?,raw_stock=?,refined_stock=?,water_stock=?,progress_ticks=?,revision=?"
                + " WHERE id=? AND actor_uuid=? AND revision=?")) {
            bindContents(statement, 1, after);
            statement.setLong(9, after.revision());
            statement.setString(10, before.id().toString());
            statement.setString(11, before.owner().toString());
            statement.setLong(12, before.revision());
            if (statement.executeUpdate() != 1) throw new SQLException("Machine state changed; retry");
        }
    }

    /** One automated withdrawal per native deposit generation and coordinate, even after a crash or a machine move. */
    static boolean claimDeposit(Connection connection, Stock stock, Position deposit, String nativeOrigin, String generation, int units,
                                long happenedAt) throws SQLException {
        if (stock.kind() != Kind.HARVESTER || !stock.home().world().equals(deposit.world())
            || (!nativeOrigin.equals("arrakis") && !nativeOrigin.equals("salusa_secundus"))
            || !MachineRules.allowedIn(stock.type(), nativeOrigin, "arrakis", "salusa_secundus")
            || !MachineDepositGeneration.valid(generation) || units < 1 || units > 2 || happenedAt < 0) throw new IllegalArgumentException("Invalid native machine deposit");
        boolean postgres = postgres(connection);
        String ignoreDuplicate = postgres ? " ON CONFLICT (world_uuid,block_x,block_y,block_z,generation) DO NOTHING" : "";
        try (var statement = prepare(connection, "INSERT INTO " + DEPOSITS
                + " (world_uuid,block_x,block_y,block_z,chunk_x,chunk_z,machine_uuid,actor_uuid,native_origin,generation,yield_units,confirmed) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)" + ignoreDuplicate)) {
            bindPosition(statement, 1, deposit);
            statement.setInt(5, deposit.x() >> 4);
            statement.setInt(6, deposit.z() >> 4);
            statement.setString(7, stock.id().toString());
            statement.setString(8, stock.owner().toString());
            statement.setString(9, nativeOrigin);
            statement.setString(10, generation);
            statement.setInt(11, units);
            statement.setLong(12, happenedAt);
            return statement.executeUpdate() == 1;
        } catch (SQLException failure) {
            if (!postgres && failure.getErrorCode() == 1062 && "23000".equals(failure.getSQLState())) return false;
            throw failure;
        }
    }

    /** Read the journal on an isolated read connection, off the Bukkit thread. */
    static List<ConfirmedClaim> confirmedInChunk(Connection connection, UUID world, int chunkX, int chunkZ) throws SQLException {
        final int max = 4096;
        try (var query = connection.prepareStatement("SELECT block_x,block_y,block_z,native_origin,generation FROM " + DEPOSITS
            + " WHERE world_uuid=? AND chunk_x=? AND chunk_z=?")) {
            query.setQueryTimeout(5);
            query.setMaxRows(max + 1);
            query.setString(1, world.toString());
            query.setInt(2, chunkX);
            query.setInt(3, chunkZ);
            try (var rows = query.executeQuery()) {
                var claims = new ArrayList<ConfirmedClaim>();
                while (rows.next()) {
                    if (claims.size() == max) throw new SQLException("Machine deposit journal exceeds safe chunk recovery limit");
                    var position = new Position(world, rows.getInt(1), rows.getInt(2), rows.getInt(3));
                    if (position.x() >> 4 != chunkX || position.z() >> 4 != chunkZ)
                        throw new SQLException("Machine deposit journal chunk identity mismatch");
                    String origin = rows.getString(4);
                    if (!origin.equals("arrakis") && !origin.equals("salusa_secundus"))
                        throw new SQLException("Machine deposit journal origin mismatch");
                    String generation = rows.getString(5);
                    if (!MachineDepositGeneration.valid(generation)) throw new SQLException("Machine deposit generation is invalid");
                    claims.add(new ConfirmedClaim(position, origin, generation));
                }
                return List.copyOf(claims);
            }
        }
    }
    static void removeEmpty(Connection connection, Stock stock) throws SQLException {
        if (stock.cargo().units() != 0 || stock.refinery().raw() != 0 || stock.refinery().refined() != 0 || stock.refinery().water() != 0)
            throw new IllegalArgumentException("Recover stored contents first");
        try (var statement = prepare(connection, "DELETE FROM " + STOCK + " WHERE id=? AND actor_uuid=? AND revision=?")) {
            statement.setString(1, stock.id().toString());
            statement.setString(2, stock.owner().toString());
            statement.setLong(3, stock.revision());
            if (statement.executeUpdate() != 1) throw new SQLException("Machine state changed; retry");
        }
    }

    private static boolean postgres(Connection connection) throws SQLException {
        return switch (connection.getMetaData().getDatabaseProductName()) {
            case "PostgreSQL" -> true;
            case "MySQL", "MariaDB" -> false;
            default -> throw new SQLException("Unsupported machine database");
        };
    }
    private static PreparedStatement prepare(Connection connection, String sql) throws SQLException {
        if (connection.getAutoCommit()) throw new SQLException("Machine access requires an owned inventory transaction");
        var statement = connection.prepareStatement(sql);
        statement.setQueryTimeout(5);
        return statement;
    }

    private static void bindPosition(PreparedStatement statement, int start, Position pos) throws SQLException {
        statement.setString(start, pos.world().toString());
        statement.setInt(start + 1, pos.x());
        statement.setInt(start + 2, pos.y());
        statement.setInt(start + 3, pos.z());
    }

    private static void bindContents(PreparedStatement statement, int start, Stock row) throws SQLException {
        statement.setInt(start, row.cargo().units());
        statement.setInt(start + 1, row.cargo().harvested());
        statement.setLong(start + 2, row.cargo().cap().since());
        statement.setInt(start + 3, row.cargo().cap().used());
        statement.setInt(start + 4, row.refinery().raw());
        statement.setInt(start + 5, row.refinery().refined());
        statement.setInt(start + 6, row.refinery().water());
        statement.setInt(start + 7, row.refinery().progress());
    }
}
