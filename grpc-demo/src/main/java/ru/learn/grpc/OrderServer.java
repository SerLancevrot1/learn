package ru.learn.grpc;

import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.ProtoReflectionServiceV1;
import io.grpc.stub.StreamObserver;
import ru.learn.grpc.contract.CheckAvailabilityRequest;
import ru.learn.grpc.contract.CheckAvailabilityResponse;
import ru.learn.grpc.contract.GetStockRequest;
import ru.learn.grpc.contract.InventoryServiceGrpc;
import ru.learn.grpc.contract.InventoryServiceGrpc.InventoryServiceBlockingStub;
import ru.learn.grpc.contract.OrderServiceGrpc;
import ru.learn.grpc.contract.StockSnapshot;

import java.net.InetSocketAddress;

public final class OrderServer extends OrderServiceGrpc.OrderServiceImplBase {

    static final String HOST = "127.0.0.1";
    static final int PORT = 50052;

    private final InventoryServiceBlockingStub inventory;

    private OrderServer(InventoryServiceBlockingStub inventory) {
        this.inventory = inventory;
    }

    public static void main(String[] args) throws Exception {
        ManagedChannel inventoryChannel = ManagedChannelBuilder.forAddress(InventoryServer.HOST, InventoryServer.PORT)
                .usePlaintext()
                .build();
        try {
            Server server = NettyServerBuilder.forAddress(new InetSocketAddress(HOST, PORT))
                    .addService(new OrderServer(InventoryServiceGrpc.newBlockingStub(inventoryChannel)))
                    .addService(ProtoReflectionServiceV1.newInstance())
                    .build()
                    .start();
            System.out.printf("OrderService listening on %s:%d%n", HOST, PORT);
            server.awaitTermination();
        } finally {
            inventoryChannel.shutdownNow();
        }
    }

    @Override
    public void checkAvailability(CheckAvailabilityRequest request,
                                  StreamObserver<CheckAvailabilityResponse> responseObserver) {
        if (request.getQuantity() <= 0) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription("quantity must be positive").asRuntimeException());
            return;
        }

        String sku = request.getSku();
        System.out.printf("Order.CheckAvailability -> Inventory.GetStock sku=%s deadline=%s%n",
                sku, Context.current().getDeadline());

        StockSnapshot stock;
        try {
            // grpc-java propagates the active server Context to this outgoing call.
            stock = inventory.getStock(GetStockRequest.newBuilder().setSku(sku).build());
        } catch (StatusRuntimeException failure) {
            System.out.printf("Order: Inventory.GetStock ended with %s%n", failure.getStatus().getCode());
            responseObserver.onError(failure.getStatus().asRuntimeException());
            return;
        }

        responseObserver.onNext(CheckAvailabilityResponse.newBuilder()
                .setSku(sku)
                .setRequested(request.getQuantity())
                .setAvailable(stock.getAvailable())
                .setCanFulfill(stock.getAvailable() >= request.getQuantity())
                .build());
        responseObserver.onCompleted();
    }
}
