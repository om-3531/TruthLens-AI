package ai.truthlens.integration;

import ai.truthlens.config.TruthLensProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class ProviderRegistry {

    private final TruthLensProperties properties;

    public ProviderRegistry(TruthLensProperties properties) {
        this.properties = properties;
    }

    public Map<String, Boolean> getProviderStatus() {
        Map<String, Boolean> status = new LinkedHashMap<>();
        status.put("gemini", hasValue(properties.ai().gemini().apiKey()));
        status.put("groq", properties.ai().groq() != null && hasValue(properties.ai().groq().apiKey())
                && hasValue(properties.ai().groq().model()));
        status.put("googleFactCheck", hasValue(properties.evidence().factCheck().apiKey()));
        status.put("tavilySearch", "tavily".equalsIgnoreCase(properties.evidence().search().provider())
                && hasValue(properties.evidence().search().apiKey()));
        status.put("redisRateLimiter", properties.rateLimit().redisEnabled());
        return status;
    }

    public static boolean hasValue(String val) {
        return val != null && !val.isBlank() && !val.startsWith("CHANGE_ME");
    }
}
