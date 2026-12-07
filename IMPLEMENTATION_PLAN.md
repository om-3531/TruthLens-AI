# TruthLens AI — Implementation Plan & Architecture Audit

> **Portfolio release scope, 2026-12-07:** feature work is closed at the owner's request. Four services were healthy, V10 and existing supported/contradicted reports were present. The owner confirmed legacy credential rotation and approved public publication after review. A new Git repository was initialized; no pre-existing history was available. The initial release was pushed to https://github.com/om-3531/TruthLens-AI. See `CODEX_HANDOVER.md` for actual security-scan scope and known AI limitations.

> **2026-12-07 final admission attempt:** V10 preserves original estimates, deadlines combine rolling/provider constraints, successful response snapshots no longer double-count their own reservation, and the scheduler polls every five seconds. The single live run fell from 221.58 s to 194.92 s but exposed erroneous supporting citations of a myth. A targeted conservative mitigation passed tests and was deployed; it was not live-retested and does not retroactively repair report 15. See CODEX_HANDOVER.md for test and release status.

> **Performance investigation, 2026-12-07:** analysis 13 completed after 223.76 seconds; three quota waits dominated. Reservations totaled 21,761 tokens versus 9,420 reported actual. Successful reservations remain unreduced. Frontend stage entry timestamps corrected in source and frontend checks passed; no deployment or backend optimization yet. See `CODEX_HANDOVER.md` for timings and correction of the previously overstated fresh backend test result.

> **2026-12-07 release-readiness:** the existing Compose stack was restored healthy with Flyway V1–V8. Analysis 12 completed live after four persisted quota waits, reusing its validated extraction/evidence checkpoint, and stored a `SUPPORTED` Chandrayaan-3 report with six cited supporting snippets. No active/deferred job remains. Frontend lint/typecheck/13 tests/build passed. The backend run completed 60 non-Testcontainers tests, but Testcontainers could not establish a valid Java Docker named-pipe connection despite Docker CLI access; explicitly setting `DOCKER_HOST` to Docker Desktop's active engine pipe did not change the HTTP 400. Do not report this as a passing fresh PostgreSQL/Testcontainers run. The P0 live-resumption issue is resolved; the local Testcontainers portability issue is still external. See `CODEX_HANDOVER.md`.

> **P0 scheduler validation:** periodic mocked recovery and concurrent gate passed in 17 PostgreSQL tests; a separate checkpoint-marker invalidation test passed. Backend 60 tests and frontend checks/13 tests passed. Actual process restart and remaining explicit invalidation cases still gate deployment; P0 remains open. See CODEX_HANDOVER.md.

> **Recovery workflow follow-up:** simulated quota wait and direct scheduler resume passed on H2 and disposable PostgreSQL; two defects were fixed. Full backend 58 tests and frontend checks passed. Actual restart, periodic scheduling, invalidation and browser verification remain before deployment; P0 open. See CODEX_HANDOVER.md.

> **Checkpoint safety follow-up:** V7 adds retrieval provenance and completion, V8 stores validated fenced assessment batches. Fifteen selected tests passed against disposable PostgreSQL 16 and V1–V8 migrated; the full backend suite passed 57 tests and frontend checks passed. Scheduled recovery, invalidation, deployment and live verification remain open; see CODEX_HANDOVER.md.

> **P0 validation review:** 56 backend tests passed before the final header edit; frontend checks and 12 tests passed. Existing services were healthy. Checkpoint correctness and PostgreSQL end-to-end recovery remain unverified and unsafe to deploy; no live verification was performed. See CODEX_HANDOVER.md.

> **2026-12-05 Groq quota investigation:** Historical analysis 7 used 7,154 recorded tokens across three successful calls in about 7.4 seconds before the rate-limited verification, consistent with but not proof of TPM exhaustion. Added sanitized header/timing/usage diagnostics, explicit truncated-output rejection and corrected stage indicators; backend 53 tests and frontend 12 tests passed. Atomic shared quota reservations, durable deferred processing, safe checkpoint reuse and live after-verification remain unimplemented. See CODEX_HANDOVER.md.

> **2026-12-05 quota implementation checkpoint:** PostgreSQL-backed configurable Groq reservations, durable `WAITING_FOR_QUOTA` state, scheduled fenced resumption, provider-reset observation and extraction/evidence checkpoint reuse are implemented. The checkpoint preserves existing citation validation and does not claim live verification. Targeted backend provider/quota tests passed (10); frontend lint/typecheck/12 tests/build passed. Full PostgreSQL/Testcontainers, Docker and controlled live verification remain required.

> **2026-12-05 Phase 4 checkpoint:** URL, image and PDF preview ingestion, language hints and V4 provenance are implemented and deployed; local three-language OCR, two-page PDF and public ESA URL extraction were observed. Backend package passed 51 tests, isolated PostgreSQL selection 8, frontend checks 9 tests. Media bias, scanned-PDF OCR, full localization and remaining Phase 3 browser checks are pending; Phase 4 and Phase 2.5 are not complete. See PROGRESS.md and CODEX_HANDOVER.md for limits and verification details. Earlier status blocks are historical.

> **2026-12-04 Phase 3 checkpoint:** authenticated dashboard aggregation, paginated/filterable history, bookmarks, safe inactive deletion, retry/reverify and report actions are implemented and deployed. Backend package passed 44 tests, isolated PostgreSQL seven and frontend checks eight tests. Browser verified the documented subset; broader accessibility/completed-report and analytics work remains. Phase 2.5 remains open due to the rate-limited live contradicted-claim test and unresolved original provider errors.

> **2026-12-04 structured-output checkpoint:** bounded four-source assessments and one narrowly scoped corrective attempt are implemented and tested (41 backend tests). Live analysis 7 completed two assessment calls but final verification was rate-limited, so no verdict or citations were produced. Phase 2.5 remains incomplete; see CODEX_HANDOVER.md for usage and remaining work.

> **2026-12-04 reliability checkpoint:** V3 attempt IDs, locked writes and heartbeats added; snippet coverage display replaced with citation counts and limitations; bounded jittered Retry-After handling and configurable worker concurrency added. Isolated PostgreSQL tests and local authentication checks passed for the cases recorded in CODEX_HANDOVER.md. The brain claim failed at evidence assessment with Groq HTTP 400 `json_validate_failed`, without a verdict. Provider reliability, distributed quota budgets, robust stage reuse and broader concurrency scenarios remain open; Phase 2.5 is not complete. Earlier status statements are historical.

> **Latest checkpoint (2026-12-03):** Phase 2.5B remains in progress. The Chandrayaan browser retry completed with assessed citations and persisted PostgreSQL records; two planned-event sources were not cited. The 10-percent brain claim failed at Groq verification after rate-limit retries and a network error, with no verdict. The original assessment HTTP 400 remains unexplained because its response body was discarded. Full mobile visual/citation navigation, provider reliability, attempt fencing and PostgreSQL concurrency remain pending. Phase 3 has not started. Earlier status statements below are historical.

> **Status:** Phase 2 Complete — Core Evidence-Based Verification Engine (Phase 1 & Phase 2 implemented and tested with mocked providers; live API & Docker/Postgres runtime verification pending user keys & Docker Desktop)
> **Target Stack:** Java 21 + Spring Boot 3.4 + PostgreSQL + Flyway + Redis + React 18 + TypeScript + Vite + Tailwind CSS + Google Gemini + Fact Check Tools + Web Search RAG

---

## 1. Existing Project Audit

### 1.1 Inventory of Existing Files

| File | Purpose | Status / Finding |
|---|---|---|
| `pom.xml` | Maven build (Java 17, MySQL, `google-cloud-aiplatform`, OkHttp, Gson, jBCrypt, FlatLaf) | Declares unused `google-cloud-aiplatform` and `flatlaf`; misses Spring Boot, testing, and validation. |
| `src/main/java/com/fakenews/Main.java` | Swing entry point launching `LoginUI` | Desktop-only; uses `UIManager.getSystemLookAndFeelClassName()` instead of FlatLaf. |
| `src/main/java/com/fakenews/ui/LoginUI.java` | Swing login form | Synchronous JDBC login on EDT; no lockout, rate limit, or token session. |
| `src/main/java/com/fakenews/ui/RegisterUI.java` | Swing registration form | Weak email regex, minimum password length 6, synchronous JDBC call on EDT. |
| `src/main/java/com/fakenews/ui/DashboardUI.java` | Swing analyzer UI | Calls `GeminiAPIService.analyzeNews()` via `SwingWorker`; never saves results via `UserDAO.saveAnalysisHistory`. |
| `src/main/java/com/fakenews/service/GeminiAPIService.java` | Direct OkHttp call to Gemini `generateContent` | **Critical flaws:** asks LLM directly for REAL/FAKE/UNCERTAIN + confidence %, no evidence retrieval, no structured JSON schema, naive substring parsing (`contains("fake")` misfires on "not fake"), logs API key URL to `System.err`, vulnerable to prompt injection. |
| `src/main/java/com/fakenews/dao/UserDAO.java` | Raw JDBC DAO for `users` and `analysis_history` | Uses BCrypt (strength 12) and `PreparedStatement` (good), but leaks `ResultSet` objects, lacks connection pooling, silently truncates `news_text` at 1000 chars, and is unused for saving history. |
| `src/main/java/com/fakenews/util/DatabaseConnection.java` | Raw `DriverManager` helper | Opens a new connection per query without pooling; loads credentials from classpath `config.properties`. |
| `src/main/java/com/fakenews/model/User.java` | POJO for `users` | Reusable domain concept; lacks roles, account status, profile metadata. |
| `src/main/java/com/fakenews/Addition.java` | Unrelated practice arithmetic class | Dead code; wrong package directory. |
| `src/main/java/com/fakenews/model/hello.java` | Unrelated factorial/prime practice class | Dead code; missing package declaration. |
| `database/schema.sql` | MySQL 8 DDL (`users`, `analysis_history`) | Minimal 2-table schema; lacks normalized claims, evidence sources, bias findings, refresh tokens, audit events, and API usage tracking. |
| `src/main/resources/config.properties` | Plaintext DB password & Gemini API key | **CRITICAL SECURITY EXPOSURE** — credentials stored plaintext in source tree and copied to `target/classes`. |
| `dependency-reduced-pom.xml`, `lib/*.jar`, `*.ps1` | Manual dependency download/compile scripts | Workaround for missing global `mvn`; replaced by Maven Wrapper (`mvnw`) inside `backend/`. |

### 1.2 Security Audit Findings

| Severity | Finding | Location | Remediation |
|---|---|---|---|
| **CRITICAL** | Plaintext Gemini API key committed in repository resources | `src/main/resources/config.properties` (line 7) & `target/classes/config.properties` | **Rotate/revoke key immediately in Google AI Studio.** Move to `GEMINI_API_KEY` environment variable; add secret files to `.gitignore` and CI secret scanning. |
| **CRITICAL** | Plaintext MySQL `root` password committed in repository resources | `src/main/resources/config.properties` (line 4) | **Rotate database password.** Use dedicated least-privilege PostgreSQL user via `DB_USERNAME`/`DB_PASSWORD` env vars. |
| **HIGH** | API key logged to `stderr` on HTTP errors | `GeminiAPIService.java` (line 102) | Never include secrets in URLs logged to console/logs; pass Gemini key via `x-goog-api-key` header and redact sensitive headers/params. |
| **HIGH** | Prompt injection risk | `GeminiAPIService.java` (line 115) | Wrap untrusted user input and fetched web content in explicit XML/JSON delimiters, enforce system instructions, and validate outputs against strict JSON schemas. |
| **MEDIUM** | No SSRF, file-upload, or rate-limit controls | N/A (new web capabilities) | Implement DNS/IP blocklist (loopback, link-local, RFC1918, metadata IPs), safe redirect validation, content-type/magic-byte verification, size caps, and Bucket4j/Redis rate limiting. |
| **MEDIUM** | Weak password policy & no JWT/RBAC/ownership checks | `RegisterUI.java`, `UserDAO.java` | Enforce strong password policy, BCrypt (cost 12), short-lived JWT access tokens + rotating refresh tokens, Spring Security method/URL RBAC, and strict resource ownership checks. |

### 1.3 Reusable Components & Preservation Strategy

- **Preserved during migration:** All original files under `src/`, `pom.xml`, `database/`, and `*.ps1` remain intact until the new `backend/` and `frontend/` replacement passes build and integration tests.
- **Reused domain patterns:** BCrypt cost-12 password hashing, core `User` fields, and parameterized queries (upgraded to Spring Data JPA + Flyway PostgreSQL).

---

## 2. Proposed System Architecture

TruthLens AI is designed as a **clean modular monolith** (Spring Boot 3 + Java 21) backed by PostgreSQL, Redis, and a React + TypeScript SPA, with a companion Manifest V3 Chrome Extension and a Python/Java AI Evaluation suite.

```mermaid
flowchart LR
    User["Web App (React + TS) / Chrome Extension (MV3)"] -->|"HTTPS + JWT / Validation"| API["Spring Boot REST API (/api/v1)"]
    API --> Security["Spring Security + JWT + Rate Limiter (Redis/Bucket4j)"]
    API --> Ingestion["Multimodal Ingestion (Text / URL SSRF-Safe / OCR / PDFBox)"]
    Ingestion --> Pipeline["Evidence-Based Verification Orchestrator"]
    Pipeline --> Cache["Smart Duplicate & Cache Service (SHA-256 + Similarity + Redis)"]
    Pipeline --> ClaimExt["Claim Extractor & Language Detector (Gemini Structured JSON)"]
    ClaimExt --> Search["Evidence Retrieval (Google Fact Check API + Search Provider)"]
    Search --> Assess["Deduplication, Ranking & Source Credibility Assessor"]
    Assess --> Reason["Gemini Evidence-Grounded Verifier + Bias Analyzer"]
    Reason --> Validator["Schema & Citation Integrity Validator"]
    Validator --> DB[("PostgreSQL + Flyway")]
    API --> Export["PDF (OpenPDF) & JSON Report Exporter"]
```

### 2.1 AI Verification Pipeline (15-Stage Modular Flow)

1. **User Input** (text, URL, image/screenshot, PDF, or Chrome extension selection)
2. **Input Validation & Sanitization** (length bounds, magic-byte check, SSRF DNS/IP check)
3. **Text Extraction** (Jsoup clean readability extraction, PDFBox text extraction, Gemini Vision / Tesseract OCR)
4. **Language Detection** (English / Hindi / Marathi detection + optional report translation preference)
5. **Smart Duplicate Check** (normalized SHA-256 + token similarity check against fresh cached analyses)
6. **Claim Extraction** (atomic factual claims separated from opinions/predictions/satire)
7. **Search Query Generation** (neutral, targeted verification queries per claim)
8. **Evidence Retrieval** (Google Fact Check Tools API + configurable Web Search provider)
9. **Evidence Deduplication** (URL canonicalization + near-duplicate snippet removal)
10. **Evidence Ranking & Source Assessment** (transparent factors: primary vs. secondary, publisher/author transparency, publication date, domain relevance — no arbitrary numeric scores)
11. **Gemini Evidence-Grounded Reasoning** (prompt-injection-hardened prompt with strict JSON schema output)
12. **Structured Verdict & Citation Validation** (enforces allowed verdicts `SUPPORTED`, `CONTRADICTED`, `MISLEADING`, `PARTIALLY_SUPPORTED`, `INSUFFICIENT_EVIDENCE`; verifies every cited URL exists in retrieved evidence)
13. **Linguistic Bias & Manipulation Analysis** (kept strictly separate from factual truth verdicts)
14. **Evidence Coverage Calculation** (transparent deterministic formula based on source count, primary evidence, agreement, freshness, and gaps)
15. **Persistence, Timeline Events & Frontend Visualization**

---

## 3. Database Design (PostgreSQL + Flyway)

Normalized 14-table schema managed via Flyway (`V1__initial_schema.sql`):

- `roles` (`id`, `name` [`ROLE_USER`, `ROLE_ADMIN`], `description`)
- `users` (`id`, `username`, `email`, `password_hash`, `full_name`, `preferred_language`, `enabled`, `locked`, `created_at`, `updated_at`, `last_login_at`)
- `user_roles` (`user_id`, `role_id`)
- `refresh_tokens` (`id`, `user_id`, `token_hash`, `expires_at`, `revoked`, `created_at`, `ip_address`, `user_agent`)
- `analyses` (`id`, `user_id`, `input_type`, `source_url`, `article_title`, `article_author`, `publisher`, `published_at`, `original_text`, `content_hash`, `detected_language`, `report_language`, `overall_verdict`, `executive_summary`, `status`, `current_stage`, `processing_ms`, `cached_from_analysis_id`, `evidence_retrieved_at`, `created_at`, `updated_at`)
- `claims` (`id`, `analysis_id`, `claim_index`, `original_claim`, `translated_claim`, `claim_type` [`FACTUAL`, `OPINION`, `PREDICTION`, `SATIRE`, `SUBJECTIVE`], `claim_date`, `created_at`)
- `evidence_sources` (`id`, `canonical_url`, `domain`, `title`, `publisher`, `author`, `published_at`, `snippet`, `provider`, `source_type` [`PRIMARY`, `SECONDARY`, `FACT_CHECK`], `retrieved_at`, `created_at`)
- `claim_evidence` (`id`, `claim_id`, `evidence_source_id`, `stance` [`SUPPORTING`, `CONTRADICTING`, `NEUTRAL`, `CONTEXT`], `relevance_score`, `credibility_factors_json`, `is_cited`, `created_at`)
- `verification_results` (`id`, `claim_id`, `verdict`, `explanation`, `evidence_limitations`, `coverage_level`, `coverage_score`, `coverage_factors_json`, `verified_at`)
- `bias_findings` (`id`, `analysis_id`, `category`, `severity`, `excerpt`, `explanation`, `created_at`)
- `saved_reports` (`id`, `user_id`, `analysis_id`, `notes`, `created_at`)
- `user_feedback` (`id`, `user_id`, `analysis_id`, `claim_id`, `helpful`, `feedback_type`, `comment`, `suggested_source_url`, `broken_url`, `status`, `created_at`, `updated_at`)
- `analysis_events` (`id`, `analysis_id`, `stage`, `status`, `message`, `created_at`)
- `api_usage` (`id`, `user_id`, `analysis_id`, `provider`, `operation`, `model_name`, `prompt_tokens`, `completion_tokens`, `latency_ms`, `success`, `error_code`, `created_at`)

---

## 4. Dependency Matrix (Verified Compatible Versions)

### Backend (`backend/pom.xml`)
- **Java:** 21 LTS
- **Spring Boot:** `3.4.5` (manages Spring Security 6.4.x, Spring Data JPA / Hibernate 6.6.x, Jackson, Bean Validation, Actuator, HikariCP)
- **PostgreSQL Driver:** Boot-managed `42.7.x`
- **Flyway:** Boot-managed `flyway-core` + `flyway-database-postgresql`
- **Redis:** `spring-boot-starter-data-redis` (with graceful local fallback mode when Redis is disabled/unavailable)
- **JWT:** `io.jsonwebtoken:jjwt-api`, `jjwt-impl`, `jjwt-jackson` (`0.12.6`)
- **OpenAPI:** `org.springdoc:springdoc-openapi-starter-webmvc-ui` (`2.8.6`)
- **HTML / PDF Parsing & Export:** `org.jsoup:jsoup` (`1.18.3`), `org.apache.pdfbox:pdfbox` (`3.0.4`), `com.github.librepdf:openpdf` (`2.0.3`)
- **Testing:** `spring-boot-starter-test`, `spring-security-test`, `org.testcontainers:postgresql` + `junit-jupiter`

### Frontend (`frontend/package.json`)
- **React:** `18.3.1`, **React DOM:** `18.3.1`
- **TypeScript:** `5.6.3`, **Vite:** `6.0.7`
- **Tailwind CSS:** `3.4.17` + `tailwindcss-animate` + `clsx` + `tailwind-merge` + `class-variance-authority`
- **UI Primitives & Icons:** `@radix-ui/react-dialog`, `@radix-ui/react-dropdown-menu`, `@radix-ui/react-tabs`, `@radix-ui/react-tooltip`, `@radix-ui/react-select`, `lucide-react`
- **Routing, State & Charts:** `react-router-dom` (`7.1.x`), `@tanstack/react-query` (`5.62.x`), `recharts` (`2.15.x`)
- **Testing:** `vitest`, `@testing-library/react`, `@testing-library/jest-dom`, `jsdom`, `@playwright/test`

---

## 5. Development Roadmap

### Phase 2.5 Runtime Verification Checkpoint (2026-12-03)

- Phase 2.5B follow-up: historical Groq 400 root cause remains unknown because its response was not retained; equivalent full-sized strict-schema diagnostic succeeded. Missing assessment IDs are now explicitly marked insufficient, never evidence of support. Full 29-test backend suite and frontend checks passed; deployed live retest remains pending.

- First live Groq/Tavily reports completed and persisted, but a cited pre-event article exposed the difference between valid citation IDs and genuine source support. Prompt mitigation reduced that specific issue in a retest; stronger source-support validation remains required. Browser rendering, full regression suite, and PostgreSQL concurrency remain pending.

- Groq adapter and opt-in selector added; live use is blocked by missing key/model. JSON-object mode is syntax-checked but not full schema validation. Complete provider failure/selection regressions and live verification before declaring Phase 2.5 complete.

- Live smoke: Tavily search succeeded; Gemini structured generation returned HTTP 404 for the configured model and listed Flash-Lite model. The backend was rebuilt and is healthy with Tavily configuration present; a live evidence-backed report remains blocked by generation access.

- Per-user pessimistic locking now serializes cooperating submission/retry transactions; a two-thread H2 test passed. PostgreSQL concurrency tests and attempt fencing remain required. Gemini model listing authenticated, but no live generation or Tavily verification has been established.

- Follow-up: the isolated stack is healthy and PostgreSQL Flyway history confirms V1/V2. The frontend health probe now uses IPv4 loopback and the frontend-to-backend health proxy succeeds. The selected Testcontainers test fails Docker discovery with HTTP 400; live provider verification remains pending.
- Before Phase 3 completion, enforce atomic duplicate submission and retry handling, and use attempt fencing so recovery cannot invalidate active work or allow an old worker to overwrite a newer attempt. Test these against PostgreSQL concurrency.

- Docker Desktop is available. Existing unrelated containers use host ports 3000, 5432, and 8000 and must remain untouched.
- TruthLens Compose was assigned the isolated project name `truthlens-ai` and default host ports `3001` (frontend), `8081` (backend), `5433` (PostgreSQL), and `6380` (Redis).
- An audit found that a process interruption could leave analyses in `PROCESSING`, and duplicate scheduling could cause duplicate provider work. Startup recovery now makes stale jobs retryable failures; an atomic conditional database update lets only one worker claim a queued job.
- Default backend tests and frontend quality gates passed, but that is not live provider or PostgreSQL evidence. The next verification step is Compose startup plus the tagged Testcontainers test.

| Phase | Scope | Key Deliverables |
|---|---|---|
| **Phase 1** | Audit & Foundation | Security audit, `IMPLEMENTATION_PLAN.md`, `PROGRESS.md`, `.env.example`, `.gitignore`, Spring Boot 3 + Java 21 + Flyway + Spring Security skeleton, React + TS + Vite + Tailwind + shadcn/ui shell, Docker Compose & CI foundation, baseline tests. |
| **Phase 2** | Core Verification Engine | Claim extraction, Google Fact Check API + configurable web search provider, deduplication, source assessment, structured Gemini JSON verification, progressive status events, results page, unit & mocked integration tests. |
| **Phase 3** | Auth & Dashboard | JWT access + rotating refresh tokens, BCrypt, profile & password change, analysis history (search/filter/pagination), saved reports, real PostgreSQL analytics dashboard. |
| **Phase 4** | Multimodal & Multilingual | SSRF-hardened URL analyzer, image/screenshot OCR (Gemini Vision), PDF extraction, EN/HI/MR auto-detection & report translation, separate bias & manipulation analyzer. |
| **Phase 5** | Differentiating Features | Interactive evidence comparison graph, transparent evidence coverage indicator, claim chronological timeline, semantic/hash duplicate caching, human feedback system, PDF & JSON report export. |
| **Phase 6** | AI Evaluation & Benchmarking | Python/Java evaluation harness on LIAR/FEVER samples comparing Gemini-only vs. TruthLens RAG, confusion matrix, F1, citation accuracy, latency/cost logged in `evaluation/results/`. |
| **Phase 7** | Extension & Admin | Manifest V3 Chrome extension (context menu, current URL, compact result, zero secrets) + protected Admin dashboard (users, API usage, errors, rate limits, feedback moderation). |
| **Phase 8** | Production Hardening | Full automated test suite (JUnit, Testcontainers, Vitest, Playwright), security review, Docker verification, GitHub Actions, screenshots, deployment guide, final README. |

