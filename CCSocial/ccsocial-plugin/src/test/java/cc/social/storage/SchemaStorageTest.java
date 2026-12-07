package cc.social.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Automated: migrations, backups, corruption recovery and restart persistence against real SQLite files. */
class SchemaStorageTest {
    static final Logger LOG = Logger.getLogger("test");

    @TempDir
    Path dir;

    @Test
    void freshDatabaseIsMigratedToTheLatestVersionAndIsIdempotent() throws Exception {
        Db db = Db.openDirect(dir.resolve("a.db"), LOG);
        try {
            Connection c = db.call(x -> x);
            assertEquals(1, Schema.migrate(c, dir.resolve("b"), LOG));
            assertEquals(Schema.VERSION, Schema.version(c));
            assertEquals(0, Schema.migrate(c, dir.resolve("b"), LOG), "a second run applies nothing");
            assertEquals(String.valueOf(Schema.VERSION), Store.meta(c).get("schema_version"));
        } finally {
            db.close();
        }
    }

    @Test
    void futureMigrationRunsOnceKeepsDataAndTakesAPreUpgradeBackup() throws Exception {
        Path file = dir.resolve("m.db");
        Path backups = dir.resolve("backups");
        UUID id = UUID.randomUUID();
        Db db = Db.openDirect(file, LOG);
        try {
            Connection c = db.call(x -> x);
            Schema.migrate(c, backups, LOG);
            Store.upsertPlayer(c, id, "Keeper", 1L);
            List<Schema.Migration> next = new ArrayList<>(Schema.MIGRATIONS);
            next.add(new Schema.Migration(Schema.VERSION + 1, "v2-test", List.of("ALTER TABLE player ADD COLUMN note TEXT", "CREATE INDEX IF NOT EXISTS idx_note ON player(note)")));
            assertEquals(1, Schema.migrate(c, next, backups, LOG));
            assertEquals(Schema.VERSION + 1, Schema.version(c));
            assertEquals(0, Schema.migrate(c, next, backups, LOG));
            assertEquals("Keeper", Store.nameOf(c, id), "existing data survives the upgrade");
            assertFalse(Backups.list(backups).isEmpty(), "a backup was taken before upgrading");
        } finally {
            db.close();
        }
    }

    @Test
    void failingMigrationRollsBackCompletely() throws Exception {
        Db db = Db.openDirect(dir.resolve("f.db"), LOG);
        try {
            Connection c = db.call(x -> x);
            Schema.migrate(c, dir.resolve("b"), LOG);
            List<Schema.Migration> bad = new ArrayList<>(Schema.MIGRATIONS);
            bad.add(new Schema.Migration(Schema.VERSION + 1, "bad", List.of("CREATE TABLE half_done(x)", "THIS IS NOT SQL")));
            assertThrows(SQLException.class, () -> Schema.migrate(c, bad, dir.resolve("b"), LOG));
            assertEquals(Schema.VERSION, Schema.version(c), "version unchanged");
            try (Statement s = c.createStatement()) {
                var rs = s.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE name = 'half_done'");
                rs.next();
                assertEquals(0, rs.getInt(1), "partial changes were rolled back");
            }
        } finally {
            db.close();
        }
    }

    @Test
    void databaseFromANewerPluginIsRefusedNotDowngraded() throws Exception {
        Db db = Db.openDirect(dir.resolve("n.db"), LOG);
        try {
            Connection c = db.call(x -> x);
            try (Statement s = c.createStatement()) {
                s.execute("PRAGMA user_version=" + (Schema.VERSION + 5));
            }
            assertThrows(Schema.TooNewException.class, () -> Schema.migrate(c, dir.resolve("b"), LOG));
        } finally {
            db.close();
        }
        Storage s = Storage.open(dir.resolve("data-new"), false, LOG);
        s.close();
        // a too-new database leaves storage unavailable (social features pause) instead of being modified
        Path tooNew = dir.resolve("data-too-new");
        Files.createDirectories(tooNew);
        Db d = Db.openDirect(tooNew.resolve("ccsocial.db"), LOG);
        Connection c = d.call(x -> x);
        try (Statement st = c.createStatement()) {
            st.execute("CREATE TABLE player(uuid TEXT)");
            st.execute("PRAGMA user_version=99");
        }
        d.close();
        Storage failed = Storage.open(tooNew, false, LOG);
        assertFalse(failed.available());
        assertEquals(Storage.Health.FAILED, failed.health());
        failed.close();
    }

    @Test
    void dataSurvivesARestart() throws Exception {
        Path data = dir.resolve("restart");
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        Storage s1 = Storage.open(data, false, LOG);
        assertTrue(s1.available());
        s1.db().call(c -> {
            Store.upsertPlayer(c, a, "Ann", 1);
            Store.upsertPlayer(c, b, "Ben", 1);
            Store.sendRequest(c, a, b, 1, StoreTest.LIM, StoreTest.D);
            Store.accept(c, b, a, 1, StoreTest.LIM);
            return null;
        });
        s1.close();
        Storage s2 = Storage.open(data, false, LOG);
        try {
            assertEquals(0, s2.migrationsApplied());
            Boolean friends = s2.db().call(c -> Store.areFriends(c, a, b));
            assertTrue(friends);
        } finally {
            s2.close();
        }
    }

    @Test
    void corruptDatabaseIsMovedAsideAndRestoredFromTheNewestHealthyBackup() throws Exception {
        Path data = dir.resolve("corrupt");
        UUID a = UUID.randomUUID();
        Storage s1 = Storage.open(data, false, LOG);
        s1.db().call(c -> {
            Store.upsertPlayer(c, a, "Survivor", 1);
            return null;
        });
        s1.backupNow(5);
        s1.close();
        Files.write(data.resolve("ccsocial.db"), "this is definitely not a sqlite database, just junk bytes".repeat(50).getBytes());
        Files.deleteIfExists(data.resolve("ccsocial.db-wal"));
        Files.deleteIfExists(data.resolve("ccsocial.db-shm"));
        Storage s2 = Storage.open(data, false, LOG);
        try {
            assertTrue(s2.available(), "the plugin keeps running");
            assertEquals(Storage.Health.RECOVERED, s2.health());
            assertTrue(s2.note().contains("restored from backup"), s2.note());
            assertEquals("Survivor", s2.db().call(c -> Store.nameOf(c, a)));
            try (var files = Files.list(data)) {
                assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("ccsocial.db.corrupt-")), "damaged file is kept for inspection");
            }
        } finally {
            s2.close();
        }
    }

    @Test
    void corruptDatabaseWithoutBackupStartsEmptyButDoesNotCrash() throws Exception {
        Path data = dir.resolve("nobackup");
        Files.createDirectories(data);
        Files.write(data.resolve("ccsocial.db"), "garbage garbage garbage".repeat(100).getBytes());
        Storage s = Storage.open(data, false, LOG);
        try {
            assertTrue(s.available());
            assertEquals(Storage.Health.RECOVERED, s.health());
            assertTrue(s.note().contains("starting empty"));
        } finally {
            s.close();
        }
    }

    @Test
    void backupsRotateAndScheduledBackupRespectsTheInterval() throws Exception {
        Storage s = Storage.open(dir.resolve("rot"), false, LOG);
        try {
            Path backups = s.backupDir();
            for (int i = 0; i < 6; i++) {
                Thread.sleep(5);
                s.backupNow(3);
            }
            assertTrue(Backups.list(backups).size() <= 3, "rotation keeps only the newest 3");
            assertFalse(s.scheduledBackup(3_600_000L, 3), "a fresh backup exists, nothing to do");
            assertTrue(Backups.isHealthy(Backups.list(backups).get(0)));
        } finally {
            s.close();
        }
    }

    @Test
    void unavailableStorageNeverThrows() {
        // a data "directory" that is really a file cannot be opened
        Path blocker = dir.resolve("blocker");
        try {
            Files.writeString(blocker, "x");
        } catch (Exception e) {
            fail(e);
        }
        Storage s = Storage.open(blocker.resolve("sub"), false, LOG);
        assertFalse(s.available());
        assertEquals(Storage.Health.FAILED, s.health());
        assertNull(s.db());
        s.close();
    }

    @Test
    void asyncWriterSerialisesConcurrentWorkAndCountsFailures() throws Exception {
        Db db = Db.open(dir.resolve("async.db"), LOG);
        try {
            db.callOutsideTransaction(c -> Schema.migrate(c, dir.resolve("ab"), LOG));
            UUID id = UUID.randomUUID();
            List<java.util.concurrent.CompletableFuture<Integer>> fs = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                int n = i;
                fs.add(db.submit(c -> {
                    Store.upsertPlayer(c, id, "Name" + n, n);
                    return n;
                }));
            }
            for (var f : fs) {
                f.get();
            }
            assertEquals("Name49", db.submit(c -> Store.nameOf(c, id)).get());
            assertThrows(Exception.class, () -> db.submit(c -> {
                throw new SQLException("boom");
            }).get());
            assertEquals(1, db.failures());
            assertTrue(db.submit(c -> true).get(), "the writer survives a failed task");
        } finally {
            db.close();
        }
    }
}
