---
name: check-invariants
description: Check the rules this project must never break (updateBalance behavior, the shared class, two endpoints, two tables, layer direction, comments that match the code). Use before finishing or reviewing any change to production code.
---

# Invariants

Run from `java/`. Report each rule as holds, broken or not checked.

```bash
# 1. TimeDeposit unchanged (no output, exit 0)
git diff --exit-code HEAD -- src/main/java/org/ikigaidigital/TimeDeposit.java

# 2. updateBalance behaves as before, 3. exactly two endpoints, 4. only the README's two tables
mvn -B test -Dtest='TimeDepositCalculator*Test,EndpointsMatchContractTest,SchemaMigrationTest'

# 5. the domain has no framework code (no output)
grep -rnE 'springframework|jakarta' src/main/java/org/ikigaidigital/domain src/main/java/org/ikigaidigital/TimeDeposit*.java

# 6. the service has no JPA, JDBC or web types (no output)
grep -rnE 'jakarta\.persistence|springframework\.(jdbc|web|http|data)|java\.sql' src/main/java/org/ikigaidigital/service

# 7. the controller doesn't reach into storage (no output)
grep -rnE 'ikigaidigital\.(repository|entity)' src/main/java/org/ikigaidigital/controller
```

For rule 2, also confirm that no expected value in `TimeDepositCalculatorTest` changed. While that file is uncommitted, compare it by reading.

## Also check by reading

- No SQL is built from input: every SQL string is a constant with named parameters.
- No comment or document claims more than the code does or than was verified. This was the most common review finding here.
- No dead code, unused dependency, or anything without a stated reason.
