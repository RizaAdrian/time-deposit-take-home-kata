# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository context

The Java variant of the "XA Bank Time Deposit" refactoring kata. The repo root (`../`) holds the same starter code in other languages; only `java/` is worked on. The assignment is `../README.md` and wins over everything here. Requirement IDs and acceptance criteria are in `.claude/docs/requirements.md`; the plan is in `.claude/plans/`.

The assigners' warning: most candidates fail on poor tests, no scalable solution, or over-engineering.

## Commands

Spring Boot 4.2 / Maven, compiled with `--release 21`. Run from `java/`:

```bash
mvn compile                                   # build
mvn test                                      # unit tests (*Test), no Docker needed
mvn verify                                    # also integration tests (*IT); they need Docker
mvn test -Dtest=TimeDepositCalculatorTest     # one test class
mvn test -Dtest=TimeDepositCalculatorTest#onlyTheInterestIsRoundedNotTheBalance   # one test method
mvn verify -Dit.test=ConcurrencyIT            # one integration test class (unit tests still run)
mvn verify -Pperformance                      # also the 1M-deposit test (200 MB heap, about 1 min)
```

JUnit 6 and AssertJ. No linter. To run it: `docker compose up -d --wait`, then `mvn spring-boot:run -Dspring-boot.run.profiles=local` (see `README.md`).

## Architecture

Dependencies point inward: `controller` → `service` → `repository` interface ← its implementation. Packages are under `src/main/java/org/ikigaidigital/`.

- `TimeDeposit`, `TimeDepositCalculator`: the shared classes. `domain/interest/` has one `InterestPolicy` per plan; the first that applies wins. A new plan is a new class plus one line in the calculator's no-argument constructor.
- `service/TimeDepositService`: `getPage` (default 100, maximum 1000) and `updateAllBalances` (one READ_COMMITTED transaction, chunk by chunk, `timedeposit.update.chunk-size` default 1000).
- `repository/`: `TimeDepositRepository` (domain types only). Pages are read with JPA (`entity/`); chunks are locked and balances batch-saved with plain JDBC.
- `controller/`: the only two endpoints. The hand-written `src/main/resources/static/openapi.yaml` is the contract, shown by Swagger UI; there is no code generator.
- `Application` creates the calculator bean, so the domain has no Spring annotations.
- `src/main/resources/db/local/` is sample data, applied only under the `local` profile.
- `src/main/resources/db/migration/`: the Flyway schema. Names are quoted camelCase, so SQL must quote them.

H2 (PostgreSQL mode) backs repository tests; PostgreSQL in Testcontainers backs the end-to-end tests in `e2e/`.

## Rules that must not be broken

- `TimeDeposit` has no breaking changes. `updateBalance(List<TimeDeposit>)` keeps its signature and behavior.
- That behavior: nothing while `days <= 30`; basic 1%/12; student 3%/12 while `days < 366`; premium 5%/12 once `days > 45`; plan names are case-sensitive and unknown ones earn 0. Only the interest is rounded, as `new BigDecimal(double).setScale(2, HALF_UP)`, with `balance * rate / 12` in `double`. The characterization tests' expected values never change.
- Exactly two API endpoints.
- Only the README's two tables.
- Invalid-input and error handling are not required.
- No class, table or library without a stated reason.

## Working agreement

- Split work into subtasks. Document the plan before implementing it.
- Test first. For tests of behavior that already exists, show instead that breaking the behavior makes them fail.
- Run `mvn verify` before and after a change. A change that breaks existing tests is wrong.
- A human reviews every subtask before the next one starts. Agent review follows `.claude/docs/review-rules.md`.
- After each subtask write a short audit in `.claude/docs/audits/`; when all are done, combine them into `FINAL.md`.
- Every agent uses the Sonnet model: set `model: sonnet` in each file in `.claude/agents/`, and pass it when starting any other agent.
- Commit or push only when asked.
- State assumptions in code comments, explaining why rather than what.
- Follow Java naming conventions. The README's table and column names override any database naming habit.

## Lessons from this project

- Seed test ids with gaps, so that a row count can't pass for an id.
- H2 returns rows in id order without `ORDER BY`: only PostgreSQL shows a missing sort.
- Binding a raw `double` to `NUMERIC` loses digits on PostgreSQL but not on H2: keep the explicit 2-decimal conversion.
- Check that a new test fails when the thing it protects is removed.
