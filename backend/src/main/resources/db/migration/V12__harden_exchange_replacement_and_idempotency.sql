ALTER TABLE sales
    DROP CONSTRAINT IF EXISTS ck_sales_normal_payment_method,
    DROP CONSTRAINT IF EXISTS ck_sales_cash_payment_details,
    DROP CONSTRAINT IF EXISTS ck_sales_non_cash_payment_details,
    DROP CONSTRAINT IF EXISTS ck_sales_exchange_payment_method,
    DROP CONSTRAINT IF EXISTS ck_sales_exchange_payment_details,
    DROP CONSTRAINT IF EXISTS ck_sales_credit_requires_customer;

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_normal_payment_method
    CHECK (
        is_exchange_replacement = TRUE
        OR payment_method IS NOT NULL
    );

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_credit_requires_customer
    CHECK (
        payment_method IS NULL
        OR payment_method <> 'CREDIT'
        OR customer_id IS NOT NULL
    );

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
            AND change_due <= amount_tendered
            AND change_due = amount_tendered - total
        )
    );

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
        CASE
            WHEN is_exchange_replacement = FALSE THEN TRUE

            WHEN payment_method IS NULL THEN
                amount_tendered IS NULL
                AND change_due IS NULL
                AND payment_reference IS NULL

            WHEN payment_method = 'CASH' THEN
                amount_tendered IS NOT NULL
                AND amount_tendered > 0.00
                AND change_due IS NOT NULL
                AND change_due >= 0.00
                AND change_due <= amount_tendered
                AND payment_reference IS NULL

            WHEN payment_method IN (
                'CARD',
                'QR_PAYMENT',
                'UPI',
                'BANK_TRANSFER'
            ) THEN
                amount_tendered IS NULL
                AND change_due IS NULL

            ELSE FALSE
        END
    );
