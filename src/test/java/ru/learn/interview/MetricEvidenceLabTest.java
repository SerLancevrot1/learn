package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Small deterministic models of measurement mistakes, not a PromQL implementation.
 */
class MetricEvidenceLabTest {

    @Test
    void fasterP99Among2xxCanHideFewerSuccessfulRequestsBeforeDeadline() {
        Run baseline = new Run(1_000, List.of(
                new Sample(200, 200, 960),
                new Sample(200, 620, 20),
                new Sample(503, 50, 10)
        ));
        Run limited = new Run(1_000, List.of(
                new Sample(200, 200, 690),
                new Sample(200, 340, 10),
                new Sample(429, 20, 90),
                new Sample(503, 50, 10)
        ));

        assertEquals(620, baseline.successP99Ms());
        assertEquals(340, limited.successP99Ms());

        assertEquals(990, baseline.started());
        assertEquals(800, limited.started());
        assertEquals(10, baseline.planned() - baseline.started());
        assertEquals(200, limited.planned() - limited.started());

        int deadlineMs = 500;
        assertEquals(960, baseline.successWithin(deadlineMs));
        assertEquals(700, limited.successWithin(deadlineMs));
        assertEquals(960.0 / 990, baseline.shareAmongStarted(deadlineMs), 1e-9);
        assertEquals(700.0 / 800, limited.shareAmongStarted(deadlineMs), 1e-9);
        assertEquals(0.960, baseline.shareAmongPlanned(deadlineMs), 1e-9);
        assertEquals(0.700, limited.shareAmongPlanned(deadlineMs), 1e-9);
        assertTrue(limited.shareAmongStarted(deadlineMs) < baseline.shareAmongStarted(deadlineMs));
    }

    @Test
    void normalizingEachCounterBeforeSumPreservesIncreaseWhenAggregateHidesReset() {
        List<Long> restarted = List.of(100L, 110L, 4L, 8L);
        List<Long> continued = List.of(200L, 215L, 325L, 335L);

        assertEquals(18L, resetAwareObservedIncrease(restarted));
        assertEquals(135L, resetAwareObservedIncrease(continued));
        assertEquals(153L, resetAwareObservedIncrease(restarted)
                + resetAwareObservedIncrease(continued));

        // Instance B grew enough that a reset in instance A looks monotonic after aggregation.
        List<Long> summedFirst = IntStream.range(0, restarted.size())
                .mapToObj(i -> restarted.get(i) + continued.get(i))
                .toList();
        assertEquals(List.of(300L, 325L, 329L, 343L), summedFirst);
        assertEquals(43L, resetAwareObservedIncrease(summedFirst));
    }

    @Test
    void missingBucketDoesNotMeanZeroAndCommonBoundariesCanBeMerged() {
        Histogram oldLayout = new Histogram(100, Map.of(100, 40L, 300, 70L, 500, 82L));
        Histogram newLayout = new Histogram(100, Map.of(100, 20L, 500, 85L));

        // This calculation wrongly divides only old-layout counts by both populations.
        assertEquals(0.35, 70.0 / (oldLayout.total() + newLayout.total()), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> shareAtBoundary(List.of(oldLayout, newLayout), 300));
        assertEquals(0.30, shareAtBoundary(List.of(oldLayout, newLayout), 100), 1e-9);
        // Keep a common boundary during migration, or assess versions separately.
        assertEquals(0.835, shareAtBoundary(List.of(oldLayout, newLayout), 500), 1e-9);
    }

    private record Sample(int httpStatus, int latencyMs, int count) {
        boolean isSuccess() {
            return httpStatus >= 200 && httpStatus < 300;
        }
    }

    private record Run(int planned, List<Sample> samples) {
        int started() {
            // In this fixture each started iteration ends in exactly one observed HTTP response.
            return samples.stream().mapToInt(Sample::count).sum();
        }

        int successWithin(int deadlineMs) {
            return samples.stream()
                    .filter(sample -> sample.isSuccess() && sample.latencyMs() <= deadlineMs)
                    .mapToInt(Sample::count).sum();
        }

        double shareAmongStarted(int deadlineMs) {
            return (double) successWithin(deadlineMs) / started();
        }

        double shareAmongPlanned(int deadlineMs) {
            return (double) successWithin(deadlineMs) / planned;
        }

        int successP99Ms() {
            List<Integer> timings = new ArrayList<>();
            for (Sample sample : samples) {
                if (sample.isSuccess()) {
                    for (int i = 0; i < sample.count(); i++) {
                        timings.add(sample.latencyMs());
                    }
                }
            }
            timings.sort(Integer::compareTo);
            int rank = (int) Math.ceil(0.99 * timings.size());
            return timings.get(rank - 1);
        }
    }

    private static long resetAwareObservedIncrease(List<Long> series) {
        long increase = 0;
        for (int i = 1; i < series.size(); i++) {
            long previous = series.get(i - 1);
            long current = series.get(i);
            increase += current < previous ? current : current - previous;
        }
        return increase;
    }

    private record Histogram(long total, Map<Integer, Long> cumulativeByUpperBoundMs) {
    }

    private static double shareAtBoundary(List<Histogram> series, int upperBoundMs) {
        long within = 0;
        long total = 0;
        for (Histogram histogram : series) {
            Long countAtBoundary = histogram.cumulativeByUpperBoundMs().get(upperBoundMs);
            if (countAtBoundary == null) {
                throw new IllegalArgumentException("Unobserved bucket: " + upperBoundMs);
            }
            within += countAtBoundary;
            total += histogram.total();
        }
        return (double) within / total;
    }
}
