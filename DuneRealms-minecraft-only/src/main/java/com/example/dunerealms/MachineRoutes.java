package com.example.dunerealms;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persistent opt-in mining areas, separate from the immovable home identity. */
final class MachineRoutes {
    private static final String TABLE = "dune_spice_machine_routes";
    private static final String BOUNDS = "dune_spice_machine_route_bounds";
    static final int MAX_OWNER_ROUTES = 16;

    record Route(UUID machine, UUID owner, MachineRules.Type type, MachineLedger.Position home,
                 MachineLedger.Position area, UUID refinery, HarvesterWorkArea bounds) {}

    private MachineRoutes() {}

    static void migrate(Connection db) throws SQLException {
        if (!db.getAutoCommit()) throw new SQLException("Machine route migration expects auto-commit");
        String engine = switch (db.getMetaData().getDatabaseProductName()) {
            case "MySQL", "MariaDB" -> " ENGINE=InnoDB";
            case "PostgreSQL" -> "";
            default -> throw new SQLException("Unsupported machine database");
        };
        try (var sql = db.createStatement()) {
            sql.setQueryTimeout(5);
            sql.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE
                + " (machine_uuid CHAR(36) NOT NULL PRIMARY KEY, area_x INT NOT NULL, area_y INT NOT NULL, area_z INT NOT NULL, refinery_uuid CHAR(36))" + engine);
            sql.executeUpdate("CREATE TABLE IF NOT EXISTS " + BOUNDS
                + " (machine_uuid CHAR(36) NOT NULL PRIMARY KEY, min_x INT NOT NULL, min_z INT NOT NULL, max_x INT NOT NULL, max_z INT NOT NULL)" + engine);
        }
    }

    static Route set(Connection db, MachineLedger.Stock stock, MachineLedger.Position area, UUID refinery,
                     HarvesterWorkArea bounds) throws SQLException {
        if (stock.kind() != MachineLedger.Kind.HARVESTER || !stock.home().world().equals(area.world()) || !within(stock.home(), area))
            throw new IllegalArgumentException("Mining area must be within 64 blocks of the harvester home");
        if (refinery != null) {
            var receiver = MachineLedger.lock(db, refinery, stock.owner());
            if (!compatible(stock, receiver) || !MachineYardJournal.active(db, refinery))
                throw new IllegalStateException("Select a compatible owned refinery within 64 blocks of the harvester home.");
        }
        if (!MachineYardJournal.active(db, stock.id())) throw new IllegalStateException("Harvester is not ready");
        if (!remove(db, stock.id()) && forOwner(db, stock.owner()).size() >= MAX_OWNER_ROUTES)
            throw new IllegalStateException("Maximum active routes reached");
        try (var sql = statement(db, "INSERT INTO " + TABLE + " (machine_uuid,area_x,area_y,area_z,refinery_uuid) VALUES (?,?,?,?,?)")) {
            sql.setString(1, stock.id().toString());
            sql.setInt(2, area.x());
            sql.setInt(3, area.y());
            sql.setInt(4, area.z());
            sql.setString(5, refinery == null ? null : refinery.toString());
            if (sql.executeUpdate() != 1) throw new SQLException("Harvester route could not be saved");
        }
        if (bounds != null) {
            try (var sql = statement(db, "INSERT INTO " + BOUNDS + " (machine_uuid,min_x,min_z,max_x,max_z) VALUES (?,?,?,?,?)")) {
                sql.setString(1, stock.id().toString());
                sql.setInt(2, bounds.minX());
                sql.setInt(3, bounds.minZ());
                sql.setInt(4, bounds.maxX());
                sql.setInt(5, bounds.maxZ());
                if (sql.executeUpdate() != 1) throw new SQLException("Harvester work area could not be saved");
            }
        }
        return new Route(stock.id(), stock.owner(), stock.type(), stock.home(), area, refinery, bounds);
    }

    static boolean remove(Connection db, UUID machine) throws SQLException {
        try (var sql = statement(db, "DELETE FROM " + BOUNDS + " WHERE machine_uuid=?")) {
            sql.setString(1, machine.toString());
            sql.executeUpdate();
        }
        try (var sql = statement(db, "DELETE FROM " + TABLE + " WHERE machine_uuid=?")) {
            sql.setString(1, machine.toString());
            return sql.executeUpdate() != 0;
        }
    }

    static List<Route> forOwner(Connection db, UUID owner) throws SQLException {
        try (var sql = statement(db, "SELECT s.id,s.machine_type,s.world_uuid,s.home_x,s.home_y,s.home_z,r.area_x,r.area_y,r.area_z,r.refinery_uuid,b.min_x,b.min_z,b.max_x,b.max_z FROM "
            + TABLE + " r JOIN dune_spice_machine_stock s ON s.id=r.machine_uuid"
            + " LEFT JOIN " + BOUNDS + " b ON b.machine_uuid=r.machine_uuid"
            + " JOIN dune_spice_machine_yards y ON y.machine_uuid=s.id AND y.phase='ACTIVE' WHERE s.actor_uuid=?"
            + " AND s.kind='HARVESTER' ORDER BY s.id LIMIT " + MAX_OWNER_ROUTES)) {
            sql.setString(1, owner.toString());
            try (var rows = sql.executeQuery()) {
                var result = new ArrayList<Route>();
                while (rows.next()) {
                    UUID world = UUID.fromString(rows.getString(3));
                    var home = new MachineLedger.Position(world, rows.getInt(4), rows.getInt(5), rows.getInt(6));
                    var area = new MachineLedger.Position(world, rows.getInt(7), rows.getInt(8), rows.getInt(9));
                    if (!within(home, area)) throw new SQLException("Stored harvester route is out of bounds");
                    String receiver = rows.getString(10);
                    var bounds = rows.getObject(11) == null ? null : HarvesterWorkArea.between(
                        HarvesterWorkArea.Profile.LIGHT_SPICE, rows.getInt(11), rows.getInt(12), rows.getInt(13), rows.getInt(14));
                    result.add(new Route(UUID.fromString(rows.getString(1)), owner, MachineRules.Type.valueOf(rows.getString(2)), home, area,
                        receiver == null ? null : UUID.fromString(receiver), bounds));
                }
                return List.copyOf(result);
            }
        }
    }

    static boolean compatible(MachineLedger.Stock miner, MachineLedger.Stock receiver) {
        return receiver != null && receiver.kind() == MachineLedger.Kind.REFINERY && miner.owner().equals(receiver.owner())
            && miner.home().world().equals(receiver.home().world()) && within(miner.home(), receiver.home())
            && (miner.type() == MachineRules.Type.SARDAUKAR) == (receiver.type() == MachineRules.Type.SARDAUKAR);
    }
    private static boolean within(MachineLedger.Position a, MachineLedger.Position b) {
        long dx = (long)a.x() - b.x(), dy = (long)a.y() - b.y(), dz = (long)a.z() - b.z();
        return dx * dx + dy * dy + dz * dz <= 64 * 64;
    }

    private static java.sql.PreparedStatement statement(Connection db, String sql) throws SQLException {
        if (db.getAutoCommit()) throw new SQLException("Machine route needs an owned-profile checkpoint");
        var query = db.prepareStatement(sql);
        query.setQueryTimeout(5);
        return query;
    }
}
