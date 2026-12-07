package ai.truthlens.service;

import ai.truthlens.ai.ClaimExtractionService;
import ai.truthlens.ai.ClaimExtractionService.ExtractedClaim;
import ai.truthlens.ai.ClaimExtractionService.ExtractionResult;
import ai.truthlens.ai.ClaimVerificationService;
import ai.truthlens.ai.ClaimVerificationService.EvidenceBinding;
import ai.truthlens.ai.ClaimVerificationService.GroundedVerificationOutcome;
import ai.truthlens.entity.Claim;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.evidence.EvidenceRetrievalService;
import ai.truthlens.evidence.EvidenceRetrievalService.RankedEvidenceCandidate;
import ai.truthlens.service.PipelinePersistenceService.AnalysisSnapshot;
import ai.truthlens.exception.QuotaDeferredException;
import ai.truthlens.ai.EvidenceAssessmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import jakarta.annotation.PreDestroy;

@Service
public class VerificationAsyncWorker {

    private static final Logger log = LoggerFactory.getLogger(VerificationAsyncWorker.class);
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "truthlens-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    private final PipelinePersistenceService persistenceService;
    private final ClaimExtractionService claimExtractionService;
    private final EvidenceRetrievalService evidenceRetrievalService;
    private final ClaimVerificationService claimVerificationService;

    public VerificationAsyncWorker(
            PipelinePersistenceService persistenceService,
            ClaimExtractionService claimExtractionService,
            EvidenceRetrievalService evidenceRetrievalService,
            ClaimVerificationService claimVerificationService
    ) {
        this.persistenceService = persistenceService;
        this.claimExtractionService = claimExtractionService;
        this.evidenceRetrievalService = evidenceRetrievalService;
        this.claimVerificationService = claimVerificationService;
    }

    @Async("verificationExecutor")
    public void runVerificationAsync(Long analysisId) {
        long startNs = System.nanoTime();
        String attemptId = null;
        ScheduledFuture<?> heartbeat = null;
        try {
            AnalysisSnapshot snapshot = persistenceService.prepareAndStartValidation(analysisId);
            if (snapshot == null) return;
            attemptId = snapshot.attemptId();
            String heartbeatAttempt = attemptId;
            heartbeat = heartbeatExecutor.scheduleWithFixedDelay(() -> {
                try { persistenceService.heartbeat(analysisId, heartbeatAttempt); }
                catch (PipelinePersistenceService.StaleAttemptException ignored) { /* Attempt already ended. */ }
                catch (Exception ex) { log.warn("Unable to renew verification heartbeat for analysisId={}", analysisId); }
            }, 30, 30, TimeUnit.SECONDS);

            Map<Long, List<EvidenceBinding>> bindingsByClaim = new LinkedHashMap<>();
            List<Claim> claims;
            if (!snapshot.hasCheckpoint()) {
                persistenceService.updateStage(analysisId, attemptId, PipelineStage.EXTRACTING_CLAIMS, AnalysisStatus.PROCESSING,
                        "Extracting verifiable factual claims and generating neutral search queries.");
                ExtractionResult extraction = claimExtractionService.extractClaims(
                        snapshot.originalText(), snapshot.userId(), analysisId, snapshot.inputLanguage());
                claims = persistenceService.saveExtractedClaims(analysisId, attemptId, extraction);

                persistenceService.updateStage(analysisId, attemptId, PipelineStage.RETRIEVING_EVIDENCE, AnalysisStatus.PROCESSING,
                        "Querying fact-check archives and external search providers.");
                Map<Long, List<RankedEvidenceCandidate>> retrievedByClaim = new LinkedHashMap<>();
                for (int i = 0; i < claims.size(); i++) {
                    Claim claim = claims.get(i);
                    ExtractedClaim ec = extraction.claims().get(i);
                    retrievedByClaim.put(claim.getId(), claim.getClaimType() == ClaimType.FACTUAL
                            ? evidenceRetrievalService.retrieveAndRank(ec.normalizedClaim(), ec.searchQueries(), extraction.detectedLanguage(), snapshot.userId(), analysisId)
                            : List.of());
                }
                persistenceService.updateStage(analysisId, attemptId, PipelineStage.RANKING_EVIDENCE, AnalysisStatus.PROCESSING,
                        "Persisting retrieved evidence checkpoint before AI assessment.");
                Instant retrievedAt = Instant.now();
                for (Claim claim : claims) {
                    bindingsByClaim.put(claim.getId(), persistenceService.persistEvidenceSources(analysisId, attemptId, claim,
                            retrievedByClaim.getOrDefault(claim.getId(), List.of()), retrievedAt));
                }
                persistenceService.markRetrievalComplete(analysisId, attemptId, retrievedAt);
            } else {
                claims = persistenceService.loadClaims(analysisId, attemptId);
                persistenceService.updateStage(analysisId, attemptId, PipelineStage.VERIFYING_CLAIMS, AnalysisStatus.PROCESSING,
                        "Resuming from the validated extraction and evidence checkpoint.");
                for (Claim claim : claims) {
                    bindingsByClaim.put(claim.getId(), persistenceService.loadEvidenceCheckpoint(analysisId, attemptId, claim));
                }
            }

            persistenceService.updateStage(analysisId, attemptId, PipelineStage.VERIFYING_CLAIMS, AnalysisStatus.PROCESSING,
                    "Evaluating each claim strictly against retrieved evidence.");

            List<Verdict> factualVerdicts = new ArrayList<>();
            for (Claim claim : claims) {
                List<EvidenceBinding> bindings = bindingsByClaim.getOrDefault(claim.getId(), List.of());
                if (claim.getVerificationResult() != null) {
                    if (claim.getClaimType() == ClaimType.FACTUAL) factualVerdicts.add(claim.getVerificationResult().getVerdict());
                    continue;
                }
                GroundedVerificationOutcome outcome = claimVerificationService.verifyClaim(
                        claim, bindings, snapshot.userId(), analysisId, snapshot.reportLanguage(), new EvidenceAssessmentService.BatchCheckpoint() {
                            public Map<Long, EvidenceAssessmentService.Assessment> load(List<EvidenceBinding> batch) {
                                return persistenceService.loadAssessmentBatch(analysisId, snapshot.attemptId(), claim.getId(), batch);
                            }
                            public void save(List<EvidenceBinding> batch, Map<Long, EvidenceAssessmentService.Assessment> values) {
                                persistenceService.saveAssessmentBatch(analysisId, snapshot.attemptId(), claim.getId(), batch, values);
                            }
                        });
                persistenceService.saveClaimVerification(analysisId, attemptId, claim.getId(), bindings, outcome);
                if (claim.getClaimType() == ClaimType.FACTUAL) {
                    factualVerdicts.add(outcome.verdict());
                }
            }

            persistenceService.updateStage(analysisId, attemptId, PipelineStage.GENERATING_REPORT, AnalysisStatus.PROCESSING,
                    "Assembling evidence-grounded verification report.");

            Verdict overall = computeOverallVerdict(factualVerdicts);
            String summary = buildExecutiveSummary(claims, factualVerdicts, overall, snapshot.reportLanguage());
            int processingMs = (int) ((System.nanoTime() - startNs) / 1_000_000L);
            persistenceService.completeReport(analysisId, attemptId, overall, summary, processingMs);
        } catch (PipelinePersistenceService.StaleAttemptException ex) {
            log.info("Discarded stale verification attempt for analysisId={}", analysisId);
        } catch (QuotaDeferredException ex) {
            if (attemptId != null) {
                try { persistenceService.deferForQuota(analysisId, attemptId, ex.retryAt(), ex.daily()); }
                catch (PipelinePersistenceService.StaleAttemptException ignored) { /* a newer fence owns the job */ }
            }
        } catch (Exception ex) {
            log.error("Verification pipeline failed for analysisId={}: {}", analysisId, ex.getMessage());
            int processingMs = (int) ((System.nanoTime() - startNs) / 1_000_000L);
            if (attemptId != null) {
                try { persistenceService.markFailed(analysisId, attemptId, safeFailureMessage(ex), processingMs); }
                catch (PipelinePersistenceService.StaleAttemptException ignored) { /* A newer attempt owns the job. */ }
            }
        } finally {
            if (heartbeat != null) heartbeat.cancel(false);
        }
    }

    @PreDestroy
    public void stopHeartbeats() { heartbeatExecutor.shutdownNow(); }

    private Verdict computeOverallVerdict(List<Verdict> factualVerdicts) {
        if (factualVerdicts.isEmpty()) {
            return Verdict.INSUFFICIENT_EVIDENCE;
        }
        boolean hasContradicted = factualVerdicts.contains(Verdict.CONTRADICTED);
        boolean hasMisleading = factualVerdicts.contains(Verdict.MISLEADING);
        boolean hasSupported = factualVerdicts.contains(Verdict.SUPPORTED);
        boolean hasPartial = factualVerdicts.contains(Verdict.PARTIALLY_SUPPORTED);
        boolean allSupported = factualVerdicts.stream().allMatch(v -> v == Verdict.SUPPORTED);

        if (allSupported) return Verdict.SUPPORTED;
        if (hasContradicted && !hasSupported && !hasPartial) return Verdict.CONTRADICTED;
        if (hasMisleading && !hasSupported) return Verdict.MISLEADING;
        if (hasContradicted || hasMisleading || hasPartial) {
            return hasSupported || hasPartial ? Verdict.PARTIALLY_SUPPORTED : Verdict.MISLEADING;
        }
        if (hasSupported) return Verdict.PARTIALLY_SUPPORTED;
        return Verdict.INSUFFICIENT_EVIDENCE;
    }

    private String buildExecutiveSummary(List<Claim> claims, List<Verdict> factualVerdicts, Verdict overall, String language) {
        long factualCount = factualVerdicts.size();
        long nonFactualCount = claims.size() - factualCount;
        long supported = factualVerdicts.stream().filter(v -> v == Verdict.SUPPORTED).count();
        long contradicted = factualVerdicts.stream().filter(v -> v == Verdict.CONTRADICTED).count();
        long insufficient = factualVerdicts.stream().filter(v -> v == Verdict.INSUFFICIENT_EVIDENCE).count();

        if ("hi".equals(language)) return String.format("%d कथनों का विश्लेषण (%d तथ्यात्मक, %d गैर-तथ्यात्मक)। समग्र निष्कर्ष: %s। समर्थित: %d, खंडित: %d, अपर्याप्त साक्ष्य: %d।", claims.size(), factualCount, nonFactualCount, overall.name(), supported, contradicted, insufficient);
        if ("mr".equals(language)) return String.format("%d विधानांचे विश्लेषण (%d तथ्यात्मक, %d अतथ्यात्मक)। एकूण निष्कर्ष: %s। समर्थित: %d, खंडित: %d, अपुरा पुरावा: %d।", claims.size(), factualCount, nonFactualCount, overall.name(), supported, contradicted, insufficient);
        return String.format(
                "Analyzed %d extracted statement(s) (%d factual, %d non-factual). Overall assessment: %s. "
                        + "Factual breakdown: %d supported, %d contradicted, %d insufficient evidence.",
                claims.size(), factualCount, nonFactualCount, overall.name(), supported, contradicted, insufficient
        );
    }

    private String safeFailureMessage(Exception ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return "Unexpected verification processing failure";
        }
        return msg.length() > 300 ? msg.substring(0, 300) : msg;
    }
}
