package ru.learn.grpc;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;
import ru.learn.grpc.contract.CheckAvailabilityRequest;
import ru.learn.grpc.contract.CheckAvailabilityResponse;
import ru.learn.grpc.contract.GetStockRequest;
import ru.learn.grpc.contract.InventoryServiceGrpc;
import ru.learn.grpc.contract.OrderServiceGrpc;
import ru.learn.grpc.contract.StockSnapshot;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

public final class LabClient {

    private static final long DEFAULT_DEADLINE_MS = 5000;

    public static void main(String[] args) throws InterruptedException {
        String mode = args.length == 0 ? "" : args[0];
        switch (mode) {
            case "check" -> {
                if (args.length < 3 || args.length > 4) {
                    throw usage();
                }
                checkAvailability(args[1], Integer.parseInt(args[2]), deadline(args, 3));
            }
            case "watch" -> {
                if (args.length < 2 || args.length > 3) {
                    throw usage();
                }
                watchStock(args[1], deadline(args, 2));
            }
            default -> throw usage();
        }
    }

    private static void checkAvailability(String sku, int quantity, long deadlineMs) throws InterruptedException {
        ManagedChannel channel = ManagedChannelBuilder.forAddress(OrderServer.HOST, OrderServer.PORT)
                .usePlaintext()
                .build();
        try {
            CheckAvailabilityResponse result = OrderServiceGrpc.newBlockingStub(channel)
                    .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .checkAvailability(CheckAvailabilityRequest.newBuilder()
                            .setSku(sku)
                            .setQuantity(quantity)
                            .build());
            System.out.printf("OK sku=%s requested=%d available=%d canFulfill=%s%n",
                    result.getSku(), result.getRequested(), result.getAvailable(), result.getCanFulfill());
        } catch (StatusRuntimeException failure) {
            printStatus(failure);
        } finally {
            channel.shutdownNow().awaitTermination(2, TimeUnit.SECONDS);
        }
    }

    private static void watchStock(String sku, long deadlineMs) throws InterruptedException {
        ManagedChannel channel = ManagedChannelBuilder.forAddress(InventoryServer.HOST, InventoryServer.PORT)
                .usePlaintext()
                .build();
        try {
            var snapshots = InventoryServiceGrpc.newBlockingStub(channel)
                    .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .watchStock(GetStockRequest.newBuilder().setSku(sku).build());
            while (snapshots.hasNext()) {
                StockSnapshot snapshot = snapshots.next();
                System.out.printf("sku=%s revision=%d available=%d%n",
                        snapshot.getSku(), snapshot.getRevision(), snapshot.getAvailable());
            }
            System.out.println("OK stream completed");
        } catch (StatusRuntimeException failure) {
            printStatus(failure);
        } finally {
            channel.shutdownNow().awaitTermination(2, TimeUnit.SECONDS);
        }
    }

    private static long deadline(String[] args, int index) {
        long millis = args.length > index ? Long.parseLong(args[index]) : DEFAULT_DEADLINE_MS;
        if (millis <= 0) {
            throw new IllegalArgumentException("deadline-ms must be positive");
        }
        return millis;
    }

    private static void printStatus(StatusRuntimeException failure) {
        System.out.printf("%s %s%n", failure.getStatus().getCode(),
                Objects.toString(failure.getStatus().getDescription(), ""));
    }

    private static IllegalArgumentException usage() {
        return new IllegalArgumentException("Usage: check <sku> <quantity> [deadline-ms] | watch <sku> [deadline-ms]");
    }
}
