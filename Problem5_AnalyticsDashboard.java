import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Problem 5: Real-Time Analytics Dashboard for Website Traffic
 *
 * Concepts: Frequency counting, multiple hash tables for different dimensions,
 *           top-N queries, unique visitor tracking.
 */
public class Problem5_AnalyticsDashboard {

    /**
     * Represents a single page view event.
     */
    static class PageViewEvent {
        final String url;
        final String userId;
        final String source; // google, facebook, direct, etc.
        final long timestamp;

        PageViewEvent(String url, String userId, String source) {
            this.url = url;
            this.userId = userId;
            this.source = source;
            this.timestamp = System.currentTimeMillis();
        }
    }

    /**
     * Dashboard snapshot for the current state.
     */
    static class DashboardSnapshot {
        final List<PageStats> topPages;
        final Map<String, Long> trafficSources;
        final long totalPageViews;
        final long totalUniqueVisitors;
        final long snapshotTime;

        DashboardSnapshot(List<PageStats> topPages, Map<String, Long> trafficSources,
                          long totalPageViews, long totalUniqueVisitors) {
            this.topPages = topPages;
            this.trafficSources = trafficSources;
            this.totalPageViews = totalPageViews;
            this.totalUniqueVisitors = totalUniqueVisitors;
            this.snapshotTime = System.currentTimeMillis();
        }
    }

    static class PageStats implements Comparable<PageStats> {
        final String url;
        final long views;
        final int uniqueVisitors;

        PageStats(String url, long views, int uniqueVisitors) {
            this.url = url;
            this.views = views;
            this.uniqueVisitors = uniqueVisitors;
        }

        @Override
        public int compareTo(PageStats other) {
            return Long.compare(other.views, this.views); // descending
        }
    }

    // Page URL -> total view count
    private final ConcurrentHashMap<String, AtomicLong> pageViews = new ConcurrentHashMap<>();

    // Page URL -> set of unique user IDs
    private final ConcurrentHashMap<String, Set<String>> uniqueVisitors = new ConcurrentHashMap<>();

    // Traffic source -> count
    private final ConcurrentHashMap<String, AtomicLong> trafficSources = new ConcurrentHashMap<>();

    // Global counters
    private final AtomicLong totalEvents = new AtomicLong(0);
    private final Set<String> globalUniqueVisitors = ConcurrentHashMap.newKeySet();

    /**
     * Process an incoming page view event. O(1) amortized.
     */
    public void processEvent(PageViewEvent event) {
        // Increment page view count
        pageViews.computeIfAbsent(event.url, k -> new AtomicLong(0)).incrementAndGet();

        // Track unique visitors per page
        uniqueVisitors.computeIfAbsent(event.url, k -> ConcurrentHashMap.newKeySet()).add(event.userId);

        // Track traffic source
        trafficSources.computeIfAbsent(event.source.toLowerCase(), k -> new AtomicLong(0)).incrementAndGet();

        // Global counters
        totalEvents.incrementAndGet();
        globalUniqueVisitors.add(event.userId);
    }

    /**
     * Convenience method to process an event from raw parameters.
     */
    public void processEvent(String url, String userId, String source) {
        processEvent(new PageViewEvent(url, userId, source));
    }

    /**
     * Get a dashboard snapshot with top N pages and traffic source breakdown.
     */
    public DashboardSnapshot getDashboard(int topN) {
        // Build top pages using a PriorityQueue (min-heap of size N)
        PriorityQueue<PageStats> minHeap = new PriorityQueue<>(Comparator.comparingLong(p -> p.views));

        for (Map.Entry<String, AtomicLong> entry : pageViews.entrySet()) {
            String url = entry.getKey();
            long views = entry.getValue().get();
            Set<String> visitors = uniqueVisitors.getOrDefault(url, Collections.emptySet());
            PageStats stats = new PageStats(url, views, visitors.size());

            minHeap.offer(stats);
            if (minHeap.size() > topN) {
                minHeap.poll(); // Remove smallest
            }
        }

        // Extract and sort descending
        List<PageStats> topPages = new ArrayList<>(minHeap);
        topPages.sort(Comparator.comparingLong((PageStats p) -> p.views).reversed());

        // Traffic source percentages
        long totalSourceViews = trafficSources.values().stream()
                .mapToLong(AtomicLong::get).sum();
        Map<String, Long> sourceBreakdown = new LinkedHashMap<>();
        trafficSources.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue().get(), a.getValue().get()))
                .forEach(e -> sourceBreakdown.put(e.getKey(), e.getValue().get()));

        return new DashboardSnapshot(topPages, sourceBreakdown,
                totalEvents.get(), globalUniqueVisitors.size());
    }

    /**
     * Get stats for a specific page.
     */
    public PageStats getPageStats(String url) {
        long views = pageViews.getOrDefault(url, new AtomicLong(0)).get();
        int unique = uniqueVisitors.getOrDefault(url, Collections.emptySet()).size();
        return new PageStats(url, views, unique);
    }

    /**
     * Format dashboard as a readable string.
     */
    public String formatDashboard(int topN) {
        DashboardSnapshot snapshot = getDashboard(topN);
        StringBuilder sb = new StringBuilder();

        sb.append("=== Real-Time Analytics Dashboard ===\n");
        sb.append(String.format("Total Page Views: %,d | Unique Visitors: %,d\n\n",
                snapshot.totalPageViews, snapshot.totalUniqueVisitors));

        sb.append("Top Pages:\n");
        int rank = 1;
        for (PageStats page : snapshot.topPages) {
            sb.append(String.format("  %d. %-40s - %,d views (%,d unique)\n",
                    rank++, page.url, page.views, page.uniqueVisitors));
        }

        long totalSourceViews = snapshot.trafficSources.values().stream()
                .mapToLong(Long::longValue).sum();
        sb.append("\nTraffic Sources:\n");
        for (Map.Entry<String, Long> source : snapshot.trafficSources.entrySet()) {
            double pct = totalSourceViews > 0 ? (source.getValue() * 100.0 / totalSourceViews) : 0;
            sb.append(String.format("  %-15s: %,8d (%.1f%%)\n", source.getKey(), source.getValue(), pct));
        }

        return sb.toString();
    }

    // ======================== DEMO ========================
    public static void main(String[] args) {
        Problem5_AnalyticsDashboard analytics = new Problem5_AnalyticsDashboard();
        Random random = new Random(42);

        System.out.println("=== Real-Time Analytics Dashboard ===\n");

        // Simulate page URLs
        String[] pages = {
                "/article/breaking-news", "/sports/championship", "/tech/ai-update",
                "/politics/election", "/entertainment/movies", "/health/fitness",
                "/business/stocks", "/science/space", "/lifestyle/food", "/opinion/editorial"
        };

        // Simulate traffic sources
        String[] sources = {"google", "direct", "facebook", "twitter", "reddit", "email"};
        double[] sourceWeights = {0.45, 0.30, 0.15, 0.05, 0.03, 0.02};

        // Generate 100,000 simulated events
        System.out.println("Generating 100,000 page view events...");
        long start = System.nanoTime();

        for (int i = 0; i < 100_000; i++) {
            // Pages follow a skewed distribution (breaking news gets most views)
            int pageIdx;
            double r = random.nextDouble();
            if (r < 0.25) pageIdx = 0;      // breaking-news: 25%
            else if (r < 0.45) pageIdx = 1;  // championship: 20%
            else if (r < 0.60) pageIdx = 2;  // ai-update: 15%
            else pageIdx = 3 + random.nextInt(pages.length - 3); // rest: 40%

            // Pick source based on weights
            String source = pickWeighted(sources, sourceWeights, random);

            // User IDs: some users visit many times, some are unique
            String userId = "user_" + random.nextInt(30_000);

            analytics.processEvent(pages[pageIdx], userId, source);
        }

        long elapsed = System.nanoTime() - start;
        System.out.printf("Processed in %.2f ms (%.0f events/ms)\n\n",
                elapsed / 1_000_000.0, 100_000 / (elapsed / 1_000_000.0));

        // Display dashboard
        System.out.println(analytics.formatDashboard(10));

        // Specific page query
        System.out.println("=== Specific Page Stats ===");
        PageStats breakingNews = analytics.getPageStats("/article/breaking-news");
        System.out.printf("%-40s: %,d views, %,d unique visitors%n",
                breakingNews.url, breakingNews.views, breakingNews.uniqueVisitors);
    }

    private static String pickWeighted(String[] items, double[] weights, Random random) {
        double r = random.nextDouble();
        double cumulative = 0;
        for (int i = 0; i < items.length; i++) {
            cumulative += weights[i];
            if (r < cumulative) return items[i];
        }
        return items[items.length - 1];
    }
}
