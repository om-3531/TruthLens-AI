# TruthLens AI

TruthLens AI is an experimental educational and portfolio application for exploring evidence-based news verification. It extracts factual claims, searches for external evidence, and presents verdicts with source citations and limitations. It is not an authoritative misinformation detector: AI assessments can be wrong, and users should check primary sources and read cited material in context.

## The problem

A language model asked to label a headline true or false can produce a confident answer without verifiable evidence. TruthLens separates claim extraction, evidence retrieval, snippet assessment, and final reasoning so readers can inspect sources behind a result.

## Implemented features

- AI-assisted factual claim extraction and evidence-grounded verdicts, with opinions and other non-factual statements separated from factual verification.
- Web search and optional fact-check retrieval, source citations, and explicit evidence limitations.
- Text input and editable extraction previews for public URLs, PNG/JPEG images, and text-based PDFs. OCR uses Tesseract with English, Hindi, and Marathi language data.
- English, Hindi, and Marathi input options; report localization is incomplete.
- Registration, sign-in, profile, user-scoped dashboard, verification history, and saved reports.
- Durable quota waiting, automatic resumption, and validated processing checkpoints that reduce repeated provider work.
- Responsive React interface and a Docker Compose stack.

## Architecture

```mermaid
flowchart LR
  User --> UI[React and TypeScript]
  UI -->|REST and authentication| API[Spring Boot API]
  API --> Ingest[Text, URL, OCR and PDF extraction]
  Ingest --> Worker[Bounded verification worker]
  Worker --> AI[Configured AI provider]
  Worker --> Search[Evidence search and fact-check providers]
  Worker --> DB[(PostgreSQL and Flyway)]
  API --> Redis[(Redis)]
  DB -->|quota state and checkpoints| Worker
```

The active application is in `backend/` and `frontend/`. The original Swing application is retained in `src/`, `database/`, and the root Maven files as legacy material.

## Verification workflow

1. Submit text or review text extracted from a URL, image, or PDF.
2. The worker extracts claims and retrieves search or fact-check evidence.
3. Bounded AI assessment examines snippets and checks selected passages against retrieved text.
4. The verifier checks evidence identifiers and records a verdict, citations, and limitations. Missing evidence is not treated as proof that a claim is false.
5. If quota is unavailable, the job waits durably and resumes through a guarded worker gate. Compatible, fresh checkpoints can be reused.

## Technology

Java 21, Spring Boot, Spring Security, JPA, Flyway, PostgreSQL 16, Redis, Tesseract, PDFBox, React, TypeScript, Vite, Tailwind CSS, Docker Compose, and configurable Groq/Gemini and Tavily/Google Fact Check integrations. Provider credentials are optional for starting the application but required for their live operations.

## Getting started

### Prerequisites

- Docker Desktop with Compose support and access to container image registries.
- Ports 3001, 8081, 5433, and 6380 available, or alternate ports configured locally.
- Provider credentials and an available model for live verification.

### Configuration

Copy `.env.example` to `.env` and replace its placeholders with your own values. Do not commit or share `.env`. At minimum, set a strong `DB_PASSWORD` and a unique `JWT_SECRET` of at least 32 bytes. Configure the selected AI provider and search provider, for example `AI_PROVIDER=groq`, `GROQ_API_KEY`, `GROQ_MODEL`, and `TAVILY_API_KEY`. Google Fact Check is optional. Review provider account limits before use.

```powershell
Copy-Item .env.example .env
docker compose -p truthlens-ai up --build -d
```

Open the application at [http://localhost:3001](http://localhost:3001). The backend is at [http://localhost:8081](http://localhost:8081), and its health endpoint is `/api/v1/health`. PostgreSQL and Redis are exposed locally on 5433 and 6380 by default. To stop this project without deleting its database volume, run `docker compose -p truthlens-ai down` without `-v`.

## Testing

The last recorded backend run passed 67 tests; a selected PostgreSQL 16 run passed 25 tests with separate test JVMs, including mocked evidence tests and actual process-restart recovery. Frontend lint, typecheck, 13 tests, and production build passed at the latest frontend checkpoint. These are local results, not claims about a GitHub Actions run.

```powershell
# From backend/
.\mvnw.cmd -o -B test

# From frontend/
npm run lint
npm run typecheck
npm run test
npm run build
```

The tagged Testcontainers suite requires a compatible Docker connection; Docker Desktop's named-pipe discovery has failed on the development machine. The recorded PostgreSQL tests used a separate isolated test container. See [CODEX_HANDOVER.md](CODEX_HANDOVER.md) for precise test scope.

## Screenshot

![TruthLens AI sign-in screen](docs/screenshots/login.jpg)

## Known limitations

- AI verdicts and source assessments can be incorrect. A live report misclassified quoted myth content as support; a narrow safeguard was tested but has not been live-retested. It does not solve general source entailment.
- Assessment relies on retrieved snippets, which can omit context. Source labels are heuristic and a valid citation does not guarantee that it supports a verdict.
- Free-tier quotas can cause multi-minute waits. Local reservations intentionally include conservative safety margins; external organization usage can also affect availability.
- OCR and web extraction can be inaccurate or include page navigation. Review the preview. Scanned PDFs are not OCRed.
- Hindi and Marathi input/OCR are supported, but complete report localization is not.
- This is a portfolio and educational application, not a production-grade fact-checking authority. Secure deployment and independent operational review are required before public service use.

## License

MIT — see [LICENSE](LICENSE).
