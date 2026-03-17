import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Problem 2: E-commerce Flash Sale Inventory Manager
 *
 * Concepts: Hash table for instant stock lookup, synchronized operations,
 *           waiting list with FIFO ordering, atomic thread safety.
 */
public class Problem2_FlashSaleInventory {

    // Product -> current stock count (atomic for thread safety)
    private final ConcurrentHashMap<String, AtomicInteger> stockMap = new ConcurrentHashMap<>();

    // Product -> waiting list (FIFO queue of user IDs)
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<Long>> waitingLists = new ConcurrentHashMap<>();

    // Product -> list of successful purchase records
    private final ConcurrentHashMap<String, List<PurchaseRecord>> purchaseHistory = new ConcurrentHashMap<>();

    // Track total purchase attempts per product
    private final ConcurrentHashMap<String, AtomicInteger> purchaseAttempts = new ConcurrentHashMap<>();

    public static class PurchaseRecord {
        public final String productId;
        public final long userId;
        public final long timestamp;

        public PurchaseRecord(String productId, long userId) {
            this.productId = productId;
            this.userId = userId;
            this.timestamp = System.currentTimeMillis();
        }

        @Override
        public String toString() {
            return String.format("PurchaseRecord{product='%s', user=%d, time=%d}", productId, userId, timestamp);
        }
    }

    public static class PurchaseResult {
        public final boolean success;
        public final int remainingStock;
        public final int waitlistPosition; // -1 if not on waitlist
        public final String message;

        private PurchaseResult(boolean success, int remainingStock, int waitlistPosition, String message) {
            this.success = success;
            this.remainingStock = remainingStock;
            this.waitlistPosition = waitlistPosition;
            this.message = message;
        }

        static PurchaseResult success(int remaining) {
            return new PurchaseResult(true, remaining, -1,
                    String.format("Success, %d units remaining", remaining));
        }

        static PurchaseResult waitlisted(int position) {
            return new PurchaseResult(false, 0, position,
                    String.format("Added to waiting list, position #%d", position));
        }

        static PurchaseResult error(String msg) {
            return new PurchaseResult(false, -1, -1, msg);
        }

        @Override
        public String toString() {
            return message;
        }
    }

    /**
     * Add a product with initial stock.
     */
    public void addProduct(String productId, int initialStock) {
        stockMap.put(productId, new AtomicInteger(initialStock));
        waitingLists.put(productId, new ConcurrentLinkedQueue<>());
        purchaseHistory.put(productId, Collections.synchronizedList(new ArrayList<>()));
        purchaseAttempts.put(productId, new AtomicInteger(0));
    }

    /**
     * Check stock for a product in O(1) time.
     */
    public int checkStock(String productId) {
        AtomicInteger stock = stockMap.get(productId);
        if (stock == null) return -1; // Product not found
        return stock.get();
    }

    /**
     * Attempt to purchase an item. Thread-safe via atomic CAS operation.
     */
    public PurchaseResult purchaseItem(String productId, long userId) {
        AtomicInteger stock = stockMap.get(productId);
        if (stock == null) {
            return PurchaseResult.error("Product not found: " + productId);
        }

        purchaseAttempts.get(productId).incrementAndGet();

        // Atomic decrement with CAS loop — no overselling possible
        while (true) {
            int current = stock.get();
            if (current <= 0) {
                // Out of stock — add to waiting list
                ConcurrentLinkedQueue<Long> waitlist = waitingLists.get(productId);
                waitlist.add(userId);
                return PurchaseResult.waitlisted(waitlist.size());
            }
            if (stock.compareAndSet(current, current - 1)) {
                // Successfully decremented
                purchaseHistory.get(productId).add(new PurchaseRecord(productId, userId));
                return PurchaseResult.success(current - 1);
            }
            // CAS failed — another thread modified concurrently, retry
        }
    }

    /**
     * Restock a product and fulfill waiting list orders.
     */
    public int restockProduct(String productId, int additionalUnits) {
        AtomicInteger stock = stockMap.get(productId);
        if (stock == null) return -1;

        ConcurrentLinkedQueue<Long> waitlist = waitingLists.get(productId);
        int fulfilled = 0;

        // Fulfill waitlisted users first
        for (int i = 0; i < additionalUnits && !waitlist.isEmpty(); i++) {
            Long userId = waitlist.poll();
            if (userId != null) {
                purchaseHistory.get(productId).add(new PurchaseRecord(productId, userId));
                fulfilled++;
            }
        }

        // Add remaining stock
        int remaining = additionalUnits - fulfilled;
        if (remaining > 0) {
            stock.addAndGet(remaining);
        }

        return fulfilled;
    }

    /**
     * Get waiting list size for a product.
     */
    public int getWaitlistSize(String productId) {
        ConcurrentLinkedQueue<Long> waitlist = waitingLists.get(productId);
        return waitlist == null ? 0 : waitlist.size();
    }

    /**
     * Get sale statistics for a product.
     */
    public String getStatistics(String productId) {
        int stock = checkStock(productId);
        int attempts = purchaseAttempts.getOrDefault(productId, new AtomicInteger(0)).get();
        int sold = purchaseHistory.getOrDefault(productId, Collections.emptyList()).size();
        int waitlisted = getWaitlistSize(productId);

        return String.format(
                "Product: %s | Stock: %d | Sold: %d | Attempts: %,d | Waitlisted: %d | Conversion: %.1f%%",
                productId, stock, sold, attempts, waitlisted,
                attempts > 0 ? (sold * 100.0 / attempts) : 0
        );
    }

    // ======================== DEMO ========================
    public static void main(String[] args) throws InterruptedException {
        Problem2_FlashSaleInventory inventory = new Problem2_FlashSaleInventory();

        String product = "IPHONE15_256GB";
        inventory.addProduct(product, 100);

        System.out.println("=== Flash Sale Inventory Manager ===\n");

        // Check initial stock
        System.out.printf("checkStock(\"%s\") -> %d units available%n%n", product, inventory.checkStock(product));

        // Simulate purchases
        System.out.println("=== Processing Purchases ===");
        for (int i = 1; i <= 103; i++) {
            PurchaseResult result = inventory.purchaseItem(product, i);
            if (i <= 3 || i >= 99) {
                System.out.printf("purchaseItem(\"%s\", userId=%d) -> %s%n", product, i, result);
            } else if (i == 4) {
                System.out.println("... (processing purchases 4 through 98) ...");
            }
        }

        System.out.println("\n=== Statistics ===");
        System.out.println(inventory.getStatistics(product));

        // Restock and fulfill waitlist
        System.out.println("\n=== Restocking ===");
        int fulfilled = inventory.restockProduct(product, 5);
        System.out.printf("Restocked 5 units -> %d waitlisted orders fulfilled%n", fulfilled);
        System.out.println(inventory.getStatistics(product));

        // Concurrency benchmark: simulate 50,000 concurrent buyers
        System.out.println("\n=== Concurrency Benchmark ===");
        String flashProduct = "PS5_BUNDLE";
        inventory.addProduct(flashProduct, 100);

        Thread[] threads = new Thread[10];
        long start = System.nanoTime();
        for (int t = 0; t < threads.length; t++) {
            final int threadId = t;
            threads[t] = new Thread(() -> {
                for (int i = 0; i < 5000; i++) {
                    inventory.purchaseItem(flashProduct, threadId * 5000L + i);
                }
            });
            threads[t].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        long elapsed = System.nanoTime() - start;

        System.out.printf("50,000 concurrent purchase attempts in %.2f ms%n", elapsed / 1_000_000.0);
        System.out.println(inventory.getStatistics(flashProduct));
        System.out.printf("Waitlist size: %d (expected: ~49,900)%n", inventory.getWaitlistSize(flashProduct));
    }
}
