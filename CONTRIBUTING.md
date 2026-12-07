# Contributing to TruthLens AI

Thank you for contributing to TruthLens AI!

## Development Workflow

1. Copy `.env.example` to `.env` and fill in local credentials (never commit `.env`).
2. Run backend tests:
   ```bash
   cd backend
   ./mvnw test
   ```
3. Run frontend checks and tests:
   ```bash
   cd frontend
   npm ci
   npm run lint
   npm run typecheck
   npm test
   npm run build
   ```
4. Ensure all new endpoints include validation, authorization checks, and automated tests, and never introduce fabricated benchmark data or hardcoded secrets.

