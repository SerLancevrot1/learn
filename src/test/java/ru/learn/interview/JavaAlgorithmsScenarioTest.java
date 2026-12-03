package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверяемые модели для сценариев JV-1 и AL-2, без внешних IO и случайного времени. */
class JavaAlgorithmsScenarioTest {
    private static final class ImportFailed extends RuntimeException {
        ImportFailed(Throwable cause) { super(cause); }
    }

    private static void importRows(List<String> events, IOException bodyFailure,
                                   IOException encoderFailure, IOException transportFailure) {
        try (
                AutoCloseable transport = () -> {
                    events.add("transport.close");
                    throw transportFailure;
                };
                AutoCloseable encoder = () -> {
                    events.add("encoder.close");
                    throw encoderFailure;
                }
        ) {
            events.add("send");
            if (bodyFailure != null) throw bodyFailure;
        } catch (Exception original) {
            throw new ImportFailed(original);
        }
    }

    @Test
    void bodyFailureIsPrimaryAndCloseFailuresFollowInReverseDeclarationOrder() {
        var events = new ArrayList<String>();
        var body = new IOException("send failed");
        var encoder = new IOException("encoder close failed");
        var transport = new SocketTimeoutException("transport close failed");

        var wrapper = assertThrows(ImportFailed.class,
                () -> importRows(events, body, encoder, transport));

        assertSame(body, wrapper.getCause());
        assertArrayEquals(new Throwable[]{encoder, transport}, body.getSuppressed());
        assertEquals(0, wrapper.getSuppressed().length);
        assertEquals(List.of("send", "encoder.close", "transport.close"), events);
    }

    @Test
    void firstCloseFailureBecomesPrimaryAfterSuccessfulBody() {
        var events = new ArrayList<String>();
        var encoder = new IOException("encoder close failed");
        var transport = new SocketTimeoutException("transport close failed");

        var wrapper = assertThrows(ImportFailed.class,
                () -> importRows(events, null, encoder, transport));

        assertSame(encoder, wrapper.getCause());
        assertArrayEquals(new Throwable[]{transport}, encoder.getSuppressed());
        assertEquals(List.of("send", "encoder.close", "transport.close"), events);
    }

    @Test
    void slidingMedianKeepsDuplicatesAndWidensBeforeAddition() {
        assertArrayEquals(new double[]{7, 4.5, 2, 5},
                medians(new int[]{7, 7, 2, 9, 2, 2, 8}, 4));
        assertArrayEquals(new double[]{-0.5},
                medians(new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE}, 2));
        assertArrayEquals(new double[]{Integer.MAX_VALUE},
                medians(new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE}, 2));
    }

    @Test
    void slidingMedianMatchesSortOracleForEverySmallWindow() {
        int cases = 0;
        for (int mask = 0; mask < 729; mask++) {
            int digits = mask;
            int[] series = new int[6];
            for (int i = 0; i < series.length; i++) {
                series[i] = digits % 3 - 1;
                digits /= 3;
            }
            for (int k = 1; k <= series.length; k++) {
                assertArrayEquals(slowMedians(series, k), medians(series, k),
                        Arrays.toString(series) + ", k=" + k);
                cases++;
            }
        }
        assertEquals(4_374, cases);
    }

    private static double[] medians(int[] series, int k) {
        if (k < 1 || k > series.length) throw new IllegalArgumentException("k");
        var window = new MedianWindow();
        var result = new double[series.length - k + 1];
        for (int right = 0; right < series.length; right++) {
            if (right >= k) window.remove(series[right - k]);
            window.add(series[right]);
            if (right + 1 >= k) result[right - k + 1] = window.median();
        }
        return result;
    }

    private static double[] slowMedians(int[] series, int k) {
        var result = new double[series.length - k + 1];
        for (int left = 0; left < result.length; left++) {
            int[] window = Arrays.copyOfRange(series, left, left + k);
            Arrays.sort(window);
            result[left] = ((long) window[(k - 1) / 2] + window[k / 2]) / 2.0;
        }
        return result;
    }

    private static final class MedianWindow {
        private final Multiset lower = new Multiset();
        private final Multiset upper = new Multiset();

        void add(int value) {
            if (lower.size == 0 || value <= lower.values.lastKey()) lower.add(value);
            else upper.add(value);
            rebalance();
        }

        void remove(int value) {
            // Равные экземпляры неразличимы, поэтому можно удалить один из любой подходящей половины.
            if (lower.values.containsKey(value)) lower.remove(value);
            else upper.remove(value);
            rebalance();
        }

        double median() {
            if (lower.size == 0) throw new IllegalStateException("empty window");
            return lower.size > upper.size
                    ? lower.values.lastKey()
                    : ((long) lower.values.lastKey() + upper.values.firstKey()) / 2.0;
        }

        private void rebalance() {
            if (lower.size > upper.size + 1) {
                int boundary = lower.values.lastKey();
                lower.remove(boundary);
                upper.add(boundary);
            } else if (upper.size > lower.size) {
                int boundary = upper.values.firstKey();
                upper.remove(boundary);
                lower.add(boundary);
            }
        }
    }

    private static final class Multiset {
        private final TreeMap<Integer, Integer> values = new TreeMap<>();
        private int size;

        void add(int value) {
            values.merge(value, 1, Integer::sum);
            size++;
        }

        void remove(int value) {
            int count = values.get(value);
            if (count == 1) values.remove(value);
            else values.put(value, count - 1);
            size--;
        }
    }
}
