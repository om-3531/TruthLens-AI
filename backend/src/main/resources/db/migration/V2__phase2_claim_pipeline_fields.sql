-- TruthLens AI - Phase 2 Additive Schema Extensions for Claim Extraction & Search Queries

ALTER TABLE claims ADD COLUMN IF NOT EXISTS normalized_claim TEXT;
ALTER TABLE claims ADD COLUMN IF NOT EXISTS entities_json TEXT;
ALTER TABLE claims ADD COLUMN IF NOT EXISTS search_queries_json TEXT;

ALTER TABLE analyses ADD COLUMN IF NOT EXISTS error_message TEXT;
