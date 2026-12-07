package ai.truthlens;

import ai.truthlens.dto.AnalysisDtos.SubmitAnalysisRequest;
import ai.truthlens.entity.User;
import ai.truthlens.repository.UserRepository;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import ai.truthlens.service.AnalysisService;
import ai.truthlens.service.VerificationAsyncWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import ai.truthlens.exception.TruthLensException;

@SpringBootTest
@ActiveProfiles("test")
class ConcurrentSubmissionTest {
    @Autowired AnalysisService service;
    @Autowired UserRepository users;
    @Autowired AnalysisRepository analyses;
    @MockitoBean VerificationAsyncWorker worker;

    @Test
    void simultaneousSubmissionsReuseOneActiveJob() throws Exception {
        User user = new User();
        user.setUsername("concurrent_user");
        user.setEmail("concurrent@truthlens.test");
        user.setPasswordHash("unused");
        user.setFullName("Concurrent Test");
        long id = users.saveAndFlush(user).getId();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Long> task = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            return service.submitTextAnalysis(id, new SubmitAnalysisRequest(
                    "This is a concurrent verification submission for the same user.", "en")).analysisId();
        };
        try {
            Future<Long> first = executor.submit(task);
            Future<Long> second = executor.submit(task);
            if (!ready.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("ready timeout");
            start.countDown();
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void differentUsersLanguagesAndCompletedReportsPermitNewAnalyses() {
        User first = new User();
        first.setUsername("scope_user_a"); first.setEmail("scope_a@truthlens.test");
        first.setPasswordHash("unused"); first.setFullName("Scope A");
        User second = new User();
        second.setUsername("scope_user_b"); second.setEmail("scope_b@truthlens.test");
        second.setPasswordHash("unused"); second.setFullName("Scope B");
        long firstId = users.saveAndFlush(first).getId();
        long secondId = users.saveAndFlush(second).getId();
        String text = "An identical sufficiently long submission checks isolation and language.";
        var en = service.submitTextAnalysis(firstId, new SubmitAnalysisRequest(text, "en"));
        var hi = service.submitTextAnalysis(firstId, new SubmitAnalysisRequest(text, "hi"));
        var other = service.submitTextAnalysis(secondId, new SubmitAnalysisRequest(text, "en"));
        assertNotEquals(en.analysisId(), hi.analysisId());
        assertNotEquals(en.analysisId(), other.analysisId());
        var completed = analyses.findById(en.analysisId()).orElseThrow();
        completed.setStatus(AnalysisStatus.COMPLETED);
        analyses.saveAndFlush(completed);
        assertNotEquals(en.analysisId(), service.submitTextAnalysis(firstId, new SubmitAnalysisRequest(text, "en")).analysisId());
    }

    @Test
    void concurrentRetriesCreateOnlyOneQueuedAttempt() throws Exception {
        User user = new User();
        user.setUsername("retry_race_user"); user.setEmail("retry_race@truthlens.test");
        user.setPasswordHash("unused"); user.setFullName("Retry Test");
        long userId = users.saveAndFlush(user).getId();
        long analysisId = service.submitTextAnalysis(userId, new SubmitAnalysisRequest(
                "A failed analysis can be retried without two active attempts.", "en")).analysisId();
        var failed = analyses.findById(analysisId).orElseThrow();
        failed.setStatus(AnalysisStatus.FAILED);
        analyses.saveAndFlush(failed);
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Boolean> retry = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            try { service.retryAnalysis(analysisId, userId); return true; }
            catch (TruthLensException expected) { return false; }
        };
        try {
            var first = executor.submit(retry); var second = executor.submit(retry);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            assertNotEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(AnalysisStatus.PENDING, analyses.findById(analysisId).orElseThrow().getStatus());
        } finally { executor.shutdownNow(); }
    }
}
