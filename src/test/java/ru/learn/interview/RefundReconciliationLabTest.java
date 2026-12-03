package ru.learn.interview;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefundReconciliationLabTest {
    private static final Instant WINDOW_END = Instant.parse("2026-01-01T01:00:00Z");
    private static final Money REFUND = new Money(6000, "RUB");
    private EmbeddedDatabase db;
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;

    @BeforeEach
    void createDatabase() {
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2).build();
        jdbc = new JdbcTemplate(db);
        tx = new TransactionTemplate(new JdbcTransactionManager(db));
        jdbc.execute("""
            CREATE TABLE refund (
                id VARCHAR(20) PRIMARY KEY,
                amount_minor BIGINT NOT NULL CHECK (amount_minor > 0),
                currency CHAR(3) NOT NULL,
                state VARCHAR(12) NOT NULL,
                version INT NOT NULL
            )
            """);
        jdbc.execute("""
            CREATE TABLE completion_outbox (
                refund_id VARCHAR(20) PRIMARY KEY REFERENCES refund(id),
                source_ref VARCHAR(40) NOT NULL
            )
            """);
    }

    @AfterEach
    void closeDatabase() {
        db.shutdown();
    }

    @Test
    void openWindowCannotProveAbsence() {
        assertTrue(review(Map.of("R1", new Local(REFUND, State.UNKNOWN, 0)),
            Map.of(), WINDOW_END.minusSeconds(1)).isEmpty());
    }

    @Test
    void completeWindowIsComparedInBothDirectionsAndByCurrency() {
        var local = Map.of(
            "R1", new Local(REFUND, State.UNKNOWN, 0),
            "R2", new Local(REFUND, State.UNKNOWN, 0),
            "R4", new Local(REFUND, State.UNKNOWN, 0),
            "R5", new Local(REFUND, State.FAILED, 0),
            "R6", new Local(REFUND, State.SUCCEEDED, 3));
        var external = Map.of(
            "R1", new Proof(REFUND, "P1"),
            "R3", new Proof(REFUND, "P3"),
            "R4", new Proof(new Money(6000, "USD"), "P4"),
            "R5", new Proof(REFUND, "P5"),
            "R6", new Proof(REFUND, "P6"));

        var findings = review(local, external, WINDOW_END).orElseThrow();

        assertEquals(Map.of(Kind.REPAIR, 1, Kind.LOCAL_ONLY, 1, Kind.EXTERNAL_ONLY, 1,
            Kind.AMOUNT_OR_CURRENCY, 1, Kind.CONFLICT, 1, Kind.MATCH, 1), findings.counts());
        assertEquals(Map.of("R1", new Repair("R1", 0, REFUND, "P1")), findings.repairs());
    }

    @Test
    void retryingTheSameProposalCannotDoTheWorkTwice() {
        seed("R1", State.UNKNOWN, 0);
        var repair = new Repair("R1", 0, REFUND, "P1");

        assertTrue(apply(repair, () -> {}));
        assertFalse(apply(repair, () -> {}));
        assertEquals(State.SUCCEEDED.name(), stateOf("R1"));
        assertEquals(1, countOutbox());
    }

    @Test
    void staleProposalCannotUndoAnInterveningStateOrVersion() {
        seed("R1", State.UNKNOWN, 0);
        seed("R2", State.UNKNOWN, 0);
        jdbc.update("UPDATE refund SET state = 'FAILED', version = 1 WHERE id = 'R1'");
        jdbc.update("UPDATE refund SET version = 1 WHERE id = 'R2'");

        assertFalse(apply(new Repair("R1", 0, REFUND, "P1"), () -> {}));
        assertFalse(apply(new Repair("R2", 0, REFUND, "P2"), () -> {}));
        assertEquals(State.FAILED.name(), stateOf("R1"));
        assertEquals(State.UNKNOWN.name(), stateOf("R2"));
        assertEquals(0, countOutbox());
    }

    @Test
    void refundTransitionAndOutboxRollBackTogether() {
        seed("R1", State.UNKNOWN, 0);
        var repair = new Repair("R1", 0, REFUND, "P1");

        assertThrows(IllegalStateException.class, () -> apply(repair, () -> {
            throw new IllegalStateException("before commit");
        }));
        assertEquals(State.UNKNOWN.name(), stateOf("R1"));
        assertEquals(0, countOutbox());
        assertTrue(apply(repair, () -> {}));
        assertEquals("P1", jdbc.queryForObject(
            "SELECT source_ref FROM completion_outbox WHERE refund_id = 'R1'", String.class));
    }

    // One account, pre-joined against stable local IDs; both inputs belong to the same window.
    private Optional<Review> review(Map<String, Local> local, Map<String, Proof> external,
                                    Instant completeThrough) {
        if (completeThrough.isBefore(WINDOW_END)) {
            return Optional.empty();
        }
        var keys = new TreeSet<>(local.keySet());
        keys.addAll(external.keySet());
        var counts = new EnumMap<Kind, Integer>(Kind.class);
        var repairs = new HashMap<String, Repair>();
        for (String id : keys) {
            var row = local.get(id);
            var proof = external.get(id);
            Kind kind;
            if (row == null) {
                kind = Kind.EXTERNAL_ONLY;
            } else if (proof == null) {
                kind = Kind.LOCAL_ONLY;
            } else if (!row.money().equals(proof.money())) {
                kind = Kind.AMOUNT_OR_CURRENCY;
            } else if (row.state() == State.FAILED) {
                kind = Kind.CONFLICT;
            } else if (row.state() == State.SUCCEEDED) {
                kind = Kind.MATCH;
            } else {
                kind = Kind.REPAIR;
                repairs.put(id, new Repair(id, row.version(), row.money(), proof.reference()));
            }
            counts.merge(kind, 1, Integer::sum);
        }
        return Optional.of(new Review(Map.copyOf(counts), Map.copyOf(repairs)));
    }

    private boolean apply(Repair repair, Runnable beforeCommit) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            int changed = jdbc.update("""
                UPDATE refund SET state = 'SUCCEEDED', version = version + 1
                WHERE id = ? AND state = 'UNKNOWN' AND version = ?
                  AND amount_minor = ? AND currency = ?
                """, repair.id(), repair.version(), repair.money().minor(), repair.money().currency());
            if (changed == 0) {
                return false;
            }
            jdbc.update("INSERT INTO completion_outbox VALUES (?, ?)", repair.id(), repair.reference());
            beforeCommit.run();
            return true;
        }));
    }

    private void seed(String id, State state, int version) {
        jdbc.update("INSERT INTO refund VALUES (?, ?, ?, ?, ?)",
            id, REFUND.minor(), REFUND.currency(), state.name(), version);
    }

    private String stateOf(String id) {
        return jdbc.queryForObject("SELECT state FROM refund WHERE id = ?", String.class, id);
    }

    private int countOutbox() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM completion_outbox", Integer.class);
    }

    private enum State { UNKNOWN, FAILED, SUCCEEDED }
    private enum Kind { REPAIR, LOCAL_ONLY, EXTERNAL_ONLY, AMOUNT_OR_CURRENCY, CONFLICT, MATCH }
    private record Money(long minor, String currency) {}
    private record Local(Money money, State state, int version) {}
    private record Proof(Money money, String reference) {}
    private record Repair(String id, int version, Money money, String reference) {}
    private record Review(Map<Kind, Integer> counts, Map<String, Repair> repairs) {}
}
