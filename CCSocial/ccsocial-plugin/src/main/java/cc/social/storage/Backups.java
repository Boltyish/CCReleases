package cc.social.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** Consistent database snapshots ({@code VACUUM INTO}) with rotation, and integrity checks used for corruption recovery. */
public final class Backups {
    private static final String SUFFIX = ".db";

    private Backups() {
    }

    /** Writes {@code <dir>/ccsocial-<label>-<millis>.db} and returns it. Must run outside a transaction. */
    public static Path snapshot(Connection c, Path dir, String label, Logger log) throws SQLException {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new SQLException("cannot create backup folder: " + e.getMessage(), e);
        }
        String safe = label.replaceAll("[^A-Za-z0-9._-]", "_");
        Path out = dir.resolve("ccsocial-" + safe + "-" + System.currentTimeMillis() + SUFFIX);
        try (Statement s = c.createStatement()) {
            s.execute("VACUUM INTO '" + out.toAbsolutePath().toString().replace("'", "''") + "'");
        }
        log.info("[storage] backup written: " + out.getFileName());
        return out;
    }

    /** Keeps the newest {@code keep} backups. Pre-migration backups count like any other. */
    public static void rotate(Path dir, int keep, Logger log) {
        List<Path> all = list(dir);
        for (int i = keep; i < all.size(); i++) {
            try {
                Files.deleteIfExists(all.get(i));
            } catch (IOException e) {
                log.log(Level.WARNING, "[storage] could not delete old backup " + all.get(i).getFileName(), e);
            }
        }
    }

    /** Newest first. */
    public static List<Path> list(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            List<Path> out = new ArrayList<>(s.filter(p -> p.getFileName().toString().startsWith("ccsocial-") && p.getFileName().toString().endsWith(SUFFIX)).toList());
            out.sort(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed().thenComparing(Comparator.reverseOrder()));
            return out;
        } catch (IOException e) {
            return List.of();
        }
    }

    public static long newestMillis(Path dir) {
        List<Path> l = list(dir);
        return l.isEmpty() ? 0 : l.get(0).toFile().lastModified();
    }

    /** True when SQLite's quick_check reports "ok" (or the file cannot even be opened: false). */
    public static boolean isHealthy(Path dbFile) {
        try (Connection c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath()); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("PRAGMA quick_check")) {
            return rs.next() && "ok".equalsIgnoreCase(rs.getString(1));
        } catch (SQLException e) {
            return false;
        }
    }
}
