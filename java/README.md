# XA Bank Time Deposit (Java)

A Spring Boot service with two endpoints over PostgreSQL: one adds a month of interest to every time deposit, the other lists the deposits with their withdrawals. The assignment is in [`../README.md`](../README.md).

## Run it

Needs JDK 21 or newer (the assignment asks for 17 or newer), Maven 3.9 and Docker. From this `java/` folder:

```bash
docker compose up -d --wait                          # PostgreSQL on localhost:5433
mvn spring-boot:run -Dspring-boot.run.profiles=local # application on localhost:8080, with sample data
```

If port 5433 is taken, prefix both commands with `DB_PORT=5440`. `docker compose down` stops the database, and the next start is empty; add `-v` to also delete the old volume.

## Try it in Swagger

Open <http://localhost:8080/swagger-ui/index.html>, expand an operation, press **Try it out**, then **Execute**.

1. `GET /time-deposits` lists six sample deposits.
2. `POST /time-deposits/balance-updates` answers `{"updatedCount": 6}`.
3. `GET /time-deposits` again: three balances have grown.

| Deposit | Plan, days | Before | After one update |
|---------|------------|--------|------------------|
| 1 | basic, 45 | 10000.00 | 10008.33 |
| 2 | student, 200 | 5000.00 | 5012.50 |
| 3 | student, 400 | 5000.00 | 5000.00 (more than a year) |
| 4 | premium, 40 | 20000.00 | 20000.00 (not past 45 days) |
| 5 | premium, 100 | 20000.00 | 20083.33 |
| 6 | basic, 20 | 1000.00 | 1000.00 (first 30 days) |

The same with `curl`:

```bash
curl -i 'http://localhost:8080/time-deposits?limit=2'
curl -X POST http://localhost:8080/time-deposits/balance-updates
```

## API

The contract is [`openapi.yaml`](src/main/resources/static/openapi.yaml), served at `/openapi.yaml`.

| Endpoint | Behavior |
|----------|----------|
| `GET /time-deposits?afterId=&limit=` | Deposits ordered by id. `limit` defaults to 100, at most 1000. A full page has a `Link: <…>; rel="next"` header |
| `POST /time-deposits/balance-updates` | Adds one month of interest to every deposit, in one transaction. Returns `{"updatedCount": n}` |

These are the only two API endpoints. Swagger UI, `/v3/api-docs` and Spring's `/error` are framework routes. `/v3/api-docs` is a description generated from the code; `/openapi.yaml` is the contract.

## Tests

```bash
mvn test                  # unit and H2 tests, no Docker needed
mvn verify                # also end-to-end and concurrency tests on PostgreSQL (Docker)
mvn verify -Pperformance  # also 1,000,000 deposits with a 200 MB heap, about 1 minute
```

The end-to-end tests are skipped, not failed, without Docker, so check the skipped count. The 1,000,000-deposit test is also skipped when the heap isn't limited, for example when run from an IDE. `mvn verify` writes a coverage report to `target/site/jacoco/`.

## Design

```
controller → service → TimeDepositRepository (interface) ← TimeDepositRepositoryDao → PostgreSQL
                 └→ TimeDepositCalculator → InterestPolicy (basic, student, premium)
```

- **`TimeDeposit` is unchanged**, and `updateBalance` keeps its signature and results. Tests written before the refactoring pin its behavior.
- **A new plan** is a new `InterestPolicy` class plus one line in the calculator's constructor.
- **Dependencies point inward**.
- **JPA reads pages; plain JDBC updates**, so that a full update builds up no persistence context.
- **Only the README's two tables**, created by Flyway (which adds its own history table).

## Scaling and concurrency

- **Flat memory:** the update handles 1,000 deposits at a time (`timedeposit.update.chunk-size`), each chunk saved as one batch. Lists are paged by id, with two queries per page.
- **Measured:** 1,000,000 deposits updated in about 12 s (11.7 to 13.3 s across runs) with a peak heap of about 80 MB (limit 200 MB), on one developer machine with PostgreSQL in Docker. Loading everything at once runs out of memory under the same limit.
- **All or nothing:** a failed update changes no balance.
- **Two updates at once:** the second waits on row locks and then adds its own month. Nothing is lost.

Accepted limits: one long transaction for very large tables; each waiting update holds a database connection, so about ten overlapping updates would starve reads. Next steps, if needed: parallel partitions with progress tracking, or an asynchronous job.

## Assumptions and deviations

- **"Get all" is paged**, because millions of deposits don't fit in one response. Follow the `Link` headers to read them all.
- **The update answers with a count**, not the updated deposits.
- **Each update adds another month.** The schema records no date of the last update, so a retry after a lost response applies interest twice.
- **Withdrawals don't affect interest**, as in the original calculation.
- **Student plans still earn on day 365** (they stop at day 366). The assignment says "no interest after 1 year", and also that the existing calculation is correct; the existing behavior is kept.
- **Percentages are annual**, paid monthly (rate / 12).
- **Money:** `TimeDeposit.balance` stays a `Double`. Interest is rounded to cents as the original code does, so some exact half-cents round down. Balances are stored as `NUMERIC(19,2)`. Balances of 10,000,000 or more appear in JSON in scientific notation.
- **Each deposit has few withdrawals:** a page limits deposits, not withdrawals.
- **No authentication**, and invalid input is not handled (for example `limit=0` gives an error 500).

## AI-assisted development

**Tools:** Claude Code (CLI) with Claude Opus 5.5 for the initial analysis and planning, and Claude Sonnet 5.5 for implementation and review.

**Setup, in this folder:**

| What | Where |
|------|-------|
| Project instructions and rules | [`CLAUDE.md`](CLAUDE.md) |
| Requirements, decisions, plan | `.claude/docs/`, `.claude/plans/` |
| Three review agents (code, tests, architecture) | `.claude/agents/`, rules in `.claude/docs/review-rules.md` |
| Skills: break code to prove a test fails, run H2 tests on PostgreSQL, check invariants | `.claude/skills/` |

**Workflow:** requirements and code analysis, then small subtasks. Subtasks with code were test-first (or, for existing behavior, shown to fail when the behavior was broken), apart from small configuration lines. All but the code analysis had an agent review, and the author approved each before the next began, except the last two (cleanup, and this README), which were run and reviewed together. Not every agent review reached the score first required (9.5 of 10), some fixes were not reviewed again, and a few approvals came before the reviews finished. The review rules were later simplified.

**Instructions the author gave**, in short: use PostgreSQL with H2 for tests; make it scale to millions of records and safe under concurrency; avoid over-engineering and poor tests; a human reviews every subtask.

**What was AI-assisted:** the production code, tests, SQL, API contract and documentation were generated by the AI. The author set the direction and constraints, chose between the options offered, approved subtasks, renamed the storage class to `TimeDepositRepositoryDao` and made the commits, apart from AI-made commits marked `Co-Authored-By`.

**Why:** to move quickly within the time limit while keeping a safety net of tests and reviews.
