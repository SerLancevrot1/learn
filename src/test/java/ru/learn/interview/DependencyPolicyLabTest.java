package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Teaching model. Time is virtual and the downstream is a controlled test double. */
class DependencyPolicyLabTest {
    @Test
    void layeringThreeAttemptsAtThreeBoundariesCreatesTwentySevenCalls() {
        var counter = new AtomicInteger();
        BooleanSupplier unavailable = () -> {
            counter.incrementAndGet();
            return false;
        };

        assertFalse(attempt(3, () -> attempt(3, () -> attempt(3, unavailable))));
        assertEquals(27, counter.get());

        counter.set(0);
        assertFalse(attempt(3, unavailable)); // One layer owns retries.
        assertEquals(3, counter.get());
    }

    @Test
    void retryUsesRemainingDeadlineAfterQueueAndBackoff() {
        var deadline = new RequestDeadline(350, 40);
        assertEquals(new Attempt(60, 170),
                deadline.plan(60, 0, 170, 50).orElseThrow());

        // The first attempt began after 60 ms in the queue, then consumed 170 ms.
        assertEquals(new Attempt(255, 55),
                deadline.plan(230, 25, 100, 50).orElseThrow());

        assertTrue(deadline.plan(265, 25, 100, 50).isEmpty());
    }

    @Test
    void callerFallbackDoesNotReleaseTheOnlyDependencySlot() {
        var slots = new Semaphore(1);
        assertTrue(slots.tryAcquire());

        var runningCall = new CompletableFuture<String>();
        runningCall.whenComplete((result, error) -> slots.release());
        var clientView = runningCall.copy();

        // Simulate the deadline firing without introducing sleeps or a real scheduler.
        assertTrue(clientView.completeExceptionally(new TimeoutException("caller deadline")));
        assertEquals("PENDING", clientView.exceptionally(error -> "PENDING").join());
        assertFalse(runningCall.isDone());
        assertFalse(slots.tryAcquire()); // Another request must wait or be rejected by policy.

        assertTrue(runningCall.complete("APPLIED"));
        assertTrue(slots.tryAcquire());  // The actual downstream call finally ended.
    }

    @Test
    void lostReplyDoesNotJustifyASecondBusinessCommand() {
        var payments = new PaymentDouble();
        var original = new Payment("refund-9", 100);
        assertThrows(TimeoutException.class, () -> payments.commitThenLoseReply(original));

        assertEquals(original, payments.apply(original));
        assertEquals(100, payments.refunded());
        assertThrows(IllegalArgumentException.class,
                () -> payments.apply(new Payment("refund-9", 120)));

        payments.apply(new Payment("refund-10", 100)); // A new business command.
        assertEquals(200, payments.refunded());
    }

    private static boolean attempt(int limit, BooleanSupplier call) {
        for (int i = 0; i < limit; i++) {
            if (call.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    private record RequestDeadline(int untilMs, int reserveMs) {
        Optional<Attempt> plan(int elapsedMs, int backoffMs, int attemptCapMs, int usefulMinMs) {
            int start = elapsedMs + backoffMs;
            int timeout = Math.min(attemptCapMs, untilMs - reserveMs - start);
            return timeout >= usefulMinMs
                    ? Optional.of(new Attempt(start, timeout))
                    : Optional.empty();
        }
    }

    private record Attempt(int startMs, int timeoutMs) {}
    private record Payment(String key, int minorUnits) {}

    /** Single-threaded model of a provider with stable request keys, not production storage. */
    private static class PaymentDouble {
        private final Map<String, Payment> effects = new HashMap<>();

        Payment apply(Payment request) {
            var existing = effects.putIfAbsent(request.key(), request);
            if (existing != null && !existing.equals(request)) {
                throw new IllegalArgumentException("same key, different command");
            }
            return existing == null ? request : existing;
        }

        void commitThenLoseReply(Payment request) throws TimeoutException {
            apply(request);
            throw new TimeoutException("response lost after commit");
        }

        int refunded() {
            return effects.values().stream().mapToInt(Payment::minorUnits).sum();
        }
    }
}
