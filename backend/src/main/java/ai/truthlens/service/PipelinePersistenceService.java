package ai.truthlens.service;

import ai.truthlens.ai.ClaimExtractionService.ExtractedClaim;
import ai.truthlens.ai.ClaimExtractionService.ExtractionResult;
import ai.truthlens.ai.ClaimVerificationService.EvidenceBinding;
import ai.truthlens.ai.ClaimVerificationService.GroundedVerificationOutcome;
import ai.truthlens.entity.*;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.evidence.EvidenceRetrievalService.RankedEvidenceCandidate;
import ai.truthlens.repository.AnalysisEventRepository;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.ClaimRepository;
import ai.truthlens.repository.EvidenceSourceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.core.type.TypeReference;
import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.util.TextNormalizer;
import ai.truthlens.ai.EvidenceAssessmentService.Assessment;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
public class PipelinePersistenceService {

    private final AnalysisRepository analysisRepository;
    private final ClaimRepository claimRepository;
    private final AnalysisEventRepository eventRepository;
    private final EvidenceSourceRepository evidenceSourceRepository;
    private final ObjectMapper objectMapper;
    private final TruthLensProperties properties;
    private final JdbcTemplate jdbc;

    public PipelinePersistenceService(
            AnalysisRepository analysisRepository,
            ClaimRepository claimRepository,
            AnalysisEventRepository eventRepository,
            EvidenceSourceRepository evidenceSourceRepository,
            ObjectMapper objectMapper,
            TruthLensProperties properties,
            JdbcTemplate jdbc
    ) {
        this.analysisRepository = analysisRepository;
        this.claimRepository = claimRepository;
        this.eventRepository = eventRepository;
        this.evidenceSourceRepository = evidenceSourceRepository;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.jdbc = jdbc;
    }

    @Transactional
    public AnalysisSnapshot prepareAndStartValidation(Long analysisId) {
        // A retry, browser double-click, or executor race may schedule the same ID twice.
        // This conditional update is the ownership gate: only one worker may call providers.
        Analysis before = analysisRepository.findById(analysisId).orElse(null);
        if (before == null) return null;
        Instant now = Instant.now();
        boolean resumingQuotaWait = before.getStatus() == AnalysisStatus.WAITING_FOR_QUOTA;
        int claimed = resumingQuotaWait
                ? analysisRepository.claimQuotaWaitingForProcessing(analysisId, now)
                : analysisRepository.claimPendingForProcessing(analysisId, now);
        if (claimed != 1) {
            return null;
        }
        Analysis analysis = analysisRepository.findById(analysisId).orElse(null);
        if (analysis == null) return null;

        String attemptId = UUID.randomUUID().toString();
        analysis.setActiveAttemptId(attemptId);
        String signature = checkpointSignature(analysis);
        boolean reusable = resumingQuotaWait && !properties.ai().fallbackEnabled() && signature.equals(analysis.getCheckpointSignature())
                && analysis.getRetrievalCompletedAt() != null
                && analysis.getRetrievalCompletedAt().isAfter(now.minusSeconds(Math.max(1, properties.evidence().cacheTtlHours()) * 3600L))
                && !analysis.getClaims().isEmpty();
        if (reusable) {
            Instant cutoff = now.minusSeconds(Math.max(1, properties.evidence().cacheTtlHours()) * 3600L);
            reusable = analysis.getClaims().stream().flatMap(c -> c.getClaimEvidences().stream())
                    .allMatch(e -> {
                        RankedEvidenceCandidate snapshot = checkpointCandidate(e);
                        return snapshot != null && snapshot.retrievedAt() != null && snapshot.retrievedAt().isAfter(cutoff);
                    });
        }
        if (!reusable) {
            analysis.getClaims().clear();
            analysis.setRetrievalCompletedAt(null);
            analysis.setCheckpointSignature(signature);
        }
        analysis.setErrorMessage(null);
        analysis.setQuotaResumeAt(null);
        analysis.setQuotaWaitDaily(null);
        analysisRepository.saveAndFlush(analysis);

        recordEvent(analysis, PipelineStage.VALIDATING_INPUT, AnalysisStatus.PROCESSING,
                "Validating submission bounds and normalizing input text.");
        return new AnalysisSnapshot(analysis.getId(), analysis.getUser().getId(), analysis.getOriginalText(), attemptId,
                analysis.getInputLanguage(), analysis.getReportLanguage(), reusable);
    }

    // Change versions whenever extraction, assessment, verification prompts or schemas change.
    private String checkpointSignature(Analysis analysis) {
        var ai = properties.ai();
        String model = "groq".equalsIgnoreCase(ai.provider()) ? ai.groq().model() : ai.gemini().model();
        return checkpointSignature(analysis, ai.provider(), model, ai.fallbackEnabled(), ai.fallbackProvider(),
                "extraction-v1-assessment-v2-verification-v2-schema-v1");
    }

    public static String checkpointSignature(Analysis analysis, String provider, String model, boolean fallback,
                                             String fallbackProvider, String promptAndSchemaVersion) {
        return TextNormalizer.sha256Hex(String.join("|", analysis.getContentHash(),
                Objects.toString(analysis.getInputLanguage(), "auto"), analysis.getReportLanguage(),
                Objects.toString(provider, ""), Objects.toString(model, ""),
                Boolean.toString(fallback), Objects.toString(fallbackProvider, ""), promptAndSchemaVersion));
    }

    @Transactional
    public void markRetrievalComplete(Long analysisId, String attemptId, Instant completedAt) {
        activeAttempt(analysisId, attemptId).setRetrievalCompletedAt(completedAt);
    }

    private String batchKey(Analysis analysis, Long claimId, List<EvidenceBinding> batch) {
        try {
            var parts = new ArrayList<Object>();
            parts.add(analysis.getCheckpointSignature());
            parts.add(claimId);
            for (var binding : batch) {
                var source = binding.source();
                // PostgreSQL and H2 persist timestamps at microsecond precision. Hash the
                // same representation before and after the entity is reloaded.
                Instant published = source.getPublishedAt();
                parts.add(Arrays.asList(source.getId(), source.getSnippet(), published == null ? null
                        : published.plusNanos(500).truncatedTo(java.time.temporal.ChronoUnit.MICROS)));
            }
            return TextNormalizer.sha256Hex(objectMapper.writeValueAsString(parts));
        } catch (Exception ex) { throw new IllegalStateException("Cannot bind assessment checkpoint", ex); }
    }

    @Transactional
    public Map<Long, Assessment> loadAssessmentBatch(Long analysisId, String attemptId, Long claimId, List<EvidenceBinding> batch) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        Claim claim = claimRepository.findById(claimId).orElseThrow();
        if (!analysisId.equals(claim.getAnalysis().getId())) throw new IllegalStateException("Claim belongs to another analysis");
        var rows = jdbc.queryForList("SELECT assessments_json FROM assessment_batch_checkpoints WHERE claim_id = ? AND batch_key = ?",
                String.class, claimId, batchKey(analysis, claimId, batch));
        if (rows.isEmpty()) return null;
        try {
            Map<Long, Assessment> values = objectMapper.readValue(rows.getFirst(), new TypeReference<>() {});
            Set<Long> expected = new HashSet<>();
            batch.forEach(b -> expected.add(b.source().getId()));
            return values.keySet().equals(expected) ? values : null;
        } catch (Exception ex) { return null; }
    }

    @Transactional
    public void saveAssessmentBatch(Long analysisId, String attemptId, Long claimId, List<EvidenceBinding> batch, Map<Long, Assessment> values) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        Claim claim = claimRepository.findById(claimId).orElseThrow();
        if (!analysisId.equals(claim.getAnalysis().getId())) throw new IllegalStateException("Claim belongs to another analysis");
        String key = batchKey(analysis, claimId, batch);
        jdbc.update("DELETE FROM assessment_batch_checkpoints WHERE claim_id = ? AND batch_key = ?", claimId, key);
        try {
            jdbc.update("INSERT INTO assessment_batch_checkpoints (claim_id, batch_key, attempt_id, assessments_json, created_at) VALUES (?, ?, ?, ?, ?)",
                    claimId, key, attemptId, objectMapper.writeValueAsString(values), java.sql.Timestamp.from(Instant.now()));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Cannot save validated assessment", ex); }
    }

    @Transactional
    public void updateStage(Long analysisId, String attemptId, PipelineStage stage, AnalysisStatus status, String message) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        recordStage(analysis, stage, status, message);
    }

    @Transactional
    public List<Claim> saveExtractedClaims(Long analysisId, String attemptId, ExtractionResult extraction) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        analysis.setDetectedLanguage(extraction.detectedLanguage());

        List<Claim> saved = new ArrayList<>();
        int idx = 1;
        for (ExtractedClaim ec : extraction.claims()) {
            Claim claim = new Claim();
            claim.setAnalysis(analysis);
            claim.setClaimIndex(idx++);
            claim.setOriginalClaim(ec.originalClaim());
            claim.setNormalizedClaim(ec.normalizedClaim());
            claim.setClaimType(ec.claimType());
            claim.setClaimDate(ec.claimDate());
            claim.setEntitiesJson(toJson(ec.entities()));
            claim.setSearchQueriesJson(toJson(ec.searchQueries()));
            analysis.getClaims().add(claim);
            saved.add(claim);
        }
        analysisRepository.saveAndFlush(analysis);
        return claimRepository.findByAnalysisIdOrderByClaimIndexAsc(analysisId);
    }

    @Transactional
    public List<Claim> loadClaims(Long analysisId, String attemptId) {
        activeAttempt(analysisId, attemptId);
        List<Claim> claims = claimRepository.findByAnalysisIdOrderByClaimIndexAsc(analysisId);
        claims.forEach(c -> { if (c.getVerificationResult() != null) c.getVerificationResult().getVerdict(); });
        return claims;
    }

    @Transactional
    public List<EvidenceBinding> persistEvidenceSources(
            Long analysisId,
            String attemptId,
            Claim claim,
            List<RankedEvidenceCandidate> candidates,
            Instant retrievedTimestamp
    ) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        claim = claimRepository.findById(claim.getId()).orElseThrow();
        if (!analysisId.equals(claim.getAnalysis().getId())) throw new IllegalStateException("Claim belongs to another analysis");
        analysis.setEvidenceRetrievedAt(retrievedTimestamp);
        analysisRepository.save(analysis);

        List<EvidenceBinding> bindings = new ArrayList<>();
        for (RankedEvidenceCandidate cand : candidates) {
            EvidenceSource source = evidenceSourceRepository.findByCanonicalUrl(cand.canonicalUrl())
                    .orElseGet(() -> createEvidenceSource(cand));
            // Keep the exact retrieved snippet and metadata for this analysis. A source URL
            // may already exist in a prior report with different, older content.
            bindings.add(new EvidenceBinding(snapshotSource(source.getId(), cand), cand));
            // This is a durable retrieval checkpoint. It is neutral until a later validated
            // assessment proves directional relevance; it never becomes a verdict by itself.
            boolean exists = claim.getClaimEvidences().stream()
                    .anyMatch(existing -> existing.getEvidenceSource().getId().equals(source.getId()));
            if (!exists) {
                ClaimEvidence checkpoint = new ClaimEvidence();
                checkpoint.setClaim(claim);
                checkpoint.setEvidenceSource(source);
                checkpoint.setRelevanceScore(cand.relevanceScore());
                Map<String, Object> factors = new LinkedHashMap<>(cand.credibilityFactors());
                factors.put("checkpointContentHash", analysis.getContentHash());
                factors.put("checkpointInputLanguage", analysis.getInputLanguage());
                factors.put("checkpointReportLanguage", analysis.getReportLanguage());
                factors.put("checkpointProvider", source.getProvider());
                factors.put("checkpointEvidenceRetrievedAt", retrievedTimestamp.toString());
                factors.put("checkpointCandidate", cand);
                checkpoint.setCredibilityFactors(toJson(factors));
                claim.getClaimEvidences().add(checkpoint);
            }
        }
        claimRepository.saveAndFlush(claim);
        return bindings;
    }

    /** Rebuilds bindings only from this analysis' persisted, immutable retrieval checkpoint. */
    @Transactional
    public List<EvidenceBinding> loadEvidenceCheckpoint(Long analysisId, String attemptId, Claim claim) {
        activeAttempt(analysisId, attemptId);
        claim = claimRepository.findById(claim.getId()).orElseThrow();
        List<EvidenceBinding> bindings = new ArrayList<>();
        for (ClaimEvidence ce : claim.getClaimEvidences()) {
            EvidenceSource source = ce.getEvidenceSource();
            Map<String, Object> factors = readMap(ce.getCredibilityFactors());
            if (!analysisId.equals(claim.getAnalysis().getId())
                    || !Objects.equals(factors.get("checkpointContentHash"), claim.getAnalysis().getContentHash())
                    || !Objects.equals(factors.get("checkpointInputLanguage"), claim.getAnalysis().getInputLanguage())
                    || !Objects.equals(factors.get("checkpointReportLanguage"), claim.getAnalysis().getReportLanguage())) {
                if (claim.getVerificationResult() != null) continue;
                throw new IllegalStateException("Evidence checkpoint is incompatible; retry the analysis to retrieve fresh evidence.");
            }
            RankedEvidenceCandidate candidate = checkpointCandidate(ce);
            if (candidate == null || !Objects.equals(source.getCanonicalUrl(), candidate.canonicalUrl()))
                throw new IllegalStateException("Evidence checkpoint snapshot is missing or incompatible.");
            bindings.add(new EvidenceBinding(snapshotSource(source.getId(), candidate), candidate));
        }
        return bindings;
    }

    @Transactional
    public void saveClaimVerification(Long analysisId, String attemptId, Long claimId, List<EvidenceBinding> bindings, GroundedVerificationOutcome outcome) {
        activeAttempt(analysisId, attemptId);
        Claim claim = claimRepository.findById(claimId).orElseThrow();
        if (!claim.getAnalysis().getId().equals(analysisId)) throw new IllegalStateException("Claim belongs to another analysis");
        Set<Long> supportIds = new HashSet<>(outcome.supportingEvidenceIds());
        Set<Long> contradictIds = new HashSet<>(outcome.contradictingEvidenceIds());

        for (EvidenceBinding binding : bindings) {
            Long srcId = binding.source().getId();
            var assessment = outcome.assessments().get(srcId);
            EvidenceStance stance = assessment != null && assessment.relation() == ai.truthlens.ai.EvidenceAssessmentService.Relation.SUPPORTS ? EvidenceStance.SUPPORTING
                    : assessment != null && assessment.relation() == ai.truthlens.ai.EvidenceAssessmentService.Relation.CONTRADICTS ? EvidenceStance.CONTRADICTING
                    : EvidenceStance.NEUTRAL;
            boolean cited = supportIds.contains(srcId) || contradictIds.contains(srcId);

            ClaimEvidence ce = claim.getClaimEvidences().stream()
                    .filter(existing -> existing.getEvidenceSource().getId().equals(srcId)).findFirst()
                    .orElseGet(() -> {
                        ClaimEvidence created = new ClaimEvidence();
                        created.setClaim(claim);
                        created.setEvidenceSource(evidenceSourceRepository.getReferenceById(srcId));
                        claim.getClaimEvidences().add(created);
                        return created;
                    });
            ce.setStance(stance);
            ce.setRelevanceScore(binding.candidate().relevanceScore());
            Map<String, Object> factors = new LinkedHashMap<>(binding.candidate().credibilityFactors());
            factors.put("checkpointContentHash", claim.getAnalysis().getContentHash());
            factors.put("checkpointInputLanguage", claim.getAnalysis().getInputLanguage());
            factors.put("checkpointReportLanguage", claim.getAnalysis().getReportLanguage());
            factors.put("checkpointCandidate", binding.candidate());
            if (assessment != null) {
                factors.put("assessmentRelationship", assessment.relation().name());
                factors.put("assessmentPassage", assessment.passage());
                factors.put("assessmentReason", assessment.reason());
                factors.put("temporalNote", assessment.temporalNote());
                factors.put("evidenceScope", "search snippet only");
            }
            ce.setCredibilityFactors(toJson(factors));
            ce.setCited(cited);
        }

        VerificationResult vr = new VerificationResult();
        vr.setClaim(claim);
        vr.setVerdict(outcome.verdict());
        vr.setExplanation(outcome.explanation());
        vr.setEvidenceLimitations(outcome.evidenceLimitations());
        vr.setCoverageLevel(outcome.coverageLevel());
        vr.setCoverageScore(outcome.coverageScore());
        vr.setCoverageFactors(toJson(outcome.coverageFactors()));
        vr.setVerifiedAt(outcome.verifiedAt());
        claim.setVerificationResult(vr);

        claimRepository.save(claim);
    }

    @Transactional
    public void completeReport(
            Long analysisId,
            String attemptId,
            Verdict overallVerdict,
            String executiveSummary,
            int processingMs
    ) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        analysis.setOverallVerdict(overallVerdict);
        analysis.setExecutiveSummary(executiveSummary);
        analysis.setProcessingMs(processingMs);
        recordStage(analysis, PipelineStage.COMPLETED, AnalysisStatus.COMPLETED, "Verification report completed.");
    }

    @Transactional
    public void markFailed(Long analysisId, String attemptId, String errorMessage, int processingMs) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        analysis.setErrorMessage(errorMessage);
        analysis.setProcessingMs(processingMs);
        recordStage(analysis, PipelineStage.FAILED, AnalysisStatus.FAILED, "Verification failed: " + errorMessage);
    }

    @Transactional
    public void deferForQuota(Long analysisId, String attemptId, Instant resumeAt, boolean daily) {
        Analysis analysis = activeAttempt(analysisId, attemptId);
        analysis.setActiveAttemptId(null); // a resumed worker gets a new fence
        analysis.setQuotaResumeAt(resumeAt);
        analysis.setQuotaWaitDaily(daily);
        String message = daily
                ? "Daily AI quota is exhausted. This report will resume automatically when the provider reset is known."
                : "Waiting for AI quota. This report will resume automatically.";
        recordStage(analysis, PipelineStage.WAITING_FOR_QUOTA, AnalysisStatus.WAITING_FOR_QUOTA, message);
    }

    @Transactional
    public void markQueueRejected(Long analysisId) {
        Analysis analysis = analysisRepository.lockById(analysisId).orElse(null);
        if (analysis == null || analysis.getStatus() != AnalysisStatus.PENDING) return;
        analysis.setErrorMessage("Verification queue is full. Please retry this analysis shortly.");
        recordStage(analysis, PipelineStage.FAILED, AnalysisStatus.FAILED, analysis.getErrorMessage());
    }

    private Analysis activeAttempt(Long analysisId, String attemptId) {
        Analysis analysis = analysisRepository.lockById(analysisId).orElseThrow();
        if (attemptId == null || !attemptId.equals(analysis.getActiveAttemptId())
                || analysis.getStatus() != AnalysisStatus.PROCESSING) {
            throw new StaleAttemptException();
        }
        return analysis;
    }

    @Transactional
    public void heartbeat(Long analysisId, String attemptId) {
        activeAttempt(analysisId, attemptId).setUpdatedAt(Instant.now());
    }

    public static class StaleAttemptException extends RuntimeException {}

    private void recordStage(Analysis analysis, PipelineStage stage, AnalysisStatus status, String message) {
        analysis.setCurrentStage(stage);
        analysis.setStatus(status);
        analysisRepository.save(analysis);

        AnalysisEvent event = new AnalysisEvent();
        event.setAnalysis(analysis);
        event.setStage(stage);
        event.setStatus(status);
        event.setMessage(message);
        eventRepository.save(event);
    }

    private void recordEvent(Analysis analysis, PipelineStage stage, AnalysisStatus status, String message) {
        AnalysisEvent event = new AnalysisEvent();
        event.setAnalysis(analysis);
        event.setStage(stage);
        event.setStatus(status);
        event.setMessage(message);
        eventRepository.save(event);
    }

    private EvidenceSource createEvidenceSource(RankedEvidenceCandidate cand) {
        EvidenceSource src = new EvidenceSource();
        src.setCanonicalUrl(cand.canonicalUrl());
        src.setDomain(cand.domain());
        src.setTitle(cand.title());
        src.setPublisher(cand.publisher());
        src.setAuthor(cand.author());
        src.setPublishedAt(cand.publishedAt());
        src.setRetrievedAt(cand.retrievedAt());
        src.setSnippet(cand.snippet());
        src.setProvider(cand.provider());
        src.setSourceType(cand.sourceType());
        return evidenceSourceRepository.save(src);
    }

    private EvidenceSource snapshotSource(Long id, RankedEvidenceCandidate cand) {
        EvidenceSource src = new EvidenceSource();
        src.setId(id); src.setCanonicalUrl(cand.canonicalUrl()); src.setDomain(cand.domain());
        src.setTitle(cand.title()); src.setPublisher(cand.publisher()); src.setAuthor(cand.author());
        src.setPublishedAt(cand.publishedAt()); src.setRetrievedAt(cand.retrievedAt());
        src.setSnippet(cand.snippet()); src.setProvider(cand.provider()); src.setSourceType(cand.sourceType());
        return src;
    }

    private RankedEvidenceCandidate checkpointCandidate(ClaimEvidence evidence) {
        Object value = readMap(evidence.getCredibilityFactors()).get("checkpointCandidate");
        if (value == null) return null;
        try { return objectMapper.convertValue(value, RankedEvidenceCandidate.class); }
        catch (IllegalArgumentException ex) { return null; }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private Map<String, Object> readMap(String json) {
        try { return objectMapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception ignored) { return Map.of(); }
    }

    public record AnalysisSnapshot(Long analysisId, Long userId, String originalText, String attemptId,
                                   String inputLanguage, String reportLanguage, boolean hasCheckpoint) {}
}
