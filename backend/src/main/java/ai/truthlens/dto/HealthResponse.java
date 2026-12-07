package ai.truthlens.dto;

import java.time.Instant;
import java.util.Map;

public record HealthResponse(
        String status,
        String application,
        String version,
        boolean databaseHealthy,
        Map<String, Boolean> configuredProviders,
        Instant timestamp
) {}

