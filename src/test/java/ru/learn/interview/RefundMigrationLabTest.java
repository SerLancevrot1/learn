package ru.learn.interview;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringJUnitConfig(RefundMigrationLabTest.Config.class)
class RefundMigrationLabTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired CompatibleWriter writer;

    @BeforeEach
    void reset() {
        jdbc.execute("DROP TABLE IF EXISTS refund_outbox");
        jdbc.execute("DROP TABLE IF EXISTS refunds");
        jdbc.execute("CREATE TABLE refunds (id INT PRIMARY KEY, amount_cents INT NOT NULL)");
        jdbc.execute("CREATE TABLE refund_outbox (event_id VARCHAR(40) PRIMARY KEY, amount_cents BIGINT NOT NULL)");
        legacyWrite(1, 100);
        jdbc.execute("ALTER TABLE refunds ADD COLUMN amount_minor BIGINT");
    }

    @Test
    void nullFallbackDoesNotDetectAStaleBackfilledValue() {
        assertNull(jdbc.queryForObject("SELECT amount_minor FROM refunds WHERE id=1", Long.class));
        assertEquals(1, backfill());
        legacyUpdate(1, 130); // An old node is still allowed to write.
        assertEquals(100L, amountWithNewFirstFallback(1));
        assertEquals(1, divergentRows());
    }

    @Test
    void legacyReadsStayCorrectUntilEveryWriterIsCompatible() {
        assertEquals(1, backfill());
        legacyWrite(2, 70);
        writer.update(1, 130, "refund-1");
        assertEquals(130, legacyRead(1));
        assertEquals(130L, amountWithNewFirstFallback(1));
        assertEquals(70, legacyRead(2));
        // Once the last old writer is drained, repair the remaining rows.
        assertEquals(1, backfill());
        assertEquals(0, backfill());
        assertEquals(0, divergentRows());
        assertEquals(70L, amountWithNewFirstFallback(2));
        assertEquals(1, outboxCount());
    }

    @Test
    void rollbackAfterOutboxInsertRestoresBothRepresentations() {
        assertEquals(1, backfill());
        assertThrows(IllegalStateException.class, () -> writer.updateThenFail(1, 130, "refund-1"));
        assertEquals(100, legacyRead(1));
        assertEquals(100L, amountWithNewFirstFallback(1));
        assertEquals(0, outboxCount());
    }

    @Test
    void destructiveContractEndsRollbackToTheOldBinary() {
        assertEquals(1, backfill());
        assertEquals(0, divergentRows());
        jdbc.execute("ALTER TABLE refunds DROP COLUMN amount_cents");
        assertEquals(100L, jdbc.queryForObject("SELECT amount_minor FROM refunds WHERE id=1", Long.class));
        assertThrows(BadSqlGrammarException.class, () -> legacyRead(1));
        assertThrows(BadSqlGrammarException.class, () -> writer.update(1, 130, "refund-1"));
        assertEquals(0, outboxCount());
    }

    private void legacyWrite(int id, int amount) {
        jdbc.update("INSERT INTO refunds(id, amount_cents) VALUES (?, ?)", id, amount);
    }

    private void legacyUpdate(int id, int amount) {
        jdbc.update("UPDATE refunds SET amount_cents=? WHERE id=?", amount, id);
    }

    private int legacyRead(int id) {
        return jdbc.queryForObject("SELECT amount_cents FROM refunds WHERE id=?", Integer.class, id);
    }

    private long amountWithNewFirstFallback(int id) {
        return jdbc.queryForObject("SELECT COALESCE(amount_minor, amount_cents) FROM refunds WHERE id=?", Long.class, id);
    }

    private int backfill() {
        return jdbc.update("UPDATE refunds SET amount_minor=amount_cents WHERE amount_minor IS DISTINCT FROM amount_cents");
    }

    private int divergentRows() {
        return jdbc.queryForObject("SELECT count(*) FROM refunds WHERE amount_minor IS DISTINCT FROM amount_cents", Integer.class);
    }

    private int outboxCount() {
        return jdbc.queryForObject("SELECT count(*) FROM refund_outbox", Integer.class);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Config {
        @Bean(destroyMethod = "shutdown")
        EmbeddedDatabase database() {
            return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
        }

        @Bean
        JdbcTemplate jdbc(EmbeddedDatabase database) {
            return new JdbcTemplate(database);
        }

        @Bean
        JdbcTransactionManager transactionManager(EmbeddedDatabase database) {
            return new JdbcTransactionManager(database);
        }

        @Bean
        CompatibleWriter compatibleWriter(JdbcTemplate jdbc) {
            return new CompatibleWriter(jdbc);
        }
    }

    static class CompatibleWriter {
        private final JdbcTemplate jdbc;

        CompatibleWriter(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @Transactional
        public void update(int id, int amount, String eventId) {
            persist(id, amount, eventId);
        }

        @Transactional
        public void updateThenFail(int id, int amount, String eventId) {
            persist(id, amount, eventId);
            throw new IllegalStateException("failure after outbox insert");
        }

        private void persist(int id, int amount, String eventId) {
            int rows = jdbc.update("UPDATE refunds SET amount_cents=?, amount_minor=? WHERE id=?", amount, amount, id);
            if (rows != 1) {
                throw new IllegalStateException("expected exactly one refund");
            }
            jdbc.update("INSERT INTO refund_outbox(event_id, amount_cents) VALUES (?, ?)", eventId, amount);
        }
    }
}
