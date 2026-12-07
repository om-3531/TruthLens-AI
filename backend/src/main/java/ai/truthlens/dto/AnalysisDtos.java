package ai.truthlens.dto;

import ai.truthlens.entity.DomainEnums.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class AnalysisDtos {

    private AnalysisDtos() {}

    public record SubmitAnalysisRequest(
            @NotBlank(message = "News text is required")
            @Size(min = 20, max = 15000, message = "News text must be between 20 and 15000 characters")
            String text,

            @Pattern(regexp = "^(en|hi|mr)$", message = "Report language must be en, hi, or mr")
            String reportLanguage,
            InputType inputType,
            @Size(max = 2048) String sourceUrl,
            @Size(max = 180) String originalFilename,
            @Size(max = 500) String articleTitle,
            @Size(max = 255) String articleAuthor,
            @Size(max = 100) String articlePublishedAt,
            @Pattern(regexp = "^(auto|en|hi|mr)$", message = "Input language must be auto, en, hi or mr") String inputLanguage,
            Instant extractedAt,
            @Size(max = 20) List<@Size(max = 500) String> extractionWarnings,
            @Size(max = 20) List<@Size(max = 100) String> pageReferences
    ) {
        public SubmitAnalysisRequest(String text, String reportLanguage) { this(text, reportLanguage, null, null, null, null, null, null, null, null, null, null); }
    }

    public record AnalysisSubmissionResponse(
            Long analysisId,
            AnalysisStatus status,
            PipelineStage currentStage,
            Instant createdAt
    ) {}

    public record StageEventDto(
            PipelineStage stage,
            AnalysisStatus status,
            String message,
            Instant createdAt
    ) {}

    public record AnalysisStatusResponse(
            Long analysisId,
            AnalysisStatus status,
            PipelineStage currentStage,
            String errorMessage,
            Integer processingMs,
            Instant quotaResumeAt,
            Boolean quotaWaitDaily,
            Instant createdAt,
            Instant updatedAt,
            List<StageEventDto> events
    ) {}

    public record EvidenceItemDto(
            Long id,
            String url,
            String domain,
            String title,
            String publisher,
            String author,
            Instant publishedAt,
            Instant retrievedAt,
            String snippet,
            String provider,
            SourceType sourceType,
            EvidenceStance stance,
            double relevanceScore,
            boolean cited,
            Map<String, Object> credibilityFactors
    ) {}

    public record ClaimEntitiesDto(
            List<String> people,
            List<String> organizations,
            List<String> locations,
            List<String> dates,
            List<String> quantities
    ) {}

    public record ClaimVerificationDto(
            Long claimId,
            int claimIndex,
            String originalClaim,
            String normalizedClaim,
            ClaimType claimType,
            LocalDate claimDate,
            ClaimEntitiesDto entities,
            List<String> searchQueries,
            Verdict verdict,
            String explanation,
            List<Long> supportingEvidenceIds,
            List<Long> contradictingEvidenceIds,
            String evidenceLimitations,
            CoverageLevel coverageLevel,
            double coverageScore,
            Map<String, Object> coverageFactors,
            Instant verifiedAt,
            List<EvidenceItemDto> evidence
    ) {}

    public record VerificationReportResponse(
            Long analysisId,
            InputType inputType,
            String originalText,
            String detectedLanguage,
            String reportLanguage,
            AnalysisStatus status,
            PipelineStage currentStage,
            Verdict overallVerdict,
            String executiveSummary,
            int totalClaims,
            Integer processingMs,
            Instant quotaResumeAt,
            Boolean quotaWaitDaily,
            Instant evidenceRetrievedAt,
            Instant createdAt,
            Instant updatedAt,
            String errorMessage,
            List<ClaimVerificationDto> claims,
            List<StageEventDto> events,
            String sourceUrl,
            String originalFilename,
            String articleTitle,
            String articleAuthor,
            Instant articlePublishedAt,
            String inputLanguage,
            Instant extractedAt,
            List<String> extractionWarnings,
            List<String> pageReferences
    ) {}
}

