ALTER TABLE orders
    ADD COLUMN provider_order_code bigint CHECK (provider_order_code BETWEEN 1 AND 9007199254740991),
    ADD COLUMN payment_link_id text,
    ADD COLUMN transfer_content text,
    ADD COLUMN link_create_until timestamptz,
    ADD COLUMN next_payment_check_at timestamptz,
    ADD COLUMN payment_check_attempts integer NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uq_orders_provider_order_code
    ON orders (provider, provider_order_code) WHERE provider_order_code IS NOT NULL;

CREATE INDEX idx_orders_due_payment_check
    ON orders (next_payment_check_at NULLS FIRST, expires_at, id)
    WHERE provider = 'payos' AND status <> 'PAID' AND provider_order_code IS NOT NULL;
