package ai.truthlens.exception;

import org.springframework.http.HttpStatus;
import java.time.Instant;

/** A temporary quota condition, carrying a conservative earliest retry time. */
public class QuotaDeferredException extends TruthLensException {
    private final Instant retryAt;
    private final boolean daily;

    public QuotaDeferredException(Instant retryAt, boolean daily) {
        super(HttpStatus.TOO_MANY_REQUESTS, "AI_QUOTA_WAIT", daily
                ? "Daily AI quota exhausted; verification will resume automatically."
                : "Waiting for AI quota; verification will resume automatically.");
        this.retryAt = retryAt;
        this.daily = daily;
    }
    public Instant retryAt() { return retryAt; }
    public boolean daily() { return daily; }
}
