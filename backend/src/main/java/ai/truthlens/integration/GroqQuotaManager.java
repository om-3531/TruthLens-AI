package ai.truthlens.integration;

import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.QuotaDeferredException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PostgreSQL row locking serializes quota reservations across application instances. */
@Service
public class GroqQuotaManager {
    private final JdbcTemplate jdbc;
    private final int rpm, rpd, tpm, tpd, marginPercent;
    private Clock clock = Clock.systemUTC();

    public GroqQuotaManager(JdbcTemplate jdbc,
            @Value("${truthlens.ai.groq.quota.requests-per-minute:30}") int rpm,
            @Value("${truthlens.ai.groq.quota.requests-per-day:1000}") int rpd,
            @Value("${truthlens.ai.groq.quota.tokens-per-minute:8000}") int tpm,
            @Value("${truthlens.ai.groq.quota.tokens-per-day:200000}") int tpd,
            @Value("${truthlens.ai.groq.quota.safety-margin-percent:10}") int marginPercent) {
        if (rpm < 1 || rpd < 1 || tpm < 1 || tpd < 1 || marginPercent < 0 || marginPercent >= 90)
            throw new IllegalArgumentException("Invalid Groq quota configuration");
        this.jdbc = jdbc; this.rpm = rpm; this.rpd = rpd; this.tpm = tpm; this.tpd = tpd;
        this.marginPercent = marginPercent;
    }

    /** Bytes/2 plus framing is deliberately conservative; this is not the provider tokenizer. */
    public int estimateTokens(String requestJson, int maxCompletionTokens) {
        long bytes = requestJson.getBytes(StandardCharsets.UTF_8).length;
        long tokens = (bytes + 1) / 2 + 256 + maxCompletionTokens;
        return (int) Math.min(Integer.MAX_VALUE, tokens);
    }

    /** Test hook; production uses UTC system time and never sleeps to wait for quota. */
    public void setClockForTesting(Clock clock) { this.clock = clock; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String reserve(int tokens) {
        int minuteBudget = tpm * (100 - marginPercent) / 100;
        int dailyBudget = tpd * (100 - marginPercent) / 100;
        if (tokens <= 0 || tokens > minuteBudget || tokens > dailyBudget)
            throw DomainExceptions.externalFailure("The AI request exceeds the configured token budget; reduce the input size.");
        Instant now = clock.instant();
        var state = jdbc.queryForMap("SELECT blocked_until, block_reason, observed_tokens_remaining, observed_tokens_until FROM groq_quota_state WHERE id = 1 FOR UPDATE");
        Object blockedValue = state.get("blocked_until");
        Instant blocked = blockedValue instanceof java.time.OffsetDateTime o ? o.toInstant()
                : blockedValue instanceof Timestamp t ? t.toInstant() : null;
        Instant resume = blocked != null && blocked.isAfter(now) ? blocked : now;
        boolean dailyBlocked = resume.isAfter(now) && "daily".equals(state.get("block_reason"));
        Instant observedUntil = instant(state.get("observed_tokens_until"));
        Number observed = (Number) state.get("observed_tokens_remaining");
        if (observedUntil != null && observedUntil.isAfter(now) && observed != null && observed.longValue() < tokens && observedUntil.isAfter(resume))
            resume = observedUntil;
        jdbc.update("DELETE FROM groq_quota_reservations WHERE reserved_at <= ?", Timestamp.from(now.minusSeconds(86400)));
        Instant dayResume = earliestFit(now, 86400, rpd, dailyBudget, tokens);
        Instant minuteResume = earliestFit(now, 60, rpm, minuteBudget, tokens);
        if (dayResume.isAfter(resume)) { resume = dayResume; dailyBlocked = true; }
        if (minuteResume.isAfter(resume)) resume = minuteResume;
        if (resume.isAfter(now)) throw new QuotaDeferredException(resume.plusMillis(100), dailyBlocked);
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO groq_quota_reservations (reservation_id, reserved_at, reserved_tokens, original_reserved_tokens) VALUES (?, ?, ?, ?)",
                id, Timestamp.from(now), tokens, tokens);
        if (observedUntil != null && observedUntil.isAfter(now) && observed != null)
            jdbc.update("UPDATE groq_quota_state SET observed_tokens_remaining = ? WHERE id = 1", observed.longValue() - tokens);
        return id;
    }

    private Instant earliestFit(Instant now, long windowSeconds, int requestLimit, int tokenBudget, int tokens) {
        var rows = jdbc.query("SELECT reserved_at, reserved_tokens FROM groq_quota_reservations WHERE reserved_at > ? ORDER BY reserved_at",
                (rs, row) -> new Reservation(rs.getTimestamp(1).toInstant(), rs.getInt(2)), Timestamp.from(now.minusSeconds(windowSeconds)));
        long total = rows.stream().mapToLong(Reservation::tokens).sum();
        int count = rows.size();
        Instant fit = now;
        for (var row : rows) {
            if (count < requestLimit && total + tokens <= tokenBudget) break;
            count--; total -= row.tokens(); fit = row.time().plusSeconds(windowSeconds);
        }
        return fit;
    }

    /** A complete provider usage record replaces the estimate; unknown outcomes retain it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reconcile(String id, Integer prompt, Integer completion) {
        if (prompt == null || completion == null || prompt <= 0 || completion < 0) return;
        long actual = (long) prompt + completion;
        int bounded = (int) Math.min(Integer.MAX_VALUE, actual);
        jdbc.queryForObject("SELECT id FROM groq_quota_state WHERE id = 1 FOR UPDATE", Integer.class);
        jdbc.update("UPDATE groq_quota_reservations SET actual_tokens = ?, reserved_tokens = ? WHERE reservation_id = ? AND actual_tokens IS NULL",
                bounded, bounded, id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deferUntil(Instant until, boolean daily) {
        jdbc.queryForObject("SELECT id FROM groq_quota_state WHERE id = 1 FOR UPDATE", Integer.class);
        jdbc.update("UPDATE groq_quota_state SET blocked_until = ?, block_reason = ? WHERE id = 1 AND (blocked_until IS NULL OR blocked_until < ?)",
                Timestamp.from(until), daily ? "daily" : "temporary", Timestamp.from(until));
    }

    /**
     * Provider counters are reconciled as a conservative temporary block, not substituted for
     * our own rolling reservations: other organization clients may also consume the provider budget.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void observeProviderHeaders(Map<String, List<String>> headers) {
        observeProviderHeaders(headers, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void observeProviderHeaders(Map<String, List<String>> headers, String completedReservationId) {
        if (headers == null) return;
        String requests = first(headers, "x-ratelimit-remaining-requests");
        String tokens = first(headers, "x-ratelimit-remaining-tokens");
        long tokenReset = parseReset(first(headers, "x-ratelimit-reset-tokens"));
        if (tokens.matches("[0-9]{1,12}") && tokenReset > 0) {
            long remaining = Long.parseLong(tokens);
            Instant until = clock.instant().plusMillis(tokenReset);
            var state = jdbc.queryForMap("SELECT observed_tokens_remaining, observed_tokens_until FROM groq_quota_state WHERE id = 1 FOR UPDATE");
            Long uncertain = jdbc.queryForObject("SELECT COALESCE(SUM(reserved_tokens), 0) FROM groq_quota_reservations WHERE actual_tokens IS NULL AND reserved_at > ? AND reservation_id <> ?", Long.class, Timestamp.from(clock.instant().minusSeconds(60)), completedReservationId == null ? "" : completedReservationId);
            remaining = Math.max(0, remaining - (uncertain == null ? 0 : uncertain));
            Instant previousUntil = instant(state.get("observed_tokens_until"));
            Number previous = (Number) state.get("observed_tokens_remaining");
            if (previousUntil != null && previousUntil.isAfter(clock.instant()) && previous != null) {
                remaining = Math.min(remaining, previous.longValue());
                if (previousUntil.isAfter(until)) until = previousUntil;
            }
            jdbc.update("UPDATE groq_quota_state SET observed_tokens_remaining = ?, observed_tokens_until = ? WHERE id = 1", remaining, Timestamp.from(until));
        }
        if (!"0".equals(requests) && !"0".equals(tokens)) return;
        long resetMs = Math.max("0".equals(requests) ? parseReset(first(headers, "x-ratelimit-reset-requests")) : 0,
                "0".equals(tokens) ? parseReset(first(headers, "x-ratelimit-reset-tokens")) : 0);
        if (resetMs > 0) deferUntil(clock.instant().plusMillis(resetMs + 100), "0".equals(requests));
    }

    private static String first(Map<String, List<String>> headers, String name) {
        List<String> values = headers.get(name);
        if (values == null) values = headers.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(name)).map(Map.Entry::getValue).findFirst().orElse(null);
        return values == null || values.isEmpty() ? "" : values.getFirst().trim();
    }

    private static Instant instant(Object value) {
        return value instanceof java.time.OffsetDateTime o ? o.toInstant()
                : value instanceof Timestamp t ? t.toInstant() : null;
    }

    private static long parseReset(String raw) {
        var m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)(ms|h|m|s)").matcher(raw == null ? "" : raw);
        double total = 0; int at = 0;
        while (m.find() && m.start() == at) {
            total += Double.parseDouble(m.group(1)) * switch (m.group(2)) {
                case "h" -> 3_600_000; case "m" -> 60_000; case "s" -> 1_000; default -> 1;
            };
            at = m.end();
        }
        return at > 0 && at == raw.length() ? Math.min((long) Math.ceil(total), Duration.ofDays(1).toMillis()) : 0;
    }

    private record Reservation(Instant time, int tokens) {}
}
