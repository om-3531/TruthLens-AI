# Changelog

## 2026-12-07 — Portfolio release preparation

- Rewrote the README for the experimental portfolio scope and captured a real, unauthenticated login screenshot. Verified four healthy services, migration V10 and the persisted supported and contradicted reports without new AI calls.
- Expanded credential/database ignore rules and corrected the root library ignore rule to preserve frontend source. The owner confirmed rotation of historical legacy credentials. Git was initialized without prior repository history; the initial release was pushed to the public `om-3531/TruthLens-AI` repository.

## 2026-12-07 — Admission scheduling and evidence mitigation
- Store original quota estimates (V10), combine known admission deadlines, avoid double-counting the successful response's own reservation and reduce scheduler polling to five seconds. Full backend suite passed 66 tests and isolated PostgreSQL selection passed 18 before the later evidence change.
- Live analysis 15 completed in 194.92 s but incorrectly treated two myth-repetition excerpts as supporting. Added an English myth-context fail-safe and assessment prompt instruction; checkpoint version bumped. Existing report remains unchanged. Backend suite after this correction passed 67 tests, the isolated PostgreSQL selection passed 25, and the corrected backend was deployed. See CODEX_HANDOVER.md for limitations.

## 2026-12-07 — Quota reconciliation and live benchmark
- Reconcile complete Groq usage once under the quota lock, retain unknown/in-flight estimates, and conservatively honor shared observed organization token headers with migration V9. Deployed backend and the previously tested frontend timestamp fix.
- Backend 64 tests and frontend lint/typecheck/13 tests/build passed. Fresh PostgreSQL selected run passed 15/16; a separate two-process restart test passed after the combined run's interference failure. All four services healthy and V9 applied.
- One live brain-claim benchmark completed CONTRADICTED in 221.58 s versus 223.76 s baseline; six waits totaled 207.03 s. No meaningful speedup is claimed. See `CODEX_HANDOVER.md` for tokens, caveats and remaining limitations.

## 2026-12-07 — Performance investigation (unfinished)
- Analysis 13 completed; measured reservation overestimation and three quota waits as described in `CODEX_HANDOVER.md`. No performance improvement is claimed.
- Changed the verification progress timestamp to the first stage entry for the current retry and labeled it Started. Frontend lint, typecheck, 13 tests and build passed; not deployed.
- Corrected the earlier claim that a fresh backend two-process restart test was confirmed; the report inspected was pre-existing.

## 2026-12-07 — Release readiness and completed live recovery

- Restored and inspected the existing `truthlens-ai` Docker Compose stack without rebuilding. Backend, frontend, PostgreSQL and Redis were healthy on their isolated ports; Flyway V1–V8 and persisted application data were present.
- Confirmed live analysis 12 completed as `SUPPORTED` after four durable quota waits. It reused the validated extraction/evidence checkpoint on later attempts and persisted one factual claim result, six cited supporting snippets and eight evidence links. No additional live claim was submitted.
- Frontend lint, TypeScript checking, 13 Vitest tests and production build passed. Browser smoke confirmed proxy/database health, registration validation and login UI.
- The backend regression run completed 60 non-Testcontainers tests; the Docker/Testcontainers Flyway case remains blocked by a Java named-pipe HTTP 400 despite Docker CLI access. Explicitly targeting Docker Desktop's active pipe did not resolve it. A selected integration rerun also lacked the restart fixture's isolated database property. This is documented as an environment limitation, not a successful fresh Testcontainers result.
- Performed a filename-only secret-pattern review without reading `.env`; no recognized provider-key token was found outside it. Historical credential rotation remains manual owner work; the workspace remains non-Git.

## 2026-12-05 — Recovery scheduler tests

- Tested mocked recovery through the periodic scheduler, a concurrent worker gate and selected checkpoint invalidation conditions on disposable PostgreSQL. Full backend 60 tests and frontend checks/13 tests passed. Actual process restart and remaining invalidation cases remain unverified; no deployment or live calls.

## 2026-12-05 — Simulated quota recovery

- Added mock-provider wait/resume workflow and ownership/deletion checks; fixed assessment checkpoint timestamp precision and PostgreSQL row locks in read-only transactions. Focused workflow passed on H2 and disposable PostgreSQL; full backend 58 tests and frontend checks passed. Restart, invalidation and live verification remain outstanding; no deployment.

## 2026-12-05 — Checkpoint safety (in progress)

- Added V7 retrieval completion and provenance/freshness validation and V8 validated assessment batch persistence. Fifteen selected tests passed on disposable PostgreSQL 16, including a mocked batch interruption/reuse test; full backend suite passed 57 tests, frontend checks and 12 tests passed. Full recovery validation, deployment and live verification remain pending.

## 2026-12-05 — P0 validation review (incomplete)

- Corrected detached checkpoint access, waiting-analysis deletion protection, transactional provider-header observation and Groq header classification. Backend 56 tests passed before the final header edit; frontend lint/typecheck/12 tests/build passed. No deployment or live verification. Remaining checkpoint and recovery gaps are documented in CODEX_HANDOVER.md.

## 2026-12-05 — Quota management and automatic resumption

- Added configurable PostgreSQL-serialized Groq RPM/RPD/TPM/TPD reservations, safety margin, conservative estimates, actual usage reconciliation, reset-header observation, unknown-consumption retention and oversized-request rejection.
- Added V6 durable quota-wait state/resume timestamp, scheduled fenced resumption, checkpointed claim/evidence retrieval, and report UI for temporary/daily quota waiting.
- Targeted backend provider/quota tests (10) and frontend lint/typecheck/12 tests/build passed. No deployment, PostgreSQL/Testcontainers run, or live provider call was performed.

## 2026-12-05 — Groq quota investigation (partial)

- Added sanitized Groq rate-header, per-attempt timing and optional reasoning-token diagnostics; preserve reported usage when response validation fails and reject length-terminated completions.
- Corrected frontend stage indicators on failure and retry. Backend package passed 53 tests; frontend lint/typecheck/12 tests/build passed. Deployed backend and frontend; four services healthy. No new live AI request.
- Central quota reservation, deferred resumption and checkpoint reuse remain outstanding; this is not a completed rate-limit fix.

## 2026-12-05 — Phase 4 ingestion checkpoint

- Added authenticated URL, image OCR and text-PDF extraction previews, editable review before submission, source provenance migration V4, language hints and associated validation/regression coverage. Removed unfinished analytics navigation.
- Installed English and Hindi OCR data and pinned, SHA-256-verified official Marathi OCR data in the non-root backend runtime. Deployed backend reports Tesseract 5.5.2 with `eng`, `hin`, `mar`.
- Backend package passed 51 tests, isolated PostgreSQL selection 8, frontend checks 9 tests; all four deployed TruthLens services were healthy. Browser confirmed three synthetic PNG OCR previews, a two-page PDF and an ESA article URL. Article chrome remained in extracted text. No live AI verification was performed. See PROGRESS.md for remaining Phase 3/4 and Phase 2.5 limitations.

## [Unreleased] - 2026-12-03

- 2026-12-04 Phase 3: Added user-scoped database-backed dashboard and paginated/filterable history, owned bookmarks, inactive analysis deletion, reverify, report actions/provider metadata, mobile logout and account-cache isolation. Added backend and frontend regression coverage; Phase 2.5 live contradicted-claim verification remains open.

- 2026-12-04: Split evidence assessments into batches of four, locally validate each response and allow one bounded correction on sanitized Groq `json_validate_failed`; added regression tests. A live brain-claim run passed extraction and assessment but final reasoning was rate-limited, so no verdict was produced.

- 2026-12-04: Added attempt-ID fencing, locked stale recovery and heartbeats; added V3 migration and isolated PostgreSQL regressions. Provider retries now honor Retry-After, use jitter, and stop on an explicitly exhausted Groq daily request allowance; worker concurrency is configurable. The report displays citation counts and source limitations in place of a numerical coverage indicator.
- Live brain-claim verification failed during Groq evidence assessment with HTTP 400 `json_validate_failed`; no verdict was produced. The original HTTP 400 cause remains unknown.

- Live retest: Chandrayaan analysis completed with assessed supporting citations and excluded scheduled-event sources; PostgreSQL persistence and browser report rendering observed. A second brain-claim analysis failed during Groq verification after rate-limit retries and a network error; no verdict was produced. The previous HTTP 400 cause remains unknown.
- Treat omitted individual evidence assessments as insufficient information and expose only allowlisted Groq error codes; added regression coverage.

- Added Groq strict structured-schema output and local validation for the pipeline schema subset, plus focused type/enum/provider failure tests. First live Groq/Tavily verification completed; citation-support limitations were recorded.

- Added configurable Groq reasoning adapter and explicit opt-in AI provider fallback, plus focused mocked tests. Live Groq verification remains pending credentials.

- Forward Tavily credentials to the Compose backend and remove the unnecessary Maven `go-offline` image-build step.

- Serialize submission and retry duplicate checks with a per-user database row lock and include report language in duplicate matching; added an H2 concurrent submission regression test.

- Fixed the frontend container health probe to use IPv4 loopback.
- Made the Maven integration-test exclusion configurable; the actual Testcontainers attempt currently fails Docker discovery on this machine.

### Fixed
- Added startup recovery for stale `PENDING` and `PROCESSING` verification jobs, returning them to a user-retryable `FAILED` state after the configured safety threshold.
- Added an atomic processing claim gate and active-submission reuse to reduce duplicate external verification work.
- Persist bounded executor queue rejection as a recoverable failed analysis rather than leaving a job queued.
- Configured Compose defaults for an isolated `truthlens-ai` project using host ports 3001, 8081, and 5433.

### Documentation
- Added `AGENTS.md` and `CODEX_HANDOVER.md` with the audited state, actual test evidence, runtime blockers, security guidance, and continuation instructions.

All notable changes to TruthLens AI are documented in this file.

## [0.2.0-SNAPSHOT] - Phase 2 Core Evidence-Based Verification Engine
### Added
- Configurable external providers: `GeminiAiReasoningProvider` (structured JSON `responseSchema`, `x-goog-api-key` header, token/usage logging), `GoogleFactCheckProvider` (`claims:search`), and `TavilySearchProvider` (`POST /search`), backed by `ResilientHttpExecutor` (timeouts, redirect blocking, exponential backoff on 429/5xx).
- `ClaimExtractionService` (extracts atomic claims, separates facts from opinions/satire/predictions, preserves wording, extracts entities, deduplicates claims, isolates untrusted text).
- `EvidenceRetrievalService` (canonical URL & syndicated duplicate removal, source-type/relevance/freshness/independence ranking, explicit `publishedAt` vs. `retrievedAt` tracking).
- `ClaimVerificationService` (immutable `EV-k` citation IDs, strict citation validation rejecting fabricated references, zero-evidence `INSUFFICIENT_EVIDENCE` guard, transparent evidence coverage calculation).
- Asynchronous verification pipeline (`VerificationAsyncWorker` + `PipelinePersistenceService`) with real persisted stages (`QUEUED` -> `VALIDATING_INPUT` -> `EXTRACTING_CLAIMS` -> `RETRIEVING_EVIDENCE` -> `RANKING_EVIDENCE` -> `VERIFYING_CLAIMS` -> `GENERATING_REPORT` -> `COMPLETED`/`FAILED`), retry support, and versioned `/api/v1/analyses` endpoints.
- Flyway migration `V2__phase2_claim_pipeline_fields.sql` and `@Tag("integration")` `PostgresFlywayIntegrationTest` for PostgreSQL 16 Testcontainers verification.
- React `VerifyNewsPage` (character count, example inputs, real backend stage polling + `<progress>`) and `ResultsPage` (claim-by-claim evidence breakdown, citations, coverage indicator, limitations).

### Security
- Scrubbed exposed credentials from legacy `src/main/resources/config.properties`, removed legacy `target/` build artifacts, and redacted API key URL logging in legacy `GeminiAPIService.java`.

## [0.1.0-SNAPSHOT] - Phase 1 Foundation
### Added
- Security audit of legacy Java Swing application and remediation plan (`IMPLEMENTATION_PLAN.md`, `SECURITY.md`).
- Spring Boot 3.4.5 + Java 21 modular monolith in `backend/` with 14 domain packages.
- Normalized 14-table PostgreSQL schema managed by Flyway (`V1__initial_schema.sql`) and documented in `docs/architecture/DATABASE_ER_DIAGRAM.md`.
- Stateless JWT access tokens + rotating SHA-256 refresh tokens with reuse detection, BCrypt (cost 12), RBAC, rate limiting, SSRF URL validator, and magic-byte file validator.
- React 18 + TypeScript + Vite + Tailwind CSS frontend in `frontend/` with accessible forms, collapsible sidebar + mobile drawer, and 3-state light/dark/system theming.
- Docker Compose (`postgres`, `redis`, `backend`, `frontend`) and GitHub Actions CI workflow (`.github/workflows/ci.yml`).

