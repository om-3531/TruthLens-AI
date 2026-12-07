# TruthLens AI — Evaluation Module

This directory houses the Phase 6 benchmarking harness comparing:
1. **Baseline Gemini-only verification** (direct prompt without external retrieval)
2. **TruthLens Evidence-Based Verification** (claim decomposition + Fact Check API + Web Search RAG)

Subdirectories:
- `datasets/` — Loader scripts and metadata for public benchmarks (e.g., LIAR, FEVER) respecting dataset licenses (large dataset files are excluded via `.gitignore`).
- `scripts/` — Reproducible evaluation runners measuring accuracy, precision, recall, F1-score, confusion matrix, citation validity, and latency.
- `results/` — Timestamped JSON/Markdown reports generated from actual benchmark runs.

