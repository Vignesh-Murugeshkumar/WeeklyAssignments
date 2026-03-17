import java.util.*;
import java.util.stream.Collectors;

/**
 * Problem 4: Plagiarism Detection System
 *
 * Concepts: String hashing, n-gram generation, frequency counting with hash maps,
 *           similarity comparison in O(n) time.
 */
public class Problem4_PlagiarismDetection {

    // N-gram to set of document IDs that contain it
    private final Map<String, Set<String>> ngramIndex = new HashMap<>();

    // Document ID -> set of all its n-grams
    private final Map<String, Set<String>> documentNgrams = new HashMap<>();

    // Document ID -> original text (for reference)
    private final Map<String, String> documentStore = new HashMap<>();

    private final int ngramSize;

    public Problem4_PlagiarismDetection(int ngramSize) {
        this.ngramSize = ngramSize;
    }

    /**
     * Result of analyzing a document for plagiarism.
     */
    static class AnalysisResult {
        final String documentId;
        final int totalNgrams;
        final List<SimilarityMatch> matches;

        AnalysisResult(String documentId, int totalNgrams, List<SimilarityMatch> matches) {
            this.documentId = documentId;
            this.totalNgrams = totalNgrams;
            this.matches = matches;
        }
    }

    static class SimilarityMatch implements Comparable<SimilarityMatch> {
        final String otherDocId;
        final int matchingNgrams;
        final double similarityPercent;
        final String verdict;

        SimilarityMatch(String otherDocId, int matchingNgrams, double similarityPercent) {
            this.otherDocId = otherDocId;
            this.matchingNgrams = matchingNgrams;
            this.similarityPercent = similarityPercent;
            if (similarityPercent >= 50) {
                this.verdict = "PLAGIARISM DETECTED";
            } else if (similarityPercent >= 15) {
                this.verdict = "SUSPICIOUS";
            } else {
                this.verdict = "OK";
            }
        }

        @Override
        public int compareTo(SimilarityMatch other) {
            return Double.compare(other.similarityPercent, this.similarityPercent);
        }
    }

    /**
     * Tokenize text into lowercase words stripped of punctuation.
     */
    private List<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase().split("\\s+"))
                .map(w -> w.replaceAll("[^a-z0-9']", ""))
                .filter(w -> !w.isEmpty())
                .collect(Collectors.toList());
    }

    /**
     * Generate n-grams from a text. Each n-gram is a sequence of n consecutive words.
     */
    Set<String> generateNgrams(String text) {
        List<String> words = tokenize(text);
        Set<String> ngrams = new HashSet<>();
        for (int i = 0; i <= words.size() - ngramSize; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < ngramSize; j++) {
                if (j > 0) sb.append(' ');
                sb.append(words.get(i + j));
            }
            ngrams.add(sb.toString());
        }
        return ngrams;
    }

    /**
     * Add a document to the corpus. O(n) where n = number of words.
     */
    public int addDocument(String docId, String text) {
        Set<String> ngrams = generateNgrams(text);
        documentNgrams.put(docId, ngrams);
        documentStore.put(docId, text);

        // Index each n-gram
        for (String ngram : ngrams) {
            ngramIndex.computeIfAbsent(ngram, k -> new HashSet<>()).add(docId);
        }

        return ngrams.size();
    }

    /**
     * Analyze a document against the entire corpus for plagiarism.
     * O(n) where n = number of n-grams in the document.
     */
    public AnalysisResult analyzeDocument(String docId) {
        Set<String> ngrams = documentNgrams.get(docId);
        if (ngrams == null) {
            throw new IllegalArgumentException("Document not found: " + docId);
        }

        // Count matching n-grams per other document using a frequency map
        Map<String, Integer> matchCounts = new HashMap<>();

        for (String ngram : ngrams) {
            Set<String> containingDocs = ngramIndex.get(ngram);
            if (containingDocs != null) {
                for (String otherDoc : containingDocs) {
                    if (!otherDoc.equals(docId)) {
                        matchCounts.merge(otherDoc, 1, Integer::sum);
                    }
                }
            }
        }

        // Build similarity results
        List<SimilarityMatch> matches = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : matchCounts.entrySet()) {
            double similarity = (entry.getValue() * 100.0) / ngrams.size();
            if (similarity > 0) {
                matches.add(new SimilarityMatch(entry.getKey(), entry.getValue(), similarity));
            }
        }

        Collections.sort(matches); // Sort by similarity descending
        return new AnalysisResult(docId, ngrams.size(), matches);
    }

    /**
     * Compare two specific documents.
     */
    public SimilarityMatch compareDocuments(String docId1, String docId2) {
        Set<String> ngrams1 = documentNgrams.get(docId1);
        Set<String> ngrams2 = documentNgrams.get(docId2);

        if (ngrams1 == null || ngrams2 == null) {
            throw new IllegalArgumentException("Document not found");
        }

        // Count intersection using hash set O(min(n1,n2))
        Set<String> smaller = ngrams1.size() <= ngrams2.size() ? ngrams1 : ngrams2;
        Set<String> larger = ngrams1.size() <= ngrams2.size() ? ngrams2 : ngrams1;

        int matching = 0;
        for (String ngram : smaller) {
            if (larger.contains(ngram)) {
                matching++;
            }
        }

        int maxNgrams = Math.max(ngrams1.size(), ngrams2.size());
        double similarity = maxNgrams > 0 ? (matching * 100.0 / maxNgrams) : 0;
        return new SimilarityMatch(docId2, matching, similarity);
    }

    /**
     * Get corpus statistics.
     */
    public String getCorpusStats() {
        int totalDocs = documentNgrams.size();
        int totalUniqueNgrams = ngramIndex.size();
        int totalNgrams = documentNgrams.values().stream().mapToInt(Set::size).sum();
        return String.format("Corpus: %d documents, %,d total n-grams, %,d unique n-grams",
                totalDocs, totalNgrams, totalUniqueNgrams);
    }

    // ======================== DEMO ========================
    public static void main(String[] args) {
        Problem4_PlagiarismDetection detector = new Problem4_PlagiarismDetection(5); // 5-grams

        System.out.println("=== Plagiarism Detection System (5-grams) ===\n");

        // Add documents to corpus
        String essay089 = "The quick brown fox jumps over the lazy dog near the river bank. "
                + "Machine learning algorithms process data to find patterns. "
                + "Neural networks have transformed artificial intelligence research significantly. "
                + "Deep learning models require massive amounts of training data to perform well. "
                + "The backpropagation algorithm is fundamental to neural network training.";

        String essay092 = "Machine learning algorithms process data to find patterns effectively. "
                + "Neural networks have transformed artificial intelligence research significantly. "
                + "Deep learning models require massive amounts of training data to perform well. "
                + "The backpropagation algorithm is fundamental to neural network training process. "
                + "Supervised learning uses labeled data for training classification models.";

        String essay123 = "Machine learning algorithms process data to find patterns in datasets. "
                + "Neural networks have transformed artificial intelligence research significantly. "
                + "Deep learning models require massive amounts of training data to perform well. "
                + "The backpropagation algorithm is fundamental to neural network training approach. "
                + "Natural language processing enables computers to understand human language.";

        String essayOriginal = "Quantum computing uses qubits to represent information. "
                + "Unlike classical bits quantum bits can exist in superposition states. "
                + "Quantum entanglement allows instantaneous correlation between particles. "
                + "Error correction in quantum systems remains a major research challenge. "
                + "Several companies are racing to achieve quantum advantage in real applications.";

        int n1 = detector.addDocument("essay_089", essay089);
        int n2 = detector.addDocument("essay_092", essay092);
        int n3 = detector.addDocument("essay_123", essay123);
        int n4 = detector.addDocument("essay_original", essayOriginal);

        System.out.printf("Added essay_089: %d n-grams%n", n1);
        System.out.printf("Added essay_092: %d n-grams%n", n2);
        System.out.printf("Added essay_123: %d n-grams%n", n3);
        System.out.printf("Added essay_original: %d n-grams%n", n4);
        System.out.println(detector.getCorpusStats());

        // Analyze essay_123
        System.out.println("\n=== Analyzing essay_123 ===");
        AnalysisResult result = detector.analyzeDocument("essay_123");
        System.out.printf("Extracted %d n-grams%n", result.totalNgrams);
        for (SimilarityMatch match : result.matches) {
            System.out.printf("  -> Found %d matching n-grams with \"%s\"%n", match.matchingNgrams, match.otherDocId);
            System.out.printf("     Similarity: %.1f%% (%s)%n", match.similarityPercent, match.verdict);
        }

        // Direct comparison
        System.out.println("\n=== Direct Comparison: essay_092 vs essay_089 ===");
        SimilarityMatch direct = detector.compareDocuments("essay_092", "essay_089");
        System.out.printf("Matching n-grams: %d, Similarity: %.1f%% (%s)%n",
                direct.matchingNgrams, direct.similarityPercent, direct.verdict);

        System.out.println("\n=== Direct Comparison: essay_123 vs essay_original ===");
        SimilarityMatch direct2 = detector.compareDocuments("essay_123", "essay_original");
        System.out.printf("Matching n-grams: %d, Similarity: %.1f%% (%s)%n",
                direct2.matchingNgrams, direct2.similarityPercent, direct2.verdict);

        // Benchmark: hash-based vs linear search
        System.out.println("\n=== Performance Benchmark ===");
        long start = System.nanoTime();
        for (int i = 0; i < 10_000; i++) {
            detector.analyzeDocument("essay_123");
        }
        long hashTime = System.nanoTime() - start;
        System.out.printf("Hash-based analysis: 10,000 runs in %.2f ms (%.3f ms/run)%n",
                hashTime / 1_000_000.0, hashTime / 1_000_000.0 / 10_000);
    }
}
