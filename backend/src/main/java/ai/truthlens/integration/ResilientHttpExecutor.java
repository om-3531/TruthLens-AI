package ai.truthlens.integration;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.StructuredGenerationException;
import ai.truthlens.exception.ProviderRateLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shared HTTP executor enforcing timeouts, redirect blocking, and exponential backoff retries
 * on rate limits (429) and transient 5xx/network errors without logging sensitive headers.
 */
@Component
public class ResilientHttpExecutor {

    private static final Logger log = LoggerFactory.getLogger(ResilientHttpExecutor.class);

    private volatile HttpClient httpClient;
    private final int maxRetries;
    private final long baseDelayMs;

    @Autowired
    public ResilientHttpExecutor(TruthLensProperties properties) {
        this(
                null,
                properties.pipeline().httpMaxRetries(),
                properties.pipeline().httpRetryBaseDelayMs()
        );
    }

    public ResilientHttpExecutor(HttpClient httpClient, int maxRetries, long baseDelayMs) {
        this.httpClient = httpClient;
        this.maxRetries = Math.max(0, maxRetries);
        this.baseDelayMs = Math.max(0, baseDelayMs);
    }

    private HttpClient client() {
        HttpClient current = this.httpClient;
        if (current == null) {
            synchronized (this) {
                current = this.httpClient;
                if (current == null) {
                    current = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(10))
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .build();
                    this.httpClient = current;
                }
            }
        }
        return current;
    }

    public HttpResponse<String> execute(String providerName, HttpRequest request) {
        return execute(providerName, request, null, null);
    }

    public HttpResponse<String> execute(String providerName, HttpRequest request, String operation, Long analysisId) {
        int attempt = 0;
        while (true) {
            try {
                long started = System.nanoTime();
                HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if ("Groq".equals(providerName)) {
                    // Log only allowlisted numeric/duration headers, never bodies, credentials or input.
                    log.info("Groq quota analysisId={} operation={} httpAttempt={} status={} elapsedMs={} remainingTokens={} resetTokens={} remainingRequests={} resetRequests={} retryAfter={}",
                            analysisId, safeOperation(operation), attempt + 1, status,
                            (System.nanoTime() - started) / 1_000_000L,
                            safeHeader(response, "x-ratelimit-remaining-tokens", "[0-9]{1,12}"),
                            safeHeader(response, "x-ratelimit-reset-tokens", "[0-9smh.d]{1,32}"),
                            safeHeader(response, "x-ratelimit-remaining-requests", "[0-9]{1,12}"),
                            safeHeader(response, "x-ratelimit-reset-requests", "[0-9smh.d]{1,32}"),
                            safeHeader(response, "retry-after", "[0-9]{1,12}"));
                }
                if (status >= 200 && status < 300) {
                    return response;
                }
                if (status == 429 && "Groq".equals(providerName)) {
                    // Groq documents remaining-requests as the daily request allowance.
                    boolean daily = response.headers().firstValue("x-ratelimit-remaining-requests")
                            .map(String::trim).filter("0"::equals).isPresent();
                    Instant now = Instant.now();
                    long waitMs = Math.max(1000L, groqRetryDelay(response, now, daily));
                    throw new ProviderRateLimitException(now.plusMillis(waitMs), daily);
                }
                if ((status == 429 || status >= 500) && attempt < maxRetries && !"Groq".equals(providerName)) {
                    long delay = computeBackoffMs(attempt, response);
                    if (delay > 10_000L) {
                        if (status == 429) throw DomainExceptions.rateLimited(providerName + " is temporarily rate limited. Please retry later.");
                        throw DomainExceptions.externalFailure(providerName + " is temporarily unavailable. Please retry later.");
                    }
                    log.warn("Provider={} returned HTTP {}; retrying attempt {}/{} after {}ms",
                            providerName, status, attempt + 1, maxRetries, delay);
                    sleep(delay);
                    attempt++;
                    continue;
                }
                if (status == 429) {
                    throw DomainExceptions.rateLimited(providerName + " is temporarily rate limited. Please retry later.");
                }
                String safeCode = "";
                if ("Groq".equals(providerName) && status == 400) {
                    try {
                        String code = new ObjectMapper().readTree(response.body()).path("error").path("code").asText("");
                        if ("json_validate_failed".equals(code)) throw new StructuredGenerationException();
                        if (java.util.Set.of("json_validate_failed", "invalid_request_error", "model_not_found",
                                "rate_limit_exceeded", "context_length_exceeded", "invalid_json_schema").contains(code)) {
                            safeCode = " (code " + code + ")";
                        }
                    } catch (StructuredGenerationException ex) { throw ex; }
                    catch (Exception ignored) { /* Never expose raw provider responses. */ }
                }
                throw DomainExceptions.externalFailure(providerName + " returned HTTP " + status + safeCode);
            } catch (IOException ex) {
                if (attempt < maxRetries && !"Groq".equals(providerName)) {
                    long delay = jitteredBackoff(attempt);
                    log.warn("Provider={} I/O error ({}); retrying attempt {}/{} after {}ms",
                            providerName, ex.getClass().getSimpleName(), attempt + 1, maxRetries, delay);
                    try { sleep(delay); }
                    catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw DomainExceptions.externalFailure(providerName + " request interrupted");
                    }
                    attempt++;
                    continue;
                }
                throw DomainExceptions.externalFailure(providerName + " request failed due to a network error");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw DomainExceptions.externalFailure(providerName + " request interrupted");
            }
        }
    }

    private static long groqRetryDelay(HttpResponse<?> response, Instant now, boolean daily) {
        long delay = 0;
        String retry = response.headers().firstValue("retry-after").orElse("").trim();
        try { delay = Math.max(0, Long.parseLong(retry)) * 1000L; }
        catch (NumberFormatException ignored) {
            try { delay = Math.max(0, Duration.between(now, ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toMillis()); }
            catch (RuntimeException invalid) { /* A missing/invalid header is handled below. */ }
        }
        String reset = response.headers().firstValue(daily ? "x-ratelimit-reset-requests" : "x-ratelimit-reset-tokens").orElse("");
        var matcher = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)(ms|h|m|s)").matcher(reset);
        double duration = 0;
        int consumed = 0;
        while (matcher.find() && matcher.start() == consumed) {
            double n = Double.parseDouble(matcher.group(1));
            duration += n * switch (matcher.group(2)) { case "h" -> 3_600_000; case "m" -> 60_000; case "s" -> 1000; default -> 1; };
            consumed = matcher.end();
        }
        if (consumed == reset.length() && consumed > 0 && duration <= 86_400_000) delay = Math.max(delay, (long) Math.ceil(duration));
        return delay > 0 ? Math.min(delay, 86_400_000L) + 100 : (daily ? 86_400_000L : 60_000L);
    }

    private static String safeOperation(String operation) {
        return operation != null && operation.matches("[a-zA-Z0-9_-]{1,60}") ? operation : "unknown";
    }

    private static String safeHeader(HttpResponse<?> response, String name, String pattern) {
        if (response.headers() == null) return "unavailable";
        return response.headers().firstValue(name).map(String::trim)
                .filter(value -> value.matches(pattern)).orElse("unavailable");
    }

    private long computeBackoffMs(int attempt, HttpResponse<String> response) {
        long fallback = jitteredBackoff(attempt);
        var retryAfter = response.headers().firstValue("Retry-After");
        if (retryAfter.isPresent()) {
            try {
                long seconds = Long.parseLong(retryAfter.get().trim());
                if (seconds > 10) return 10_001L;
                return Math.max(Math.max(seconds, 0) * 1000L, fallback);
            } catch (NumberFormatException ignored) {
                try {
                    long delay = Duration.between(Instant.now(), ZonedDateTime.parse(retryAfter.get(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toMillis();
                    return Math.max(Math.max(delay, 0), fallback);
                } catch (RuntimeException invalidDate) { /* Use local backoff. */ }
            }
        }
        return fallback;
    }

    private long jitteredBackoff(int attempt) {
        long base = Math.min(10_000L, baseDelayMs * (1L << Math.min(attempt, 16)));
        return base == 0 ? 0 : Math.min(10_000L, base + ThreadLocalRandom.current().nextLong(base / 2 + 1));
    }

    private void sleep(long delayMs) throws InterruptedException {
        if (delayMs <= 0) return;
        Thread.sleep(delayMs);
    }
}
