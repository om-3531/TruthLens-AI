package ai.truthlens.exception;

import org.springframework.http.HttpStatus;
import java.time.Instant;

public class ProviderRateLimitException extends TruthLensException {
    private final Instant retryAt;
    private final boolean daily;
    public ProviderRateLimitException(Instant retryAt, boolean daily) {
        super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED", daily
                ? "Groq daily request allowance is exhausted." : "Groq is temporarily rate limited.");
        this.retryAt = retryAt; this.daily = daily;
    }
    public Instant retryAt() { return retryAt; }
    public boolean daily() { return daily; }
}
