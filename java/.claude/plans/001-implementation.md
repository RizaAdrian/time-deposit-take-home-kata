# 001: Implementation plan

**Status:** Approved 2026-11-28 (revision 4, lean). ST-00 and ST-01 approved, including the criteria strengthened in review. ST-02 approved; ST-03 approved; ST-04 approved; ST-05 approved; ST-06 approved; ST-07 approved; ST-08 approved; ST-09 approved; ST-10 approved; ST-11 approved; ST-12 partly done; ST-13 in progress.
**Covers:** every FR, NFR and deliverable in [`../docs/requirements.md`](../docs/requirements.md)
**Decisions it builds on:** [`../docs/001-database.md`](../docs/001-database.md) and [`../docs/002-scalability.md`](../docs/002-scalability.md)

## Goal

Turn the kata into a Spring Boot service with exactly two REST endpoints, backed by PostgreSQL.
- It uses familiar Spring layers while keeping the hexagonal dependency rule.
- It scales to millions of deposits with a chunked update and a paginated GET.
- It is safe under concurrent requests.
- `TimeDeposit` and `TimeDepositCalculator.updateBalance` keep working exactly as they do today.

**The bar, from the assigners:** *"Most people fail the test due to poor tests, not having a scalable solution or over engineering."* Every subtask is judged on those three points:
- **Tests:** behavior-focused, covering both sides of each boundary, and not redundant.
- **Scale:** memory stays flat at any table size.
- **Simplicity:** no class or table without a stated reason; bigger-scale ideas are documented, not built.

## Workflow for every subtask

These steps come from the working agreement in `CLAUDE.md` and the interviewer's tips. The review step was simplified on 2026-11-29; ST-00 to ST-11 were reviewed under the earlier rule (an average of at least 9.5), which several did not reach, as their audits record.

1. **Pre-checks:** `mvn verify` passes.
2. **RED:** write the failing test first, with a descriptive name and an outcome-based assertion, and confirm it fails for the right reason.
3. **GREEN:** write the minimum code to make it pass.
4. **REFACTOR:** clean up while the tests stay green.
5. **Post-checks:** run the relevant tests after each small step and `mvn verify` at the end. No existing test may change its expectations.
6. **Assumptions in code:** every assumption the subtask relies on (A-1 to A-9) gets a short code comment where it applies, with its ID. The README requires assumptions to be justified in code comments.
7. **Review:** read every line, including AI-generated code and tests. Then agent review as `.claude/docs/review-rules.md` describes, then **human review**.
8. **Audit:** write `.claude/docs/audits/ST-NN.md`, covering:
   - what changed and why;
   - **which parts were AI-generated, which were written or changed by hand, and why** (this feeds the README requirement 6 summary);
   - the tests added;
   - the check results, with test run and skipped counts (the PostgreSQL tests are skipped without Docker);
   - each reviewer's score and open points;
   - any deviations.
9. **Commit:** one atomic commit per subtask, made only after the human approves. Nothing is committed or pushed without explicit approval.

**Current instruction (user, 2026-11-28):** commit nothing for now. Keep all work uncommitted, with no branches or pull requests, until the user says otherwise. Each subtask still waits for human review before the next one starts.

---

## Target architecture

```
org.ikigaidigital
├── TimeDeposit                      (unchanged, shared)
├── TimeDepositCalculator            (same signature; delegates to policies; stateless, thread-safe)
├── domain
│   ├── interest
│   │   ├── InterestPolicy           (strategy: appliesTo(deposit), monthlyInterest(deposit))
│   │   ├── BasicInterestPolicy
│   │   ├── StudentInterestPolicy
│   │   └── PremiumInterestPolicy
│   └── model
│       ├── Withdrawal               (record)
│       ├── TimeDepositPage          (record: items, effective limit, nextAfterId)
│       └── TimeDepositDetails       (record: deposit + withdrawals, for GET)
├── service
│   └── TimeDepositService           (getPage(afterId, limit); updateAllBalances(), chunked, @Transactional)
├── repository
│   ├── TimeDepositRepository        (interface, domain types: findPage, lockChunkAfter, saveBalances)
│   ├── TimeDepositRepositoryDao     (implements it: JPA for reads, JDBC batch for writes)
│   ├── TimeDepositEntityRepository  (Spring Data)
│   └── WithdrawalEntityRepository   (Spring Data)
├── entity
│   ├── TimeDepositEntity            (@Entity, maps to "timeDeposits")
│   └── WithdrawalEntity             (@Entity, maps to "withdrawals")
├── Application                  (main class; @Bean for the calculator)
└── controller
    ├── TimeDepositController        (hand-written; matches openapi.yaml)
    └── TimeDepositDtoMapper         (domain → response DTOs)
```

| Layer | Hexagonal role | Allowed to depend on |
|-------|----------------|----------------------|
| `domain` (and the calculator) | Domain core | Nothing (no Spring) |
| `service` | Application core (the use cases) | `domain`, `TimeDepositRepository`, and Spring's `@Service`, `@Transactional` and `@Value`. **No** JPA, JDBC or web types |
| `repository.TimeDepositRepository` | Outbound port | `domain` |
| `repository` implementations, `entity` | Outbound (persistence) adapter | The port, `domain`, JPA and JDBC |
| `controller` | Inbound (web) adapter | `service`, `domain` |

**Why each non-obvious piece exists, and what was left out**
- **`InterestPolicy`:** NFR-2. A new plan is a new class plus one line in the calculator's default list; existing rules don't change.
- **`TimeDepositRepository` interface:** it keeps JPA and JDBC out of the service, and lets the service tests use an in-memory fake instead of mocks.
- **JDBC for writes, JPA for reads:** at millions of rows, entities in a Hibernate session use too much memory, while JDBC batches stay flat. The entities stay for the simple, paginated read side.
- **One service, no interfaces in front of it:** two small use cases and one implementation. More classes would add nothing.
- **Review agents in `.claude/agents/`:** agent review supports the human review, and README requirement 6 requires the agent configuration to be included and reproducible.
- **Left out on purpose:** a custom thread pool, progress or lock tables, async jobs, Spring Batch and an OpenAPI code generator. Each is listed as a "next step" in `002-scalability.md`, with its reason.

---

## Test strategy

These tests follow the interviewer's tips:
- test behavior and outcomes, not interactions;
- use in-memory fakes, not heavy mocking;
- test both sides of each boundary;
- avoid redundant tests;
- use coverage as a guide only.

| Level | What it proves | Database | Maven |
|-------|----------------|----------|-------|
| Unit | Interest rules, calculator, the service's chunking (with a fake repository) | none | `*Test`, surefire |
| Repository | Mappings, schema, pagination, batching, no N+1 | H2 (PostgreSQL mode) | `*Test`, surefire |
| End to end | Both endpoints over HTTP against the real database | PostgreSQL in Testcontainers | `*IT`, failsafe |
| Concurrency | Two concurrent POSTs; no lost update | PostgreSQL in Testcontainers | `*IT`, failsafe |
| Performance (opt-in) | 1M deposits, with flat memory | PostgreSQL in Testcontainers | `*IT` with `@Tag("performance")`, run with `-Pperformance` |

There are no separate controller tests: the end-to-end tests cover the HTTP layer. The PostgreSQL tests are marked `@Testcontainers(disabledWithoutDocker = true)`, so they're skipped, not failed, when Docker isn't running.

### End-to-end scenarios (PostgreSQL)

| ID | Scenario | Checks |
|----|----------|--------|
| E2E-1 | GET deposits with zero and with several withdrawals | `200`; exactly `id`, `planType`, `balance`, `days`, `withdrawals[{id, amount, date}]`; an empty list where a deposit has none; withdrawals in `id` order, inserted out of order (AC-2.1, AC-2.2) |
| E2E-2 | GET pagination | Following `Link rel="next"` returns every deposit exactly once, in `id` order; the last page has no `next` link; totals of limit − 1, limit and limit + 1; `limit=5000` over 1001 rows returns 1000 and still links onward (AC-2.3) |
| E2E-3 | POST across every FR-4 boundary row | `200` with `updatedCount` equal to the number of rows. Every stored balance equals calling `updateBalance` on the same input, rounded HALF_UP to 2 decimals (AC-1.2, AC-1.4) |
| E2E-4 | POST twice | Two months of interest, the second applied on the new balance |
| E2E-5 | POST leaves other data unchanged | `planType`, `days` and the withdrawals are unchanged (OQ-2) |
| E2E-6 | Empty database | GET returns `[]` with no `next` link; POST returns `updatedCount: 0` |
| E2E-7 | Stored precision | `"balance"` is stored with scale 2 and the expected value (OQ-5); include a balance over 15 significant digits, which only PostgreSQL would lose without the conversion |
| C-1 | Two overlapping POSTs: the first is paused inside its transaction until the second waits on a lock | Both return `200`; each balance has exactly two months of interest; fails without `FOR UPDATE` (NFR-11) |
| C-2 | A run fails partway: a test-only `InterestPolicy` throws on a chosen id that sits in the second chunk | POST returns an error; **every** balance is unchanged, including the first chunk, which was already written, so the rollback is proven (AC-1.3, NFR-11); a following normal POST applies exactly one month |
| P-1 | Opt-in: 1,000,000 deposits seeded with `generate_series` | POST completes; one SQL aggregate checks every row was updated exactly once; elapsed time and peak heap are recorded for the README (NFR-10, D-8) |

### Test data and isolation

- **Fixtures:** small SQL files in `src/test/resources/fixtures/` with explicit IDs, loaded with `@Sql`.
- **Clean-up:** each test starts by truncating both tables and resetting the identity sequences, so tests don't depend on run order.

---

## Subtasks

### ST-00: Code analysis and questions for the interviewer
- **Change:** write `.claude/docs/004-code-analysis.md`. It records what's implemented, what's missing, whether the existing code meets the README, and each weakness with its severity, plus whether we fix it or keep it because of NFR-1. It must cover:
  - day 365 still earns student interest (OQ-6);
  - the 30-day rule's wording ("first 30 days" vs `> 30`);
  - money held as `Double`;
  - plan types as plain strings;
  - rates hard-coded in the logic;
  - `new BigDecimal(double)`;
  - an unknown plan silently earns 0;
  - the index-based loop with repeated `xs.get(i)`;
  - the placeholder test that asserts nothing;
  - loading everything into one list doesn't scale.
- **Also:** draft the email to the interviewer with OQ-2, OQ-6 and OQ-7. The human sends it.
- **AC:** the human approves the doc. No code changes.
- **Feedback point:** when the interviewer replies, update `requirements.md` and the assumptions table here **before the subtask the answer affects**. OQ-6 affects ST-02 and ST-03; OQ-7 affects ST-06 and ST-09; OQ-2 affects ST-08. Until then, the current assumptions stand.

### ST-01: Architecture doc (D-3)
- **Change:**
  - write `.claude/docs/003-architecture.md`. It covers the layer table, why each piece exists, what was left out, the test strategy, the endpoints (A-1, A-2) and a link to `002-scalability.md`;
  - create three review agents as Claude Code subagents: `.claude/agents/principal-reviewer.md`, `qa-reviewer.md` and `architect-reviewer.md`. Each has its review focus, the scoring rubric from §15.4, the interviewer's tips as a checklist, and a fixed output format (score, findings, required fixes). They're used in step 7 of every subtask, and they're part of the reproducible AI setup (README requirement 6).
- **AC:** the human approves the doc and the agent definitions; each agent can be run against a subtask diff. No production code changes.

### ST-02: Characterization tests for `updateBalance` (FR-4)
- **Change:** add `junit-jupiter-params` 5.9.0 (test scope) to `pom.xml`, then replace the placeholder with a parameterized test covering all 14 boundary rows in FR-4, with hard-coded expected values and exact equality, plus:
  - a multi-deposit list, updated in order;
  - the rounding (R-7), including the half-cent case: basic, 18.00, 100 days gives **18.01** (exact decimal math would give 18.02; code analysis I-1).
  - only the interest is rounded (R-7): basic, 1200.005, 100 days gives exactly **1201.005**, so rounding the whole balance would fail.
- **Naming:** test names describe the behavior, for example `premiumEarnsNoInterestUntilDay45`.
- **TDD note:** these tests pin down behavior that already exists, so they pass immediately. To prove each can fail, temporarily break its rule, watch it fail, then revert. Record this in the audit.
- **AC:** every FR-4 row is covered; production code is unchanged.

### ST-03: Extract interest strategies (NFR-1, NFR-2)
- **Change:**
  - Add `InterestPolicy` and one stateless implementation per plan, each with its rate as a named constant and its own day limits (including the 30-day rule). The calculator uses the first policy that applies; if none does, the interest is 0.
  - `TimeDepositCalculator` keeps its public no-argument constructor (which uses the default policies) and its `updateBalance` signature. It also gets a constructor that takes the policies, which it stores in an immutable list.
  - The rounding (R-7) and the "unknown plan earns 0 and is still reassigned" behavior (R-5) stay in the calculator, with exactly the same arithmetic.
- **RED:** **an extensibility test**: a calculator built with an extra test-only policy (for example `"gold"`, 2%) applies it, while the existing plans give the same results. This proves NFR-2. There are no per-policy boundary tests, because ST-02 already covers every boundary through the calculator.
- **Code comment:** the student policy's `days < 366` gets a comment explaining that day 365 still earns interest and why it's kept (A-7).
- **AC:** the ST-02 tests pass **without changes**; the extensibility test is green; the calculator has only `final`, immutable fields; `TimeDeposit` is untouched.

### ST-04: Spring Boot skeleton
- **Change:**
  - Add Spring Boot (the latest stable version that supports Java 17), plus Web, Data JPA, JDBC, Flyway, the PostgreSQL driver and H2 (test scope).
  - Set `maven.compiler.release=17`, replacing `source`/`target`. Your local JDK is 21, and only `release` stops Java 21 APIs from compiling (NFR-8).
  - If the chosen Spring Boot is 4.x, check its module changes (Flyway and test-slice modules, `flyway-database-postgresql`).
  - Add `maven-failsafe-plugin`, and a `performance` profile that includes `@Tag("performance")` tests.
  - Record the exact versions in `../tech-stack.md`. Update the Commands section of `CLAUDE.md` with `mvn verify`, `mvn verify -Dit.test=...` and `mvn verify -Pperformance`.
- **RED:** a context-loads test on H2.
- **AC:** `mvn verify` is green, including ST-02 and ST-03.

### ST-05: Schema migration (FR-3)
- **Change:** add `db/migration/V1__create_tables.sql`:
  - `"timeDeposits"` and `"withdrawals"`, with quoted identifiers and portable types;
  - ids use `GENERATED BY DEFAULT AS IDENTITY`;
  - a foreign key, and the index `"withdrawals_timeDepositId_idx"`.
- **RED:** an H2 test that reads the database's own metadata and checks the exact set of application tables (excluding Flyway's history), column names, types (including the precision and scale of `balance` and `amount`), nullability, both primary keys, the foreign key and the index.
- **AC:** the README's names match exactly; there are no other tables; there's no PostgreSQL-only syntax.

### ST-06: Repository, read side (FR-2)
- **Change:**
  - add the entities and the two Spring Data repositories;
  - add the `findPage(afterId, limit)` port method and its implementation;
  - the read takes two queries: the deposits page (keyset, ordered by `id`), then the withdrawals with `"timeDepositId" IN (:ids)`;
  - results are mapped to `TimeDepositDetails`.
- **RED:** a `@DataJpaTest` on H2. It checks:
  - the page contents and order;
  - that `afterId` works;
  - that a deposit with no withdrawals gets an empty list;
  - that an empty page skips the withdrawals query;
  - **that a page takes exactly 2 SQL statements** (counted with Hibernate statistics).
- **AC:** there's no N+1; the mappings validate against the Flyway schema (`ddl-auto=validate`); the port has no JPA imports.

### ST-07: Repository, write side (FR-1, NFR-10)
- **Change:** two JDBC methods, using `NamedParameterJdbcTemplate`:
  - **`lockChunkAfter(afterId, limit)`** runs `SELECT ... WHERE id > :afterId ORDER BY id LIMIT :limit FOR UPDATE` and maps each row directly to `TimeDeposit`.
  - **`saveBalances(list)`** runs one `batchUpdate`, converting each balance with `BigDecimal.valueOf(d).setScale(2, HALF_UP)`. A code comment explains why that's safe: balances start with two decimals and the interest is already rounded to two, so only floating-point noise is removed (OQ-5).
- **RED:** an H2 test. It checks the chunk contents and `afterId`, then saves, reloads and checks the values, and that `days` and `planType` are unchanged. It also wraps the data source with `datasource-proxy` (test scope) and checks that saving a chunk is **one batch execution** holding every row.
- **AC:** the tests are green; the batching test fails if the save is changed to one statement per row.

### ST-08: Service (FR-1, FR-2)
- **Change:** `TimeDepositService`, with two methods:
  - **`getPage(afterId, limit)`** applies the default limit (100) and the maximum (1000), and returns a `TimeDepositPage` with the effective limit and `nextAfterId`.
  - **`updateAllBalances()`** is `@Transactional(isolation = Isolation.READ_COMMITTED)`. It loops `lockChunkAfter` → `calculator.updateBalance(chunk)` → `saveBalances` until a chunk comes back empty, then returns `updatedCount`. The chunk size is a constructor parameter, default 1000, overridable in configuration.
- **RED:** unit tests with an **in-memory fake** `TimeDepositRepository` and the **real** calculator. They check:
  - with 10 deposits and `chunkSize=3`, every deposit is updated exactly once, and the fake records saved chunk sizes of **3, 3, 3, 1** and a largest requested limit of 3. This proves memory stays flat, and must fail if the chunk size is ignored;
  - an empty repository gives `0`;
  - the limit is defaulted and capped (1000 and 1001);
  - a total that is an exact multiple of the chunk size;
  - `nextAfterId` is set for a full page and empty otherwise, including when the requested limit exceeds 1000.

  All of these check returned or stored data, not which calls were made.
- **AC:** the tests are green; the service has no JPA, JDBC or web imports.

### ST-09: OpenAPI contract and Swagger UI (NFR-4, NFR-5)
- **Change:** a hand-written `src/main/resources/static/openapi.yaml` with exactly two operations:
  - `GET /time-deposits`, with `afterId`, `limit` and a `Link` response header;
  - `POST /time-deposits/balance-updates`, returning `200` with `{ updatedCount }`.

  Add springdoc Swagger UI, configured to serve that file.
- **RED:**
  - a test that parses the YAML and asserts exactly two operations, with the expected schemas;
  - an HTTP test that Swagger UI loads, its config points at `/openapi.yaml`, and the served file is the committed one (NFR-5). "Try it out" for both operations is checked by hand in ST-13.
- **AC:** the test is green; there's no code generator.

### ST-10: Controller, driven by the end-to-end tests (FR-1, FR-2)
- **Change:**
  - add the Testcontainers dependencies, a shared PostgreSQL base test (with a pinned `postgres` image tag and `@ServiceConnection`), and E2E-1 to E2E-7;
  - then add `TimeDepositController` and `TimeDepositDtoMapper` to make them pass.
- **RED:** E2E-1 to E2E-7 fail first, because no controller exists yet.
- **AC:**
  - E2E-1 to E2E-7 are green on PostgreSQL;
  - the controller contains only mapping;
  - a test compares the application's own registered mappings with `openapi.yaml` and finds them equal, which proves there are exactly two endpoints (NFR-4). Framework mappings (Spring's `/error`, Swagger UI and static resources) are excluded by package, and the README says so.

### ST-11: Concurrency and scale evidence (NFR-10, NFR-11)
- **Change:** C-1 (two concurrent POSTs), C-2 (a failed run rolls back) and P-1 (1M deposits, opt-in).
- **AC:**
  - C-1 and C-2 are green and deterministic. C-1 forces the overlap: a test-only `InterestPolicy` pauses the first run inside its transaction until PostgreSQL shows the second waiting on a lock (a bounded poll of `pg_stat_activity`);
  - C-1 or C-2 seeds deposits out of id order with several chunks, and checks each gets exactly one month per run: only PostgreSQL can show a chunk query that lost its `ORDER BY`;
  - C-1 uses a small chunk size and pauses the first run in its **second** chunk, so a real lost update can occur, and it **fails when `FOR UPDATE` is removed**, recorded in the audit;
  - C-2 puts its test-only policy before the default ones, has at least two chunks, and **fails when `@Transactional` is removed**;
  - P-1 passes in a forked JVM with a fixed small `-Xmx`, chosen so that a load-everything version fails under it (confirmed once and recorded);
  - P-1's elapsed time and peak heap are recorded in the audit, for the README.

### ST-12: Review: coverage, dependencies, dead code
- **Change:**
  - add JaCoCo in report-only mode; for each uncovered branch, add a test that catches a real defect, or record why none is needed;
  - ~~add an ArchUnit test for the dependency rules~~ added, then removed on 2026-11-29 at the author's request; the `check-invariants` skill checks the rules by hand;
  - remove dead code;
  - check that every assumption (A-1 to A-9) has its code comment;
  - read every file line by line;
  - run `mvn verify`, and `mvn verify -Pperformance` once.
- **AC:** nothing is left that can't be explained; no required review fix is open; everything is green.

### ST-13: README and final audit (D-1, D-2, D-5, D-7, D-8)
- **Change:**
  - add `docker-compose.yml` with PostgreSQL, and `V2__sample_data.sql`, applied only under a `local` profile;
  - write the README sections listed below;
  - write `.claude/docs/audits/FINAL.md`, mapping every requirement and scenario ID to its evidence.
- **README sections:**
  - that Swagger UI, `/v3/api-docs` and Spring's `/error` are framework routes, not API endpoints, and `/openapi.yaml` is the contract (deferred from ST-10);
  - how to run the app, and how to call both endpoints from Swagger UI, with examples;
  - **Scaling**: how millions of rows are handled, the P-1 numbers, the trade-offs, and the next steps from `002-scalability.md`;
  - assumptions and deviations (OQ-2 to OQ-7);
  - the AI-assisted development write-up: the tools, the setup (`CLAUDE.md` and `.claude/`), the rules and prompts, and which parts were AI-assisted and why.
- **AC:** a human can follow the README from a clean checkout, including "Try it out" on both operations in Swagger UI; every requirement ID is covered; README requirement 6 is fully addressed.
- **Submission (D-6):** once the human approves, push to the fork (`origin` is already `RizaAdrian/time-deposit-take-home-kata`). Make sure the repository is **public**, check the README renders on GitHub, and the human emails the link to Ikigai within the 48-hour window.

---

## Dependency order

```
ST-00 → ST-01 → ST-02 → ST-03 → ST-04 → ST-05 → ST-06 → ST-07 → ST-08 → ST-09 → ST-10 → ST-11 → ST-12 → ST-13
```

ST-02 and ST-03 must be done before any Spring work, so the calculator's behavior is locked in early.

---

## Assumptions for human review

| ID | Assumption | Why |
|----|------------|-----|
| A-1 (OQ-3, OQ-7) | `GET /time-deposits?afterId&limit` returns `200` with one page (default 100, maximum 1000) and a `Link rel="next"` header | A response with millions of rows can't fit in memory; keyset pagination stays fast at depth |
| A-2 (OQ-3) | `POST /time-deposits/balance-updates` returns `200` with `{ updatedCount }` | It isn't idempotent, so it's a `POST`. It returns a summary because the deposits could be millions of rows |
| A-3 (OQ-2) | The update ignores withdrawals | `updateBalance` ignores them, and NFR-1 forbids changing that |
| A-4 (OQ-5) | `Double` ↔ `NUMERIC(19,2)` is converted in the repository implementation | `TimeDeposit` must keep `Double` |
| A-5 | `id` values are assigned by the database (`GENERATED BY DEFAULT AS IDENTITY`) | It's portable across PostgreSQL and H2 |
| A-6 | The sample data is applied only under the `local` profile | It keeps the test databases clean and still makes the Swagger demo work |
| A-7 (OQ-6) | Day 365 keeps earning student interest | The README says `updateBalance` is correct; this is recorded in the code analysis and asked of the interviewer |
| A-8 | The update runs as one transaction, on one thread | All or nothing with no extra tables, and the database is the bottleneck anyway. Parallel workers are a documented next step |
| A-9 | Each deposit has few withdrawals | `limit` bounds the deposits on a page, not their withdrawals |

## Risks

| Risk | Mitigation |
|------|------------|
| H2 and PostgreSQL differ (quoting, locking) | Locking and end-to-end behavior are proven only on PostgreSQL; portable DDL only |
| The refactor changes rounding | The ST-02 tests are written first and never edited; E2E-3 checks against the calculator end to end |
| A long transaction on very large tables | Acceptable for a monthly batch (row locks don't block GETs; the pool limit is in `002-scalability.md`); measured in P-1; the upgrade path is documented |
| Interviewers push on scale | The README "Scaling" section has measured numbers and a costed next-steps table |
| Over-engineering creeps back in | ST-12 removes anything that can't be justified; any new class needs a stated reason in its audit |
| An extra endpoint creeps in | No Actuator; the ST-10 mapping test checks against `openapi.yaml` |
| H2 rejects `... LIMIT n FOR UPDATE` | Try it first in ST-07. If H2 doesn't accept it, run that one repository test on PostgreSQL (Testcontainers) rather than change the SQL |
| The 48-hour window | Rough time budget: ST-00 to ST-03 in 6h, ST-04 to ST-08 in 12h, ST-09 to ST-11 in 10h, ST-12 and ST-13 in 6h. That's about 34h, leaving a buffer for reviews. If time runs short, P-1 is the first to drop; the scaling design and its README section stay |

## Verification (whole plan)

- `mvn verify`: the unit and H2 tests run without Docker; the end-to-end and concurrency tests run, and pass, when Docker is up.
- `mvn verify -Pperformance`: 1M deposits update exactly once; the time is recorded in the README.
- `docker compose up` plus `mvn spring-boot:run -Dspring-boot.run.profiles=local`. Then, in Swagger UI, GET → update → GET shows interest applied according to FR-4; the `Link` header leads to the next page.
- `FINAL.md` maps every requirement and scenario ID to its evidence.
