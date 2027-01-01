package com.example.dunerealms;

import java.sql.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;

/** A committed delivery is a sale even when the buyer immediately relists it. */
final class ExchangeSaleNotices {
    private final DuneCore core;
    private final SharedDatabase db;
    private final AtomicBoolean busy = new AtomicBoolean();
    private long since = -1;
    private long nextWarning;

    private ExchangeSaleNotices(DuneCore core, SharedDatabase db) {
        this.core = core;
        this.db = db;
    }

    static void start(DuneCore core, SharedDatabase db) {
        var notices = new ExchangeSaleNotices(core, db);
        Bukkit.getScheduler().runTaskTimer(core, notices::poll, 20L, 200L);
    }

    private void poll() {
        if (busy.get()) return;
        var sellers = Bukkit.getOnlinePlayers().stream().map(p -> p.getUniqueId())
            .filter(db::isLoaded).toList();
        if (sellers.isEmpty() && since >= 0) return;
        busy.set(true);
        Bukkit.getScheduler().runTaskAsynchronously(core, () -> {
            try (Connection c = db.connect()) {
                c.setAutoCommit(true);
                if (since < 0) since = initialize(c);
                if (!sellers.isEmpty()) dispatch(c, sellers);
            } catch (Exception ex) {
                if (System.currentTimeMillis() >= nextWarning) {
                    core.getLogger().warning("Exchange sale notices delayed: " + ex.getClass().getSimpleName());
                    nextWarning = System.currentTimeMillis() + 300000;
                }
            } finally { busy.set(false); }
        });
    }

    // One network-wide launch time prevents replaying the old sales archive on installation.
    private static long initialize(Connection c) throws SQLException {
        try (var s = c.createStatement()) {
            s.setQueryTimeout(5);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS dune_exchange_sale_notices (id VARCHAR(40) PRIMARY KEY, sent_at BIGINT NOT NULL)");
            try (var q = c.prepareStatement("INSERT INTO dune_exchange_sale_notices(id,sent_at) VALUES ('launch',?)")) {
                q.setLong(1, System.currentTimeMillis());
                q.executeUpdate();
            } catch (SQLException ex) {
                if (ex.getErrorCode()!=1062 && !"23505".equals(ex.getSQLState())) throw ex;
            }
            try (var r = s.executeQuery("SELECT sent_at FROM dune_exchange_sale_notices WHERE id='launch'")) {
                if (!r.next()) throw new SQLException("Missing launch time");
                return r.getLong(1);
            }
        }
    }

    record Sale(String id, UUID seller, long listing, String title, int quantity, long unitMinor) {
        String message() {
            String name = title.replaceAll("§.|[\\p{Cntrl}\\p{Cf}]", "").strip();
            var gross = java.math.BigDecimal.valueOf(unitMinor, 2).multiply(java.math.BigDecimal.valueOf(quantity));
            return "[Exchange] Sold " + quantity + " × " + name + " for " + gross.toPlainString()
                + " DM before tax (listing #" + listing + ").";
        }
    }

    private void dispatch(Connection c, List<UUID> sellers) throws Exception {
        String sql = "SELECT d.id,d.seller_uuid,d.listing_id,d.display_name,d.quantity,d.unit_minor "
            + "FROM dune_exchange_deliveries d LEFT JOIN dune_exchange_sale_notices n ON n.id=d.id "
            + "WHERE n.id IS NULL AND d.created_at>=? AND d.seller_uuid IN ("
            + String.join(",", Collections.nCopies(sellers.size(), "?")) + ") ORDER BY d.created_at,d.id LIMIT 48";
        var sales = new ArrayList<Sale>();
        var counts = new HashMap<UUID,Integer>();
        try (var q = c.prepareStatement(sql)) {
            q.setQueryTimeout(5);
            q.setLong(1, since);
            int i = 2;
            for (var seller : sellers) q.setString(i++, seller.toString());
            try (var r = q.executeQuery()) {
                while (r.next()) {
                    UUID seller = UUID.fromString(r.getString(2));
                    if (counts.merge(seller,1,Integer::sum) <= 4)
                        sales.add(new Sale(r.getString(1),seller,r.getLong(3),r.getString(4),r.getInt(5),r.getLong(6)));
                }
            }
        }
        // Only the backend holding the loaded profile may deliver. Never touch Bukkit players off-thread.
        for (Sale sale : sales) {
            c.setAutoCommit(false);
            try (var claim = c.prepareStatement("INSERT INTO dune_exchange_sale_notices(id,sent_at) VALUES (?,?)")) {
                claim.setQueryTimeout(5);
                claim.setString(1, sale.id());
                claim.setLong(2, System.currentTimeMillis());
                claim.executeUpdate();
                var sent = Bukkit.getScheduler().callSyncMethod(core, () -> {
                    var p = Bukkit.getPlayer(sale.seller());
                    if (p == null || !p.isOnline() || !db.isLoaded(sale.seller())) return false;
                    p.sendMessage(net.kyori.adventure.text.Component.text(sale.message()));
                    return true;
                });
                try {
                    if (sent.get(5, TimeUnit.SECONDS)) c.commit();
                    else c.rollback();
                } finally { sent.cancel(false); }
            } catch (Exception ex) {
                c.rollback();
                throw ex;
            }
        }
    }
}
