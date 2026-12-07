package com.example.dunerealms;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;

/** Write-once site snapshots are committed with the original crate consumption. */
final class MachineYardJournal {
    private static final String TABLE = "dune_spice_machine_yards";
    static final int MAX_CELLS = 1800;

    enum Phase { BUILDING, ACTIVE, RETIRING }

    record Plan(UUID machine, Phase phase, List<MachineYard.Cell> cells) {
        Plan {
            Objects.requireNonNull(machine);
            Objects.requireNonNull(phase);
            cells = List.copyOf(cells);
            if (cells.isEmpty() || cells.size() > MAX_CELLS) throw new IllegalArgumentException("Invalid machine yard size");
        }
    }

    private MachineYardJournal() {}

    static void migrate(Connection connection) throws SQLException {
        if (!connection.getAutoCommit()) throw new SQLException("Machine yard requires the startup migration connection");
        String engine = switch (connection.getMetaData().getDatabaseProductName()) {
            case "MySQL", "MariaDB" -> " ENGINE=InnoDB";
            case "PostgreSQL" -> "";
            default -> throw new SQLException("Unsupported machine database");
        };
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE
                + " (machine_uuid CHAR(36) NOT NULL PRIMARY KEY, phase VARCHAR(12) NOT NULL, plan "
                + (engine.isEmpty() ? "TEXT" : "MEDIUMTEXT") + " NOT NULL)" + engine);
        }
    }

    static void create(Connection connection, Plan plan) throws SQLException {
        if (plan.phase() != Phase.BUILDING) throw new IllegalArgumentException("New yard is not in the building phase");
        try (var statement = prepare(connection, "INSERT INTO " + TABLE + " (machine_uuid,phase,plan) VALUES (?,?,?)")) {
            statement.setString(1, plan.machine().toString());
            statement.setString(2, plan.phase().name());
            statement.setString(3, encode(plan.cells()));
            if (statement.executeUpdate() != 1) throw new SQLException("Machine yard could not be created");
        }
    }

    static Plan lock(Connection connection, MachineLedger.Stock stock) throws SQLException {
        try (var statement = prepare(connection, "SELECT phase,plan FROM " + TABLE + " WHERE machine_uuid=? FOR UPDATE")) {
            statement.setString(1, stock.id().toString());
            try (var row = statement.executeQuery()) {
                return row.next() ? new Plan(stock.id(), Phase.valueOf(row.getString(1)), decode(row.getString(2), stock.home())) : null;
            }
        }
    }

    static boolean active(Connection connection, UUID machine) throws SQLException {
        try (var statement = prepare(connection, "SELECT phase FROM " + TABLE + " WHERE machine_uuid=?")) {
            statement.setString(1, machine.toString());
            try (var row = statement.executeQuery()) {
                return row.next() && Phase.ACTIVE.name().equals(row.getString(1));
            }
        }
    }
    static void phase(Connection connection, Plan plan, Phase next) throws SQLException {
        if (next != Phase.ACTIVE && next != Phase.RETIRING || plan.phase() == Phase.RETIRING || next == plan.phase())
            throw new IllegalArgumentException("Invalid yard phase transition");
        try (var statement = prepare(connection, "UPDATE " + TABLE + " SET phase=? WHERE machine_uuid=? AND phase=?")) {
            statement.setString(1, next.name());
            statement.setString(2, plan.machine().toString());
            statement.setString(3, plan.phase().name());
            if (statement.executeUpdate() != 1) throw new SQLException("Machine yard phase changed");
        }
    }

    static void remove(Connection connection, Plan plan) throws SQLException {
        if (plan.phase() != Phase.RETIRING) throw new IllegalArgumentException("Machine yard has not retired");
        try (var statement = prepare(connection, "DELETE FROM " + TABLE + " WHERE machine_uuid=? AND phase=?")) {
            statement.setString(1, plan.machine().toString());
            statement.setString(2, plan.phase().name());
            if (statement.executeUpdate() != 1) throw new SQLException("Machine yard has changed");
        }
    }

    private static String encode(List<MachineYard.Cell> cells) throws SQLException {
        var encoded = new StringBuilder();
        for (var cell : cells) {
            encoded.append(cell.x()).append('|').append(cell.y()).append('|').append(cell.z()).append('|')
                .append(cell.original().getAsString()).append('|').append(cell.placed().getAsString()).append('\n');
        }
        // Native block-data strings and coordinates use ASCII.
        if (encoded.length() > 240_000) throw new SQLException("Machine yard exceeds the maximum snapshot size");
        return encoded.toString();
    }

    private static List<MachineYard.Cell> decode(String data, MachineLedger.Position home) throws SQLException {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Yard snapshots require the Bukkit thread");
        if (data == null || data.length() > 240_000) throw new SQLException("Invalid machine yard snapshot");
        var cells = new ArrayList<MachineYard.Cell>();
        var seen = new HashSet<MachineLedger.Position>();
        try {
            for (String line : data.split("\\n")) {
                var fields = line.split("\\|", -1);
                if (fields.length != 5 || cells.size() >= MAX_CELLS) throw new IllegalArgumentException("Malformed cell");
                int x = Integer.parseInt(fields[0]), y = Integer.parseInt(fields[1]), z = Integer.parseInt(fields[2]);
                if (Math.abs((long)x - home.x()) >= RefineryBlueprint.LENGTH || Math.abs((long)z - home.z()) >= RefineryBlueprint.LENGTH
                    || Math.abs((long)y - home.y()) > RefineryBlueprint.MAX_HEIGHT + 1
                    || !seen.add(new MachineLedger.Position(home.world(), x, y, z))) throw new IllegalArgumentException("Unexpected yard position");
                cells.add(new MachineYard.Cell(x, y, z, Bukkit.createBlockData(fields[3]), Bukkit.createBlockData(fields[4])));
            }
        } catch (IllegalArgumentException malformed) {
            throw new SQLException("Malformed machine yard snapshot", malformed);
        }
        return List.copyOf(cells);
    }

    private static java.sql.PreparedStatement prepare(Connection connection, String sql) throws SQLException {
        if (connection.getAutoCommit()) throw new SQLException("Machine yard requires an owned inventory transaction");
        var statement = connection.prepareStatement(sql);
        statement.setQueryTimeout(5);
        return statement;
    }
}
