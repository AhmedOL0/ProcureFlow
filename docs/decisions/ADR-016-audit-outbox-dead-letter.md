# ADR-016: Audit outbox dead-letter policy

- Status: Accepted (2026-12-19, QA findings follow-up)
- Related: ADR-014 (transactional audit outbox).
- Context: ADR-014 gave the outbox retry with exponential backoff, a
  failure counter, an oldest-age gauge and two critical alerts, but it did
  not say what happens to a row that can never be delivered (a corrupt
  payload, a deleted tenant, a constraint the event violates forever). The
  three usual answers are: drop the row, move it to a dead-letter table, or
  park it after N attempts. Every one of them ends with an audit
  obligation that is no longer being delivered automatically.
- Decision:
  - No automatic dead-letter. A row is retried indefinitely with backoff
    capped at one hour. The relay never deletes a row it did not deliver.
  - The `audit_outbox` table is itself the dead-letter queue. A stuck row
    stays visible with its `attempts`, `last_error`, `occurred_at` and
    `tenant_slug`, and the existing two alerts (failure counter increase,
    oldest row older than 15 minutes) keep firing until it is resolved.
  - Resolution is manual and is documented in
    `infrastructure/monitoring/README.md` (section `audit-outbox`): fix the
    dependency and let the relay drain, or delete the row only when the
    tenant no longer exists.
  - Revisit when any of these becomes true: alert fatigue on a permanently
    failing row, a second deployable or an on-call rotation, or a
    requirement for per-row acknowledgement in the audit UI.
- Alternatives rejected:
  - Auto-drop after N attempts: silently loses a compliance obligation and
    turns a red alert into a green dashboard with a hole in the trail.
  - Dead-letter table plus replay tool: preserves the obligation, but adds
    a second table, a replay command and a second state model to a solo
    project whose alert already names the row. The current table serves the
    same purpose with no extra machinery.
  - Park after N attempts (stop retrying, keep the row): stops hourly retry
    noise but also stops the automatic recovery that succeeds today as soon
    as the dependency heals. The backoff cap already makes retries cheap.
- Consequences: A permanently failing row keeps the audit alerts red until
  a human acts, which is the intended semantics for a compliance trail. The
  runbook, not automation, owns the final decision on a stuck row. No schema
  or code change is required by this decision.
