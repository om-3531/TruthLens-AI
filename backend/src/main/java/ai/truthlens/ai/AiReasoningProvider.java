package ai.truthlens.ai;

/**
 * Abstraction over LLM reasoning providers (Gemini, mock test providers, etc.)
 * so external AI services can be swapped without modifying verification orchestration.
 */
public interface AiReasoningProvider {

    String providerId();

    boolean isConfigured();

    AiCompletion generateStructuredJson(
            String operation,
            String systemInstruction,
            String userPayload,
            String responseSchemaJson,
            Long userId,
            Long analysisId
    );

    record AiCompletion(
            String jsonText,
            String modelName,
            Integer promptTokens,
            Integer completionTokens
    ) {}
}
