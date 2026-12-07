package ai.truthlens.evidence;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.integration.ProviderRegistry;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class GoogleFactCheckProvider implements FactCheckProvider {

    private static final Logger log = LoggerFactory.getLogger(GoogleFactCheckProvider.class);

    private final TruthLensProperties properties;
    private final ResilientHttpExecutor httpExecutor;
    private final ObjectMapper objectMapper;
    private final ApiUsageService apiUsageService;

    public GoogleFactCheckProvider(
            TruthLensProperties properties,
            ResilientHttpExecutor httpExecutor,
            ObjectMapper objectMapper,
            ApiUsageService apiUsageService
    ) {
        this.properties = properties;
        this.httpExecutor = httpExecutor;
        this.objectMapper = objectMapper;
        this.apiUsageService = apiUsageService;
    }

    @Override
    public String providerId() {
        return "google_fact_check";
    }

    @Override
    public boolean isConfigured() {
        return ProviderRegistry.hasValue(properties.evidence().factCheck().apiKey());
    }

    @Override
    public List<FactCheckMatch> searchClaims(String query, String languageCode) {
        if (!isConfigured() || query == null || query.isBlank()) {
            return List.of();
        }
        var cfg = properties.evidence().factCheck();
        long startNs = System.nanoTime();
        try {
            String encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
            String langParam = (languageCode != null && !languageCode.isBlank())
                    ? "&languageCode=" + URLEncoder.encode(languageCode, StandardCharsets.UTF_8)
                    : "";
            String url = cfg.baseUrl().replaceAll("/+$", "")
                    + "/claims:search?query=" + encodedQuery
                    + "&pageSize=" + cfg.pageSize()
                    + langParam;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(cfg.timeoutSeconds()))
                    .header("x-goog-api-key", cfg.apiKey())
                    .GET()
                    .build();

            HttpResponse<String> response = httpExecutor.execute("GoogleFactCheck", request);
            JsonNode root = objectMapper.readTree(response.body());
            List<FactCheckMatch> matches = parseMatches(root);

            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            apiUsageService.record(null, null, providerId(), "claims:search", null,
                    null, null, latencyMs, true, null);
            return matches;
        } catch (Exception ex) {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            log.warn("Google Fact Check lookup unavailable: {}", ex.getMessage());
            apiUsageService.record(null, null, providerId(), "claims:search", null,
                    null, null, latencyMs, false, "FACT_CHECK_ERROR");
            return List.of();
        }
    }

    private List<FactCheckMatch> parseMatches(JsonNode root) {
        List<FactCheckMatch> out = new ArrayList<>();
        JsonNode claims = root.path("claims");
        if (!claims.isArray()) {
            return out;
        }
        for (JsonNode claimNode : claims) {
            String claimText = claimNode.path("text").asText("");
            String claimant = claimNode.path("claimant").asText(null);
            JsonNode reviews = claimNode.path("claimReview");
            if (!reviews.isArray()) continue;
            for (JsonNode review : reviews) {
                String reviewUrl = review.path("url").asText("");
                if (reviewUrl.isBlank()) continue;
                JsonNode publisher = review.path("publisher");
                Instant reviewDate = parseInstantOrNull(review.path("reviewDate").asText(null));
                out.add(new FactCheckMatch(
                        claimText,
                        claimant,
                        publisher.path("name").asText(null),
                        publisher.path("site").asText(null),
                        reviewUrl,
                        review.path("title").asText(""),
                        review.path("textualRating").asText(""),
                        reviewDate
                ));
            }
        }
        return out;
    }

    private Instant parseInstantOrNull(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Instant.parse(raw);
        } catch (Exception ignored) {
            return null;
        }
    }
}

