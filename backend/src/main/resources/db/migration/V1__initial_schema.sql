-- TruthLens AI - Initial Normalized PostgreSQL Schema

CREATE TABLE roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'en',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    locked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_users_username ON users (username);
CREATE INDEX idx_users_email ON users (email);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    ip_address VARCHAR(64),
    user_agent VARCHAR(512),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

CREATE TABLE analyses (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    input_type VARCHAR(30) NOT NULL,
    source_url TEXT,
    article_title TEXT,
    article_author VARCHAR(255),
    publisher VARCHAR(255),
    published_at TIMESTAMP WITH TIME ZONE,
    original_text TEXT NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    detected_language VARCHAR(10) NOT NULL DEFAULT 'en',
    report_language VARCHAR(10) NOT NULL DEFAULT 'en',
    overall_verdict VARCHAR(40),
    executive_summary TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    current_stage VARCHAR(60),
    processing_ms INTEGER,
    cached_from_analysis_id BIGINT REFERENCES analyses (id) ON DELETE SET NULL,
    evidence_retrieved_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_analyses_user_created ON analyses (user_id, created_at DESC);
CREATE INDEX idx_analyses_content_hash ON analyses (content_hash);
CREATE INDEX idx_analyses_verdict ON analyses (overall_verdict);
CREATE INDEX idx_analyses_language ON analyses (detected_language);

CREATE TABLE claims (
    id BIGSERIAL PRIMARY KEY,
    analysis_id BIGINT NOT NULL REFERENCES analyses (id) ON DELETE CASCADE,
    claim_index INTEGER NOT NULL,
    original_claim TEXT NOT NULL,
    translated_claim TEXT,
    claim_type VARCHAR(30) NOT NULL DEFAULT 'FACTUAL',
    claim_date DATE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_claim_analysis_index UNIQUE (analysis_id, claim_index)
);

CREATE INDEX idx_claims_analysis_id ON claims (analysis_id);

CREATE TABLE evidence_sources (
    id BIGSERIAL PRIMARY KEY,
    canonical_url TEXT NOT NULL UNIQUE,
    domain VARCHAR(255) NOT NULL,
    title TEXT,
    publisher VARCHAR(255),
    author VARCHAR(255),
    published_at TIMESTAMP WITH TIME ZONE,
    snippet TEXT,
    provider VARCHAR(60) NOT NULL,
    source_type VARCHAR(30) NOT NULL DEFAULT 'SECONDARY',
    retrieved_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_evidence_sources_domain ON evidence_sources (domain);
CREATE INDEX idx_evidence_sources_provider ON evidence_sources (provider);

CREATE TABLE claim_evidence (
    id BIGSERIAL PRIMARY KEY,
    claim_id BIGINT NOT NULL REFERENCES claims (id) ON DELETE CASCADE,
    evidence_source_id BIGINT NOT NULL REFERENCES evidence_sources (id) ON DELETE CASCADE,
    stance VARCHAR(30) NOT NULL DEFAULT 'NEUTRAL',
    relevance_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    credibility_factors TEXT,
    is_cited BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_claim_evidence_pair UNIQUE (claim_id, evidence_source_id)
);

CREATE INDEX idx_claim_evidence_claim_id ON claim_evidence (claim_id);

CREATE TABLE verification_results (
    id BIGSERIAL PRIMARY KEY,
    claim_id BIGINT NOT NULL UNIQUE REFERENCES claims (id) ON DELETE CASCADE,
    verdict VARCHAR(40) NOT NULL,
    explanation TEXT NOT NULL,
    evidence_limitations TEXT,
    coverage_level VARCHAR(30) NOT NULL,
    coverage_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    coverage_factors TEXT,
    verified_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE bias_findings (
    id BIGSERIAL PRIMARY KEY,
    analysis_id BIGINT NOT NULL REFERENCES analyses (id) ON DELETE CASCADE,
    category VARCHAR(60) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'LOW',
    excerpt TEXT NOT NULL,
    explanation TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_bias_findings_analysis_id ON bias_findings (analysis_id);

CREATE TABLE saved_reports (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    analysis_id BIGINT NOT NULL REFERENCES analyses (id) ON DELETE CASCADE,
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_saved_report_user_analysis UNIQUE (user_id, analysis_id)
);

CREATE INDEX idx_saved_reports_user_id ON saved_reports (user_id);

CREATE TABLE user_feedback (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    analysis_id BIGINT NOT NULL REFERENCES analyses (id) ON DELETE CASCADE,
    claim_id BIGINT REFERENCES claims (id) ON DELETE SET NULL,
    helpful BOOLEAN,
    feedback_type VARCHAR(40) NOT NULL,
    comment TEXT,
    suggested_source_url TEXT,
    broken_url TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_user_feedback_analysis_id ON user_feedback (analysis_id);
CREATE INDEX idx_user_feedback_status ON user_feedback (status);

CREATE TABLE analysis_events (
    id BIGSERIAL PRIMARY KEY,
    analysis_id BIGINT NOT NULL REFERENCES analyses (id) ON DELETE CASCADE,
    stage VARCHAR(60) NOT NULL,
    status VARCHAR(30) NOT NULL,
    message TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_analysis_events_analysis_id ON analysis_events (analysis_id, created_at);

CREATE TABLE api_usage (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users (id) ON DELETE SET NULL,
    analysis_id BIGINT REFERENCES analyses (id) ON DELETE SET NULL,
    provider VARCHAR(60) NOT NULL,
    operation VARCHAR(60) NOT NULL,
    model_name VARCHAR(80),
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    latency_ms INTEGER,
    success BOOLEAN NOT NULL DEFAULT TRUE,
    error_code VARCHAR(80),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_api_usage_created_at ON api_usage (created_at DESC);
CREATE INDEX idx_api_usage_provider ON api_usage (provider);

-- Seed base authorization roles portably
INSERT INTO roles (name, description)
SELECT 'ROLE_USER', 'Standard TruthLens user'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_USER');

INSERT INTO roles (name, description)
SELECT 'ROLE_ADMIN', 'Platform administrator'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_ADMIN');

