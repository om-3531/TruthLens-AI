package ai.truthlens.entity;

import ai.truthlens.entity.DomainEnums.ClaimType;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "claims")
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_id", nullable = false)
    private Analysis analysis;

    @Column(name = "claim_index", nullable = false)
    private Integer claimIndex;

    @Column(name = "original_claim", nullable = false, columnDefinition = "TEXT")
    private String originalClaim;

    @Column(name = "translated_claim", columnDefinition = "TEXT")
    private String translatedClaim;

    @Enumerated(EnumType.STRING)
    @Column(name = "claim_type", nullable = false, length = 30)
    private ClaimType claimType = ClaimType.FACTUAL;

    @Column(name = "claim_date")
    private LocalDate claimDate;

    @Column(name = "normalized_claim", columnDefinition = "TEXT")
    private String normalizedClaim;

    @Column(name = "entities_json", columnDefinition = "TEXT")
    private String entitiesJson;

    @Column(name = "search_queries_json", columnDefinition = "TEXT")
    private String searchQueriesJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ClaimEvidence> claimEvidences = new ArrayList<>();

    @OneToOne(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true)
    private VerificationResult verificationResult;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Analysis getAnalysis() { return analysis; }
    public void setAnalysis(Analysis analysis) { this.analysis = analysis; }
    public Integer getClaimIndex() { return claimIndex; }
    public void setClaimIndex(Integer claimIndex) { this.claimIndex = claimIndex; }
    public String getOriginalClaim() { return originalClaim; }
    public void setOriginalClaim(String originalClaim) { this.originalClaim = originalClaim; }
    public String getTranslatedClaim() { return translatedClaim; }
    public void setTranslatedClaim(String translatedClaim) { this.translatedClaim = translatedClaim; }
    public ClaimType getClaimType() { return claimType; }
    public void setClaimType(ClaimType claimType) { this.claimType = claimType; }
    public LocalDate getClaimDate() { return claimDate; }
    public void setClaimDate(LocalDate claimDate) { this.claimDate = claimDate; }
    public String getNormalizedClaim() { return normalizedClaim; }
    public void setNormalizedClaim(String normalizedClaim) { this.normalizedClaim = normalizedClaim; }
    public String getEntitiesJson() { return entitiesJson; }
    public void setEntitiesJson(String entitiesJson) { this.entitiesJson = entitiesJson; }
    public String getSearchQueriesJson() { return searchQueriesJson; }
    public void setSearchQueriesJson(String searchQueriesJson) { this.searchQueriesJson = searchQueriesJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public List<ClaimEvidence> getClaimEvidences() { return claimEvidences; }
    public void setClaimEvidences(List<ClaimEvidence> claimEvidences) { this.claimEvidences = claimEvidences; }
    public VerificationResult getVerificationResult() { return verificationResult; }
    public void setVerificationResult(VerificationResult verificationResult) { this.verificationResult = verificationResult; }
}

