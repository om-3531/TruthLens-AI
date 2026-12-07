-- Conservative shared snapshot of provider-reported organization-wide token availability.
ALTER TABLE groq_quota_state ADD COLUMN observed_tokens_remaining BIGINT;
ALTER TABLE groq_quota_state ADD COLUMN observed_tokens_until TIMESTAMP WITH TIME ZONE;
