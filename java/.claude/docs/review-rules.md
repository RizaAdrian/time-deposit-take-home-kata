# Review rules

Agents: [`principal-reviewer`](../agents/principal-reviewer.md) (code and architecture), [`qa-reviewer`](../agents/qa-reviewer.md) (tests), [`architect-reviewer`](../agents/architect-reviewer.md) (scale, transactions, design). Agent review supports the human review; it doesn't replace it.

All reviewers, and any other agent, use the **Sonnet** model.

## Skills

| Skill (`.claude/skills/`) | Used by | For |
|---|---|---|
| `prove-test-fails` | QA | Break the code in a scratch copy and see a test fail |
| `verify-on-postgres` | QA, Architect | Defects that H2 hides |
| `check-invariants` | Principal, Architect | The rules that must never break |

## How much review

- **Small or low-risk subtask** (documents, configuration, test-only): one reviewer, the one whose focus fits.
- **Risky subtask** (money, transactions, concurrency, schema, public API): all three.
- **One round.** A second round happens only if fixing a required finding changed production code, and only the reviewer who raised it takes part.
- **Pass:** no required fixes left open. The score is information, not a threshold.

## The request

Name the subtask, list the changed files, and give the evidence that the new tests can fail (RED output, or breaking the behavior).

## Scope

- Read the subtask in the plan, the changed files and their tests. Read `../README.md` and `requirements.md` only for what the subtask touches.
- Don't review work scheduled for a later subtask, or re-run checks the author recorded unless something looks wrong. Spend the effort on what would slip past them.
- Edit nothing. Scratch copies only in a new directory under `target/`. Delete nothing, and stop any server or container you start.

## Priorities

1. `../README.md`
2. `requirements.md` and the approved plan
3. `CLAUDE.md`

## The bar

The assigners' warning: poor tests, no scalable solution, over-engineering.

- Would each test catch a real defect? Outcomes rather than calls, light mocking, both sides of each boundary, no redundant tests.
- Memory flat as tables grow; correct under concurrency and partial failure.
- Layers depend inward; one responsibility each; every line explainable; no dead code; nothing without a stated benefit.
- Is anything claimed that isn't true or wasn't verified?

## Output

A **required fix** is a real defect, a wrong build, an unmet acceptance criterion or a false statement. Preferences are suggestions.

```
SCORE: <n>/10
REQUIRED FIXES:
1. <file:line> — <problem> — <why it matters> — <suggested fix>
SUGGESTIONS:
- <optional improvements>
VERIFIED:
- <what you actually checked or ran>
```
