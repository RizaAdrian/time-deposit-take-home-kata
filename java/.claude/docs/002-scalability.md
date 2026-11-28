# 002: Scalability and concurrency

**Status:** Accepted (2026-11-28, with ST-01), lean revision.
**Covers:** NFR-10 and NFR-11 in [`requirements.md`](requirements.md)

## Context

The assigners said: *"Most people fail the test due to poor tests, not having a scalable solution or over engineering."* So the solution has to handle millions of deposits **without** machinery the problem doesn't need. Every mechanism below fixes a named failure, and anything bigger is written down as a next step, not built.

## What breaks at millions of rows if we do nothing

| # | Failure | Cause |
|---|---------|-------|
| F-1 | Out of memory | Loading every deposit into one `List` for the update, or serializing them all into one GET response |
| F-2 | Very slow update | One database round trip per deposit |
| F-3 | Very slow GET | N+1 queries for withdrawals; no index on `withdrawals.timeDepositId` (PostgreSQL doesn't index foreign keys automatically) |
| F-4 | Lost updates | Two concurrent update requests read the same balance, and one overwrites the other |
| F-5 | Interest applied twice | A run fails halfway, and a retry re-applies interest to the deposits that were already updated |

## Decisions

### D-1: Chunked update in a single transaction (F-1, F-2, F-5)
- The service walks the table in **chunks of 1,000** using keyset pagination, in one transaction:
  1. `SELECT ... WHERE id > :lastId ORDER BY id LIMIT 1000 FOR UPDATE`;
  2. pass the chunk to the **unchanged** `TimeDepositCalculator.updateBalance(List<TimeDeposit>)`, whose signature already takes a list (NFR-1);
  3. write the new balances with **one JDBC batch statement**;
  4. move to the next chunk.
- **Memory stays flat** at any table size, because only one chunk is in memory at a time. Writes use plain JDBC, not JPA entities, so there's no Hibernate session growing with every row.
- **It's all or nothing.** The run commits once at the end. If it fails, everything rolls back, and a retry starts from a clean state. A failed run can never apply interest twice, so no progress-tracking tables are needed.

### D-2: Safe under concurrent requests (F-4, NFR-11)
- **Shared code is thread-safe.** The web server handles requests on many threads. `TimeDepositCalculator` and the `InterestPolicy` classes have no mutable state, so they're safe to share. Each `TimeDeposit` object belongs to a single request.
- **Concurrent POSTs serialize; they don't overwrite.** `FOR UPDATE` locks rows in `id` order:
  - A second POST waits on the first locked row until the first run commits.
  - It then reads the **committed** balances (PostgreSQL re-reads locked rows after the wait) and applies its month on top.
  - Two POSTs give exactly two months of interest, with no lost update.
  - Both runs lock in the same order, so they can't deadlock.
- **Row locks never block GETs.** PostgreSQL's MVCC lets reads see the last committed balances while an update runs. The connection pool still can: each waiting POST holds a connection, so with HikariCP's default of 10, ten overlapping POSTs leave none and GETs wait or time out. Accepted for a monthly batch.

### D-3: Paginated GET (F-1, F-3)
- `GET /time-deposits?afterId={id}&limit={n}` uses keyset pagination ordered by `id`. The default `limit` is 100 and the maximum is 1,000. The body is a JSON array of the FR-2 schema.
- When more data may follow, the response has an RFC 8288 `Link: <...?afterId=X&limit=n>; rel="next"` header.
- **Two queries per page, no N+1:**
  1. the page of deposits;
  2. the withdrawals for those deposits, using `WHERE "timeDepositId" IN (:ids)`.
- The V1 migration adds an index on `"withdrawals"("timeDepositId")`.

### D-4: Synchronous POST with a summary response
- `POST /time-deposits/balance-updates` returns `200` with `{ "updatedCount": n }`, not the deposits, because a response with millions of rows causes F-1.
- It stays synchronous. An async job would need a third endpoint to check its status (NFR-4).

## Trade-offs we accept (and say so)

- **One long transaction for a very large run.** It holds row locks on all deposits until it commits. For a monthly batch job that's acceptable: row locks don't block GETs (the connection pool can, if many POSTs overlap; see D-2), and nothing else writes deposits.
- **Withdrawal inserts wait.** `FOR UPDATE` on a deposit also blocks inserting a withdrawal for it (the foreign key check) until the run commits. No endpoint writes withdrawals.
- **Retries and bloat.** If a client times out, the run may still commit, so retrying adds a second month. One long transaction that rewrites every row also delays vacuum and grows the table and the write-ahead log.
- **The update runs on one thread.** Interest is cheap to compute, so the database is the bottleneck, and extra threads add little. Parallel workers would also force a transaction per chunk, which brings back F-5 and needs progress tables to fix it. See "Next steps".
- **GET returns one page, not literally "all" deposits.** A client follows the `next` links to get every page. This is a stated deviation (OQ-7).

## Evidence

- **Batching and no N+1:** repository tests count the SQL statements.
- **Flat memory:** a service test records the size of every chunk (3, 3, 3, 1 for 10 deposits with `chunkSize=3`) and fails if the chunk size is ignored (ST-08).
- **Concurrency:** a test on PostgreSQL forces two update runs to overlap (the first is paused inside its transaction until the second waits on a lock) and checks for exactly two months of interest. It must fail when `FOR UPDATE` is removed (ST-11).
- **Volume:** an opt-in test (`-Pperformance`) updates **1,000,000 deposits** on PostgreSQL. It checks every row is updated exactly once and records the elapsed time and heap usage for the README (ST-11).

**Measured (ST-11, one run on the developer's machine, PostgreSQL 17.12 in Docker, JVM `-Xmx200m`):** 1,000,000 deposits with 2,000,000 withdrawals were updated in **12.0 s**, every row exactly once, with a peak heap of 81 MB. The first GET of a 1,000-item page near the end of the table took 305 ms (not warmed up). With the chunk size removed, the same test fails with `OutOfMemoryError`.

## Next steps if this ever isn't enough (for the live session)

| When | Next step | Cost |
|------|-----------|------|
| A single run gets too slow (tens of millions of rows) | Split the id range into partitions processed by a bounded thread pool, with one transaction per chunk | Needs a progress table so a failed run **resumes** instead of re-applying interest, plus a run lock so only one runs at a time |
| The run must not hold locks for long | The same per-chunk transactions with progress tracking | The same as above |
| HTTP timeouts become a problem | Start the run asynchronously and report its status | Needs a status endpoint, which breaks the "exactly two endpoints" rule |
| Raw speed matters most | Compute the interest in SQL (`UPDATE ... SET balance = ...`) | Duplicates the calculator's rules and rounding in SQL; breaks NFR-1 and NFR-2 |
| GET traffic grows | Read replicas, caching of pages | Infrastructure, not code |
| Tables reach hundreds of millions of rows | Partition `timeDeposits` and `withdrawals` by id range | Database administration work |

## Alternatives considered

| Option | Why it was rejected |
|--------|---------------------|
| Load everything, call `updateBalance` once | F-1: runs out of memory at millions of rows |
| Parallel partitions with progress tables (the earlier revision of this doc) | Over-engineered for this kata: three extra tables, a run lock and resume logic, for a speed-up that isn't needed yet. Kept as a next step |
| Spring Batch | Adds its own tables and a framework to explain, for the same result |
| `OFFSET` pagination | Gets slower deep into the table, and rows can be skipped or repeated while data changes |
| Optimistic locking with a `version` column | Changes the README's schema; row locks already prevent lost updates |
