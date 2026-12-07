package ai.truthlens.entity;

public final class DomainEnums {

    private DomainEnums() {}

    public enum RoleName {
        ROLE_USER,
        ROLE_ADMIN
    }

    public enum InputType {
        TEXT,
        URL,
        IMAGE,
        PDF,
        EXTENSION_TEXT,
        EXTENSION_URL
    }

    public enum AnalysisStatus {
        PENDING,
        PROCESSING,
        WAITING_FOR_QUOTA,
        COMPLETED,
        FAILED
    }

    public enum PipelineStage {
        QUEUED,
        VALIDATING_INPUT,
        EXTRACTING_CLAIMS,
        RETRIEVING_EVIDENCE,
        RANKING_EVIDENCE,
        VERIFYING_CLAIMS,
        GENERATING_REPORT,
        WAITING_FOR_QUOTA,
        COMPLETED,
        FAILED
    }

    public enum ClaimType {
        FACTUAL,
        OPINION,
        PREDICTION,
        SATIRE,
        SUBJECTIVE
    }

    public enum Verdict {
        SUPPORTED,
        CONTRADICTED,
        MISLEADING,
        PARTIALLY_SUPPORTED,
        INSUFFICIENT_EVIDENCE
    }

    public enum EvidenceStance {
        SUPPORTING,
        CONTRADICTING,
        NEUTRAL,
        CONTEXT
    }

    public enum SourceType {
        PRIMARY,
        SECONDARY,
        FACT_CHECK,
        UNKNOWN
    }

    public enum CoverageLevel {
        HIGH,
        MODERATE,
        LIMITED,
        NONE
    }

    public enum FeedbackType {
        HELPFUL,
        INCORRECT_VERDICT,
        ADDITIONAL_EVIDENCE,
        BROKEN_SOURCE_LINK,
        OTHER
    }

    public enum FeedbackStatus {
        OPEN,
        REVIEWED,
        RESOLVED,
        DISMISSED
    }

    public enum Severity {
        LOW,
        MEDIUM,
        HIGH
    }
}
