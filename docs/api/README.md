# TruthLens AI — API Documentation

When the backend is running (`http://localhost:8080`), interactive OpenAPI 3 / Swagger UI documentation is available at:

- Swagger UI: `/swagger-ui.html`
- OpenAPI JSON spec: `/v3/api-docs`

All responses use the uniform `ApiResponse<T>` envelope:

```json
{
  "success": true,
  "message": "...",
  "data": { },
  "errorCode": null,
  "fieldErrors": null,
  "timestamp": "2026-11-30T05:00:00Z"
}
```

## Health (`/api/v1/health`)
- `GET /api/v1/health` — Public API, database connectivity, and provider configuration readiness status (never exposes secret values).

## Authentication (`/api/v1/auth`)
- `POST /api/v1/auth/register` — Register user account (`201 Created`, BCrypt cost 12, JWT access + rotating refresh token).
- `POST /api/v1/auth/login` — Authenticate via username or email (`200 OK`).
- `POST /api/v1/auth/refresh` — Rotate refresh token; detects reuse of revoked tokens and revokes all active user sessions.
- `POST /api/v1/auth/logout` — Revoke refresh token.
- `GET /api/v1/auth/me` — Retrieve authenticated user profile (`Bearer` JWT required).
- `PUT /api/v1/auth/me` — Update full name & preferred language (`en`, `hi`, `mr`).
- `POST /api/v1/auth/change-password` — Update password and revoke all active refresh tokens.

## Verification Pipeline (`/api/v1/analyses`)
All endpoints require `Authorization: Bearer <accessToken>` and enforce strict resource ownership (`403 Forbidden` for other users' analyses).

- `POST /api/v1/analyses` — Submit news text (`20–15000` chars) and optional `reportLanguage` (`en|hi|mr`). Returns `202 Accepted` with `analysisId` and initial stage `QUEUED`.
- `GET /api/v1/analyses/{id}/status` — Poll current `status`, `currentStage`, `processingMs`, `errorMessage`, and chronological `events` (`QUEUED`, `VALIDATING_INPUT`, `EXTRACTING_CLAIMS`, `RETRIEVING_EVIDENCE`, `RANKING_EVIDENCE`, `VERIFYING_CLAIMS`, `GENERATING_REPORT`, `COMPLETED`, `FAILED`).
- `GET /api/v1/analyses/{id}` — Retrieve complete verification report including overall assessment, extracted claims, claim verdicts, reasoning, evidence limitations, coverage metrics, and traceable external source citations.
- `GET /api/v1/analyses/{id}/claims` — Retrieve extracted claims and per-claim verification outcomes.
- `GET /api/v1/analyses/{id}/evidence` — Retrieve deduplicated evidence sources associated with the analysis.
- `POST /api/v1/analyses/{id}/retry` — Re-queue a `FAILED` analysis (`202 Accepted`).
