-- ============================================================
-- V22: correctness P2 fixes.
--
-- 1. Purchase-request idempotency is scoped to the requester, not only
--    the tenant: two members may legitimately use the same client key.
-- 2. Auth-throttle purge scans requested_at, so it gets its own index.
-- 3. Payments and goods receipts carry a client reference, unique per
--    tenant, so a network retry replays instead of double-booking.
-- ============================================================

ALTER TABLE purchase_requests DROP CONSTRAINT uq_purchase_requests_tenant_key;
ALTER TABLE purchase_requests
    ADD CONSTRAINT uq_purchase_requests_tenant_requester_key
        UNIQUE (tenant_id, requester_id, idempotency_key);

CREATE INDEX ix_auth_throttle_requested_at ON auth_throttle (requested_at);

ALTER TABLE invoice_payments ADD COLUMN tenant_id UUID;
ALTER TABLE invoice_payments ADD COLUMN client_reference VARCHAR(100);
UPDATE invoice_payments p
    SET tenant_id = i.tenant_id
    FROM invoices i
    WHERE i.id = p.invoice_id;
ALTER TABLE invoice_payments ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE invoice_payments
    ADD CONSTRAINT fk_invoice_payments_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE;
ALTER TABLE invoice_payments
    ADD CONSTRAINT uq_invoice_payments_tenant_reference
        UNIQUE (tenant_id, client_reference);
CREATE INDEX ix_invoice_payments_tenant_id ON invoice_payments (tenant_id);

CREATE TABLE order_receipts (
    id               UUID         PRIMARY KEY,
    tenant_id        UUID         NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    order_id         UUID         NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    client_reference VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_receipts_tenant_reference
        UNIQUE (tenant_id, client_reference)
);
CREATE INDEX ix_order_receipts_order_id ON order_receipts (order_id);
