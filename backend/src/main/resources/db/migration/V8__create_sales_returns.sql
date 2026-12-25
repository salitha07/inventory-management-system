-- ============================================================================
-- Migration: V8__create_sales_returns.sql
-- Module: Sales Returns - Member 10
-- ============================================================================

CREATE TABLE sales_returns (
    id BIGSERIAL PRIMARY KEY,
    return_number VARCHAR(32) NOT NULL,
    sale_id BIGINT NOT NULL,
    return_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACCEPTED',
    reason VARCHAR(500),
    refund_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    refund_method VARCHAR(30),
    exchange_sale_id BIGINT,
    processed_by BIGINT NOT NULL,
    return_date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_sales_returns_number UNIQUE (return_number),
    CONSTRAINT ck_sales_returns_type
        CHECK (return_type IN ('REFUND', 'EXCHANGE')),
    CONSTRAINT ck_sales_returns_status
        CHECK (status IN ('ACCEPTED', 'REJECTED')),
    CONSTRAINT ck_sales_returns_refund_amount
        CHECK (refund_amount >= 0.00),
    CONSTRAINT ck_sales_returns_refund_method
        CHECK (
            refund_method IS NULL OR
            refund_method IN ('CASH', 'CARD', 'QR_PAYMENT', 'UPI', 'BANK_TRANSFER', 'CREDIT')
        ),
    CONSTRAINT fk_sales_returns_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sales_returns_exchange_sale
        FOREIGN KEY (exchange_sale_id) REFERENCES sales(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sales_returns_processed_by
        FOREIGN KEY (processed_by) REFERENCES users(id) ON DELETE RESTRICT
);

CREATE INDEX idx_sales_returns_sale_id
    ON sales_returns(sale_id);

CREATE INDEX idx_sales_returns_return_date
    ON sales_returns(return_date DESC);

CREATE INDEX idx_sales_returns_status
    ON sales_returns(status);


CREATE TABLE sales_return_items (
    id BIGSERIAL PRIMARY KEY,
    return_id BIGINT NOT NULL,
    sale_item_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL,
    unit_refund_amount NUMERIC(12,2) NOT NULL,
    line_refund_amount NUMERIC(12,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_sales_return_items_quantity
        CHECK (quantity >= 1),
    CONSTRAINT ck_sales_return_items_unit_refund
        CHECK (unit_refund_amount >= 0.00),
    CONSTRAINT ck_sales_return_items_line_refund
        CHECK (line_refund_amount >= 0.00),
    CONSTRAINT uq_sales_return_items_return_sale_item
        UNIQUE (return_id, sale_item_id),
    CONSTRAINT fk_sales_return_items_return
        FOREIGN KEY (return_id) REFERENCES sales_returns(id) ON DELETE CASCADE,
    CONSTRAINT fk_sales_return_items_sale_item
        FOREIGN KEY (sale_item_id) REFERENCES sale_items(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sales_return_items_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT
);

CREATE INDEX idx_sales_return_items_sale_item_id
    ON sales_return_items(sale_item_id);

CREATE INDEX idx_sales_return_items_product_id
    ON sales_return_items(product_id);