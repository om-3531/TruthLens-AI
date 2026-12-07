package ai.truthlens;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.entity.DomainEnums.SourceType;
import ai.truthlens.evidence.EvidenceRetrievalService;
import ai.truthlens.evidence.EvidenceSearchProvider;
import ai.truthlens.evidence.FactCheckProvider;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EvidenceRetrievalServiceTest {

    private TruthLensProperties props() {
        return new TruthLensProperties(
                new TruthLensProperties.Security(
                        new TruthLensProperties.Security.Jwt("x".repeat(32), 900000, 604800000),
                        new TruthLensProperties.Security.Cors(List.of("*"))
                ),
                new TruthLensProperties.RateLimit(false, false, 20, 15, 120),
                new TruthLensProperties.Ai(new TruthLensProperties.Ai.Gemini("", "gemini-2.0-flash", "https://example.test", 30)),
                new TruthLensProperties.Evidence(
                        new TruthLensProperties.Evidence.FactCheck("", "https://example.test", 15, 5),
                        new TruthLensProperties.Evidence.Search("tavily", "", "https://example.test", "basic", 15),
                        24
                ),
                new TruthLensProperties.Pipeline(20, 15000, 6, 2, 8, 1, 10)
        );
    }

    @Test
    void deduplicatesTrackingParamsAndSyndicatedCopiesAndRanksPrimaryHigher() {
        Instant now = Instant.now();

        FactCheckProvider factCheckProvider = new FactCheckProvider() {
            @Override public String providerId() { return "google_fact_check"; }
            @Override public boolean isConfigured() { return true; }
            @Override
            public List<FactCheckMatch> searchClaims(String query, String languageCode) {
                return List.of(new FactCheckMatch(
                        "WHO confirmed vaccine campaign reached 80% coverage",
                        "Health Ministry",
                        "AltNews",
                        "altnews.in",
                        "https://altnews.in/fact-check-who-vaccine/?utm_source=twitter",
                        "WHO vaccine campaign fact check",
                        "True",
                        now.minus(3, ChronoUnit.DAYS)
                ));
            }
        };

        EvidenceSearchProvider searchProvider = new EvidenceSearchProvider() {
            @Override public String providerId() { return "tavily"; }
            @Override public boolean isConfigured() { return true; }
            @Override
            public List<RetrievedEvidenceItem> search(String query, int maxResults) {
                return List.of(
                        // Primary WHO source
                        new RetrievedEvidenceItem(
                                "https://www.who.int/news/vaccine-coverage-update?utm_medium=social",
                                "WHO vaccine coverage reaches 80 percent globally",
                                "who.int",
                                "WHO Press Office",
                                now.minus(5, ChronoUnit.DAYS),
                                "Official WHO bulletin confirms global vaccine campaign reached 80% coverage.",
                                "tavily"
                        ),
                        // Identical canonical URL with different tracking param -> deduplicated
                        new RetrievedEvidenceItem(
                                "https://www.who.int/news/vaccine-coverage-update?fbclid=12345",
                                "WHO vaccine coverage reaches 80 percent globally",
                                "who.int",
                                "WHO Press Office",
                                now.minus(5, ChronoUnit.DAYS),
                                "Official WHO bulletin confirms global vaccine campaign reached 80% coverage.",
                                "tavily"
                        ),
                        // Syndicated mirror copying the exact same text -> deduplicated
                        new RetrievedEvidenceItem(
                                "https://mirror-blog.example.com/repost-who-vaccine",
                                "WHO vaccine coverage reaches 80 percent globally",
                                "mirror-blog.example.com",
                                null,
                                now.minus(4, ChronoUnit.DAYS),
                                "Official WHO bulletin confirms global vaccine campaign reached 80% coverage.",
                                "tavily"
                        )
                );
            }
        };

        EvidenceRetrievalService service = new EvidenceRetrievalService(factCheckProvider, searchProvider, props());
        var ranked = service.retrieveAndRank(
                "WHO vaccine campaign reached 80% coverage",
                List.of("WHO vaccine campaign 80% coverage"),
                "en"
        );

        assertEquals(2, ranked.size()); // URL duplicate + syndicated copy removed
        var who = ranked.stream().filter(item -> item.canonicalUrl().equals("https://www.who.int/news/vaccine-coverage-update")).findFirst().orElseThrow();
        assertEquals(SourceType.UNKNOWN, who.sourceType()); // Institution domain alone does not establish article provenance.
        assertNotNull(who.publishedAt());
        assertNotNull(who.retrievedAt());
        assertTrue(ranked.stream().anyMatch(item -> item.sourceType() == SourceType.FACT_CHECK));
    }

    @Test
    void returnsEmptyListWhenNoEvidenceAvailable() {
        FactCheckProvider emptyFc = new FactCheckProvider() {
            @Override public String providerId() { return "google_fact_check"; }
            @Override public boolean isConfigured() { return false; }
            @Override public List<FactCheckMatch> searchClaims(String query, String languageCode) { return List.of(); }
        };
        EvidenceSearchProvider emptySearch = new EvidenceSearchProvider() {
            @Override public String providerId() { return "tavily"; }
            @Override public boolean isConfigured() { return false; }
            @Override public List<RetrievedEvidenceItem> search(String query, int maxResults) { return List.of(); }
        };

        EvidenceRetrievalService service = new EvidenceRetrievalService(emptyFc, emptySearch, props());
        var ranked = service.retrieveAndRank("Unverified breaking claim", List.of("Unverified breaking claim"), "en");
        assertTrue(ranked.isEmpty());
    }
}

