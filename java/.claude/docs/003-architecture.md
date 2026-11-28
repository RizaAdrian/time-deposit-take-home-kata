# 003: Architecture

**Subtask:** ST-01. **Status:** approved (2026-11-28).
**Builds on:** [`001-database.md`](001-database.md), [`002-scalability.md`](002-scalability.md), [`004-code-analysis.md`](004-code-analysis.md). The work breakdown is in [`../plans/001-implementation.md`](../plans/001-implementation.md).

This describes the **target** design. So far `TimeDeposit`, `TimeDepositCalculator`, `domain.interest`, `domain.model`, `service`, `controller`, `Application`, the schema migration, `entity` and `repository` exist.

## Overview

One Spring Boot application with two REST endpoints over PostgreSQL. The packages use familiar Spring names and follow the hexagonal rule: dependencies point inward, and business logic doesn't depend on persistence or the web.

```
HTTP ─▶ controller ─▶ service ─▶ TimeDepositRepository (interface) ◀─ JpaTimeDepositRepository ─▶ PostgreSQL
                         │
                         └─▶ TimeDepositCalculator ─▶ InterestPolicy (basic, student, premium)
```

## Packages (under `org.ikigaidigital`)

| Package / class | Contents | Hexagonal role | May depend on |
|-----------------|----------|----------------|---------------|
| `TimeDeposit`, `TimeDepositCalculator` | The existing shared classes, kept where they are | Domain core | The domain core |
| `domain.interest` | `InterestPolicy` and one class per plan | Domain core | The domain core |
| `domain.model` | `Withdrawal`, `TimeDepositDetails`, `TimeDepositPage` (records) | Domain core | The domain core |
| `service` | `TimeDepositService` | Use cases | Domain core, the repository interface, `@Service`, `@Transactional`, `@Value` |
| `repository.TimeDepositRepository` | Interface: `findPage`, `lockChunkAfter`, `saveBalances` | Outbound port | Domain core |
| Other `repository` classes, `entity` | JPA entities, Spring Data repositories, `JpaTimeDepositRepository` | Persistence adapter | The port, domain core, JPA, JDBC, Spring |
| `controller` | `TimeDepositController`, `TimeDepositDtoMapper`, the response records | Web adapter | `service`, domain core, Spring web |
| `Application` | Main class and the `@Bean` that creates `TimeDepositCalculator` | Wiring | Anything |

The root package and `domain.*` depend on each other. This package cycle comes from keeping the two shared classes where they are.

**Dependency rules, checked by an ArchUnit test (ST-12).** ArchUnit checks type references, so it also catches references inside one package, which need no `import`.

- **Persistence** means `jakarta.persistence`, `org.hibernate`, `org.springframework.data`, `org.springframework.jdbc`, `org.springframework.orm`, `java.sql` and `javax.sql`.
- **Web** means `org.springframework.web`, `org.springframework.http` and `jakarta.servlet`.

| Code | Must not depend on |
|------|--------------------|
| Domain core | Spring, persistence, web, `service`, `repository`, `entity`, `controller` |
| `repository.TimeDepositRepository` | Persistence, web, `entity`, `service`, `controller`, any other `repository` type |
| `service` | Persistence, web, `entity`, `controller`, any `repository` type except `TimeDepositRepository` |
| `controller` | Persistence, `repository`, `entity` |
| Other `repository` classes, `entity` | `service`, `controller`, web |

**Policies:** each holds its own day limits, including the 30-day rule. The calculator uses the first policy that applies; if none does, the interest is 0.

**Wiring:** the calculator is a domain class, so it has no Spring annotation. `Application` creates it with its no-argument constructor, which holds the default list of policies. A separate `config` package isn't needed for one bean.

**Persistence:** Flyway creates `"timeDeposits"` and `"withdrawals"` with quoted camelCase names, and an index on `"withdrawals"("timeDepositId")`.

## Why each piece exists

| Piece | Reason |
|-------|--------|
| `InterestPolicy` | The README asks for an extensible design. A new plan is a new class plus one line in the default list in the calculator's no-argument constructor. Existing plans' rules don't change |
| Repository interface | Keeps JPA and JDBC out of the service; lets service tests use an in-memory fake |
| JPA for reads, JDBC for writes | Entities are simple for a page of rows. A full update through a Hibernate session would grow memory with every row |
| `TimeDepositPage` | Carries the effective limit and next id from the service, which applies the cap, to the controller, which builds the `Link` |
| `TimeDepositDtoMapper` | Keeps the response format out of the domain and the controller methods short |
| `TimeDepositDetails` | `TimeDeposit` can't gain a withdrawals field without changing the shared class |
| One service, no service interface | Two small use cases, one implementation |

**Left out on purpose:** a custom thread pool, progress or lock tables, async jobs, Spring Batch, an OpenAPI code generator. [`002-scalability.md`](002-scalability.md) lists when each would be worth adding.

## Endpoints

The contract is a hand-written `openapi.yaml`, shown in Swagger UI (ST-09).

### `GET /time-deposits?afterId={id}&limit={n}` (A-1)
- Returns `200` with a JSON array ordered by `id`:
  `{ id, planType, balance, days, withdrawals: [{ id, amount, date }] }`
- `limit` defaults to 100, with a maximum of 1000. `afterId` defaults to the start.
- The **service** applies the default and the cap. `getPage` returns a `TimeDepositPage(items, limit, nextAfterId)`, where `limit` is the effective one and `nextAfterId` is set only when `items.size() == limit`.
- When `nextAfterId` is set, the controller adds `Link: <…?afterId=<nextAfterId>&limit=<effective limit>>; rel="next"`. So `limit=5000` returns 1000 items and still links onward.
- When the total is an exact multiple of the limit, the last link leads to an empty page with no `Link`.
- Two SQL statements per page: the deposits, then their withdrawals. An empty page skips the second.
- **Known limit (A-9):** `limit` bounds deposits, not withdrawals. We assume each deposit has few withdrawals.

### `POST /time-deposits/balance-updates` (A-2)
- Adds one month of interest to every deposit and returns `200` with `{ "updatedCount": n }`.
- Not idempotent: each call adds another month (code analysis, I-7). If a client times out, the server may still commit, so a retry adds a second month.

## The update flow

```
BEGIN                                   (one transaction, isolation set to READ_COMMITTED)
  lastId = 0                            (ids are positive)
  repeat:
    chunk = SELECT … WHERE id > lastId ORDER BY id LIMIT 1000 FOR UPDATE
    stop if chunk is empty
    calculator.updateBalance(chunk)     (unchanged signature)
    batch UPDATE balances               (rounded to 2 decimals here only)
    lastId = last id of the chunk
COMMIT
```

- **Failure:** the transaction rolls back, so no balance changes.
- **Concurrency:** a second update waits on the first locked row, then reads the committed balances. This needs READ COMMITTED, so `@Transactional` sets it explicitly.
- **GETs during an update:** row locks don't block them. A client paging while an update commits can see old balances on early pages and new ones on later pages.
- **Known limit:** each waiting POST holds a pooled connection. With HikariCP's default of 10, ten overlapping POSTs leave none for GETs, which then wait and can time out. Accepted for a monthly batch; no run lock or second pool.

## Test strategy

| Test | Proves | Database | Subtask |
|------|--------|----------|---------|
| `updateBalance` characterization tests | Behavior unchanged (FR-4, NFR-1) | none | ST-02 |
| Extensibility test | A new plan plugs in (NFR-2) | none | ST-03 |
| Context loads | The application wires up | H2 | ST-04 |
| Half-cent rounding case | `double` arithmetic is preserved | none | ST-02 |
| Schema and repository tests | Table names, pagination, no N+1, one batch per chunk (NFR-10) | H2, PostgreSQL mode | ST-05 to ST-07 |
| Service tests (in-memory fake) | Chunk sizes, so memory stays flat (NFR-10); limit default and cap | none | ST-08 |
| Contract and Swagger UI tests | Two operations in `openapi.yaml`; Swagger UI serves it (NFR-5) | none (YAML parse); H2 (Swagger UI over HTTP) | ST-09 |
| End to end, E2E-1 to E2E-7 | Both endpoints over HTTP | PostgreSQL (Testcontainers) | ST-10 |
| Mappings equal the contract | Exactly two endpoints (NFR-4) | H2, so it runs without Docker | ST-10 |
| C-1, C-2 | No lost update; a failed run changes nothing (NFR-11) | PostgreSQL | ST-11 |
| P-1, opt-in | 1,000,000 deposits under a fixed small heap (NFR-10) | PostgreSQL | ST-11 |
| Dependency rules | The table above (NFR-3) | none | ST-12 |

**C-1 must force the two runs to overlap**, or it would pass without any locking. A test-only `InterestPolicy` pauses the first run inside its transaction until PostgreSQL shows the second one waiting on a lock. The evidence that the test works is that it **fails when `FOR UPDATE` is removed**.

Tests assert outcomes, cover both sides of each boundary, and don't repeat each other. Coverage is reported and reviewed.

## Assumptions

The list, A-1 to A-9 with reasons, is in the plan. Each also gets a code comment where it applies.

## To verify during implementation

| Item | Subtask |
|------|---------|
| ~~H2 accepts `ORDER BY … LIMIT … FOR UPDATE`~~ Verified in ST-07: it does | ST-07 |
| ~~springdoc can show Swagger UI for the hand-written `openapi.yaml`~~ Verified in ST-09. Its own routes stay exposed: `/swagger-ui*`, `/webjars/swagger-ui/**`, `/v3/api-docs*` (its generated description) and `/v3/api-docs/swagger-config`. Disabling the api-docs also removes Swagger UI | ST-09 |
