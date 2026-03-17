import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Problem 3: DNS Cache with TTL (Time To Live)
 *
 * Concepts: Hash table with custom Entry class, chaining collision resolution,
 *           time-based expiration, LRU eviction, cache hit/miss metrics.
 */
public class Problem3_DNSCache {

    /**
     * Represents a cached DNS entry with TTL.
     */
    static class DNSEntry {
        final String domain;
        final String ipAddress;
        final long createdAt;   // System.nanoTime()
        final long ttlMillis;
        volatile long lastAccessTime;

        DNSEntry(String domain, String ipAddress, long ttlMillis) {
            this.domain = domain;
            this.ipAddress = ipAddress;
            this.ttlMillis = ttlMillis;
            this.createdAt = System.nanoTime();
            this.lastAccessTime = this.createdAt;
        }

        boolean isExpired() {
            return (System.nanoTime() - createdAt) / 1_000_000 >= ttlMillis;
        }

        void touch() {
            this.lastAccessTime = System.nanoTime();
        }
    }

    /**
     * Result of a DNS resolution.
     */
    static class ResolveResult {
        final String ipAddress;
        final String status; // HIT, MISS, EXPIRED
        final double lookupTimeMs;

        ResolveResult(String ipAddress, String status, double lookupTimeMs) {
            this.ipAddress = ipAddress;
            this.status = status;
            this.lookupTimeMs = lookupTimeMs;
        }

        @Override
        public String toString() {
            return String.format("%-15s [Cache %s] (%.2fms)", ipAddress, status, lookupTimeMs);
        }
    }

    // Main cache: domain -> DNS entry (using LinkedHashMap for LRU access order)
    private final LinkedHashMap<String, DNSEntry> cache;
    private final int maxCapacity;
    private final long defaultTTLMillis;

    // Metrics
    private final AtomicLong hits = new AtomicLong(0);
    private final AtomicLong misses = new AtomicLong(0);
    private final AtomicLong expirations = new AtomicLong(0);
    private double totalLookupTimeMs = 0;
    private long totalLookups = 0;

    // Simulated upstream DNS for demo purposes
    private final Map<String, String> upstreamDNS = new ConcurrentHashMap<>();

    // Background cleanup
    private final ScheduledExecutorService cleaner;

    public Problem3_DNSCache(int maxCapacity, long defaultTTLMillis) {
        this.maxCapacity = maxCapacity;
        this.defaultTTLMillis = defaultTTLMillis;

        // LinkedHashMap in access-order mode for LRU eviction
        this.cache = new LinkedHashMap<>(maxCapacity, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, DNSEntry> eldest) {
                return size() > maxCapacity;
            }
        };

        // Seed upstream DNS
        upstreamDNS.put("google.com", "172.217.14.206");
        upstreamDNS.put("facebook.com", "157.240.1.35");
        upstreamDNS.put("twitter.com", "104.244.42.65");
        upstreamDNS.put("amazon.com", "176.32.103.205");
        upstreamDNS.put("github.com", "140.82.121.3");
        upstreamDNS.put("stackoverflow.com", "151.101.1.69");
        upstreamDNS.put("netflix.com", "52.94.228.167");
        upstreamDNS.put("reddit.com", "151.101.129.140");

        // Background thread to clean expired entries every second
        cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dns-cache-cleaner");
            t.setDaemon(true);
            return t;
        });
        cleaner.scheduleAtFixedRate(this::removeExpiredEntries, 1, 1, TimeUnit.SECONDS);
    }

    /**
     * Resolve a domain name. Checks cache first, falls back to upstream DNS.
     */
    public synchronized ResolveResult resolve(String domain) {
        long start = System.nanoTime();
        domain = domain.toLowerCase().trim();

        DNSEntry entry = cache.get(domain);

        if (entry != null && !entry.isExpired()) {
            // Cache HIT
            entry.touch();
            hits.incrementAndGet();
            double elapsed = (System.nanoTime() - start) / 1_000_000.0;
            recordLookupTime(elapsed);
            return new ResolveResult(entry.ipAddress, "HIT", elapsed);
        }

        if (entry != null) {
            // Expired entry — remove it
            cache.remove(domain);
            expirations.incrementAndGet();
        }

        // Cache MISS — query upstream
        misses.incrementAndGet();
        String ip = queryUpstreamDNS(domain);
        String status = entry != null ? "EXPIRED" : "MISS";

        if (ip != null) {
            cache.put(domain, new DNSEntry(domain, ip, defaultTTLMillis));
        }

        double elapsed = (System.nanoTime() - start) / 1_000_000.0;
        recordLookupTime(elapsed);
        return new ResolveResult(ip != null ? ip : "NXDOMAIN", status, elapsed);
    }

    /**
     * Manually add a DNS entry (e.g., from /etc/hosts).
     */
    public synchronized void addEntry(String domain, String ipAddress, long ttlMillis) {
        cache.put(domain.toLowerCase().trim(), new DNSEntry(domain, ipAddress, ttlMillis));
    }

    /**
     * Invalidate a specific cache entry.
     */
    public synchronized boolean invalidate(String domain) {
        return cache.remove(domain.toLowerCase().trim()) != null;
    }

    /**
     * Remove all expired entries (called by background thread).
     */
    synchronized void removeExpiredEntries() {
        cache.entrySet().removeIf(e -> e.getValue().isExpired());
    }

    /**
     * Simulates querying an upstream DNS server with realistic latency.
     */
    private String queryUpstreamDNS(String domain) {
        // Simulate network latency
        try {
            Thread.sleep(2); // Simulated 2ms upstream query
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return upstreamDNS.get(domain);
    }

    private void recordLookupTime(double ms) {
        totalLookupTimeMs += ms;
        totalLookups++;
    }

    /**
     * Get cache performance statistics.
     */
    public synchronized String getCacheStats() {
        long h = hits.get();
        long m = misses.get();
        long total = h + m;
        double hitRate = total > 0 ? (h * 100.0 / total) : 0;
        double avgTime = totalLookups > 0 ? totalLookupTimeMs / totalLookups : 0;

        return String.format(
                "Cache Stats: Entries=%d/%d, Hits=%,d, Misses=%,d, Expirations=%,d, Hit Rate=%.1f%%, Avg Lookup=%.2fms",
                cache.size(), maxCapacity, h, m, expirations.get(), hitRate, avgTime
        );
    }

    public void shutdown() {
        cleaner.shutdown();
    }

    // ======================== DEMO ========================
    public static void main(String[] args) throws InterruptedException {
        // Cache max 5 entries, TTL = 3 seconds (short for demo)
        Problem3_DNSCache dnsCache = new Problem3_DNSCache(5, 3000);

        System.out.println("=== DNS Cache with TTL ===\n");

        // First resolution — cache miss
        System.out.println("resolve(\"google.com\")      -> " + dnsCache.resolve("google.com"));
        // Second — cache hit
        System.out.println("resolve(\"google.com\")      -> " + dnsCache.resolve("google.com"));

        System.out.println("resolve(\"facebook.com\")    -> " + dnsCache.resolve("facebook.com"));
        System.out.println("resolve(\"twitter.com\")     -> " + dnsCache.resolve("twitter.com"));
        System.out.println("resolve(\"github.com\")      -> " + dnsCache.resolve("github.com"));
        System.out.println("resolve(\"amazon.com\")      -> " + dnsCache.resolve("amazon.com"));

        // Cache is full (5); this will evict the LRU entry (google.com hasn't been accessed recently)
        System.out.println("\nresolve(\"netflix.com\")     -> " + dnsCache.resolve("netflix.com"));

        // google.com was evicted (LRU)
        System.out.println("resolve(\"google.com\")      -> " + dnsCache.resolve("google.com"));

        System.out.println("\n" + dnsCache.getCacheStats());

        // Wait for TTL expiration
        System.out.println("\n--- Waiting 4 seconds for TTL expiration ---");
        Thread.sleep(4000);

        System.out.println("resolve(\"google.com\")      -> " + dnsCache.resolve("google.com"));
        System.out.println("resolve(\"unknown.xyz\")     -> " + dnsCache.resolve("unknown.xyz"));

        System.out.println("\n" + dnsCache.getCacheStats());

        // Benchmark: many lookups
        System.out.println("\n=== Benchmark: 100,000 lookups ===");
        String[] domains = {"google.com", "facebook.com", "twitter.com", "github.com", "amazon.com"};
        long start = System.nanoTime();
        for (int i = 0; i < 100_000; i++) {
            dnsCache.resolve(domains[i % domains.length]);
        }
        long elapsed = System.nanoTime() - start;
        System.out.printf("100,000 lookups in %.2f ms (%.3f ms/lookup)%n",
                elapsed / 1_000_000.0, elapsed / 1_000_000.0 / 100_000);
        System.out.println(dnsCache.getCacheStats());

        dnsCache.shutdown();
    }
}
