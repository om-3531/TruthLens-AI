package ai.truthlens;

import ai.truthlens.entity.*;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.UserRepository;
import ai.truthlens.repository.SavedReportRepository;
import ai.truthlens.service.WorkspaceService;
import ai.truthlens.service.VerificationAsyncWorker;
import ai.truthlens.service.AnalysisService;
import ai.truthlens.dto.AnalysisDtos.SubmitAnalysisRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class WorkspaceIntegrationTest {
    @Autowired WorkspaceService workspace;
    @Autowired UserRepository users;
    @Autowired AnalysisRepository analyses;
    @Autowired SavedReportRepository saved;
    @Autowired AnalysisService analysisService;
    @MockitoBean VerificationAsyncWorker worker;
    long owner, other;

    @BeforeEach void setup() { owner = createUser(); other = createUser(); }
    private long createUser() {
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User u = new User(); u.setUsername("ws_" + id); u.setEmail(id + "@example.test");
        u.setFullName("Workspace User"); u.setPasswordHash("unused"); return users.saveAndFlush(u).getId();
    }
    private long createAnalysis(long user, AnalysisStatus status, String text, String language, Verdict verdict) {
        Analysis a = new Analysis(); a.setUser(users.findById(user).orElseThrow()); a.setInputType(InputType.TEXT);
        a.setOriginalText(text); a.setContentHash("a".repeat(64)); a.setReportLanguage(language);
        a.setStatus(status); a.setCurrentStage(status == AnalysisStatus.COMPLETED ? PipelineStage.COMPLETED : PipelineStage.QUEUED);
        if (verdict != null) {
            a.setOverallVerdict(verdict);
            Claim c = new Claim(); c.setAnalysis(a); c.setClaimIndex(1); c.setOriginalClaim("Extracted claim about the Moon"); c.setClaimType(ClaimType.FACTUAL);
            VerificationResult v = new VerificationResult(); v.setClaim(c); v.setVerdict(verdict); v.setExplanation("Fixture explanation");
            v.setCoverageLevel(CoverageLevel.LIMITED); v.setVerifiedAt(Instant.now()); c.setVerificationResult(v); a.getClaims().add(c);
        }
        return analyses.saveAndFlush(a).getId();
    }
    @Test void aggregatesOnlyOwnersCompletedClaimsAndProvidesEmptyDashboard() {
        assertEquals(0, workspace.dashboard(owner).total());
        createAnalysis(owner, AnalysisStatus.COMPLETED, "First article", "en", Verdict.SUPPORTED);
        createAnalysis(owner, AnalysisStatus.FAILED, "Second article", "hi", null);
        createAnalysis(other, AnalysisStatus.COMPLETED, "Other article", "en", Verdict.CONTRADICTED);
        var d = workspace.dashboard(owner);
        assertEquals(2, d.total()); assertEquals(1, d.completed()); assertEquals(1, d.failed());
        assertEquals(1, d.supported()); assertEquals(0, d.contradicted()); assertEquals(2, d.recent().size());
        assertEquals(2, d.activity().stream().mapToLong(WorkspaceService.Trend::count).sum());
    }
    @Test void historyFiltersPagesBookmarksAndOwnership() {
        long first = createAnalysis(owner, AnalysisStatus.COMPLETED, "Space article", "en", Verdict.SUPPORTED);
        long second = createAnalysis(owner, AnalysisStatus.FAILED, "Other article", "hi", null);
        createAnalysis(other, AnalysisStatus.COMPLETED, "Space private", "en", Verdict.SUPPORTED);
        var p = workspace.history(owner, 0, 1, null, null, null, null, null, null, "createdAt", "asc", false);
        assertEquals(2, p.total()); assertEquals(2, p.totalPages()); assertEquals(first, p.items().get(0).id());
        assertEquals(first, workspace.history(owner, 0, 10, "moon", "COMPLETED", "SUPPORTED", "en", LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), "createdAt", "desc", false).items().get(0).id());
        workspace.bookmark(first, owner, true); workspace.bookmark(first, owner, true);
        assertEquals(1, saved.countByUserId(owner)); assertTrue(workspace.isBookmarked(first, owner));
        assertEquals(1, workspace.history(owner, 0, 10, null, null, null, null, null, null, "updatedAt", "desc", true).total());
        assertThrows(TruthLensException.class, () -> workspace.bookmark(first, other, true));
        assertTrue(workspace.providers(first, owner).isEmpty());
        assertThrows(TruthLensException.class, () -> workspace.providers(first, other));
        assertThrows(TruthLensException.class, () -> workspace.delete(first, other));
        workspace.bookmark(first, owner, false); assertFalse(workspace.isBookmarked(first, owner));
        workspace.bookmark(first, owner, true);
        workspace.delete(first, owner);
        assertTrue(analyses.findById(first).isEmpty()); assertEquals(0, saved.countByUserId(owner));
        workspace.delete(second, owner); assertTrue(analyses.findById(second).isEmpty());
    }
    @Test void activeAnalysesCannotBeDeleted() {
        long id = createAnalysis(owner, AnalysisStatus.PROCESSING, "Active article", "en", null);
        assertEquals("CONFLICT", assertThrows(TruthLensException.class, () -> workspace.delete(id, owner)).getErrorCode());
        assertTrue(analyses.findById(id).isPresent());
    }
    @Test void preservesUploadedPreviewProvenanceAndOwnership() {
        var submitted = analysisService.submitTextAnalysis(owner, new SubmitAnalysisRequest(
                "Fixture PDF text contains an independently testable statement.", "en", InputType.PDF, null,
                "fixture.pdf", null, null, null, "hi", Instant.now(), java.util.List.of("Review OCR"), java.util.List.of("Page 1")));
        var report = analysisService.getReport(submitted.analysisId(), owner);
        assertEquals(InputType.PDF, report.inputType()); assertEquals("fixture.pdf", report.originalFilename());
        assertEquals("hi", report.inputLanguage()); assertEquals(java.util.List.of("Page 1"), report.pageReferences());
        assertThrows(TruthLensException.class, () -> analysisService.getReport(submitted.analysisId(), other));
    }
}
