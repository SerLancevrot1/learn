package ru.learn.interview;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Управляемые чередования, а не проверка всех возможных исполнений JMM. */
class ConcurrencyInvariantsLabTest {
    private static final long WAIT_SECONDS = 5;

    private static final class SplitStock {
        volatile int available = 8;
        volatile int reserved = 2;
    }

    private record Stock(int available, int reserved) {
        int total() { return available + reserved; }
    }

    private static final class Snapshots {
        volatile Stock current = new Stock(8, 2);
    }

    private record Handoff(List<Integer> live, List<Integer> snapshot) {}

    @Test
    void twoVolatileFieldsPermitAnIntermediateBusinessState() throws Exception {
        var stock = new SplitStock();
        var availableWritten = new CountDownLatch(1);
        var allowReservedWrite = new CountDownLatch(1);
        var writer = Executors.newSingleThreadExecutor();
        try {
            var transfer = writer.submit(() -> {
                stock.available = 7;
                availableWritten.countDown();
                await(allowReservedWrite, "reserved write not allowed");
                stock.reserved = 3;
                return null;
            });

            await(availableWritten, "available was not written");
            assertEquals(7, stock.available);
            assertEquals(2, stock.reserved);
            assertEquals(9, stock.available + stock.reserved);

            allowReservedWrite.countDown();
            transfer.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(10, stock.available + stock.reserved);
        } finally {
            allowReservedWrite.countDown();
            stop(writer);
        }
    }

    @Test
    void captureOnceKeepsOneSnapshotWhileTwoVolatileReadsMayMixVersions() throws Exception {
        var holder = new Snapshots();
        var startUpdate = new CountDownLatch(1);
        var writer = Executors.newSingleThreadExecutor();
        try {
            var publication = writer.submit(() -> {
                await(startUpdate, "update not allowed");
                holder.current = new Stock(7, 3);
                return null;
            });

            Stock captured = holder.current;
            int availableFromOldVersion = holder.current.available();
            startUpdate.countDown();
            publication.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(11, availableFromOldVersion + holder.current.reserved());
            assertEquals(new Stock(8, 2), captured);
            assertEquals(10, captured.total());
            assertEquals(new Stock(7, 3), holder.current);
            assertEquals(10, holder.current.total());
        } finally {
            startUpdate.countDown();
            stop(writer);
        }
    }

    @Test
    void boundedHandoffPublishesItemButDoesNotFreezeAnAlias() throws Exception {
        var queue = new ArrayBlockingQueue<Handoff>(1);
        var allowTake = new CountDownLatch(1);
        var consumer = Executors.newSingleThreadExecutor();
        try {
            var received = consumer.submit(() -> {
                await(allowTake, "consumer not opened");
                var item = queue.poll(WAIT_SECONDS, TimeUnit.SECONDS);
                if (item == null) throw new IllegalStateException("no item");
                return item;
            });

            var live = new ArrayList<>(List.of(41));
            var original = new Handoff(live, List.copyOf(live));
            assertTrue(queue.offer(original));
            assertFalse(queue.offer(new Handoff(List.of(99), List.of(99))));

            live.add(42); // Намеренно оставили у producer изменяемый alias.
            allowTake.countDown();
            var handoff = received.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertSame(original, handoff);
            assertSame(live, handoff.live());
            assertEquals(List.of(41, 42), handoff.live());
            assertEquals(List.of(41), handoff.snapshot());
        } finally {
            allowTake.countDown();
            stop(consumer);
        }
    }

    @Test
    void oneMapEntryDoesNotMeanOneAttemptToBuildIt() throws Exception {
        var map = new ConcurrentHashMap<String, String>();
        var attempts = new AtomicInteger();
        var candidatesReady = new CountDownLatch(2);
        var allowInstall = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var a = workers.submit(() -> prepareThenInstall(map, attempts,
                    candidatesReady, allowInstall, "candidate-a"));
            var b = workers.submit(() -> prepareThenInstall(map, attempts,
                    candidatesReady, allowInstall, "candidate-b"));

            await(candidatesReady, "both candidates were not built");
            assertEquals(2, attempts.get());
            assertFalse(map.containsKey("price"));
            allowInstall.countDown();

            var winner = a.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(winner, b.get(WAIT_SECONDS, TimeUnit.SECONDS));
            assertEquals(winner, map.get("price"));
            assertEquals(1, map.size());
        } finally {
            allowInstall.countDown();
            stop(workers);
        }

        // Проброс исключения из mapping function не фиксирует значение.
        var mappingAttempts = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> map.computeIfAbsent("stock", key -> {
            mappingAttempts.incrementAndGet();
            throw new IllegalStateException("construction failed");
        }));
        assertNull(map.get("stock"));
        assertEquals("ready", map.computeIfAbsent("stock", key -> {
            mappingAttempts.incrementAndGet();
            return "ready";
        }));
        assertEquals(2, mappingAttempts.get());
    }

    private static String prepareThenInstall(ConcurrentHashMap<String, String> map,
                                             AtomicInteger attempts,
                                             CountDownLatch candidatesReady,
                                             CountDownLatch allowInstall,
                                             String candidate) throws InterruptedException {
        attempts.incrementAndGet();
        candidatesReady.countDown();
        await(allowInstall, "install not allowed");
        var alreadyPresent = map.putIfAbsent("price", candidate);
        return alreadyPresent == null ? candidate : alreadyPresent;
    }

    private static void await(CountDownLatch latch, String failure) throws InterruptedException {
        if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) throw new IllegalStateException(failure);
    }

    private static void stop(ExecutorService executor) throws InterruptedException {
        executor.shutdownNow();
        if (!executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("executor did not stop");
        }
    }
}
