# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in TruthLens AI, please report it responsibly by opening a private security advisory on GitHub rather than disclosing details in a public issue.

## Security Architecture Highlights

- **Secrets Management:** All API keys, database credentials, and JWT signing secrets must be supplied via environment variables (see `.env.example`) and never committed to source control.
- **Authentication & Authorization:** Passwords hashed with BCrypt (cost 12); stateless JWT access tokens paired with SHA-256-hashed rotating refresh tokens with reuse detection; role-based access control (`ROLE_USER`, `ROLE_ADMIN`).
- **SSRF Defense:** External URL analysis validates schemes (`http`/`https` only), rejects embedded credentials, blocks internal/local hostnames, and resolves DNS to block loopback, link-local, private RFC1918, CGNAT, and cloud metadata IP ranges.
- **Upload Validation:** Uploaded images and PDFs are validated against size caps, content types, and binary magic bytes.
- **Prompt-Injection Isolation:** User inputs and retrieved external snippets are delimited as untrusted data and verified against strict JSON schemas before persistence.

