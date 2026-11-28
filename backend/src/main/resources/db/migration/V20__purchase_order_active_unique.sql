-- ============================================================
-- V20: allow a replacement order after a cancelled one.
--
-- The original unique constraint (one order per request) blocked any
-- retry after a cancellation, and a cancelled SENT order also left its
-- request ORDERED with a live budget reservation. The active-order
-- invariant is now "at most one non-cancelled order per request"; the
-- service checks it before insert, and this partial index is the
-- database backstop. Cancelled rows remain for the audit trail.
-- ============================================================

ALTER TABLE purchase_orders DROP CONSTRAINT uq_purchase_orders_request;

CREATE UNIQUE INDEX uq_purchase_orders_request_active
    ON purchase_orders (request_id) WHERE status <> 'CANCELLED';
