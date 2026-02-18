package com.learning;

import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Supplier;

public class ResilientCompletableFuturePipeline {

    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(8);
    private static final ScheduledExecutorService SCHEDULER = Executors.newScheduledThreadPool(1);

    public static void main(String[] args) {
        System.out.println("Java: " + System.getProperty("java.version"));

        for (int i = 1; i <= 5; i++) {
            System.out.println("\n--- Run " + i + " ---");
            long start = System.nanoTime();

            CompletableFuture<OrderView> pipeline =
                    fetchUser("u-123")
                            .thenCompose(user ->
                                    // inventory + price in parallel, both resilient
                                    fetchInventory("item-9")
                                            .thenCombine(fetchPrice("item-9"),
                                                    (inv, price) -> new OrderView(user, inv, price))
                            )
                            .handle((view, ex) -> {
                                // Final safety net: if something escaped, return a safe default
                                if (ex != null) {
                                    System.out.println("Final pipeline error: " + rootMessage(ex));
                                    return OrderView.safeDefault();
                                }
                                return view;
                            });

            OrderView result = pipeline.join(); // for demo; in real apps prefer async boundary
            long end = System.nanoTime();

            System.out.println("Result: " + result);
            System.out.printf("Total time: %.2f ms%n", (end - start) / 1_000_000.0);
        }

        shutdown();
    }

    // ---------- Resilient service calls ----------

    private static CompletableFuture<User> fetchUser(String userId) {
        return resilientCall(
                "UserService",
                () -> simulateUserService(userId),
                250, TimeUnit.MILLISECONDS,
                new User("unknown", "Guest") // fallback
        );
    }

    private static CompletableFuture<Inventory> fetchInventory(String sku) {
        return resilientCall(
                "InventoryService",
                () -> simulateInventoryService(sku),
                300, TimeUnit.MILLISECONDS,
                new Inventory(sku, 0) // fallback: assume out of stock
        );
    }

    private static CompletableFuture<Price> fetchPrice(String sku) {
        return resilientCall(
                "PricingService",
                () -> simulatePricingService(sku),
                300, TimeUnit.MILLISECONDS,
                new Price(sku, 9999.0) // fallback: "safe high" price (example)
        );
    }

    /**
     * A reusable resilience wrapper:
     * - runs async work
     * - applies timeout
     * - on error/timeout uses fallback
     */
    private static <T> CompletableFuture<T> resilientCall(
            String name,
            Supplier<T> blockingWork,
            long timeout,
            TimeUnit unit,
            T fallbackValue
    ) {
        long start = System.nanoTime();

        CompletableFuture<T> call = CompletableFuture.supplyAsync(() -> {
            System.out.println(name + " started on " + Thread.currentThread().getName());
            return blockingWork.get();
        }, WORKERS);

        CompletableFuture<T> timed = withTimeout(call, timeout, unit);

        return timed.handle((value, ex) -> {
            long end = System.nanoTime();
            double ms = (end - start) / 1_000_000.0;

            if (ex != null) {
                System.out.println(name + " failed/timeout after " + String.format("%.2f", ms) +
                        " ms => fallback. Cause: " + rootMessage(ex));
                return fallbackValue;
            } else {
                System.out.println(name + " success in " + String.format("%.2f", ms) + " ms");
                return value;
            }
        });
    }

    // ---------- Timeout utility for Java 8 ----------

    /**
     * Returns a future that completes with the original future OR fails with TimeoutException.
     */
    private static <T> CompletableFuture<T> withTimeout(CompletableFuture<T> original,
                                                        long timeout,
                                                        TimeUnit unit) {
        CompletableFuture<T> timeoutFuture = new CompletableFuture<>();

        SCHEDULER.schedule(() ->
                        timeoutFuture.completeExceptionally(new TimeoutException("Timeout after " + timeout + " " + unit)),
                timeout, unit);

        // whichever completes first wins
        return original.applyToEither(timeoutFuture, Function.identity());
    }

    // ---------- Simulated services (slow + failure) ----------

    private static User simulateUserService(String userId) {
        randomDelay(50, 400);
        randomFail(0.2); // 20% failure
        return new User(userId, "Ranjith");
    }

    private static Inventory simulateInventoryService(String sku) {
        randomDelay(50, 500);
        randomFail(0.25); // 25% failure
        int qty = ThreadLocalRandom.current().nextInt(0, 20);
        return new Inventory(sku, qty);
    }

    private static Price simulatePricingService(String sku) {
        randomDelay(50, 500);
        randomFail(0.25); // 25% failure
        double price = 199.0 + ThreadLocalRandom.current().nextDouble(0, 200);
        return new Price(sku, price);
    }

    private static void randomDelay(int minMs, int maxMs) {
        int delay = ThreadLocalRandom.current().nextInt(minMs, maxMs + 1);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted");
        }
    }

    private static void randomFail(double probability) {
        if (ThreadLocalRandom.current().nextDouble() < probability) {
            throw new RuntimeException("Simulated service error");
        }
    }

    private static String rootMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null) t = t.getCause();
        return t.getClass().getSimpleName() + ": " + t.getMessage();
    }

    private static void shutdown() {
        WORKERS.shutdown();
        SCHEDULER.shutdown();
    }

    // ---------- Simple DTOs ----------

    static class User {
        final String id;
        final String name;

        User(String id, String name) { this.id = id; this.name = name; }

        @Override public String toString() { return "User{id='" + id + "', name='" + name + "'}"; }
    }

    static class Inventory {
        final String sku;
        final int qty;

        Inventory(String sku, int qty) { this.sku = sku; this.qty = qty; }

        @Override public String toString() { return "Inventory{sku='" + sku + "', qty=" + qty + "}"; }
    }

    static class Price {
        final String sku;
        final double amount;

        Price(String sku, double amount) { this.sku = sku; this.amount = amount; }

        @Override public String toString() { return "Price{sku='" + sku + "', amount=" + String.format("%.2f", amount) + "}"; }
    }

    static class OrderView {
        final User user;
        final Inventory inventory;
        final Price price;

        OrderView(User user, Inventory inventory, Price price) {
            this.user = user;
            this.inventory = inventory;
            this.price = price;
        }

        static OrderView safeDefault() {
            return new OrderView(new User("unknown", "Guest"),
                    new Inventory("unknown", 0),
                    new Price("unknown", 9999.0));
        }

        @Override public String toString() {
            return "OrderView{" + user + ", " + inventory + ", " + price + "}";
        }
    }
}
