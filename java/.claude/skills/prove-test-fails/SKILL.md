---
name: prove-test-fails
description: Show that a test can actually fail by breaking the code it protects in a scratch copy. Use when writing or reviewing any test in this project, especially for money, paging, locking or schema behavior.
---

# Prove a test can fail

A passing test proves nothing until you have seen it fail for the right reason.

## Run it (from `java/`)

```bash
python3 -I .claude/skills/prove-test-fails/mutate.py <file> '<exact old text>' '<new text>' <TestClass> [more classes]
```

It copies `pom.xml` and `src/` to a new directory under `target/`, runs the tests unchanged (the control), applies the one change and runs them again. The real source is never edited, and nothing is deleted. `*IT` classes need Docker.

Result: `CAUGHT` (good), `SURVIVED` (the tests miss this), or `INVALID` (the control failed or the change didn't compile, so it proves nothing).

## Breaks worth trying here

- **Boundaries:** move a day limit by one, in both directions.
- **Money:** reorder `balance * rate / 12`; swap `new BigDecimal(d)` and `BigDecimal.valueOf(d)`; round the sum instead of the interest.
- **Paging and chunks:** use a row count or the limit where the last id belongs; load everything; stop after one chunk.
- **Database:** drop `ORDER BY`, `FOR UPDATE` or `@Transactional`; bind a raw `double`.
- **API:** change a field's type; add a third endpoint.

## Traps seen in this project

- Ids 1, 2, 3 make an id and a count equal. Seed ids with gaps.
- "Nothing happened" can look like success: also assert what was done.
- H2 returns id order without `ORDER BY`. Use the `verify-on-postgres` skill.
- A survivor is a finding. Report it; don't explain it away.
