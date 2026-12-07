package cc.social.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Schema versioning through {@code PRAGMA user_version} plus a {@code meta} table. Every migration is idempotent
 * (IF NOT EXISTS) and runs in its own transaction, so a failure leaves the database at the previous version. A database
 * that is NEWER than this jar is refused, never downgraded. Before an upgrade of an existing database a consistent copy is
 * written to the backups folder.
 */
public final class Schema {
    public static final int VERSION = 1;

    public record Migration(int version, String id, List<String> sql) {
    }

    /** Thrown when the database was written by a newer CCSocial. */
    public static final class TooNewException extends SQLException {
        public TooNewException(int found, int supported) {
            super("database schema v" + found + " is newer than this CCSocial supports (v" + supported + "); refusing to touch it");
        }
    }

    public static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "v1-initial", List.of(
                    "CREATE TABLE IF NOT EXISTS meta(k TEXT PRIMARY KEY, v TEXT NOT NULL)",
                    // accounts that have logged in with a verified identity; the only source of name -> UUID lookups
                    "CREATE TABLE IF NOT EXISTS player(uuid TEXT PRIMARY KEY, name TEXT NOT NULL, name_lower TEXT NOT NULL, first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL)",
                    "CREATE INDEX IF NOT EXISTS player_name ON player(name_lower)",
                    // one row per friendship, canonical order a < b (text order) so a pair can never be stored twice
                    "CREATE TABLE IF NOT EXISTS friendship(a TEXT NOT NULL, b TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(a, b), CHECK(a < b))",
                    "CREATE INDEX IF NOT EXISTS friendship_b ON friendship(b)",
                    "CREATE TABLE IF NOT EXISTS friend_request(from_uuid TEXT NOT NULL, to_uuid TEXT NOT NULL, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL,"
                            + " PRIMARY KEY(from_uuid, to_uuid), CHECK(from_uuid <> to_uuid))",
                    "CREATE INDEX IF NOT EXISTS friend_request_to ON friend_request(to_uuid)",
                    "CREATE INDEX IF NOT EXISTS friend_request_exp ON friend_request(expires_at)",
                    // favourites are private to the owner
                    "CREATE TABLE IF NOT EXISTS favorite(owner TEXT NOT NULL, friend TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(owner, friend))",
                    "CREATE TABLE IF NOT EXISTS block(blocker TEXT NOT NULL, blocked TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(blocker, blocked), CHECK(blocker <> blocked))",
                    "CREATE INDEX IF NOT EXISTS block_blocked ON block(blocked)",
                    "CREATE TABLE IF NOT EXISTS privacy(uuid TEXT PRIMARY KEY, friend_requests TEXT NOT NULL, party_invites TEXT NOT NULL, online_status TEXT NOT NULL,"
                            + " notify_friend_join INTEGER NOT NULL, notify_requests INTEGER NOT NULL, notify_party_invites INTEGER NOT NULL, public_stats TEXT NOT NULL, updated_at INTEGER NOT NULL)")));

    private Schema() {
    }

    public static int version(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public static int migrate(Connection c, Path backupDir, java.util.logging.Logger log) throws SQLException {
        return migrate(c, MIGRATIONS, backupDir, log);
    }

    /** Applies pending migrations. Returns the number applied. {@code backupDir == null} skips the pre-upgrade copy (in-memory databases). */
    public static int migrate(Connection c, List<Migration> migrations, Path backupDir, java.util.logging.Logger log) throws SQLException {
        int latest = migrations.get(migrations.size() - 1).version();
        int current = version(c);
        if (current > latest) {
            throw new TooNewException(current, latest);
        }
        if (current == latest) {
            return 0;
        }
        if (current > 0 && backupDir != null) {
            Backups.snapshot(c, backupDir, "pre-migrate-v" + current + "-to-v" + latest, log);
        }
        int applied = 0;
        for (Migration m : migrations) {
            if (m.version() <= current) {
                continue;
            }
            try (Statement s = c.createStatement()) {
                s.execute("BEGIN IMMEDIATE");
            }
            try {
                try (Statement s = c.createStatement()) {
                    for (String sql : m.sql()) {
                        s.execute(sql);
                    }
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO meta(k, v) VALUES(?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v")) {
                    p.setString(1, "migration." + m.version());
                    p.setString(2, m.id() + "@" + System.currentTimeMillis());
                    p.executeUpdate();
                    p.setString(1, "schema_version");
                    p.setString(2, Integer.toString(m.version()));
                    p.executeUpdate();
                }
                try (Statement s = c.createStatement()) {
                    s.execute("PRAGMA user_version=" + m.version()); // part of the same transaction
                    s.execute("COMMIT");
                }
            } catch (SQLException | RuntimeException e) {
                try (Statement s = c.createStatement()) {
                    s.execute("ROLLBACK");
                } catch (SQLException ignored) {
                    // the original failure is what matters
                }
                throw new SQLException("migration " + m.id() + " failed and was rolled back: " + e.getMessage(), e);
            }
            applied++;
        }
        return applied;
    }

    /** Best-effort size of the main database file, for diagnostics. */
    public static long sizeOf(Path file) {
        try {
            return file == null ? 0 : Files.size(file);
        } catch (java.io.IOException e) {
            return 0;
        }
    }
}
