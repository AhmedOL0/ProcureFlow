-- Monthly AI token budget, reserved before the provider call and settled
-- afterwards with the real prompt/completion counts. The conditional UPDATE
-- is the atomic gate: concurrent calls cannot both slip under a spent cap.
CREATE TABLE ai_quota (
    id              UUID        PRIMARY KEY,
    tenant_id       UUID        NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    period_start    DATE        NOT NULL,
    used_tokens     BIGINT      NOT NULL DEFAULT 0,
    reserved_tokens BIGINT      NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_ai_quota_tenant_period UNIQUE (tenant_id, period_start),
    CONSTRAINT ck_ai_quota_non_negative CHECK (used_tokens >= 0 AND reserved_tokens >= 0)
);
