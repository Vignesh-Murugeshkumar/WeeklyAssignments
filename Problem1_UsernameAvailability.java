import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Problem 1: Social Media Username Availability Checker
 *
 * Concepts: Hash table O(1) lookup, collision handling, frequency counting.
 */
public class Problem1_UsernameAvailability {

    // Username -> UserId mapping for O(1) existence checks
    private final ConcurrentHashMap<String, Long> usernameToUserId = new ConcurrentHashMap<>();

    // Frequency counter: username -> number of check attempts
    private final ConcurrentHashMap<String, AtomicLong> attemptFrequency = new ConcurrentHashMap<>();

    // Auto-incrementing user ID
    private final AtomicLong nextUserId = new AtomicLong(1);

    /**
     * Check if a username is available. O(1) lookup via HashMap.
     */
    public boolean checkAvailability(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be null or blank");
        }
        String normalized = username.toLowerCase().trim();

        // Track attempt frequency
        attemptFrequency.computeIfAbsent(normalized, k -> new AtomicLong(0)).incrementAndGet();

        return !usernameToUserId.containsKey(normalized);
    }

    /**
     * Register a username. Returns the assigned userId, or -1 if already taken.
     */
    public long registerUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be null or blank");
        }
        String normalized = username.toLowerCase().trim();
        long userId = nextUserId.getAndIncrement();

        // putIfAbsent is atomic — prevents race conditions
        Long existing = usernameToUserId.putIfAbsent(normalized, userId);
        if (existing != null) {
            // Username was already taken; roll back is fine since IDs don't need to be contiguous
            return -1;
        }
        return userId;
    }

    /**
     * Suggest alternative available usernames if the requested one is taken.
     * Strategies: append numbers, insert separators, modify characters.
     */
    public List<String> suggestAlternatives(String username) {
        String normalized = username.toLowerCase().trim();
        List<String> suggestions = new ArrayList<>();

        // Strategy 1: Append numbers
        for (int i = 1; i <= 10 && suggestions.size() < 5; i++) {
            String candidate = normalized + i;
            if (!usernameToUserId.containsKey(candidate)) {
                suggestions.add(candidate);
            }
        }

        // Strategy 2: Insert separators (dot, underscore, hyphen)
        char[] separators = {'.', '_', '-'};
        for (char sep : separators) {
            if (suggestions.size() >= 10) break;
            // Insert separator at various positions
            for (int i = 1; i < normalized.length() && suggestions.size() < 10; i++) {
                String candidate = normalized.substring(0, i) + sep + normalized.substring(i);
                if (!usernameToUserId.containsKey(candidate)) {
                    suggestions.add(candidate);
                    break; // one per separator type
                }
            }
        }

        // Strategy 3: Append random suffixes
        String[] suffixes = {"_official", "_real", "_x", "00", "99"};
        for (String suffix : suffixes) {
            if (suggestions.size() >= 10) break;
            String candidate = normalized + suffix;
            if (!usernameToUserId.containsKey(candidate)) {
                suggestions.add(candidate);
            }
        }

        return suggestions.stream().distinct().limit(10).collect(Collectors.toList());
    }

    /**
     * Get the most attempted username(s).
     */
    public Map.Entry<String, Long> getMostAttempted() {
        return attemptFrequency.entrySet().stream()
                .max(Comparator.comparingLong(e -> e.getValue().get()))
                .map(e -> Map.entry(e.getKey(), e.getValue().get()))
                .orElse(null);
    }

    /**
     * Get top N most attempted usernames.
     */
    public List<Map.Entry<String, Long>> getTopAttempted(int n) {
        return attemptFrequency.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue().get(), a.getValue().get()))
                .limit(n)
                .map(e -> Map.entry(e.getKey(), e.getValue().get()))
                .collect(Collectors.toList());
    }

    public int getTotalRegistered() {
        return usernameToUserId.size();
    }

    // ======================== DEMO ========================
    public static void main(String[] args) {
        Problem1_UsernameAvailability checker = new Problem1_UsernameAvailability();

        // Pre-register some users
        System.out.println("=== Registering Users ===");
        String[] existingUsers = {"john_doe", "jane_smith", "admin", "user123", "cool_cat"};
        for (String user : existingUsers) {
            long id = checker.registerUsername(user);
            System.out.printf("Registered '%s' -> userId: %d%n", user, id);
        }

        System.out.println("\n=== Checking Availability ===");
        System.out.printf("checkAvailability(\"john_doe\")  -> %b (expected: false)%n",
                checker.checkAvailability("john_doe"));
        System.out.printf("checkAvailability(\"jane_smith\") -> %b (expected: false)%n",
                checker.checkAvailability("jane_smith"));
        System.out.printf("checkAvailability(\"new_user\")   -> %b (expected: true)%n",
                checker.checkAvailability("new_user"));

        // Simulate multiple attempts on "admin"
        System.out.println("\n=== Simulating Popularity ===");
        for (int i = 0; i < 10_543; i++) {
            checker.checkAvailability("admin");
        }
        for (int i = 0; i < 5_000; i++) {
            checker.checkAvailability("john_doe");
        }

        Map.Entry<String, Long> mostAttempted = checker.getMostAttempted();
        System.out.printf("getMostAttempted() -> \"%s\" (%,d attempts)%n",
                mostAttempted.getKey(), mostAttempted.getValue());

        System.out.println("\n=== Suggesting Alternatives ===");
        List<String> suggestions = checker.suggestAlternatives("john_doe");
        System.out.printf("suggestAlternatives(\"john_doe\") -> %s%n", suggestions);

        // Concurrency benchmark
        System.out.println("\n=== Concurrency Benchmark ===");
        long start = System.nanoTime();
        int totalChecks = 100_000;
        for (int i = 0; i < totalChecks; i++) {
            checker.checkAvailability("test_user_" + (i % 1000));
        }
        long elapsed = System.nanoTime() - start;
        System.out.printf("%,d checks in %.2f ms (%.0f checks/ms)%n",
                totalChecks, elapsed / 1_000_000.0, totalChecks / (elapsed / 1_000_000.0));

        System.out.println("\nTotal registered users: " + checker.getTotalRegistered());
    }
}
