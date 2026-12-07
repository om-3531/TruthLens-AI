package ai.truthlens.evidence;

import java.time.Instant;
import java.util.List;

/**
 * Abstraction over configurable web search providers (Tavily, Serper, Brave, etc.).
 */
public interface EvidenceSearchProvider {

    String providerId();

    boolean isConfigured();

    List<RetrievedEvidenceItem> search(String query, int maxResults);

    default List<RetrievedEvidenceItem> search(String query, int maxResults, Long userId, Long analysisId) {
        return search(query, maxResults);
    }

    record RetrievedEvidenceItem(
            String url,
            String title,
            String publisher,
            String author,
            Instant publishedAt,
            String snippet,
            String provider
    ) {}
}

