# Project Docs

Project-specific patterns and archived decisions. Read this folder before implementation work.

## Contents

- [`requirements.md`](requirements.md): structured requirements (FR, NFR, deliverables, open questions) derived from `../../../README.md`.
- [`001-database.md`](001-database.md): PostgreSQL at runtime; H2 for repository tests; Testcontainers PostgreSQL for the end-to-end suites.
- [`002-scalability.md`](002-scalability.md): lean scaling to millions of rows (a chunked, single-transaction update and a paginated GET), concurrency safety, and costed next steps for the interview.
- [`003-architecture.md`](003-architecture.md): target packages, dependency rules, endpoints and the update flow (ST-01).
- [`004-code-analysis.md`](004-code-analysis.md): analysis of the starter code (ST-00).
- [`archive/`](archive/): the previous 826-line `CLAUDE.md`, kept for reference.
- [`review-rules.md`](review-rules.md): scoring rubric and output format for the review agents in `../agents/`.

## What belongs here

- **Decisions:** one file per decision, named `NNN-short-title.md`, saying what was decided, why, and what alternatives were rejected. Examples: database choice, how plan-type strategies are selected, and the assumptions the README asks to be justified.
- **Patterns:** how ports, adapters and tests are structured once the first ones exist.
- **AI-assisted development:** the tools, setup and rules used, and which parts were AI-assisted (README requirement 6).
- **Audits:** the per-subtask audit files and the final combined audit (CLAUDE.md, working agreement), under `audits/`.
