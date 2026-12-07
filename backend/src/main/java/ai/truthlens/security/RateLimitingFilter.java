package ai.truthlens.security;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.dto.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final TruthLensProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, WindowCounter> localCounters = new ConcurrentHashMap<>();

    public RateLimitingFilter(
            TruthLensProperties properties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.rateLimit().enabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String method = request.getMethod();
        int limit = resolveLimit(method, path);
        String clientKey = resolveClientKey(request, method, path);

        if (!tryConsume(clientKey, limit)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getWriter(),
                    ApiResponse.error("RATE_LIMIT_EXCEEDED", "Too many requests. Please slow down and try again shortly.")
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private int resolveLimit(String method, String path) {
        if (path.startsWith("/api/v1/auth/")) {
            return properties.rateLimit().authRequestsPerMinute();
        }
        if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/v1/analyses")) {
            return properties.rateLimit().analysisRequestsPerMinute();
        }
        return properties.rateLimit().generalRequestsPerMinute();
    }

    private String resolveClientKey(HttpServletRequest request, String method, String path) {
        String ip = request.getRemoteAddr();
        String bucket = path.startsWith("/api/v1/auth/") ? "auth"
                : ("POST".equalsIgnoreCase(method) && path.startsWith("/api/v1/analyses"))
                ? "analysis-submit" : "general";
        long currentMinute = Instant.now().getEpochSecond() / 60;
        return "rl:" + bucket + ":" + ip + ":" + currentMinute;
    }

    private boolean tryConsume(String key, int limit) {
        if (properties.rateLimit().redisEnabled() && redisTemplate != null) {
            try {
                Long count = redisTemplate.opsForValue().increment(key);
                if (count != null && count == 1L) {
                    redisTemplate.expire(key, Duration.ofMinutes(2));
                }
                return count == null || count <= limit;
            } catch (Exception ignored) {
                // Fall back to in-memory limiter when Redis is unreachable
            }
        }

        if (localCounters.size() > 10_000) {
            long thresholdEpoch = Instant.now().getEpochSecond() - 120;
            localCounters.entrySet().removeIf(e -> e.getValue().createdEpochSec < thresholdEpoch);
        }

        WindowCounter counter = localCounters.computeIfAbsent(
                key, k -> new WindowCounter(Instant.now().getEpochSecond())
        );
        return counter.count.incrementAndGet() <= limit;
    }

    private static final class WindowCounter {
        final long createdEpochSec;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long createdEpochSec) {
            this.createdEpochSec = createdEpochSec;
        }
    }
}

