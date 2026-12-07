package ai.truthlens.service;

import ai.truthlens.dto.HealthResponse;
import ai.truthlens.integration.ProviderRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final ProviderRegistry providerRegistry;

    public HealthService(JdbcTemplate jdbcTemplate, ProviderRegistry providerRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.providerRegistry = providerRegistry;
    }

    public HealthResponse getHealth() {
        boolean dbHealthy = checkDatabase();
        return new HealthResponse(
                dbHealthy ? "UP" : "DEGRADED",
                "TruthLens AI",
                "0.1.0-SNAPSHOT",
                dbHealthy,
                providerRegistry.getProviderStatus(),
                Instant.now()
        );
    }

    private boolean checkDatabase() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return result != null && result == 1;
        } catch (Exception ex) {
            return false;
        }
    }
}

