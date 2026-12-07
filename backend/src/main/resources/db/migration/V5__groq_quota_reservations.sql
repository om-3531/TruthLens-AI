-- PostgreSQL provides a durable shared lock; Redis in the current Compose setup
-- has no configured persistence and could lose quota state on restart.
CREATE TABLE groq_quota_state (
    id INTEGER PRIMARY KEY,
    blocked_until TIMESTAMP WITH TIME ZONE,
    block_reason VARCHAR(40)
);
INSERT INTO groq_quota_state (id) VALUES (1);

CREATE TABLE groq_quota_reservations (
    reservation_id VARCHAR(36) PRIMARY KEY,
    reserved_at TIMESTAMP WITH TIME ZONE NOT NULL,
    reserved_tokens INTEGER NOT NULL,
    actual_tokens INTEGER
);
CREATE INDEX idx_groq_quota_reservations_time ON groq_quota_reservations (reserved_at);
