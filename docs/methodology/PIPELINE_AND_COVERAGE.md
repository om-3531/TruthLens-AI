# TruthLens AI — Verification Methodology & Evidence Coverage

## 1. Evidence-Based Pipeline Overview

TruthLens AI does **not** ask an LLM directly whether a news article is "real" or "fake". Every submission flows through a staged, asynchronous verification pipeline (`VerificationAsyncWorker` + `PipelinePersistenceService`):

1. **Input Validation & Isolation (`VALIDATING_INPUT`)** — Enforces character bounds and isolates untrusted user text inside XML-style delimiters (`TextNormalizer.isolateUntrustedContent`).
2. **Claim Extraction (`EXTRACTING_CLAIMS`)** — `ClaimExtractionService` uses Gemini structured JSON (`responseMimeType: application/json`, `responseSchema`) to extract atomic statements, preserve original wording, normalize claims for search, identify entities (`people`, `organizations`, `locations`, `dates`, `quantities`), distinguish `FACTUAL` claims from `OPINION`, `PREDICTION`, `SATIRE`, and `SUBJECTIVE` remarks, deduplicate repeated claims, and generate neutral verification queries.
3. **External Evidence Retrieval (`RETRIEVING_EVIDENCE`)** — `EvidenceRetrievalService` queries:
   - **Google Fact Check Tools API (`claims:search`)** via `GoogleFactCheckProvider`
   - **Tavily Search API (`POST /search`)** via `TavilySearchProvider`
4. **Deduplication & Ranking (`RANKING_EVIDENCE`)** — Strips tracking query parameters (`utm_*`, `fbclid`, `gclid`), deduplicates canonical URLs and syndicated wire copies (Jaccard token similarity >= 0.78), distinguishes `publishedAt` from `retrievedAt`, and ranks sources by source type (`PRIMARY` > `FACT_CHECK` > `SECONDARY`), query-term relevance, freshness, and domain independence.
5. **Grounded Reasoning & Citation Validation (`VERIFYING_CLAIMS`)** — `ClaimVerificationService` assigns immutable prompt IDs (`EV-1`, `EV-2`, ...) to persisted `EvidenceSource` rows. Gemini may reference only those IDs.
   - Any unknown or fabricated ID is rejected and documented in `evidenceLimitations`.
   - If a non-`INSUFFICIENT_EVIDENCE` verdict lacks valid retrieved citations, it is automatically downgraded to `INSUFFICIENT_EVIDENCE`.
   - When no evidence is retrieved or a statement is non-factual, Gemini is not called and `INSUFFICIENT_EVIDENCE` is returned directly.
6. **Report Assembly (`GENERATING_REPORT` -> `COMPLETED`)** — Aggregates factual claim verdicts into an overall article assessment and records processing duration and retrieval timestamps.

## 2. Verdict Taxonomy

- **Supported** — Credible retrieved sources directly corroborate the claim.
- **Contradicted** — Credible retrieved evidence or primary documentation directly refutes the claim.
- **Misleading** — Contains accurate fragments framed out of context or paired with false implications.
- **Partially Supported** — Some factual components are corroborated while others are refuted or unverified.
- **Insufficient Evidence** — Retrieved sources do not provide enough reliable evidence to confirm or refute the claim (or the statement is non-factual).

> **Core Invariant:** TruthLens AI never classifies a claim as `CONTRADICTED` simply because supporting evidence is missing, and never displays fabricated AI confidence percentages.

## 3. Transparent Evidence Coverage Indicator

Evidence Coverage (`HIGH`, `MODERATE`, `LIMITED`, `NONE`) is calculated deterministically from:
- Number of independent source domains (`independentDomains`)
- Presence of primary institutional or fact-check sources (`primaryOrFactCheckSources`)
- Number of supporting/contradicting retrieved citations (`supportingCitations`, `contradictingCitations`)
- Recency of retrieved publications (`recentSourcesCount`)

**Evidence coverage measures how thoroughly a claim is documented in retrieved sources — NOT the probability that a claim is true.**
