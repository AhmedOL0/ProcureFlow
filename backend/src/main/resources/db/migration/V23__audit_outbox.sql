-- ============================================================
-- V23: transactional audit outbox.
--
-- Sensitive actions now write an outbox row in the same transaction as the
-- business change. A relay copies due rows into audit_events, retries with
-- exponential backoff, and exposes failure metrics for alerting. A database
-- fault after commit can no longer drop the audit row silently.
-- ============================================================

CREATE TABLE audit_outbox (
    id              UUID         PRIMARY KEY,
    tenant_slug     VARCHAR(80)  NOT NULL,
    actor_id        UUID         NOT NULL,
    action          VARCHAR(100) NOT NULL,
    entity_type     VARCHAR(60)  NOT NULL,
    entity_id       UUID,
    before_json     TEXT,
    after_json      TEXT,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_error      VARCHAR(500)
);
CREATE INDEX ix_audit_outbox_due ON audit_outbox (next_attempt_at, occurred_at);
