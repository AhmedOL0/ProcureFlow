# ADR-014: Transactional outbox for the audit trail

- Status: Accepted (2026-12-07, full code review)
- Supersedes in part: ADR-010 (audit only; notification delivery keeps the
  in-process `AFTER_COMMIT` behavior).
- Context: `AuditTrailLogged` was persisted after commit in a fresh
  transaction wrapped in catch-and-log. A database fault between the
  business commit and the audit insert dropped the row silently. The code
  review treated a missing audit row as a compliance and incident-response
  risk, not an acceptable availability trade-off.
- Decision:
  - Producers keep publishing the existing in-process event. A synchronous
    listener writes one `audit_outbox` row in the producer's transaction,
    so the obligation commits or rolls back with the business change.
  - Read-only producers (document and export paths) write that row in a
    short `REQUIRES_NEW` transaction because Hibernate does not flush in a
    read-only transaction. Those reads have no business state to roll back.
  - `AuditOutboxRelay` inserts `audit_events` and deletes the outbox row in
    one transaction, using a row lock and `REQUIRES_NEW` per row. An
    after-commit hook delivers immediately; a scheduled sweep retries with
    exponential backoff up to once an hour.
  - Failures increment `procureflow.audit.outbox.failed`; a gauge reports
    the oldest pending row's age. `alerts.yml` covers both, and the
    monitoring README carries the runbook.
  - No broker, no second deployable. Notification delivery stays
    in-process and best-effort; ADR-010 still governs it.
- Consequences: One new table, one relay, one scheduler, two counters/gauge
  and two alert rules. Committed business work always leaves an audit
  obligation; a persistent fault surfaces as an alert and a growing
  backlog instead of a silent gap. Audit reads stay current because the
  after-commit hook normally drains the row before the response returns.
