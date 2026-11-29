# Requirements: XA Bank Time Deposit (Java)

Structured requirements for the kata, with IDs that plans (`../plans/`) and audits can refer to.

## Sources

| Source | What it contributes |
|--------|---------------------|
| [`../../../README.md`](../../../README.md) | The assignment. Authoritative if anything here conflicts with it. |
| The challenge email and the interviewer's tips (pasted by the user, 2026-11-28) | Java ≥ 17; a 48-hour window; a follow-up 1-hour live session that extends the solution; the recommended approach and quality bar (summarized below) |
| The user (2026-11-28) | Scale to millions of rows, and be safe under concurrent requests (NFR-10, NFR-11). The assigners' warning: "Most people fail the test due to poor tests, not having a scalable solution or over engineering" |
| [`../../CLAUDE.md`](../../CLAUDE.md) | Commands, architecture, constraints and the working agreement |
| [`../tech-stack.md`](../tech-stack.md) | Technology choices and constraints |
| `src/main/java/org/ikigaidigital/TimeDepositCalculator.java` | The existing behavior that must be preserved (FR-4) |

The original note this file replaces read: *"Check the README.md and please also take into consideration"*. It stopped mid-sentence; see OQ-4.

### Interviewer tips (summary)

- **Approach, in this order:** requirements → code analysis → identify issues → tests → coverage review → refactoring → architecture and dependency review → dead code removal → final code review → full test suite run.
- **Tests:**
  - test both sides of every boundary (for example 29, 30 and 31);
  - give tests descriptive names and meaningful assertions;
  - test behavior and outcomes; avoid heavy mocking and "was it called" tests;
  - avoid redundant tests;
  - use coverage as a guide, not a goal.
- **Architecture:**
  - keep entry point, application, domain and infrastructure separated;
  - make dependencies point inward;
  - give each class one responsibility;
  - no abstraction without a clear benefit; don't over-engineer;
  - renaming alone doesn't count as refactoring.
- **AI-generated code:** read and understand every line. Remove dead code. Be able to explain everything.
- **Ambiguity:** ask the interviewer before assuming. See the "Questions for the interviewer" list below.

---

## Functional requirements

### FR-1 Update balances endpoint
One REST endpoint that applies one month of interest to **every** time deposit stored in the database.

- **AC-1.1:** Every deposit's balance is updated with `TimeDepositCalculator.updateBalance(List<TimeDeposit>)`, called chunk by chunk, and the result is saved.
- **AC-1.2:** The resulting balances are identical to calling `updateBalance` directly on the same input (see FR-4).
- **AC-1.3:** A run is all or nothing (a single transaction). Every deposit receives exactly one month of interest per successful run, and none if the run fails (NFR-11).
- **AC-1.4:** It returns a summary (`updatedCount`), not the deposits themselves ([`002-scalability.md`](002-scalability.md) D-4).
- **AC-1.5:** It is described in the OpenAPI contract (NFR-5).

### FR-2 Get all time deposits endpoint
One REST `GET` endpoint that returns the time deposits.

- **AC-2.1:** Each item contains exactly `id`, `planType`, `balance`, `days` and `withdrawals`.
- **AC-2.2:** `withdrawals` lists that deposit's rows from the `withdrawals` table. A deposit with no withdrawals returns an empty list.
- **AC-2.3:** Results are keyset-paginated (`afterId`, `limit`) and ordered by `id`. Following the `Link rel="next"` headers returns every deposit exactly once (OQ-7, [`002-scalability.md`](002-scalability.md) D-3).
- **AC-2.4:** It is described in the OpenAPI contract (NFR-5).

### FR-3 Persistence
All time deposit plans are stored in a database with these tables:

**`timeDeposits`**

| Column | Type | Constraint |
|--------|------|------------|
| `id` | Integer | Primary key |
| `planType` | String | Required |
| `days` | Integer | Required |
| `balance` | Decimal | Required |

**`withdrawals`**

| Column | Type | Constraint |
|--------|------|------------|
| `id` | Integer | Primary key |
| `timeDepositId` | Integer | Foreign key → `timeDeposits.id`, required |
| `amount` | Decimal | Required |
| `date` | Date | Required |

- **AC-3.1:** The table and column names match the README exactly. This overrides any database naming habit.
- **AC-3.2:** Repository tests run on H2 in PostgreSQL mode. The end-to-end, concurrency and performance tests run on PostgreSQL in Testcontainers (NFR-6, [`001-database.md`](001-database.md)).
- **AC-3.3:** The runtime database is PostgreSQL. The camelCase table and column names are quoted so they match exactly on both PostgreSQL and H2.
- **AC-3.4:** `"withdrawals"("timeDepositId")` has an index. There are no tables beyond the README's two.

### FR-4 Monthly interest calculation
Preserve the existing `updateBalance` behavior exactly:

| Rule | Behavior |
|------|----------|
| R-1 | No interest for any plan while `days <= 30` |
| R-2 | `basic`: `balance * 0.01 / 12` |
| R-3 | `student`: `balance * 0.03 / 12`, only while `days < 366` (none from day 366 onward) |
| R-4 | `premium`: `balance * 0.05 / 12`, only when `days > 45` |
| R-5 | Any other plan type: 0 interest, but the balance is still reassigned |
| R-6 | Plan types are matched case-sensitively (`"Basic"` is an unknown plan) |
| R-7 | Only the interest is rounded, as `new BigDecimal(interest).setScale(2, HALF_UP)`, then added to the unrounded `Double` balance |
| R-8 | The list is updated in place, in order |

**Boundary cases for characterization tests** (both sides of every limit)

| Plan | Days | Expected interest | Rule |
|------|------|-------------------|------|
| basic | 29 | none | R-1 |
| basic | 30 | none | R-1 |
| basic | 31 | 1% / 12 | R-1, R-2 |
| student | 30 | none | R-1 |
| student | 31 | 3% / 12 | R-3 |
| student | 364 | 3% / 12 | R-3 |
| student | 365 | 3% / 12 | R-3 (see OQ-6) |
| student | 366 | none | R-3 |
| premium | 31 | none | R-4 (past the 30-day rule, not yet past 45) |
| premium | 44 | none | R-4 |
| premium | 45 | none | R-4 |
| premium | 46 | 5% / 12 | R-4 |
| unknown plan (`"gold"`) | 100 | none | R-5 |
| wrong case (`"Basic"`) | 100 | none | R-6 |

- **AC-4.1:** Characterization tests that cover every row above pass **before** any refactoring (CLAUDE.md, working agreement).
- **AC-4.2:** The same tests pass unchanged after refactoring.

---

## Non-functional requirements

| ID | Requirement | Acceptance |
|----|-------------|------------|
| NFR-1 | No breaking change to `TimeDeposit`, or to the signature or behavior of `updateBalance` | Public API unchanged; FR-4 tests green |
| NFR-2 | Interest logic is extensible per plan type (Open/Closed) | A new plan can be added without editing existing plan logic |
| NFR-3 | Hexagonal architecture | The domain has no Spring imports. The service has no JPA, JDBC or web types. Dependencies point inward |
| NFR-4 | Exactly two API endpoints | The OpenAPI contract and the registered controller mappings match, with exactly FR-1 and FR-2 |
| NFR-5 | OpenAPI / Swagger contract | Swagger UI serves the committed contract and can call both endpoints |
| NFR-6 | Testcontainers for integration tests | The end-to-end, concurrency and performance suites run against PostgreSQL in a container; repository tests use H2 |
| NFR-7 | TDD and atomic commits | Test-first per the working agreement; one logical change per commit |
| NFR-8 | Java 21 (the assignment asks for 17 or newer), Maven | Builds with `mvn verify` |
| NFR-9 | SOLID and clean code, without over-engineering | No required review fix open (`review-rules.md`). Every abstraction has a stated reason |
| NFR-10 | Scales to millions of deposits and withdrawals, without over-engineering | Memory stays flat regardless of table size (chunked update, paginated GET); batch writes; no N+1; the opt-in 1M-deposit test passes, and its time is recorded ([`002-scalability.md`](002-scalability.md)) |
| NFR-11 | Safe under concurrent requests (multi-threaded server, multiple instances) | Shared code is stateless; two concurrent POSTs give exactly two months of interest with no lost update; a failed run changes nothing |

---

## Deliverables

| ID | Deliverable | Source |
|----|-------------|--------|
| D-1 | Instructions for calling both endpoints through Swagger | README, Submission |
| D-2 | AI-assisted development write-up: tools, setup, rules, prompts, agent configuration, and which parts were AI-assisted and why | README, requirement 6 |
| D-3 | A documentation file written after the planning phase | CLAUDE.md, working agreement |
| D-4 | Work split into subtasks, each reviewed by a human, with an audit file per subtask | CLAUDE.md, working agreement |
| D-5 | A final audit combining all subtask audits | CLAUDE.md, working agreement |
| D-6 | A public fork of the repo, emailed to Ikigai within 48 hours, with no PR or branch on ikigai-digital | README, Guidelines; challenge email |
| D-7 | A written list of assumptions and deviations (OQ-2 to OQ-7) in the submission | Challenge email, README |
| D-8 | A "Scaling" README section: how the solution handles millions of rows, the measured 1M result, and the next steps ([`002-scalability.md`](002-scalability.md)) | User; expected interviewer question |

## Out of scope

- Handling invalid input and exceptions (the README says it isn't required).
- Parallel update workers, resumable runs and async jobs. These are documented as next steps in [`002-scalability.md`](002-scalability.md), not built.
- Any endpoint beyond FR-1 and FR-2.
- The C#, Kotlin, Python and TypeScript variants in the repo root.

## Open questions and assumptions

| ID | Question | Current assumption |
|----|----------|--------------------|
| OQ-1 | Which database? | **Resolved:** PostgreSQL at runtime, H2 for repository tests, Testcontainers PostgreSQL for the end-to-end suites ([`001-database.md`](001-database.md)) |
| OQ-2 | Should FR-1 subtract or otherwise account for withdrawals? | No. `updateBalance` ignores withdrawals, and NFR-1 forbids changing its behavior |
| OQ-3 | HTTP method and path for each endpoint | `GET /time-deposits` and `POST /time-deposits/balance-updates` (see the plan's A-1 and A-2) |
| OQ-4 | The original note said "please also take into consideration" and then stopped | Unknown; waiting for the user |
| OQ-5 | `TimeDeposit.balance` is a `Double` but the column is Decimal | Convert in the repository implementation; keep `Double` in `TimeDeposit` (NFR-1) |
| OQ-6 | The README says student plans get "no interest after 1 year", but the code pays interest through day 365 | Keep the code's behavior (the README says `updateBalance` "is functioning correctly"); record it in the code analysis |
| OQ-7 | The README says GET returns "all" deposits; at millions of rows that has to be paginated | Keyset pagination with `Link` headers; document it as a deviation |

### Questions for the interviewer

The tips say to ask before assuming. Send OQ-2, OQ-6 and OQ-7 before or early in implementation, and update this table with the answers.
