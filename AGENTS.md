# TruthLens AI — Development Instructions

## Project shape

- Keep the legacy Java Swing app in `src/`, `database/`, and root Maven files intact until its Spring Boot + React replacement is live-tested and the project owner approves cleanup.
- The active application is `backend/` (Java 21, Spring Boot, JPA/Flyway) and `frontend/` (React, TypeScript, Vite, Tailwind).
- Git was initialized locally for the first release on 2026-12-07. No pre-existing Git history or prior CI runs were available to audit.

## Commands

Run from the indicated folder:

- Backend tests: `backend\\mvnw.cmd -o -B test`
- Backend production package: `backend\\mvnw.cmd -o -B package`
- PostgreSQL Testcontainers test (from `backend/`): `mvnw.cmd -B -Dgroups=integration -Dtest.excludedGroups=none test` (requires a Testcontainers-compatible Docker connection)
- Frontend checks: `npm run lint`, `npm run typecheck`, `npm run test`, and `npm run build` from `frontend/`
- Local stack: `docker compose -p truthlens-ai up --build -d`; use `docker compose -p truthlens-ai down` only for this project and never with `-v` unless explicitly approved.

## Architecture rules

- Keep external-provider code behind `AiReasoningProvider`, `EvidenceSearchProvider`, and `FactCheckProvider`; live keys must remain optional.
- Never turn unavailable evidence into a negative factual verdict. Keep opinions, predictions, satire, and linguistic-bias findings separate from factual verification.
- External HTTP happens outside database transactions. Persist observable pipeline stages in short transactions.
- The async queue is bounded. A job can only move from `PENDING` to `PROCESSING` through the conditional worker gate; stale queued or processing jobs become retryable failures at startup.
- Use database-backed ownership checks for every report, claim, evidence, saved-report, feedback, and future admin endpoint.

## Security rules

- Never print or commit `.env`, keys, passwords, JWTs, provider responses that include credentials, or database connection URLs with passwords.
- `.env` is local-only; edit `.env.example` with placeholders/blank values only.
- Treat old exposed legacy credentials as compromised until the owner confirms rotation. The absent Git repository means historical exposure cannot be audited here.
- Validate URLs before fetching and revalidate every redirect/connected address when URL ingestion is added. Keep file limits, media validation, and SSRF protections enabled.

## Learning requirement

When adding an important dependency, pattern, algorithm, or command, document briefly in the relevant handover/progress note: what it is, why it is used here, how it works in this project, and a simple interview explanation.

## Documentation discipline

After a material checkpoint update `PROGRESS.md`, `IMPLEMENTATION_PLAN.md`, `CHANGELOG.md`, and `CODEX_HANDOVER.md` with only observed test/runtime results. Never label mock-provider tests or placeholders as live verification.
