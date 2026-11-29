INSERT INTO "timeDeposits" ("planType", "days", "balance") VALUES
    ('basic',    45, 10000.00),
    ('student', 200,  5000.00),
    ('student', 400,  5000.00),
    ('premium',  40, 20000.00),
    ('premium', 100, 20000.00),
    ('basic',    20,  1000.00);

INSERT INTO "withdrawals" ("timeDepositId", "amount", "date") VALUES
    (1, 250.00, DATE '2026-09-15'),
    (1, 100.00, DATE '2026-10-20'),
    (5, 500.00, DATE '2026-11-02');
