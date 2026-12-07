CREATE TABLE assessment_batch_checkpoints (
    claim_id BIGINT NOT NULL REFERENCES claims(id) ON DELETE CASCADE,
    batch_key VARCHAR(64) NOT NULL,
    attempt_id VARCHAR(36) NOT NULL,
    assessments_json TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (claim_id, batch_key)
);
