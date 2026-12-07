package ai.truthlens.ai;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.exception.QuotaDeferredException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

@Primary
@Component
public class SelectedAiReasoningProvider implements AiReasoningProvider {
    private final TruthLensProperties properties;
    private final GeminiAiReasoningProvider gemini;
    private final GroqAiReasoningProvider groq;

    public SelectedAiReasoningProvider(TruthLensProperties properties, GeminiAiReasoningProvider gemini,
                                       GroqAiReasoningProvider groq) {
        this.properties = properties; this.gemini = gemini; this.groq = groq;
    }
    private AiReasoningProvider resolve(String name) {
        if ("gemini".equalsIgnoreCase(name)) return gemini;
        if ("groq".equalsIgnoreCase(name)) return groq;
        throw DomainExceptions.externalFailure("Unsupported AI provider configuration");
    }
    public String providerId() { return properties.ai().provider(); }
    public boolean isConfigured() { return resolve(properties.ai().provider()).isConfigured(); }
    public AiCompletion generateStructuredJson(String operation, String instruction, String payload,
                                                String schema, Long userId, Long analysisId) {
        AiReasoningProvider primary = resolve(properties.ai().provider());
        try {
            return primary.generateStructuredJson(operation, instruction, payload, schema, userId, analysisId);
        } catch (TruthLensException ex) {
            if (ex instanceof QuotaDeferredException) throw ex;
            if (!properties.ai().fallbackEnabled()) throw ex;
            AiReasoningProvider fallback = resolve(properties.ai().fallbackProvider());
            if (fallback == primary || !fallback.isConfigured()) throw ex;
            return fallback.generateStructuredJson(operation, instruction, payload, schema, userId, analysisId);
        }
    }
}
