ALTER TABLE sales
    ADD COLUMN amount_tendered NUMERIC(12,2),
    ADD COLUMN change_due NUMERIC(12,2),
    ADD COLUMN payment_reference VARCHAR(100);

UPDATE sales
SET amount_tendered = total,
    change_due = 0.00
WHERE payment_method = 'CASH';

UPDATE sales
SET amount_tendered = NULL,
    change_due = NULL
WHERE payment_method <> 'CASH';

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_cash_payment_details
    CHECK (
        payment_method <> 'CASH'
        OR (
            amount_tendered IS NOT NULL
            AND amount_tendered >= 0.00
            AND amount_tendered >= total
            AND change_due IS NOT NULL
            AND change_due >= 0.00
            AND change_due = amount_tendered - total
        )
    );

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_non_cash_payment_details
    CHECK (
        payment_method = 'CASH'
        OR (
            amount_tendered IS NULL
            AND change_due IS NULL
        )
    );
