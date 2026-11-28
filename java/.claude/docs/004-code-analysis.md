# 004: Code analysis of the starter code

**Subtask:** ST-00. **Status:** approved (2026-11-28).
**Scope:** `TimeDeposit`, `TimeDepositCalculator`, `TimeDepositCalculatorTest` and `pom.xml`, compared with `../../../README.md`.
**Method:** read the code, ran `mvn verify` (passes; 1 test), and ran the compiled calculator in `jshell`.

## What's implemented and what's missing

| README requirement | State |
|--------------------|-------|
| 1. Update-balances and GET endpoints | Missing. There's no web layer |
| 2. `timeDeposits` and `withdrawals` tables | Missing. There's no persistence, and no withdrawal type |
| 3. Interest rules | Implemented in `updateBalance` (see below) |
| 4. Extensible interest design | Missing. One method with nested `if`s |
| 5. SOLID, clean code | Weak (see the issues) |
| 6. AI-assisted workflow and its documentation | Setup in progress (`CLAUDE.md`, `.claude/`) |

## Does the interest logic meet the README?

| README rule | Code | Verdict |
|-------------|------|---------|
| No interest for the first 30 days | `days > 30` | Meets it. Day 30 earns nothing, day 31 earns |
| Basic: 1% | `balance * 0.01 / 12` | Meets it, **if** the percentages are annual rates paid monthly. The README says "monthly interest" and "1% interest" without saying annual |
| Student: 3%, no interest after 1 year | `days < 366` | **Ambiguous.** Day 365 earns, day 366 doesn't. Whether "1 year" ends at day 365 isn't stated, and leap years are ignored (OQ-6) |
| Premium: 5%, starts after 45 days | `days > 45` | Meets it |

The README says `updateBalance` "is functioning correctly" and must not change, so **every behavior below is preserved**. This list records them; it doesn't propose changing results.

## Measured behavior

| Input (plan, balance, days) | Result |
|------------------------------|--------|
| basic, 1234567.00, 45 (the existing test's data) | 1235595.81 |
| basic, 1200.00, 30 / 31 | 1200.00 / 1201.00 |
| student, 1200.00, 365 / 366 | 1203.00 / 1200.00 |
| basic, 5.99 / 6.00, 100 | 5.99 / 6.01 (interest under half a cent is dropped) |
| basic, -1200.00, 100 | -1201.00 (negative balances are charged) |
| unknown plan `gold`, 0.1+0.2, 100 | unchanged |
| plan `null`, 100.0, 100 | `NullPointerException` |
| plan `null`, 100.0, 10 | unchanged (the plan is never read) |
| balance `null` | `NullPointerException` |
| balance `NaN`, 100 days | `NumberFormatException` |

### Rounding compared with exact decimal arithmetic

Every balance from 0.01 to 100,000.00 was run at 100 days and compared with `balance + (balance × rate / 12, rounded HALF_UP)` computed entirely in `BigDecimal`.

| Plan | Balances that differ by a cent | First example (code vs exact) |
|------|--------------------------------|-------------------------------|
| basic | 3,019 of 10,000,000 | 18.00 → 18.01 vs 18.02 |
| student | 17,069 | 6.00 → 6.01 vs 6.02 |
| premium | 10,216 | 18.00 → 18.07 vs 18.08 |

**Cause:** the interest is computed in `double`. An exact half-cent such as 0.015 is held as slightly less than 0.015, so `HALF_UP` rounds it down.

About 2.5 million of the 10 million results per plan also carry floating-point noise, for example 6.02 → 6.029999999999999.

## Issues

| # | Issue | Severity | Decision |
|---|-------|----------|----------|
| I-1 | Money is `Double`: noise in stored values and the half-cent differences above | High | **Keep** (NFR-1: `TimeDeposit` and results must not change). Round to 2 decimals only when saving (A-4). ST-02 pins at least one half-cent case so a refactor can't silently "fix" it |
| I-2 | The existing test asserts `1 == 1`, so nothing protects the behavior | High | **Fix** (ST-02) |
| I-3 | One method holds every plan's rule; a new plan means editing it | High | **Fix** (ST-03) |
| I-4 | Rates and day limits are unnamed literals | Medium | **Fix** (ST-03) |
| I-5 | Plan types are free strings; a typo or wrong case silently earns 0 | Medium | **Keep** the behavior (NFR-1). The `String` getter must stay |
| I-6 | `updateBalance` takes one in-memory list; loading every row doesn't scale | Medium | **Fix** outside the method: call it per chunk (ST-08) |
| I-7 | Nothing records when interest was applied, and `days` never advances, so every call adds another month | Medium | **Keep.** Adding a date or run record would change the README's schema or add endpoints. State it in the README |
| I-8 | `null` plan or balance, and `NaN`, throw | Low | **Keep.** Invalid input is out of scope, and the schema makes the columns required |
| I-9 | Index loop with repeated `xs.get(i)`, names `xs` and `a2d` | Low | **Fix** (ST-03). A parameter name isn't part of the signature |
| I-10 | `new BigDecimal(double)` looks like the usual mistake | Low | **Keep** (R-7). `BigDecimal.valueOf` would change results. Add a comment (ST-03) |
| I-11 | `TimeDeposit` is mutable and has no withdrawals | Low | **Keep** the class. Use a separate `TimeDepositDetails` for GET (ST-06) |
| I-12 | `maven.compiler.source`/`target` on a JDK 21 machine allows Java 21 APIs | Low | **Fix** (ST-04: `release=17`) |

## Questions for the interviewer (draft email)

Not sent. Review it and send it yourself.

> **Subject:** Time Deposit kata: three quick questions
>
> Hi,
>
> Before I go further, I'd like to confirm three points. For each, I've noted what I'll assume unless you say otherwise.
>
> 1. **Student plan:** the README says "no interest after 1 year", and the existing code still pays interest on day 365 (it stops from day 366). I'll keep the code's behavior, since the README says `updateBalance` is correct.
> 2. **Withdrawals:** should the update endpoint take withdrawals into account? The existing calculation ignores them, so I'll leave them out of it and only return them in the GET.
> 3. **GET all time deposits:** so that it works with very large tables, I plan to paginate it, with a `Link` header to the next page. Is that acceptable, or do you expect every record in one response?
>
> Thanks

When there's a reply, update `requirements.md` (OQ-2, OQ-6, OQ-7) before the subtask it affects.
