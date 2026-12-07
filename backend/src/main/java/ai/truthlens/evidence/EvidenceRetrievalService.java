package ai.truthlens.evidence;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.entity.DomainEnums.SourceType;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class EvidenceRetrievalService {

    private static final Set<String> TRACKING_PARAMS = Set.of(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "fbclid", "gclid", "mc_cid", "mc_eid", "ref"
    );

    private static final Set<String> PRIMARY_INSTITUTION_DOMAINS = Set.of(
            "who.int", "cdc.gov", "nih.gov", "nasa.gov", "un.org", "worldbank.org",
            "imf.org", "oecd.org", "europa.eu", "pib.gov.in", "rbi.org.in", "sec.gov"
    );

    private final FactCheckProvider factCheckProvider;
    private final EvidenceSearchProvider searchProvider;
    private final TruthLensProperties properties;

    public EvidenceRetrievalService(
            FactCheckProvider factCheckProvider,
            EvidenceSearchProvider searchProvider,
            TruthLensProperties properties
    ) {
        this.factCheckProvider = factCheckProvider;
        this.searchProvider = searchProvider;
        this.properties = properties;
    }

    public List<RankedEvidenceCandidate> retrieveAndRank(
            String normalizedClaim,
            List<String> searchQueries,
            String languageCode
    ) {
        return retrieveAndRank(normalizedClaim, searchQueries, languageCode, null, null);
    }

    public List<RankedEvidenceCandidate> retrieveAndRank(
            String normalizedClaim, List<String> searchQueries, String languageCode, Long userId, Long analysisId
    ) {
        if (searchQueries == null || searchQueries.isEmpty()) {
            return List.of();
        }

        Instant retrievedAt = Instant.now();
        List<RawCandidate> collected = new ArrayList<>();

        // 1. Query existing fact-check reports
        String primaryQuery = searchQueries.get(0);
        for (FactCheckProvider.FactCheckMatch match : factCheckProvider.searchClaims(primaryQuery, languageCode)) {
            String canonical = canonicalizeUrl(match.reviewUrl());
            if (canonical == null) continue;
            String snippet = buildFactCheckSnippet(match);
            collected.add(new RawCandidate(
                    canonical,
                    extractDomain(canonical),
                    match.title(),
                    match.publisherName() != null ? match.publisherName() : match.publisherSite(),
                    null,
                    match.reviewDate(),
                    retrievedAt,
                    snippet,
                    factCheckProvider.providerId(),
                    SourceType.FACT_CHECK
            ));
        }

        // 2. Query configurable web search provider across generated queries
        int perQueryLimit = Math.max(3, properties.pipeline().maxEvidencePerClaim());
        for (String q : searchQueries) {
            for (EvidenceSearchProvider.RetrievedEvidenceItem item : searchProvider.search(q, perQueryLimit, userId, analysisId)) {
                String canonical = canonicalizeUrl(item.url());
                if (canonical == null) continue;
                String domain = extractDomain(canonical);
                SourceType sourceType = classifySourceType(domain);
                collected.add(new RawCandidate(
                        canonical,
                        domain,
                        item.title(),
                        item.publisher() != null && !item.publisher().isBlank() ? item.publisher() : domain,
                        item.author(),
                        item.publishedAt(),
                        retrievedAt,
                        item.snippet(),
                        item.provider(),
                        sourceType
                ));
            }
        }

        // 3. Deduplicate identical canonical URLs and syndicated near-duplicates
        List<RawCandidate> deduplicated = deduplicate(collected);

        // 4. Score and rank by relevance, freshness, source quality, and domain independence
        return rankAndCap(normalizedClaim, deduplicated, retrievedAt, properties.pipeline().maxEvidencePerClaim());
    }

    public List<RawCandidate> deduplicate(List<RawCandidate> candidates) {
        Map<String, RawCandidate> byCanonicalUrl = new LinkedHashMap<>();
        for (RawCandidate c : candidates) {
            byCanonicalUrl.merge(c.canonicalUrl(), c, this::preferRicherCandidate);
        }

        List<RawCandidate> uniqueContent = new ArrayList<>();
        List<Set<String>> seenTokenSets = new ArrayList<>();

        // Sort so primary/fact-check sources are kept over syndicated copies
        List<RawCandidate> ordered = new ArrayList<>(byCanonicalUrl.values());
        ordered.sort(Comparator.comparingInt(c -> sourcePriority(c.sourceType())));

        for (RawCandidate candidate : ordered) {
            Set<String> tokens = tokenize((candidate.title() != null ? candidate.title() : "")
                    + " " + (candidate.snippet() != null ? candidate.snippet() : ""));
            if (tokens.isEmpty()) continue;

            boolean isSyndicatedDuplicate = false;
            for (Set<String> existingTokens : seenTokenSets) {
                if (jaccardSimilarity(tokens, existingTokens) >= 0.78) {
                    isSyndicatedDuplicate = true;
                    break;
                }
            }
            if (!isSyndicatedDuplicate) {
                uniqueContent.add(candidate);
                seenTokenSets.add(tokens);
            }
        }
        return uniqueContent;
    }

    public List<RankedEvidenceCandidate> rankAndCap(
            String claimText,
            List<RawCandidate> candidates,
            Instant now,
            int maxItems
    ) {
        Set<String> claimTokens = tokenize(claimText);
        Set<String> seenDomains = new HashSet<>();

        List<RankedEvidenceCandidate> ranked = new ArrayList<>();
        for (RawCandidate c : candidates) {
            Set<String> evidenceTokens = tokenize((c.title() != null ? c.title() : "")
                    + " " + (c.snippet() != null ? c.snippet() : ""));
            double relevance = computeOverlapScore(claimTokens, evidenceTokens);
            double qualityBonus = switch (c.sourceType()) {
                case PRIMARY -> 0.28;
                case FACT_CHECK -> 0.24;
                case SECONDARY -> 0.10;
                case UNKNOWN -> isInstitutionDomain(c.domain()) ? 0.18 : 0.10;
            };
            double freshnessBonus = computeFreshnessBonus(c.publishedAt(), now);
            boolean independentDomain = seenDomains.add(c.domain());
            double independenceBonus = independentDomain ? 0.10 : 0.0;

            double totalScore = Math.min(1.0, relevance * 0.52 + qualityBonus + freshnessBonus + independenceBonus);

            ranked.add(new RankedEvidenceCandidate(
                    c.canonicalUrl(),
                    c.domain(),
                    c.title(),
                    c.publisher(),
                    c.author(),
                    c.publishedAt(),
                    c.retrievedAt(),
                    c.snippet(),
                    c.provider(),
                    c.sourceType(),
                    roundScore(totalScore),
                    buildCredibilityFactors(c, independentDomain, relevance)
            ));
        }

        ranked.sort(Comparator.comparingDouble(RankedEvidenceCandidate::relevanceScore).reversed());
        if (ranked.size() > maxItems) {
            return List.copyOf(ranked.subList(0, maxItems));
        }
        return List.copyOf(ranked);
    }

    public static String canonicalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return null;
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
            if (!scheme.equals("http") && !scheme.equals("https")) return null;
            String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.ROOT) : "";
            if (host.isBlank()) return null;

            String path = uri.getPath() == null || uri.getPath().isBlank() ? "/" : uri.getPath();
            if (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }

            String filteredQuery = filterTrackingParams(uri.getRawQuery());
            return scheme + "://" + host + path + (filteredQuery.isEmpty() ? "" : "?" + filteredQuery);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String filterTrackingParams(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return "";
        List<String> kept = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isBlank()) continue;
            String key = pair.split("=", 2)[0].toLowerCase(Locale.ROOT);
            if (!TRACKING_PARAMS.contains(key)) {
                kept.add(pair);
            }
        }
        Collections.sort(kept);
        return String.join("&", kept);
    }

    private RawCandidate preferRicherCandidate(RawCandidate a, RawCandidate b) {
        if (sourcePriority(b.sourceType()) < sourcePriority(a.sourceType())) return b;
        int lenA = a.snippet() != null ? a.snippet().length() : 0;
        int lenB = b.snippet() != null ? b.snippet().length() : 0;
        return lenB > lenA ? b : a;
    }

    private int sourcePriority(SourceType type) {
        return switch (type) {
            case PRIMARY -> 0;
            case FACT_CHECK -> 1;
            case SECONDARY -> 2;
            case UNKNOWN -> 2;
        };
    }

    private SourceType classifySourceType(String domain) {
        // Domain ownership is not enough to establish whether this particular article is a primary source.
        return SourceType.UNKNOWN;
    }

    private boolean isInstitutionDomain(String domain) {
        if (domain.endsWith(".gov") || domain.endsWith(".gov.in") || domain.endsWith(".edu")
                || domain.endsWith(".int") || PRIMARY_INSTITUTION_DOMAINS.contains(domain)) {
            return true;
        }
        return false;
    }

    private String extractDomain(String canonicalUrl) {
        try {
            String host = URI.create(canonicalUrl).getHost();
            return host != null ? host.replaceFirst("^www\\.", "") : "unknown";
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private String buildFactCheckSnippet(FactCheckProvider.FactCheckMatch match) {
        StringBuilder sb = new StringBuilder();
        if (match.textualRating() != null && !match.textualRating().isBlank()) {
            sb.append("Fact-check rating: ").append(match.textualRating()).append(". ");
        }
        if (match.claimText() != null && !match.claimText().isBlank()) {
            sb.append("Reviewed claim: ").append(match.claimText());
        }
        return sb.toString().trim();
    }

    private double computeOverlapScore(Set<String> claimTokens, Set<String> evidenceTokens) {
        if (claimTokens.isEmpty() || evidenceTokens.isEmpty()) return 0.0;
        long matches = claimTokens.stream().filter(evidenceTokens::contains).count();
        return (double) matches / claimTokens.size();
    }

    private double computeFreshnessBonus(Instant publishedAt, Instant now) {
        if (publishedAt == null) return 0.02;
        long ageDays = Math.max(0, Duration.between(publishedAt, now).toDays());
        if (ageDays <= 30) return 0.10;
        if (ageDays <= 365) return 0.06;
        return 0.02;
    }

    private Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) return Set.of();
        String[] parts = text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{Nd}]+");
        Set<String> tokens = new HashSet<>();
        for (String p : parts) {
            if (p.length() >= 3) {
                tokens.add(p);
            }
        }
        return tokens;
    }

    private double jaccardSimilarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        long intersection = a.stream().filter(b::contains).count();
        long union = a.size() + b.size() - intersection;
        return union == 0 ? 0.0 : (double) intersection / union;
    }

    private double roundScore(double val) {
        return Math.round(val * 1000.0) / 1000.0;
    }

    private Map<String, Object> buildCredibilityFactors(RawCandidate c, boolean independentDomain, double relevance) {
        Map<String, Object> factors = new LinkedHashMap<>();
        factors.put("sourceType", c.sourceType().name());
        factors.put("publisherProvided", c.publisher() != null && !c.publisher().isBlank());
        factors.put("authorTransparency", c.author() != null && !c.author().isBlank());
        factors.put("publicationDatePresent", c.publishedAt() != null);
        factors.put("independentDomain", independentDomain);
        factors.put("termOverlap", roundScore(relevance));
        return factors;
    }

    public record RawCandidate(
            String canonicalUrl,
            String domain,
            String title,
            String publisher,
            String author,
            Instant publishedAt,
            Instant retrievedAt,
            String snippet,
            String provider,
            SourceType sourceType
    ) {}

    public record RankedEvidenceCandidate(
            String canonicalUrl,
            String domain,
            String title,
            String publisher,
            String author,
            Instant publishedAt,
            Instant retrievedAt,
            String snippet,
            String provider,
            SourceType sourceType,
            double relevanceScore,
            Map<String, Object> credibilityFactors
    ) {}
}

