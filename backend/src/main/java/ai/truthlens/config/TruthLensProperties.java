package ai.truthlens.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.util.List;

@ConfigurationProperties(prefix = "truthlens")
public record TruthLensProperties(
        Security security,
        RateLimit rateLimit,
        Ai ai,
        Evidence evidence,
        Pipeline pipeline,
        Recovery recovery
) {
    @ConstructorBinding
    public TruthLensProperties {}

    /**
     * Keeps direct construction in focused unit tests concise while production configuration
     * receives the explicit value from application.yml.
     */
    public TruthLensProperties(Security security, RateLimit rateLimit, Ai ai, Evidence evidence, Pipeline pipeline) {
        this(security, rateLimit, ai, evidence, pipeline, new Recovery(30));
    }

    public record Security(Jwt jwt, Cors cors) {
        public record Jwt(String secret, long accessExpirationMs, long refreshExpirationMs) {}
        public record Cors(List<String> allowedOrigins) {}
    }

    public record RateLimit(
            boolean enabled,
            boolean redisEnabled,
            int authRequestsPerMinute,
            int analysisRequestsPerMinute,
            int generalRequestsPerMinute
    ) {}

    public record Ai(Gemini gemini, Groq groq, String provider, boolean fallbackEnabled, String fallbackProvider) {
        @ConstructorBinding
        public Ai {}
        public Ai(Gemini gemini) { this(gemini, new Groq("", "", "https://api.groq.com/openai/v1", 30), "gemini", false, ""); }
        public record Gemini(String apiKey, String model, String baseUrl, int timeoutSeconds) {}
        public record Groq(String apiKey, String model, String baseUrl, int timeoutSeconds) {}
    }

    public record Evidence(FactCheck factCheck, Search search, int cacheTtlHours) {
        public record FactCheck(String apiKey, String baseUrl, int timeoutSeconds, int pageSize) {}
        public record Search(
                String provider,
                String apiKey,
                String tavilyBaseUrl,
                String tavilySearchDepth,
                int timeoutSeconds
        ) {}
    }

    public record Pipeline(
            int minInputLength,
            int maxInputLength,
            int maxClaims,
            int maxQueriesPerClaim,
            int maxEvidencePerClaim,
            int httpMaxRetries,
            long httpRetryBaseDelayMs
    ) {}

    /**
     * Jobs are asynchronous, so a process stop can leave a row marked PROCESSING.
     * Startup recovery changes only sufficiently old jobs to FAILED, allowing their owner to retry.
     */
    public record Recovery(int staleAfterMinutes) {}
}
