package ai.truthlens.entity;

import ai.truthlens.entity.DomainEnums.*;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "analyses")
public class Analysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "input_type", nullable = false, length = 30)
    private InputType inputType;

    @Column(name = "source_url", columnDefinition = "TEXT")
    private String sourceUrl;

    @Column(name = "original_filename", length = 180)
    private String originalFilename;
    @Column(name = "input_language", length = 10)
    private String inputLanguage;
    @Column(name = "extracted_at")
    private Instant extractedAt;
    @Column(name = "extraction_warnings", columnDefinition = "TEXT")
    private String extractionWarnings;
    @Column(name = "extraction_page_references", columnDefinition = "TEXT")
    private String extractionPageReferences;

    @Column(name = "article_title", columnDefinition = "TEXT")
    private String articleTitle;

    @Column(name = "article_author", length = 255)
    private String articleAuthor;

    @Column(length = 255)
    private String publisher;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "original_text", nullable = false, columnDefinition = "TEXT")
    private String originalText;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "detected_language", nullable = false, length = 10)
    private String detectedLanguage = "en";

    @Column(name = "report_language", nullable = false, length = 10)
    private String reportLanguage = "en";

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_verdict", length = 40)
    private Verdict overallVerdict;

    @Column(name = "executive_summary", columnDefinition = "TEXT")
    private String executiveSummary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AnalysisStatus status = AnalysisStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", length = 60)
    private PipelineStage currentStage;

    @Column(name = "processing_ms")
    private Integer processingMs;

    @Column(name = "cached_from_analysis_id")
    private Long cachedFromAnalysisId;

    @Column(name = "evidence_retrieved_at")
    private Instant evidenceRetrievedAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "active_attempt_id", length = 36)
    private String activeAttemptId;

    @Column(name = "quota_resume_at")
    private Instant quotaResumeAt;

    @Column(name = "quota_wait_daily")
    private Boolean quotaWaitDaily;

    @Column(name = "checkpoint_signature", length = 64)
    private String checkpointSignature;
    @Column(name = "retrieval_completed_at")
    private Instant retrievalCompletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "analysis", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("claimIndex ASC")
    private List<Claim> claims = new ArrayList<>();

    @OneToMany(mappedBy = "analysis", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BiasFinding> biasFindings = new ArrayList<>();

    @OneToMany(mappedBy = "analysis", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<AnalysisEvent> events = new ArrayList<>();

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public InputType getInputType() { return inputType; }
    public void setInputType(InputType inputType) { this.inputType = inputType; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getInputLanguage() { return inputLanguage; }
    public void setInputLanguage(String inputLanguage) { this.inputLanguage = inputLanguage; }
    public Instant getExtractedAt() { return extractedAt; }
    public void setExtractedAt(Instant extractedAt) { this.extractedAt = extractedAt; }
    public String getExtractionWarnings() { return extractionWarnings; }
    public void setExtractionWarnings(String extractionWarnings) { this.extractionWarnings = extractionWarnings; }
    public String getExtractionPageReferences() { return extractionPageReferences; }
    public void setExtractionPageReferences(String extractionPageReferences) { this.extractionPageReferences = extractionPageReferences; }
    public String getArticleTitle() { return articleTitle; }
    public void setArticleTitle(String articleTitle) { this.articleTitle = articleTitle; }
    public String getArticleAuthor() { return articleAuthor; }
    public void setArticleAuthor(String articleAuthor) { this.articleAuthor = articleAuthor; }
    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public String getOriginalText() { return originalText; }
    public void setOriginalText(String originalText) { this.originalText = originalText; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public String getDetectedLanguage() { return detectedLanguage; }
    public void setDetectedLanguage(String detectedLanguage) { this.detectedLanguage = detectedLanguage; }
    public String getReportLanguage() { return reportLanguage; }
    public void setReportLanguage(String reportLanguage) { this.reportLanguage = reportLanguage; }
    public Verdict getOverallVerdict() { return overallVerdict; }
    public void setOverallVerdict(Verdict overallVerdict) { this.overallVerdict = overallVerdict; }
    public String getExecutiveSummary() { return executiveSummary; }
    public void setExecutiveSummary(String executiveSummary) { this.executiveSummary = executiveSummary; }
    public AnalysisStatus getStatus() { return status; }
    public void setStatus(AnalysisStatus status) { this.status = status; }
    public PipelineStage getCurrentStage() { return currentStage; }
    public void setCurrentStage(PipelineStage currentStage) { this.currentStage = currentStage; }
    public Integer getProcessingMs() { return processingMs; }
    public void setProcessingMs(Integer processingMs) { this.processingMs = processingMs; }
    public Long getCachedFromAnalysisId() { return cachedFromAnalysisId; }
    public void setCachedFromAnalysisId(Long cachedFromAnalysisId) { this.cachedFromAnalysisId = cachedFromAnalysisId; }
    public Instant getEvidenceRetrievedAt() { return evidenceRetrievedAt; }
    public void setEvidenceRetrievedAt(Instant evidenceRetrievedAt) { this.evidenceRetrievedAt = evidenceRetrievedAt; }
    public String getErrorMessage() { return errorMessage; }
    public String getActiveAttemptId() { return activeAttemptId; }
    public void setActiveAttemptId(String activeAttemptId) { this.activeAttemptId = activeAttemptId; }
    public Instant getQuotaResumeAt() { return quotaResumeAt; }
    public void setQuotaResumeAt(Instant quotaResumeAt) { this.quotaResumeAt = quotaResumeAt; }
    public Boolean getQuotaWaitDaily() { return quotaWaitDaily; }
    public void setQuotaWaitDaily(Boolean quotaWaitDaily) { this.quotaWaitDaily = quotaWaitDaily; }
    public String getCheckpointSignature() { return checkpointSignature; }
    public void setCheckpointSignature(String signature) { this.checkpointSignature = signature; }
    public Instant getRetrievalCompletedAt() { return retrievalCompletedAt; }
    public void setRetrievalCompletedAt(Instant value) { this.retrievalCompletedAt = value; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public List<Claim> getClaims() { return claims; }
    public void setClaims(List<Claim> claims) { this.claims = claims; }
    public List<BiasFinding> getBiasFindings() { return biasFindings; }
    public void setBiasFindings(List<BiasFinding> biasFindings) { this.biasFindings = biasFindings; }
    public List<AnalysisEvent> getEvents() { return events; }
    public void setEvents(List<AnalysisEvent> events) { this.events = events; }
}

