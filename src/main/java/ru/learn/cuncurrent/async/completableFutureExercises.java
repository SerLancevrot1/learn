package ru.learn.cuncurrent.async;

import lombok.SneakyThrows;

import java.util.concurrent.CompletableFuture;

public class completableFutureExercises {

    @SneakyThrows
    public static void main(String[] args) {
        var order = new CompletableFuture<Integer>();
        System.out.println(order.isDone());

        boolean first = order.complete(42);  // TODO: попытка записать 42
        boolean second = order.complete(99); // TODO: попытка записать 99

        System.out.println(first);
        System.out.println(second);
        System.out.println(order.join());
    }
}
