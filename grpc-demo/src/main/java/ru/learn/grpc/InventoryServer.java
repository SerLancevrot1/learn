package ru.learn.grpc;

import io.grpc.Context;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.ProtoReflectionServiceV1;
import io.grpc.stub.StreamObserver;
import ru.learn.grpc.contract.GetStockRequest;
import ru.learn.grpc.contract.InventoryServiceGrpc;
import ru.learn.grpc.contract.StockSnapshot;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class InventoryServer extends InventoryServiceGrpc.InventoryServiceImplBase {

    static final String HOST = "127.0.0.1";
    static final int PORT = 50051;
    private static final Map<String, Integer> STOCK = Map.of("BOOK-1", 7, "PEN-1", 0, "SLOW-1", 3);

    public static void main(String[] args) throws Exception {
        Server server = NettyServerBuilder.forAddress(new InetSocketAddress(HOST, PORT))
                .addService(new InventoryServer())
                .addService(ProtoReflectionServiceV1.newInstance())
                .build()
                .start();
        System.out.printf("InventoryService listening on %s:%d%n", HOST, PORT);
        server.awaitTermination();
    }

    @Override
    public void getStock(GetStockRequest request, StreamObserver<StockSnapshot> responseObserver) {
        String sku = request.getSku();
        Context call = Context.current();
        System.out.printf("Inventory.GetStock sku=%s deadline=%s%n", sku, call.getDeadline());

        try {
            int available = stockFor(sku);
            if (sku.equals("SLOW-1") && !waitForWork(call, 1800)) {
                System.out.printf("Inventory.GetStock cancelled sku=%s%n", sku);
                return;
            }
            responseObserver.onNext(snapshot(sku, available, 1));
            responseObserver.onCompleted();
        } catch (StatusRuntimeException failure) {
            responseObserver.onError(failure);
        }
    }

    @Override
    public void watchStock(GetStockRequest request, StreamObserver<StockSnapshot> responseObserver) {
        String sku = request.getSku();
        Context call = Context.current();
        System.out.printf("Inventory.WatchStock sku=%s%n", sku);

        try {
            int available = stockFor(sku);
            for (int revision = 1; revision <= 3; revision++) {
                if (!waitForWork(call, 250)) {
                    System.out.printf("Inventory.WatchStock cancelled sku=%s%n", sku);
                    return;
                }
                responseObserver.onNext(snapshot(sku, available + revision - 1, revision));
            }
            responseObserver.onCompleted();
        } catch (StatusRuntimeException failure) {
            responseObserver.onError(failure);
        }
    }

    private static int stockFor(String sku) {
        if (sku.isBlank()) {
            throw Status.INVALID_ARGUMENT.withDescription("sku is required").asRuntimeException();
        }
        Integer available = STOCK.get(sku);
        if (available == null) {
            throw Status.NOT_FOUND.withDescription("Unknown sku " + sku).asRuntimeException();
        }
        return available;
    }

    private static StockSnapshot snapshot(String sku, int available, int revision) {
        return StockSnapshot.newBuilder()
                .setSku(sku)
                .setAvailable(available)
                .setRevision(revision)
                .build();
    }

    private static boolean waitForWork(Context call, long millis) {
        CountDownLatch cancelled = new CountDownLatch(1);
        Context.CancellationListener listener = ignored -> cancelled.countDown();
        call.addListener(listener, Runnable::run);
        try {
            return !cancelled.await(millis, TimeUnit.MILLISECONDS) && !call.isCancelled();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw Status.CANCELLED.withDescription("Inventory worker interrupted").asRuntimeException();
        } finally {
            call.removeListener(listener);
        }
    }
}
