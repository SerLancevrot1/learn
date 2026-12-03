package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DataScenarioTest {
    private static final String HALF_OPEN = """
            t.merchant_id = p.merchant_id
            AND p.paid_at >= t.valid_from
            AND p.paid_at < t.valid_until
            """;
    private static final String INCLUSIVE = """
            t.merchant_id = p.merchant_id
            AND p.paid_at BETWEEN t.valid_from AND t.valid_until
            """;

    @Test
    void inclusiveBoundaryChargesForTwoTariffsAtExactlyTenOClock() throws SQLException {
        try (Connection db = newFixture()) {
            List<Fee> fees = fees(db, INCLUSIVE);
            assertEquals(List.of(new Fee(101, 100), new Fee(102, 100),
                    new Fee(102, 150), new Fee(103, 300)), fees);
            assertEquals(650, fees.stream().mapToInt(Fee::cents).sum());
        }
    }

    @Test
    void halfOpenBoundaryProducesExactlyOneFeeForEachPayment() throws SQLException {
        try (Connection db = newFixture()) {
            List<Fee> fees = fees(db, HALF_OPEN);
            assertEquals(List.of(new Fee(101, 100), new Fee(102, 150),
                    new Fee(103, 300)), fees);
            assertEquals(550, fees.stream().mapToInt(Fee::cents).sum());
            assertEquals(List.of(), paymentsWithInvalidRateCardinality(db));
        }
    }

    @Test
    void overlappingImportAndMissingRatesAreBothVisibleAsViolations() throws SQLException {
        try (Connection db = newFixture(); var sql = db.createStatement()) {
            sql.executeUpdate("""
                    INSERT INTO rate_table VALUES (
                        13, 7,
                        TIMESTAMP WITH TIME ZONE '2026-03-01 09:30:00+00:00',
                        TIMESTAMP WITH TIME ZONE '2026-03-01 10:30:00+00:00',
                        200
                    )
                    """);
            assertEquals(List.of(101, 102), paymentsWithInvalidRateCardinality(db));
            sql.executeUpdate("""
                    INSERT INTO payment VALUES (
                        104, 8, TIMESTAMP WITH TIME ZONE '2026-03-01 11:00:00+00:00', 10000
                    )
                    """);
            assertEquals(List.of(101, 102, 104), paymentsWithInvalidRateCardinality(db));
        }
    }

    private static Connection newFixture() throws SQLException {
        Connection db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL");
        try (var sql = db.createStatement()) {
            sql.execute("""
                    CREATE TABLE payment (
                        payment_id INT PRIMARY KEY, merchant_id INT NOT NULL,
                        paid_at TIMESTAMP WITH TIME ZONE NOT NULL, amount_cents INT NOT NULL
                    )
                    """);
            sql.execute("""
                    CREATE TABLE rate_table (
                        rate_id INT PRIMARY KEY, merchant_id INT NOT NULL,
                        valid_from TIMESTAMP WITH TIME ZONE NOT NULL,
                        valid_until TIMESTAMP WITH TIME ZONE NOT NULL,
                        rate_bps INT NOT NULL
                    )
                    """);
            sql.executeUpdate("""
                    INSERT INTO payment VALUES
                    (101, 7, TIMESTAMP WITH TIME ZONE '2026-03-01 09:59:59+00:00', 10000),
                    (102, 7, TIMESTAMP WITH TIME ZONE '2026-03-01 10:00:00+00:00', 10000),
                    (103, 8, TIMESTAMP WITH TIME ZONE '2026-03-01 10:00:00+00:00', 10000)
                    """);
            sql.executeUpdate("""
                    INSERT INTO rate_table VALUES
                    (11, 7, TIMESTAMP WITH TIME ZONE '2026-03-01 09:00:00+00:00',
                            TIMESTAMP WITH TIME ZONE '2026-03-01 10:00:00+00:00', 100),
                    (12, 7, TIMESTAMP WITH TIME ZONE '2026-03-01 10:00:00+00:00',
                            TIMESTAMP WITH TIME ZONE '2026-03-01 11:00:00+00:00', 150),
                    (21, 8, TIMESTAMP WITH TIME ZONE '2026-03-01 09:00:00+00:00',
                            TIMESTAMP WITH TIME ZONE '2026-03-01 11:00:00+00:00', 300)
                    """);
            return db;
        } catch (SQLException failure) {
            db.close();
            throw failure;
        }
    }

    private static List<Fee> fees(Connection db, String predicate) throws SQLException {
        // Each fixture amount is exactly divisible at each test rate; rounding policy is not under test.
        String query = """
                SELECT p.payment_id, p.amount_cents * t.rate_bps / 10000 AS fee_cents
                FROM payment p JOIN rate_table t ON %s
                ORDER BY p.payment_id, t.rate_id
                """.formatted(predicate);
        List<Fee> result = new ArrayList<>();
        try (var sql = db.createStatement(); var rows = sql.executeQuery(query)) {
            while (rows.next()) {
                result.add(new Fee(rows.getInt("payment_id"), rows.getInt("fee_cents")));
            }
        }
        return result;
    }

    private static List<Integer> paymentsWithInvalidRateCardinality(Connection db) throws SQLException {
        String query = """
                SELECT p.payment_id
                FROM payment p LEFT JOIN rate_table t ON %s
                GROUP BY p.payment_id
                HAVING COUNT(t.rate_id) <> 1
                ORDER BY p.payment_id
                """.formatted(HALF_OPEN);
        List<Integer> result = new ArrayList<>();
        try (var sql = db.createStatement(); var rows = sql.executeQuery(query)) {
            while (rows.next()) {
                result.add(rows.getInt(1));
            }
        }
        return result;
    }

    private record Fee(int paymentId, int cents) {}
}
