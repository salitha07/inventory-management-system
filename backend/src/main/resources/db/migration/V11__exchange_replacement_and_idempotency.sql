ALTER TABLE sales
    ADD COLUMN is_exchange_replacement BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE sales
    ALTER COLUMN payment_method DROP NOT NULL;

ALTER TABLE sales
    DROP CONSTRAINT IF EXISTS ck_sales_payment_method;

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_payment_method
    CHECK (
        payment_method IS NULL
        OR payment_method IN (
            'CASH',
            'CARD',
            'QR_PAYMENT',
            'UPI',
            'BANK_TRANSFER',
            'CREDIT'
        )
    );

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_normal_payment_method
    CHECK (
        is_exchange_replacement = TRUE
        OR payment_method IS NOT NULL
    );

ALTER TABLE sales
    DROP CONSTRAINT IF EXISTS ck_sales_cash_payment_details;

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_cash_payment_details
    CHECK (
        is_exchange_replacement = TRUE
        OR payment_method <> 'CASH'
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
    DROP CONSTRAINT IF EXISTS ck_sales_non_cash_payment_details;

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_non_cash_payment_details
    CHECK (
        is_exchange_replacement = TRUE
        OR payment_method = 'CASH'
        OR (
            amount_tendered IS NULL
            AND change_due IS NULL
        )
    );

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_exchange_payment_method
    CHECK (
        is_exchange_replacement = FALSE
        OR payment_method IS NULL
        OR payment_method IN (
            'CASH',
            'CARD',
            'QR_PAYMENT',
            'UPI',
            'BANK_TRANSFER'
        )
    );

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_exchange_payment_details
    CHECK (
        is_exchange_replacement = FALSE
        OR payment_method IS NULL
        OR (
            payment_method = 'CASH'
            AND amount_tendered IS NOT NULL
            AND change_due IS NOT NULL
        )
        OR (
            payment_method <> 'CASH'
            AND amount_tendered IS NULL
            AND change_due IS NULL
        )
    );

ALTER TABLE sales_returns
    ADD COLUMN idempotency_key VARCHAR(64),
    ADD COLUMN request_hash CHAR(64);

CREATE UNIQUE INDEX uq_sales_returns_idempotency_key
    ON sales_returns(idempotency_key)
    WHERE idempotency_key IS NOT NULL;
