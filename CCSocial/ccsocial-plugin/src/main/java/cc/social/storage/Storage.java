package cc.social.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Opens the CCSocial database with corruption recovery, migrations and scheduled backups, and reports its health. If anything
 * fails the plugin keeps running without persistent storage (DEGRADED) and says so; it never deletes a damaged file.
 */
public final class Storage implements AutoCloseable {
    public enum Health { HEALTHY, RECOVERED, FAILED }

    private final Db db;
    private final Health health;
    private final String note;
    private final Path dataFile;
    private final Path backupDir;
    private final int schemaVersion;
    private final int migrationsApplied;
    private final Logger log;

    private Storage(Db db, Health health, String note, Path dataFile, Path backupDir, int schemaVersion, int applied, Logger log) {
        this.db = db;
        this.health = health;
        this.note = note;
        this.dataFile = dataFile;
        this.backupDir = backupDir;
        this.schemaVersion = schemaVersion;
        this.migrationsApplied = applied;
        this.log = log;
    }

    /** Never throws: a failure is reported as {@link Health#FAILED} with {@link #db()} == null. */
    public static Storage open(Path dataDir, boolean async, Logger log) {
        Path file = dataDir.resolve("ccsocial.db");
        Path backups = dataDir.resolve("backups");
        String note = "";
        Health health = Health.HEALTHY;
        try {
            Files.createDirectories(dataDir);
            if (Files.exists(file) && !Backups.isHealthy(file)) {
                log.severe("[storage] ccsocial.db failed its integrity check; moving it aside and recovering from the newest healthy backup");
                Path aside = dataDir.resolve("ccsocial.db.corrupt-" + System.currentTimeMillis());
                Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
                for (String ext : List.of("-wal", "-shm")) {
                    Path side = dataDir.resolve("ccsocial.db" + ext);
                    if (Files.exists(side)) {
                        Files.move(side, dataDir.resolve("ccsocial.db" + ext + ".corrupt-" + System.currentTimeMillis()), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                health = Health.RECOVERED;
                note = "damaged database kept as " + aside.getFileName();
                boolean restored = false;
                for (Path b : Backups.list(backups)) {
                    if (Backups.isHealthy(b)) {
                        Files.copy(b, file, StandardCopyOption.REPLACE_EXISTING);
                        note += "; restored from backup " + b.getFileName();
                        restored = true;
                        break;
                    }
                }
                if (!restored) {
                    note += "; no healthy backup existed, starting empty";
                    log.severe("[storage] no healthy backup found; starting with an empty database (the damaged file was kept)");
                }
            }
            Db db = async ? Db.open(file, log) : Db.openDirect(file, log);
            int[] result = new int[2];
            try {
                int applied = db.callOutsideTransaction(c -> Schema.migrate(c, backups, log));
                result[0] = applied;
                result[1] = db.callOutsideTransaction(Schema::version);
            } catch (SQLException e) {
                db.close();
                throw e;
            }
            Storage s = new Storage(db, health, note, file, backups, result[1], result[0], log);
            s.scheduledBackup(24 * 3_600_000L, 5);
            return s;
        } catch (SQLException | IOException | RuntimeException e) {
            log.log(Level.SEVERE, "[storage] could not open the database; running WITHOUT persistent storage: " + e.getMessage());
            return new Storage(null, Health.FAILED, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), file, backups, 0, 0, log);
        }
    }

    public Db db() {
        return db;
    }

    public boolean available() {
        return db != null;
    }

    public Health health() {
        return health;
    }

    public String note() {
        return note;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public int migrationsApplied() {
        return migrationsApplied;
    }

    public Path backupDir() {
        return backupDir;
    }

    public long sizeBytes() {
        return Schema.sizeOf(dataFile);
    }

    public long newestBackupMillis() {
        return Backups.newestMillis(backupDir);
    }

    /** Takes a backup when the newest is older than {@code intervalMillis}. Safe to call repeatedly; failures are logged, not thrown. */
    public boolean scheduledBackup(long intervalMillis, int keep) {
        if (db == null) {
            return false;
        }
        try {
            long newest = Backups.newestMillis(backupDir);
            if (System.currentTimeMillis() - newest < intervalMillis) {
                return false;
            }
            db.callOutsideTransaction(c -> Backups.snapshot(c, backupDir, "scheduled", log));
            Backups.rotate(backupDir, keep, log);
            return true;
        } catch (SQLException e) {
            log.warning("[storage] scheduled backup failed: " + e.getMessage());
            return false;
        }
    }

    /** Forces a backup now (admin command). */
    public Path backupNow(int keep) throws SQLException {
        if (db == null) {
            throw new SQLException("storage unavailable");
        }
        Path p = db.callOutsideTransaction(c -> Backups.snapshot(c, backupDir, "manual", log));
        Backups.rotate(backupDir, keep, log);
        return p;
    }

    @Override
    public void close() {
        if (db != null) {
            db.close();
        }
    }
}
