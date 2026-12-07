package ai.truthlens.entity;

import ai.truthlens.entity.DomainEnums.CoverageLevel;
import ai.truthlens.entity.DomainEnums.Verdict;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "verification_results")
public class VerificationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id", nullable = false, unique = true)
    private Claim claim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Verdict verdict;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "evidence_limitations", columnDefinition = "TEXT")
    private String evidenceLimitations;

    @Enumerated(EnumType.STRING)
    @Column(name = "coverage_level", nullable = false, length = 30)
    private CoverageLevel coverageLevel;

    @Column(name = "coverage_score", nullable = false)
    private double coverageScore = 0.0;

    @Column(name = "coverage_factors", columnDefinition = "TEXT")
    private String coverageFactors;

    @Column(name = "verified_at", nullable = false)
    private Instant verifiedAt;

    @PrePersist
    void onCreate() {
        if (this.verifiedAt == null) {
            this.verifiedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Claim getClaim() { return claim; }
    public void setClaim(Claim claim) { this.claim = claim; }
    public Verdict getVerdict() { return verdict; }
    public void setVerdict(Verdict verdict) { this.verdict = verdict; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public String getEvidenceLimitations() { return evidenceLimitations; }
    public void setEvidenceLimitations(String evidenceLimitations) { this.evidenceLimitations = evidenceLimitations; }
    public CoverageLevel getCoverageLevel() { return coverageLevel; }
    public void setCoverageLevel(CoverageLevel coverageLevel) { this.coverageLevel = coverageLevel; }
    public double getCoverageScore() { return coverageScore; }
    public void setCoverageScore(double coverageScore) { this.coverageScore = coverageScore; }
    public String getCoverageFactors() { return coverageFactors; }
    public void setCoverageFactors(String coverageFactors) { this.coverageFactors = coverageFactors; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }
}

