package ai.truthlens;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import ai.truthlens.entity.DomainEnums.InputType;
import ai.truthlens.entity.DomainEnums.PipelineStage;
import ai.truthlens.entity.User;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.UserRepository;
import ai.truthlens.service.PipelineRecoveryService;
import ai.truthlens.service.PipelinePersistenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@SpringBootTest
@ActiveProfiles("test")
class PipelineRecoveryServiceTest {

    @Autowired private PipelineRecoveryService recoveryService;
    @Autowired private AnalysisRepository analysisRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PipelinePersistenceService persistence;

    @Test
    void providerModelPromptAndSchemaChangesAlterCheckpointSignature() {
        Analysis a = new Analysis(); a.setContentHash("d".repeat(64)); a.setReportLanguage("en");
        String original = PipelinePersistenceService.checkpointSignature(a, "groq", "model-a", false, "", "prompt-v1-schema-v1");
        assertNotEquals(original, PipelinePersistenceService.checkpointSignature(a, "gemini", "model-a", false, "", "prompt-v1-schema-v1"));
        assertNotEquals(original, PipelinePersistenceService.checkpointSignature(a, "groq", "model-b", false, "", "prompt-v1-schema-v1"));
        assertNotEquals(original, PipelinePersistenceService.checkpointSignature(a, "groq", "model-a", false, "", "prompt-v2-schema-v1"));
        assertNotEquals(original, PipelinePersistenceService.checkpointSignature(a, "groq", "model-a", false, "", "prompt-v1-schema-v2"));
    }

    @Test
    void incompatibleExpiredAndIncompleteCheckpointsAreNotReused() {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setUsername("invalidate" + suffix); user.setEmail("invalid" + suffix + "@truthlens.test");
        user.setPasswordHash("test"); user.setFullName("Checkpoint Test");
        user = userRepository.saveAndFlush(user);
        for (String mutation : new String[]{"signature", "language", "expired", "expired_source", "incomplete", "valid"}) {
            Analysis a = new Analysis();
            a.setUser(user); a.setInputType(InputType.TEXT); a.setOriginalText("A test claim with checkpointed verification data.");
            a.setContentHash("c".repeat(64)); a.setStatus(AnalysisStatus.PENDING); a.setCurrentStage(PipelineStage.QUEUED);
            Long id = analysisRepository.saveAndFlush(a).getId();
            var attempt = persistence.prepareAndStartValidation(id);
            jdbcTemplate.update("INSERT INTO claims (analysis_id, claim_index, original_claim, claim_type) VALUES (?, 1, ?, 'FACTUAL')", id, "A test claim");
            if (mutation.equals("expired_source")) {
                String sourceUrl = "https://example.org/expired/" + suffix;
                jdbcTemplate.update("INSERT INTO evidence_sources (canonical_url, domain, provider, source_type, retrieved_at) VALUES (?, 'example.org', 'fixture', 'UNKNOWN', ?)", sourceUrl, Timestamp.from(Instant.now().minusSeconds(172800)));
                jdbcTemplate.update("INSERT INTO claim_evidence (claim_id, evidence_source_id) SELECT c.id, e.id FROM claims c, evidence_sources e WHERE c.analysis_id=? AND e.canonical_url=?", id, sourceUrl);
            }
            if (!mutation.equals("incomplete")) persistence.markRetrievalComplete(id, attempt.attemptId(),
                    mutation.equals("expired") ? Instant.now().minusSeconds(172800) : Instant.now());
            persistence.deferForQuota(id, attempt.attemptId(), Instant.now().plusSeconds(3600), false);
            if (mutation.equals("signature")) jdbcTemplate.update("UPDATE analyses SET checkpoint_signature = ? WHERE id = ?", "x".repeat(64), id);
            if (mutation.equals("language")) jdbcTemplate.update("UPDATE analyses SET report_language = 'hi' WHERE id = ?", id);
            jdbcTemplate.update("UPDATE analyses SET quota_resume_at = ? WHERE id = ?", Timestamp.from(Instant.now().minusSeconds(1)), id);
            var resumed = persistence.prepareAndStartValidation(id);
            assertEquals(mutation.equals("valid"), resumed.hasCheckpoint(), mutation);
        }
    }

    @Test
    void simultaneousResumeOffersElectOneWorker() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setUsername("gate" + suffix); user.setEmail("gate" + suffix + "@truthlens.test");
        user.setPasswordHash("test"); user.setFullName("Gate Test");
        user = userRepository.saveAndFlush(user);
        Analysis a = new Analysis();
        a.setUser(user); a.setInputType(InputType.TEXT); a.setOriginalText("A sufficiently long test claim for concurrent recovery.");
        a.setContentHash("b".repeat(64)); a.setStatus(AnalysisStatus.WAITING_FOR_QUOTA);
        a.setCurrentStage(PipelineStage.WAITING_FOR_QUOTA); a.setQuotaResumeAt(Instant.now().minusSeconds(1));
        Long id = analysisRepository.saveAndFlush(a).getId();
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            var one = pool.submit(() -> { start.await(); return persistence.prepareAndStartValidation(id); });
            var two = pool.submit(() -> { start.await(); return persistence.prepareAndStartValidation(id); });
            start.countDown();
            var first = one.get(20, TimeUnit.SECONDS); var second = two.get(20, TimeUnit.SECONDS);
            assertTrue((first == null) != (second == null));
            assertEquals(AnalysisStatus.PROCESSING, analysisRepository.findById(id).orElseThrow().getStatus());
        } finally { pool.shutdownNow(); }
    }

    @Test
    void staleProcessingJobBecomesRetryableFailure() throws Exception {
        User user = new User();
        user.setUsername("recovery_user");
        user.setEmail("recovery@truthlens.test");
        user.setPasswordHash("not-used-in-this-test");
        user.setFullName("Recovery Test User");
        user = userRepository.saveAndFlush(user);

        Analysis analysis = new Analysis();
        analysis.setUser(user);
        analysis.setInputType(InputType.TEXT);
        analysis.setOriginalText("A stale verification job used to test safe recovery behavior.");
        analysis.setContentHash("a".repeat(64));
        analysis.setStatus(AnalysisStatus.PROCESSING);
        analysis.setCurrentStage(PipelineStage.VERIFYING_CLAIMS);
        analysis.setActiveAttemptId("old-worker-attempt");
        analysis = analysisRepository.saveAndFlush(analysis);

        // Bypass @PreUpdate so the stored job genuinely looks abandoned to startup recovery.
        jdbcTemplate.update(
                "UPDATE analyses SET updated_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(31 * 60)),
                analysis.getId()
        );

        assertTrue(recoveryService.recoverInterruptedJobs() >= 1);

        Analysis recovered = analysisRepository.findById(analysis.getId()).orElseThrow();
        assertEquals(AnalysisStatus.FAILED, recovered.getStatus());
        assertEquals(PipelineStage.FAILED, recovered.getCurrentStage());
        assertTrue(recovered.getErrorMessage().contains("retry"));

        recovered.setStatus(AnalysisStatus.PENDING);
        recovered.setCurrentStage(PipelineStage.QUEUED);
        analysisRepository.saveAndFlush(recovered);
        var newAttempt = persistence.prepareAndStartValidation(analysis.getId());
        assertNotEquals("old-worker-attempt", newAttempt.attemptId());
        Long analysisId = analysis.getId();
        assertThrows(PipelinePersistenceService.StaleAttemptException.class,
                () -> persistence.completeReport(analysisId, "old-worker-attempt", null, "stale", 1));
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var currentWrite = pool.submit(() -> {
                start.await();
                persistence.updateStage(analysisId, newAttempt.attemptId(), PipelineStage.VERIFYING_CLAIMS,
                        AnalysisStatus.PROCESSING, "Current attempt progress");
                return true;
            });
            var staleWrite = pool.submit(() -> {
                start.await();
                try { persistence.completeReport(analysisId, "old-worker-attempt", null, "stale", 1); return false; }
                catch (PipelinePersistenceService.StaleAttemptException expected) { return true; }
            });
            start.countDown();
            assertTrue(currentWrite.get(30, TimeUnit.SECONDS));
            assertTrue(staleWrite.get(30, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
        assertEquals(AnalysisStatus.PROCESSING, analysisRepository.findById(analysisId).orElseThrow().getStatus());
    }
}
