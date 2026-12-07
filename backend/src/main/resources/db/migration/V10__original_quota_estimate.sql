ALTER TABLE groq_quota_reservations ADD COLUMN original_reserved_tokens INTEGER;
UPDATE groq_quota_reservations SET original_reserved_tokens = reserved_tokens WHERE actual_tokens IS NULL;
