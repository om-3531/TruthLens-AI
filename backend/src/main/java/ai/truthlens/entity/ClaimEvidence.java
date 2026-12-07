package ai.truthlens.entity;

import ai.truthlens.entity.DomainEnums.EvidenceStance;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "claim_evidence", uniqueConstraints = {
        @UniqueConstraint(name = "uq_claim_evidence_pair", columnNames = {"claim_id", "evidence_source_id"})
})
public class ClaimEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id", nullable = false)
    private Claim claim;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evidence_source_id", nullable = false)
    private EvidenceSource evidenceSource;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EvidenceStance stance = EvidenceStance.NEUTRAL;

    @Column(name = "relevance_score", nullable = false)
    private double relevanceScore = 0.0;

    @Column(name = "credibility_factors", columnDefinition = "TEXT")
    private String credibilityFactors;

    @Column(name = "is_cited", nullable = false)
    private boolean isCited = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Claim getClaim() { return claim; }
    public void setClaim(Claim claim) { this.claim = claim; }
    public EvidenceSource getEvidenceSource() { return evidenceSource; }
    public void setEvidenceSource(EvidenceSource evidenceSource) { this.evidenceSource = evidenceSource; }
    public EvidenceStance getStance() { return stance; }
    public void setStance(EvidenceStance stance) { this.stance = stance; }
    public double getRelevanceScore() { return relevanceScore; }
    public void setRelevanceScore(double relevanceScore) { this.relevanceScore = relevanceScore; }
    public String getCredibilityFactors() { return credibilityFactors; }
    public void setCredibilityFactors(String credibilityFactors) { this.credibilityFactors = credibilityFactors; }
    public boolean isCited() { return isCited; }
    public void setCited(boolean cited) { isCited = cited; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}

