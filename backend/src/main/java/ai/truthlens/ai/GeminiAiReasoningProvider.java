package ai.truthlens.ai;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.integration.ProviderRegistry;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class GeminiAiReasoningProvider implements AiReasoningProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiAiReasoningProvider.class);

    private final TruthLensProperties properties;
    private final ResilientHttpExecutor httpExecutor;
    private final ObjectMapper objectMapper;
    private final ApiUsageService apiUsageService;

    public GeminiAiReasoningProvider(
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
        return "gemini";
    }

    @Override
    public boolean isConfigured() {
        return ProviderRegistry.hasValue(properties.ai().gemini().apiKey());
    }

    @Override
    public AiCompletion generateStructuredJson(
            String operation,
            String systemInstruction,
            String userPayload,
            String responseSchemaJson,
            Long userId,
            Long analysisId
    ) {
        if (!isConfigured()) {
            throw DomainExceptions.externalFailure("Gemini API key is not configured");
        }

        var cfg = properties.ai().gemini();
        String endpoint = cfg.baseUrl().replaceAll("/+$", "")
                + "/models/" + cfg.model() + ":generateContent";
        long startNs = System.nanoTime();

        try {
            ObjectNode root = objectMapper.createObjectNode();

            ObjectNode sysNode = root.putObject("systemInstruction");
            ArrayNode sysParts = sysNode.putArray("parts");
            sysParts.addObject().put("text", systemInstruction);

            ArrayNode contents = root.putArray("contents");
            ObjectNode userContent = contents.addObject();
            userContent.put("role", "user");
            userContent.putArray("parts").addObject().put("text", userPayload);

            ObjectNode genConfig = root.putObject("generationConfig");
            genConfig.put("temperature", 0.1);
            genConfig.put("responseMimeType", "application/json");
            if (responseSchemaJson != null && !responseSchemaJson.isBlank()) {
                genConfig.set("responseSchema", objectMapper.readTree(responseSchemaJson));
            }

            String requestJson = objectMapper.writeValueAsString(root);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(cfg.timeoutSeconds()))
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .header("x-goog-api-key", cfg.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            HttpResponse<String> response = httpExecutor.execute("Gemini", request);
            JsonNode responseJson = objectMapper.readTree(response.body());

            String text = extractCandidateText(responseJson);
            Integer promptTokens = readIntOrNull(responseJson.path("usageMetadata").path("promptTokenCount"));
            Integer completionTokens = readIntOrNull(responseJson.path("usageMetadata").path("candidatesTokenCount"));

            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            apiUsageService.record(userId, analysisId, providerId(), operation, cfg.model(),
                    promptTokens, completionTokens, latencyMs, true, null);

            return new AiCompletion(text, cfg.model(), promptTokens, completionTokens);
        } catch (TruthLensException ex) {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            apiUsageService.record(userId, analysisId, providerId(), operation, cfg.model(),
                    null, null, latencyMs, false, ex.getErrorCode());
            throw ex;
        } catch (Exception ex) {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            log.error("Gemini structured JSON invocation failed for operation={}", operation, ex);
            apiUsageService.record(userId, analysisId, providerId(), operation, cfg.model(),
                    null, null, latencyMs, false, "GEMINI_PARSE_OR_CALL_ERROR");
            throw DomainExceptions.externalFailure("Failed to process Gemini response");
        }
    }

    private String extractCandidateText(JsonNode responseJson) {
        JsonNode candidates = responseJson.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw DomainExceptions.externalFailure("Gemini returned no candidate responses");
        }
        JsonNode parts = candidates.get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty() || !parts.get(0).hasNonNull("text")) {
            throw DomainExceptions.externalFailure("Gemini candidate contained no text payload");
        }
        return parts.get(0).get("text").asText();
    }

    private Integer readIntOrNull(JsonNode node) {
        return node != null && node.isNumber() ? node.asInt() : null;
    }
}

