package ai.truthlens.ai;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.exception.ProviderRateLimitException;
import ai.truthlens.exception.QuotaDeferredException;
import ai.truthlens.integration.GroqQuotaManager;
import ai.truthlens.integration.ProviderRegistry;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Duration;

@Component
public class GroqAiReasoningProvider implements AiReasoningProvider {
    private static final Logger log = LoggerFactory.getLogger(GroqAiReasoningProvider.class);
    private final TruthLensProperties properties;
    private final ResilientHttpExecutor executor;
    private final ObjectMapper mapper;
    private final ApiUsageService usage;
    private final GroqQuotaManager quota;
    @Value("${truthlens.ai.groq.quota.completion-tokens:2048}")
    private int completionTokens = 2048;
    @Value("${truthlens.ai.groq.quota.assessment-completion-tokens:3072}")
    private int assessmentCompletionTokens = 3072;

    public GroqAiReasoningProvider(TruthLensProperties properties, ResilientHttpExecutor executor,
                                   ObjectMapper mapper, ApiUsageService usage, GroqQuotaManager quota) {
        this.properties = properties; this.executor = executor; this.mapper = mapper; this.usage = usage; this.quota = quota;
    }

    public String providerId() { return "groq"; }
    public boolean isConfigured() {
        var cfg = properties.ai().groq();
        return cfg != null && ProviderRegistry.hasValue(cfg.apiKey()) && ProviderRegistry.hasValue(cfg.model());
    }

    public AiCompletion generateStructuredJson(String operation, String instruction, String payload,
                                                String schema, Long userId, Long analysisId) {
        if (!isConfigured()) throw DomainExceptions.externalFailure("Groq API key or model is not configured");
        var cfg = properties.ai().groq();
        long started = System.nanoTime();
        Integer prompt = null;
        Integer completion = null;
        String reservationId = null;
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("model", cfg.model());
            body.put("temperature", 0.1);
            int completionLimit = "evidence_assessment".equals(operation) ? assessmentCompletionTokens : completionTokens;
            body.put("max_completion_tokens", completionLimit);
            var messages = body.putArray("messages");
            messages.addObject().put("role", "system").put("content", instruction +
                    "\nReturn a JSON object matching this schema: " + schema);
            messages.addObject().put("role", "user").put("content", payload);
            JsonNode originalSchema = mapper.readTree(schema);
            ObjectNode format = body.putObject("response_format");
            format.put("type", "json_schema");
            ObjectNode jsonSchema = format.putObject("json_schema");
            jsonSchema.put("name", operation.replaceAll("[^a-zA-Z0-9_-]", "_"));
            jsonSchema.put("strict", true);
            jsonSchema.set("schema", StructuredSchema.forGroq(originalSchema, mapper));
            String requestJson = mapper.writeValueAsString(body);
            reservationId = quota.reserve(quota.estimateTokens(requestJson, completionLimit));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.baseUrl().replaceAll("/+$", "") + "/chat/completions"))
                    .timeout(Duration.ofSeconds(cfg.timeoutSeconds()))
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson)).build();
            var httpResponse = executor.execute("Groq", request, operation, analysisId);
            if (httpResponse.headers() != null) quota.observeProviderHeaders(httpResponse.headers().map(), reservationId);
            JsonNode response = mapper.readTree(httpResponse.body());
            JsonNode counts = response.path("usage");
            prompt = counts.path("prompt_tokens").isInt() ? counts.path("prompt_tokens").asInt() : null;
            completion = counts.path("completion_tokens").isInt() ? counts.path("completion_tokens").asInt() : null;
            JsonNode reasoning = counts.path("completion_tokens_details").path("reasoning_tokens");
            log.info("Groq usage analysisId={} operation={} promptTokens={} completionTokens={} reasoningTokens={}",
                    analysisId, operation != null && operation.matches("[a-zA-Z0-9_-]{1,60}") ? operation : "unknown",
                    prompt, completion, reasoning.isInt() && reasoning.asInt() >= 0 ? reasoning.asInt() : null);
            if ("length".equals(response.path("choices").path(0).path("finish_reason").asText()))
                throw DomainExceptions.externalFailure("Groq response exceeded its completion limit");
            JsonNode content = response.path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || !mapper.readTree(content.asText()).isObject())
                throw DomainExceptions.externalFailure("Groq returned invalid JSON object");
            StructuredSchema.validate(originalSchema, mapper.readTree(content.asText()));
            String actualModel = response.path("model").asText(cfg.model());
            usage.record(userId, analysisId, providerId(), operation, actualModel, prompt, completion,
                    (System.nanoTime() - started) / 1_000_000L, true, null);
            return new AiCompletion(content.asText(), actualModel, prompt, completion);
        } catch (ProviderRateLimitException ex) {
            quota.deferUntil(ex.retryAt(), ex.daily());
            throw new QuotaDeferredException(ex.retryAt(), ex.daily());
        } catch (QuotaDeferredException ex) {
            throw ex;
        } catch (TruthLensException ex) {
            usage.record(userId, analysisId, providerId(), operation, cfg.model(), prompt, completion,
                    (System.nanoTime() - started) / 1_000_000L, false, ex.getErrorCode());
            throw ex;
        } catch (Exception ex) {
            usage.record(userId, analysisId, providerId(), operation, cfg.model(), prompt, completion,
                    (System.nanoTime() - started) / 1_000_000L, false, "GROQ_RESPONSE_ERROR");
            throw DomainExceptions.externalFailure("Failed to process Groq response");
        } finally {
            if (reservationId != null) quota.reconcile(reservationId, prompt, completion);
        }
    }
}
