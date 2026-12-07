# TruthLens AI — Database ER Diagram

Managed by Flyway migrations (`backend/src/main/resources/db/migration/V1__initial_schema.sql`) on PostgreSQL 16.

```mermaid
erDiagram
    roles {
        bigserial id PK
        varchar name UK
        varchar description
    }
    users {
        bigserial id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar preferred_language
        boolean enabled
        boolean locked
        timestamptz created_at
        timestamptz updated_at
        timestamptz last_login_at
    }
    user_roles {
        bigint user_id PK,FK
        bigint role_id PK,FK
    }
    refresh_tokens {
        bigserial id PK
        bigint user_id FK
        varchar token_hash UK
        timestamptz expires_at
        boolean revoked
        varchar ip_address
        varchar user_agent
        timestamptz created_at
    }
    analyses {
        bigserial id PK
        bigint user_id FK
        varchar input_type
        text source_url
        text article_title
        varchar article_author
        varchar publisher
        timestamptz published_at
        text original_text
        varchar content_hash
        varchar detected_language
        varchar report_language
        varchar overall_verdict
        text executive_summary
        varchar status
        varchar current_stage
        integer processing_ms
        bigint cached_from_analysis_id FK
        timestamptz evidence_retrieved_at
        timestamptz created_at
        timestamptz updated_at
    }
    claims {
        bigserial id PK
        bigint analysis_id FK
        integer claim_index
        text original_claim
        text translated_claim
        varchar claim_type
        date claim_date
        timestamptz created_at
    }
    evidence_sources {
        bigserial id PK
        text canonical_url UK
        varchar domain
        text title
        varchar publisher
        varchar author
        timestamptz published_at
        text snippet
        varchar provider
        varchar source_type
        timestamptz retrieved_at
        timestamptz created_at
    }
    claim_evidence {
        bigserial id PK
        bigint claim_id FK
        bigint evidence_source_id FK
        varchar stance
        double relevance_score
        jsonb credibility_factors
        boolean is_cited
        timestamptz created_at
    }
    verification_results {
        bigserial id PK
        bigint claim_id UK,FK
        varchar verdict
        text explanation
        text evidence_limitations
        varchar coverage_level
        double coverage_score
        jsonb coverage_factors
        timestamptz verified_at
    }
    bias_findings {
        bigserial id PK
        bigint analysis_id FK
        varchar category
        varchar severity
        text excerpt
        text explanation
        timestamptz created_at
    }
    saved_reports {
        bigserial id PK
        bigint user_id FK
        bigint analysis_id FK
        text notes
        timestamptz created_at
    }
    user_feedback {
        bigserial id PK
        bigint user_id FK
        bigint analysis_id FK
        bigint claim_id FK
        boolean helpful
        varchar feedback_type
        text comment
        text suggested_source_url
        text broken_url
        varchar status
        timestamptz created_at
        timestamptz updated_at
    }
    analysis_events {
        bigserial id PK
        bigint analysis_id FK
        varchar stage
        varchar status
        text message
        timestamptz created_at
    }
    api_usage {
        bigserial id PK
        bigint user_id FK
        bigint analysis_id FK
        varchar provider
        varchar operation
        varchar model_name
        integer prompt_tokens
        integer completion_tokens
        integer latency_ms
        boolean success
        varchar error_code
        timestamptz created_at
    }

    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    users ||--o{ refresh_tokens : owns
    users ||--o{ analyses : submits
    analyses ||--o{ analyses : cached_from
    analyses ||--o{ claims : extracts
    analyses ||--o{ bias_findings : detects
    analyses ||--o{ analysis_events : logs
    claims ||--o{ claim_evidence : links
    evidence_sources ||--o{ claim_evidence : referenced_in
    claims ||--|| verification_results : produces
    users ||--o{ saved_reports : bookmarks
    analyses ||--o{ saved_reports : saved_in
    users ||--o{ user_feedback : submits
    analyses ||--o{ user_feedback : receives
    claims ||--o{ user_feedback : targets
    users ||--o{ api_usage : triggers
    analyses ||--o{ api_usage : consumes
```

