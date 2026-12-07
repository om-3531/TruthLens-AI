package ai.truthlens.service;

import ai.truthlens.ai.ClaimExtractionService.ClaimEntities;
import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.dto.AnalysisDtos.*;
import ai.truthlens.entity.*;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.repository.AnalysisEventRepository;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.UserRepository;
import ai.truthlens.util.TextNormalizer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.core.task.TaskRejectedException;

import java.util.*;

@Service
public class AnalysisService {

    private final AnalysisRepository analysisRepository;
    private final AnalysisEventRepository eventRepository;
    private final UserRepository userRepository;
    private final VerificationAsyncWorker asyncWorker;
    private final PipelinePersistenceService persistenceService;
    private final TruthLensProperties properties;
    private final ObjectMapper objectMapper;

    public AnalysisService(
            AnalysisRepository analysisRepository,
            AnalysisEventRepository eventRepository,
            UserRepository userRepository,
            VerificationAsyncWorker asyncWorker,
            PipelinePersistenceService persistenceService,
            TruthLensProperties properties,
            ObjectMapper objectMapper
    ) {
        this.analysisRepository = analysisRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.asyncWorker = asyncWorker;
        this.persistenceService = persistenceService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AnalysisSubmissionResponse submitTextAnalysis(Long userId, SubmitAnalysisRequest request) {
        String text = request.text().trim();
        int minLen = properties.pipeline().minInputLength();
        int maxLen = properties.pipeline().maxInputLength();
        if (text.length() < minLen || text.length() > maxLen) {
            throw DomainExceptions.badRequest(
                    "News text must be between " + minLen + " and " + maxLen + " characters");
        }

        // Serialize the lookup and insertion for this account across application instances.
        User user = userRepository.lockById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("User account not found"));

        String contentHash = TextNormalizer.sha256Hex(TextNormalizer.normalizeForHash(text));
        String reportLanguage = request.reportLanguage() != null ? request.reportLanguage() : user.getPreferredLanguage();
        Optional<Analysis> activeDuplicate = analysisRepository
                .findFirstByUserIdAndContentHashAndReportLanguageAndStatusInOrderByCreatedAtDesc(
                        userId, contentHash, reportLanguage, List.of(AnalysisStatus.PENDING, AnalysisStatus.PROCESSING, AnalysisStatus.WAITING_FOR_QUOTA));
        if (activeDuplicate.isPresent()) {
            Analysis existing = activeDuplicate.get();
            return new AnalysisSubmissionResponse(
                    existing.getId(), existing.getStatus(), existing.getCurrentStage(), existing.getCreatedAt());
        }

        Analysis analysis = new Analysis();
        analysis.setUser(user);
        InputType inputType = request.inputType() == null ? InputType.TEXT : request.inputType();
        if (!List.of(InputType.TEXT, InputType.URL, InputType.IMAGE, InputType.PDF).contains(inputType))
            throw DomainExceptions.badRequest("Unsupported input type");
        if (inputType == InputType.URL) {
            try {
                var uri = java.net.URI.create(request.sourceUrl());
                if (uri.getHost() == null || uri.getRawUserInfo() != null || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
                    throw new IllegalArgumentException();
            } catch (Exception ex) { throw DomainExceptions.badRequest("A valid HTTP or HTTPS source URL is required"); }
        }
        analysis.setInputType(inputType);
        analysis.setSourceUrl(inputType == InputType.URL ? request.sourceUrl() : null);
        analysis.setOriginalFilename(inputType == InputType.IMAGE || inputType == InputType.PDF ? request.originalFilename() : null);
        analysis.setArticleTitle(request.articleTitle());
        analysis.setArticleAuthor(request.articleAuthor());
        if (request.articlePublishedAt() != null && !request.articlePublishedAt().isBlank()) {
            try { analysis.setPublishedAt(java.time.OffsetDateTime.parse(request.articlePublishedAt()).toInstant()); }
            catch (java.time.format.DateTimeParseException ignored) { /* Unparseable dates remain unknown. */ }
        }
        analysis.setInputLanguage(request.inputLanguage());
        analysis.setExtractedAt(request.extractedAt());
        analysis.setExtractionWarnings(request.extractionWarnings() == null ? null : toJson(request.extractionWarnings()));
        analysis.setExtractionPageReferences(request.pageReferences() == null ? null : toJson(request.pageReferences()));
        analysis.setOriginalText(text);
        analysis.setContentHash(contentHash);
        analysis.setReportLanguage(reportLanguage);
        analysis.setStatus(AnalysisStatus.PENDING);
        analysis.setCurrentStage(PipelineStage.QUEUED);

        Analysis saved = analysisRepository.save(analysis);

        AnalysisEvent queuedEvent = new AnalysisEvent();
        queuedEvent.setAnalysis(saved);
        queuedEvent.setStage(PipelineStage.QUEUED);
        queuedEvent.setStatus(AnalysisStatus.PENDING);
        queuedEvent.setMessage("Verification request queued for processing.");
        eventRepository.save(queuedEvent);

        triggerAfterCommit(saved.getId());

        return new AnalysisSubmissionResponse(
                saved.getId(),
                saved.getStatus(),
                saved.getCurrentStage(),
                saved.getCreatedAt()
        );
    }

    @Transactional
    public AnalysisSubmissionResponse retryAnalysis(Long analysisId, Long userId) {
        userRepository.lockById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("User account not found"));
        Analysis analysis = loadOwnedAnalysis(analysisId, userId);
        if (analysis.getStatus() != AnalysisStatus.FAILED) {
            throw DomainExceptions.badRequest("Only failed analyses can be retried");
        }

        Optional<Analysis> activeDuplicate = analysisRepository
                .findFirstByUserIdAndContentHashAndReportLanguageAndStatusInOrderByCreatedAtDesc(
                        userId, analysis.getContentHash(), analysis.getReportLanguage(),
                        List.of(AnalysisStatus.PENDING, AnalysisStatus.PROCESSING, AnalysisStatus.WAITING_FOR_QUOTA));
        if (activeDuplicate.isPresent()) {
            Analysis existing = activeDuplicate.get();
            return new AnalysisSubmissionResponse(existing.getId(), existing.getStatus(),
                    existing.getCurrentStage(), existing.getCreatedAt());
        }

        analysis.setStatus(AnalysisStatus.PENDING);
        analysis.setCurrentStage(PipelineStage.QUEUED);
        analysis.setErrorMessage(null);
        analysisRepository.save(analysis);

        AnalysisEvent event = new AnalysisEvent();
        event.setAnalysis(analysis);
        event.setStage(PipelineStage.QUEUED);
        event.setStatus(AnalysisStatus.PENDING);
        event.setMessage("Analysis re-queued for retry.");
        eventRepository.save(event);

        triggerAfterCommit(analysis.getId());

        return new AnalysisSubmissionResponse(
                analysis.getId(),
                analysis.getStatus(),
                analysis.getCurrentStage(),
                analysis.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public AnalysisStatusResponse getStatus(Long analysisId, Long userId) {
        Analysis analysis = loadOwnedAnalysis(analysisId, userId);
        List<StageEventDto> events = eventRepository.findByAnalysisIdOrderByCreatedAtAsc(analysisId)
                .stream()
                .map(e -> new StageEventDto(e.getStage(), e.getStatus(), e.getMessage(), e.getCreatedAt()))
                .toList();

        return new AnalysisStatusResponse(
                analysis.getId(),
                analysis.getStatus(),
                analysis.getCurrentStage(),
                analysis.getErrorMessage(),
                analysis.getProcessingMs(),
                analysis.getQuotaResumeAt(),
                analysis.getQuotaWaitDaily(),
                analysis.getCreatedAt(),
                analysis.getUpdatedAt(),
                events
        );
    }

    @Transactional(readOnly = true)
    public VerificationReportResponse getReport(Long analysisId, Long userId) {
        Analysis analysis = loadOwnedAnalysis(analysisId, userId);
        List<ClaimVerificationDto> claims = analysis.getClaims().stream()
                .map(this::toClaimDto)
                .toList();
        List<StageEventDto> events = eventRepository.findByAnalysisIdOrderByCreatedAtAsc(analysisId)
                .stream()
                .map(e -> new StageEventDto(e.getStage(), e.getStatus(), e.getMessage(), e.getCreatedAt()))
                .toList();

        return new VerificationReportResponse(
                analysis.getId(),
                analysis.getInputType(),
                analysis.getOriginalText(),
                analysis.getDetectedLanguage(),
                analysis.getReportLanguage(),
                analysis.getStatus(),
                analysis.getCurrentStage(),
                analysis.getOverallVerdict(),
                analysis.getExecutiveSummary(),
                claims.size(),
                analysis.getProcessingMs(),
                analysis.getQuotaResumeAt(),
                analysis.getQuotaWaitDaily(),
                analysis.getEvidenceRetrievedAt(),
                analysis.getCreatedAt(),
                analysis.getUpdatedAt(),
                analysis.getErrorMessage(),
                claims,
                events,
                analysis.getSourceUrl(), analysis.getOriginalFilename(), analysis.getArticleTitle(), analysis.getArticleAuthor(), analysis.getPublishedAt(),
                analysis.getInputLanguage(), analysis.getExtractedAt(),
                readJson(analysis.getExtractionWarnings(), new TypeReference<List<String>>() {}),
                readJson(analysis.getExtractionPageReferences(), new TypeReference<List<String>>() {})
        );
    }

    @Transactional(readOnly = true)
    public List<ClaimVerificationDto> getClaims(Long analysisId, Long userId) {
        Analysis analysis = loadOwnedAnalysis(analysisId, userId);
        return analysis.getClaims().stream().map(this::toClaimDto).toList();
    }

    @Transactional(readOnly = true)
    public List<EvidenceItemDto> getEvidence(Long analysisId, Long userId) {
        Analysis analysis = loadOwnedAnalysis(analysisId, userId);
        Map<Long, EvidenceItemDto> unique = new LinkedHashMap<>();
        for (Claim claim : analysis.getClaims()) {
            for (ClaimEvidence ce : claim.getClaimEvidences()) {
                EvidenceItemDto dto = toEvidenceDto(ce);
                unique.putIfAbsent(dto.id(), dto);
            }
        }
        return List.copyOf(unique.values());
    }

    private Analysis loadOwnedAnalysis(Long analysisId, Long userId) {
        Analysis analysis = analysisRepository.findById(analysisId)
                .orElseThrow(() -> DomainExceptions.notFound("Analysis not found"));
        if (!analysis.getUser().getId().equals(userId)) {
            throw DomainExceptions.forbidden("You do not have permission to access this analysis");
        }
        return analysis;
    }

    private void triggerAfterCommit(Long analysisId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchVerification(analysisId);
                }
            });
        } else {
            dispatchVerification(analysisId);
        }
    }

    private void dispatchVerification(Long analysisId) {
        try {
            asyncWorker.runVerificationAsync(analysisId);
        } catch (TaskRejectedException ex) {
            // The executor has a bounded queue. Persist a recoverable failure instead of leaving PENDING forever.
            persistenceService.markQueueRejected(analysisId);
        }
    }

    private ClaimVerificationDto toClaimDto(Claim claim) {
        List<EvidenceItemDto> evidenceList = claim.getClaimEvidences().stream()
                .map(this::toEvidenceDto)
                .toList();
        List<Long> supportingIds = evidenceList.stream()
                .filter(e -> e.cited() && e.stance() == EvidenceStance.SUPPORTING)
                .map(EvidenceItemDto::id)
                .toList();
        List<Long> contradictingIds = evidenceList.stream()
                .filter(e -> e.cited() && e.stance() == EvidenceStance.CONTRADICTING)
                .map(EvidenceItemDto::id)
                .toList();

        VerificationResult vr = claim.getVerificationResult();
        ClaimEntities entities = readJson(claim.getEntitiesJson(), new TypeReference<>() {});
        ClaimEntitiesDto entitiesDto = entities != null
                ? new ClaimEntitiesDto(entities.people(), entities.organizations(),
                entities.locations(), entities.dates(), entities.quantities())
                : new ClaimEntitiesDto(List.of(), List.of(), List.of(), List.of(), List.of());

        List<String> queries = readJson(claim.getSearchQueriesJson(), new TypeReference<>() {});

        return new ClaimVerificationDto(
                claim.getId(),
                claim.getClaimIndex(),
                claim.getOriginalClaim(),
                claim.getNormalizedClaim(),
                claim.getClaimType(),
                claim.getClaimDate(),
                entitiesDto,
                queries != null ? queries : List.of(),
                vr != null ? vr.getVerdict() : Verdict.INSUFFICIENT_EVIDENCE,
                vr != null ? vr.getExplanation() : "Pending verification.",
                supportingIds,
                contradictingIds,
                vr != null ? vr.getEvidenceLimitations() : null,
                vr != null ? vr.getCoverageLevel() : CoverageLevel.NONE,
                vr != null ? vr.getCoverageScore() : 0.0,
                vr != null ? readJson(vr.getCoverageFactors(), new TypeReference<>() {}) : Map.of(),
                vr != null ? vr.getVerifiedAt() : null,
                evidenceList
        );
    }

    private EvidenceItemDto toEvidenceDto(ClaimEvidence ce) {
        EvidenceSource src = ce.getEvidenceSource();
        Map<String, Object> factors = readJson(ce.getCredibilityFactors(), new TypeReference<>() {});
        ai.truthlens.evidence.EvidenceRetrievalService.RankedEvidenceCandidate snapshot = null;
        if (factors != null && factors.get("checkpointCandidate") != null) {
            try {
                var candidate = objectMapper.convertValue(factors.get("checkpointCandidate"), ai.truthlens.evidence.EvidenceRetrievalService.RankedEvidenceCandidate.class);
                if (Objects.equals(src.getCanonicalUrl(), candidate.canonicalUrl())) snapshot = candidate;
            } catch (IllegalArgumentException ignored) { /* Historical reports retain their original source fields. */ }
        }
        return new EvidenceItemDto(
                src.getId(),
                src.getCanonicalUrl(),
                snapshot != null ? snapshot.domain() : src.getDomain(),
                snapshot != null ? snapshot.title() : src.getTitle(),
                snapshot != null ? snapshot.publisher() : src.getPublisher(),
                snapshot != null ? snapshot.author() : src.getAuthor(),
                snapshot != null ? snapshot.publishedAt() : src.getPublishedAt(),
                snapshot != null ? snapshot.retrievedAt() : src.getRetrievedAt(),
                snapshot != null ? snapshot.snippet() : src.getSnippet(),
                snapshot != null ? snapshot.provider() : src.getProvider(),
                snapshot != null ? snapshot.sourceType() : src.getSourceType(),
                ce.getStance(),
                ce.getRelevanceScore(),
                ce.isCited(),
                factors
        );
    }

    private <T> T readJson(String raw, TypeReference<T> ref) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return objectMapper.readValue(raw, ref);
        } catch (Exception ex) {
            return null;
        }
    }

    private String toJson(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception ex) { throw DomainExceptions.badRequest("Invalid extraction metadata"); }
    }

    SubmitAnalysisRequest copyForReverification(Analysis analysis) {
        return new SubmitAnalysisRequest(analysis.getOriginalText(), analysis.getReportLanguage(), analysis.getInputType(),
                analysis.getSourceUrl(), analysis.getOriginalFilename(), analysis.getArticleTitle(), analysis.getArticleAuthor(),
                analysis.getPublishedAt() == null ? null : analysis.getPublishedAt().toString(),
                analysis.getInputLanguage(), analysis.getExtractedAt(),
                readJson(analysis.getExtractionWarnings(), new TypeReference<List<String>>() {}),
                readJson(analysis.getExtractionPageReferences(), new TypeReference<List<String>>() {}));
    }
}

