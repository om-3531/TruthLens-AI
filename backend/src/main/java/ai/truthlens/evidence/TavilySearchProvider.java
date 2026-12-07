package ai.truthlens.evidence;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.integration.ProviderRegistry;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Component
public class TavilySearchProvider implements EvidenceSearchProvider {

    private static final Logger log = LoggerFactory.getLogger(TavilySearchProvider.class);

    private final TruthLensProperties properties;
    private final ResilientHttpExecutor httpExecutor;
    private final ObjectMapper objectMapper;
    private final ApiUsageService apiUsageService;

    public TavilySearchProvider(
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
        return "tavily";
    }

    @Override
    public boolean isConfigured() {
        var search = properties.evidence().search();
        return "tavily".equalsIgnoreCase(search.provider()) && ProviderRegistry.hasValue(search.apiKey());
    }

    @Override
    public List<RetrievedEvidenceItem> search(String query, int maxResults) {
        return search(query, maxResults, null, null);
    }

    @Override
    public List<RetrievedEvidenceItem> search(String query, int maxResults, Long userId, Long analysisId) {
        if (!isConfigured() || query == null || query.isBlank()) {
            return List.of();
        }
        var cfg = properties.evidence().search();
        long startNs = System.nanoTime();
        try {
            ObjectNode payload = objectMapper.createObjectNode();
            String safeQuery = query.length() > 380 ? query.substring(0, 380) : query.trim();
            payload.put("query", safeQuery);
            payload.put("search_depth", cfg.tavilySearchDepth());
            payload.put("topic", "general");
            payload.put("max_results", Math.max(1, Math.min(maxResults, 10)));
            payload.put("include_answer", false);
            payload.put("include_raw_content", false);

            String url = cfg.tavilyBaseUrl().replaceAll("/+$", "") + "/search";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(cfg.timeoutSeconds()))
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpExecutor.execute("Tavily", request);
            JsonNode root = objectMapper.readTree(response.body());
            List<RetrievedEvidenceItem> items = parseResults(root);

            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            apiUsageService.record(userId, analysisId, providerId(), "search", null,
                    null, null, latencyMs, true, null);
            return items;
        } catch (Exception ex) {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            log.warn("Tavily web search unavailable: {}", ex.getMessage());
            apiUsageService.record(userId, analysisId, providerId(), "search", null,
                    null, null, latencyMs, false, "TAVILY_SEARCH_ERROR");
            return List.of();
        }
    }

    private List<RetrievedEvidenceItem> parseResults(JsonNode root) {
        List<RetrievedEvidenceItem> items = new ArrayList<>();
        JsonNode results = root.path("results");
        if (!results.isArray()) {
            return items;
        }
        for (JsonNode r : results) {
            String resultUrl = r.path("url").asText("");
            if (resultUrl.isBlank()) continue;
            String host = extractHost(resultUrl);
            Instant publishedAt = parseDateOrNull(r.path("published_date").asText(null));
            items.add(new RetrievedEvidenceItem(
                    resultUrl,
                    r.path("title").asText(""),
                    host,
                    null,
                    publishedAt,
                    r.path("content").asText(""),
                    providerId()
            ));
        }
        return items;
    }

    private String extractHost(String rawUrl) {
        try {
            String host = URI.create(rawUrl).getHost();
            return host != null ? host.replaceFirst("^www\\.", "") : "unknown";
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private Instant parseDateOrNull(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Instant.parse(raw);
        } catch (Exception ignored) {
            try {
                return LocalDate.parse(raw.substring(0, 10)).atStartOfDay().toInstant(ZoneOffset.UTC);
            } catch (Exception ignored2) {
                return null;
            }
        }
    }
}

