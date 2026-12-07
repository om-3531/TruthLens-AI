-- A quota wait is durable application state, not a sleeping worker thread. Claims and
-- claim_evidence are the persisted extraction/retrieval checkpoint for an immutable analysis.
ALTER TABLE analyses ADD COLUMN quota_resume_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE analyses ADD COLUMN quota_wait_daily BOOLEAN;
CREATE INDEX idx_analyses_quota_resume ON analyses (status, quota_resume_at);
