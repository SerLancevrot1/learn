package ru.learn.interview;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(15)
class DatabaseWaitLayersLabTest {
    @Test
    void poolExhaustionStopsThirdRequestBeforeSql() throws Exception {
        ExecutorService worker = worker();
        try (HikariDataSource pool = newPool(2)) {
            AtomicBoolean reachedSql = new AtomicBoolean();
            CountDownLatch borrowing = new CountDownLatch(1);
            try (Connection first = pool.getConnection(); Connection second = pool.getConnection()) {
                assertNotEquals(sessionId(first), sessionId(second));
                assertEquals(100, balance(first, 1));
                assertEquals(200, balance(second, 2));
                var failure = worker.submit(() -> assertThrows(SQLTransientConnectionException.class, () -> {
                    borrowing.countDown();
                    try (Connection third = pool.getConnection()) {
                        reachedSql.set(true);
                        add(third, 1, 1);
                    }
                }));

                assertTrue(borrowing.await(3, TimeUnit.SECONDS), "third request did not start");
                await(() -> pool.getHikariPoolMXBean().getThreadsAwaitingConnection() == 1,
                        1_800, "third request did not wait for a connection");
                assertNotNull(failure.get(4, TimeUnit.SECONDS));
                assertFalse(reachedSql.get(), "pool timeout must happen before SQL");
            }
            try (Connection returned = pool.getConnection()) {
                assertEquals(100, balance(returned, 1));
            }
        } finally {
            stop(worker);
        }
    }

    @Test
    void borrowedConnectionWaitsOnRowUntilOwnerCommits() throws Exception {
        ExecutorService worker = worker();
        try (HikariDataSource pool = newPool(3); Connection owner = pool.getConnection()) {
            owner.setAutoCommit(false);
            try {
                int ownerSession = sessionId(owner);
                assertEquals(1, add(owner, 1, 100));
                CompletableFuture<Integer> waiterSession = new CompletableFuture<>();
                var result = worker.submit(() -> {
                    try (Connection borrower = pool.getConnection()) {
                        waiterSession.complete(sessionId(borrower));
                        return add(borrower, 1, 1); // Auto-commit only after this UPDATE finishes.
                    } catch (Exception failure) {
                        waiterSession.completeExceptionally(failure);
                        throw failure;
                    }
                });

                int blockedSession = waiterSession.get(4, TimeUnit.SECONDS);
                assertNotEquals(ownerSession, blockedSession);
                try (Connection observer = pool.getConnection()) {
                    await(() -> blockerId(observer, blockedSession) == ownerSession,
                            3_000, "H2 did not report the expected row blocker");
                    assertEquals(0, pool.getHikariPoolMXBean().getThreadsAwaitingConnection());
                    assertEquals(200, balance(observer, 2), "unrelated query can still run");
                    assertFalse(result.isDone(), "the update should still be blocked");
                    owner.commit();
                    assertEquals(1, result.get(4, TimeUnit.SECONDS));
                    assertEquals(201, balance(observer, 1));
                }
            } finally {
                owner.rollback();
            }
        } finally {
            stop(worker);
        }
    }

    @Test
    void lockTimeoutComesFromDatabaseAndFreshAttemptCanSucceed() throws Exception {
        try (HikariDataSource pool = newPool(3);
             Connection owner = pool.getConnection();
             Connection borrower = pool.getConnection()) {
            owner.setAutoCommit(false);
            try {
                assertNotEquals(sessionId(owner), sessionId(borrower));
                assertEquals(1, add(owner, 1, 100));
                try (var sql = borrower.createStatement()) {
                    sql.execute("SET LOCK_TIMEOUT 400");
                }
                SQLException failure = assertThrows(SQLException.class, () -> add(borrower, 1, 1));
                assertEquals(50_200, failure.getErrorCode(), "H2 lock timeout, not Hikari acquisition");
                try (Connection observer = pool.getConnection()) {
                    assertEquals(200, balance(observer, 2));
                }
            } finally {
                owner.rollback();
            }
            try (Connection fresh = pool.getConnection()) {
                assertEquals(1, add(fresh, 1, 1));
                assertEquals(101, balance(fresh, 1));
            }
        }
    }

    private static HikariDataSource newPool(int size) throws SQLException {
        var config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:wait_layers_" + UUID.randomUUID() + ";LOCK_TIMEOUT=6000");
        config.setMaximumPoolSize(size);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(2_000);
        HikariDataSource pool = new HikariDataSource(config);
        try (Connection seed = pool.getConnection(); var sql = seed.createStatement()) {
            sql.execute("CREATE TABLE account (id INT PRIMARY KEY, balance INT NOT NULL)");
            sql.executeUpdate("INSERT INTO account VALUES (1, 100), (2, 200)");
            return pool;
        } catch (SQLException failure) {
            pool.close();
            throw failure;
        }
    }

    private static int add(Connection db, int id, int delta) throws SQLException {
        try (var sql = db.prepareStatement("UPDATE account SET balance = balance + ? WHERE id = ?")) {
            sql.setInt(1, delta);
            sql.setInt(2, id);
            return sql.executeUpdate();
        }
    }

    private static int balance(Connection db, int id) throws SQLException {
        try (var sql = db.prepareStatement("SELECT balance FROM account WHERE id = ?")) {
            sql.setInt(1, id);
            try (var row = sql.executeQuery()) {
                assertTrue(row.next());
                return row.getInt(1);
            }
        }
    }

    private static int sessionId(Connection db) throws SQLException {
        try (var sql = db.createStatement(); var row = sql.executeQuery("SELECT SESSION_ID()")) {
            assertTrue(row.next());
            return row.getInt(1);
        }
    }

    private static int blockerId(Connection db, int session) throws SQLException {
        try (var sql = db.prepareStatement(
                "SELECT COALESCE(BLOCKER_ID, -1) FROM INFORMATION_SCHEMA.SESSIONS WHERE SESSION_ID = ?")) {
            sql.setInt(1, session);
            try (var row = sql.executeQuery()) {
                return row.next() ? row.getInt(1) : -1;
            }
        }
    }

    private static void await(Condition condition, long timeoutMillis, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            if (condition.met()) {
                return;
            }
            Thread.sleep(10); // Poll a real readiness condition, not a fixed race delay.
        }
        assertTrue(condition.met(), message);
    }

    private static ExecutorService worker() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "learn-database-wait");
            thread.setDaemon(true);
            return thread;
        });
    }

    private static void stop(ExecutorService worker) throws InterruptedException {
        worker.shutdownNow();
        assertTrue(worker.awaitTermination(4, TimeUnit.SECONDS), "JDBC worker did not stop");
    }

    @FunctionalInterface
    private interface Condition {
        boolean met() throws Exception;
    }
}
