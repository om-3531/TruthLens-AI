ALTER TABLE analyses ADD COLUMN checkpoint_signature VARCHAR(64);
ALTER TABLE analyses ADD COLUMN retrieval_completed_at TIMESTAMP WITH TIME ZONE;
