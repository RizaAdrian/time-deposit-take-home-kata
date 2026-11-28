---
name: verify-on-postgres
description: Run the H2-based tests against a real PostgreSQL. Use when a change touches SQL, the schema, JPA mappings, ordering, locking or numeric conversion, because H2 hides some of those defects.
---

# Check it on PostgreSQL

Repository and schema tests run on H2, which differs from PostgreSQL in ways that have already mattered here:
- H2 returns rows in id order without `ORDER BY`.
- PostgreSQL keeps only about 15 digits of a raw `double` bound to `NUMERIC`.

## Run it (from `java/`)

```bash
.claude/skills/verify-on-postgres/with-postgres.sh mvn -B test -Dtest='TimeDepositRepository*Test'
```

The script starts a throwaway PostgreSQL from the local installation (`initdb`, `pg_ctl`) in a new directory under `target/`, listening on localhost only, points Spring's datasource at it, runs your command and stops the server. It touches no existing database and deletes nothing. It doesn't need Docker.

- End-to-end tests (`e2e/*IT`) already use PostgreSQL in Testcontainers: run those with `mvn verify`.
- `ApplicationContextTest` is expected to fail here, because it asserts H2's PostgreSQL mode.
- If port 54329 is busy, set `PG_PORT`.
- To test a break on PostgreSQL, run the command inside the scratch copy made by `prove-test-fails`.
