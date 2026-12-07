package cc.social.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One SQLite connection owned by one executor thread: every unit of work is a single IMMEDIATE transaction (atomic, durable
 * before its future completes). Bukkit APIs are never touched on this thread. The queue is bounded in practice by the
 * number of human-driven actions; {@link #queued()} is reported in diagnostics.
 */
public final class Db implements AutoCloseable {
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    private final Connection conn;
    private final Executor executor;
    private final ExecutorService owned;
    private final Logger log;
    private final Path file;
    private final AtomicLong queued = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();
    private volatile String lastError = "";
    private volatile boolean closed;

    private Db(Connection conn, Executor executor, ExecutorService owned, Logger log, Path file) {
        this.conn = conn;
        this.executor = executor;
        this.owned = owned;
        this.log = log;
        this.file = file;
    }

    /** Production: a single non-daemon writer thread so queued work finishes before shutdown. */
    public static Db open(Path file, Logger log) throws SQLException {
        ExecutorService ex = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "CCSocial-DB");
            t.setDaemon(false);
            return t;
        });
        try {
            return new Db(connect(file), ex, ex, log, file);
        } catch (SQLException | RuntimeException e) {
            ex.shutdownNow();
            throw e;
        }
    }

    /** Tests and maintenance: same transactional behaviour, runs inline. {@code file == null} = in-memory. */
    public static Db openDirect(Path file, Logger log) throws SQLException {
        return new Db(connect(file), Runnable::run, null, log, file);
    }

    private static Connection connect(Path file) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("sqlite driver missing", e);
        }
        if (file != null) {
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
            } catch (java.io.IOException e) {
                throw new SQLException(e);
            }
        }
        Connection c = DriverManager.getConnection(file == null ? "jdbc:sqlite::memory:" : "jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = c.createStatement()) {
            if (file != null) {
                s.execute("PRAGMA journal_mode=WAL");
            }
            s.execute("PRAGMA synchronous=FULL");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
        }
        c.setAutoCommit(true); // transactions are explicit (BEGIN IMMEDIATE ... COMMIT/ROLLBACK)
        return c;
    }

    public Path file() {
        return file;
    }

    public long queued() {
        return queued.get();
    }

    public long failures() {
        return failures.get();
    }

    public String lastError() {
        return lastError;
    }

    public CompletableFuture<Boolean> ping() {
        return submit(c -> {
            try (Statement s = c.createStatement()) {
                s.execute("SELECT 1");
            }
            return true;
        });
    }

    public <T> CompletableFuture<T> submit(Work<T> w) {
        CompletableFuture<T> f = new CompletableFuture<>();
        if (closed) {
            f.completeExceptionally(new SQLException("storage closed"));
            return f;
        }
        queued.incrementAndGet();
        try {
            executor.execute(() -> {
                try {
                    f.complete(call(w));
                } catch (Throwable t) {
                    failures.incrementAndGet();
                    lastError = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
                    f.completeExceptionally(t);
                } finally {
                    queued.decrementAndGet();
                }
            });
        } catch (RuntimeException e) { // executor shut down
            queued.decrementAndGet();
            f.completeExceptionally(e);
        }
        return f;
    }

    /** Runs the work in one transaction on the calling thread. Only the DB thread (or a test) may call it. */
    public synchronized <T> T call(Work<T> w) throws SQLException {
        try (Statement s = conn.createStatement()) {
            s.execute("BEGIN IMMEDIATE");
        }
        try {
            T r = w.run(conn);
            try (Statement s = conn.createStatement()) {
                s.execute("COMMIT");
            }
            return r;
        } catch (Throwable t) {
            try (Statement s = conn.createStatement()) {
                s.execute("ROLLBACK");
            } catch (SQLException e) {
                log.log(Level.SEVERE, "rollback failed", e);
            }
            if (t instanceof SQLException se) {
                throw se;
            }
            if (t instanceof RuntimeException re) {
                throw re;
            }
            throw new SQLException(t);
        }
    }

    /** For statements SQLite refuses inside a transaction (VACUUM INTO, wal_checkpoint). Not atomic; only for maintenance. */
    public synchronized <T> T callOutsideTransaction(Work<T> w) throws SQLException {
        return w.run(conn);
    }

    @Override
    public void close() {
        closed = true;
        if (owned != null) {
            owned.shutdown();
            try {
                if (!owned.awaitTermination(20, TimeUnit.SECONDS)) {
                    log.warning("database worker did not finish within 20s");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            synchronized (this) {
                conn.close();
            }
        } catch (SQLException e) {
            log.log(Level.WARNING, "close failed", e);
        }
    }
}
