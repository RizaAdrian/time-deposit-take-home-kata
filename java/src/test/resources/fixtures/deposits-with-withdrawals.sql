-- Rows are inserted out of id order, which lets PostgreSQL expose a missing ORDER BY.
-- H2 returns them in id order anyway, so on H2 the tests do not prove the ordering.
-- Deposit 10's balance is one that a float could not hold.
INSERT INTO "timeDeposits" ("id", "planType", "days", "balance") VALUES
    (30, 'premium', 100, 300.00),
    (10, 'basic',    45, 1234567.89),
    (20, 'student', 200, 200.00),
    (40, 'basic',     5, 400.00);

INSERT INTO "withdrawals" ("id", "timeDepositId", "amount", "date") VALUES
    (2, 10, 5.25, DATE '2026-02-15'),
    (1, 10, 1.00, DATE '2026-01-31'),
    (3, 30, 7.00, DATE '2026-03-01');
