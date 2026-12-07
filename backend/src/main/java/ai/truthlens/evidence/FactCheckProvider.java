package ai.truthlens.evidence;

import java.time.Instant;
import java.util.List;

/**
 * Abstraction over fact-checking repositories (e.g., Google Fact Check Tools API).
 */
public interface FactCheckProvider {

    String providerId();

    boolean isConfigured();

    List<FactCheckMatch> searchClaims(String query, String languageCode);

    record FactCheckMatch(
            String claimText,
            String claimant,
            String publisherName,
            String publisherSite,
            String reviewUrl,
            String title,
            String textualRating,
            Instant reviewDate
    ) {}
}

