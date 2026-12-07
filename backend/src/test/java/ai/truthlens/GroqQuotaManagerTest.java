package ai.truthlens;

import ai.truthlens.exception.QuotaDeferredException;
import ai.truthlens.integration.GroqQuotaManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Deterministic quota tests use a fixed clock; they never wait for a real provider window. */
@SpringBootTest(properties = {
        "truthlens.ai.groq.quota.requests-per-minute=3",
        "truthlens.ai.groq.quota.requests-per-day=5",
        "truthlens.ai.groq.quota.tokens-per-minute=1000",
        "truthlens.ai.groq.quota.tokens-per-day=2000",
        "truthlens.ai.groq.quota.safety-margin-percent=0"
})
@ActiveProfiles("test")
class GroqQuotaManagerTest {
    private static final Instant NOW = Instant.parse("2026-12-05T00:00:00Z");
    @Autowired GroqQuotaManager quota;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM groq_quota_reservations");
        jdbc.update("UPDATE groq_quota_state SET blocked_until = NULL, block_reason = NULL, observed_tokens_remaining = NULL, observed_tokens_until = NULL WHERE id = 1");
        quota.setClockForTesting(Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void reservesAtomicallyAndDefersWhenMinuteBudgetIsFull() throws Exception {
        var pool = Executors.newFixedThreadPool(4);
        var start = new CountDownLatch(1);
        var admitted = new AtomicInteger();
        try {
            var futures = java.util.stream.IntStream.range(0, 4).mapToObj(i -> pool.submit(() -> {
                start.await();
                try { quota.reserve(100); admitted.incrementAndGet(); }
                catch (QuotaDeferredException expected) { /* budget correctly denied */ }
                return null;
            })).toList();
            start.countDown();
            for (var future : futures) future.get(10, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertEquals(3, admitted.get());
    }

    @Test
    void keepsUnknownConsumptionConservativelyAndExpiresOldReservations() {
        quota.reserve(400); // No reconcile: an interrupted request must still consume the rolling allowance.
        quota.reserve(400);
        assertThrows(QuotaDeferredException.class, () -> quota.reserve(300));
        quota.setClockForTesting(Clock.fixed(NOW.plusSeconds(61), ZoneOffset.UTC));
        assertDoesNotThrow(() -> quota.reserve(300));
    }

    @Test
    void rejectsARequestThatCanNeverFitInsteadOfSchedulingAnInfiniteWait() {
        var error = assertThrows(ai.truthlens.exception.TruthLensException.class, () -> quota.reserve(1001));
        assertEquals("EXTERNAL_SERVICE_ERROR", error.getErrorCode());
    }

    @Test
    void completeUsageReconcilesDownOrUpOnlyOnceAndMissingUsageRetainsEstimate() {
        String a = quota.reserve(400);
        quota.reconcile(a, 100, 50);
        quota.reconcile(a, 1, 1);
        assertEquals(150, jdbc.queryForObject("SELECT reserved_tokens FROM groq_quota_reservations WHERE reservation_id=?", Integer.class, a));
        assertEquals(400, jdbc.queryForObject("SELECT original_reserved_tokens FROM groq_quota_reservations WHERE reservation_id=?", Integer.class, a));
        String b = quota.reserve(200);
        quota.reconcile(b, 250, 50);
        assertEquals(300, jdbc.queryForObject("SELECT reserved_tokens FROM groq_quota_reservations WHERE reservation_id=?", Integer.class, b));
        String c = quota.reserve(200);
        quota.reconcile(c, 100, null);
        assertEquals(200, jdbc.queryForObject("SELECT reserved_tokens FROM groq_quota_reservations WHERE reservation_id=?", Integer.class, c));
    }

    @Test
    void providerRemainingProtectsOtherClientsAndInflightReservationsUntilReset() {
        quota.reserve(300);
        quota.observeProviderHeaders(java.util.Map.of("x-ratelimit-remaining-tokens", java.util.List.of("500"), "x-ratelimit-reset-tokens", java.util.List.of("10s")));
        assertThrows(QuotaDeferredException.class, () -> quota.reserve(201));
        assertDoesNotThrow(() -> quota.reserve(200));
        quota.setClockForTesting(Clock.fixed(NOW.plusSeconds(11), ZoneOffset.UTC));
        assertDoesNotThrow(() -> quota.reserve(100));
    }

    @Test
    void computesDeadlineAfterAllNeededReservationsExpire() {
        quota.reserve(400);
        quota.setClockForTesting(Clock.fixed(NOW.plusSeconds(10), ZoneOffset.UTC));
        quota.reserve(400);
        quota.setClockForTesting(Clock.fixed(NOW.plusSeconds(20), ZoneOffset.UTC));
        var deferred = assertThrows(QuotaDeferredException.class, () -> quota.reserve(700));
        assertEquals(NOW.plusSeconds(70).plusMillis(100), deferred.retryAt());
    }

    @Test
    void completedResponseIsNotCountedTwiceInProviderSnapshot() {
        String completed = quota.reserve(300);
        quota.observeProviderHeaders(java.util.Map.of("x-ratelimit-remaining-tokens", java.util.List.of("500"), "x-ratelimit-reset-tokens", java.util.List.of("10s")), completed);
        quota.reconcile(completed, 100, 50);
        assertDoesNotThrow(() -> quota.reserve(400));
        assertThrows(QuotaDeferredException.class, () -> quota.reserve(101));
    }
}
