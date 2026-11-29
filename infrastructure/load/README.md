# Load probes (first measurement, local only)

k6 read-heavy mix against the compose backend on `:8081`. This is a first
ruler against the floor, not a capacity claim: one laptop, one run, small
data. Re-run after any H-3/perf work and compare with the table below.

## Run

Backend must be up (`docker compose up -d backend`):

```powershell
docker run --rm -i -v "${PWD}/infrastructure/load:/scripts" grafana/k6:0.57.0 `
  run --vus 5 --duration 2m /scripts/read-mix.js
```

`setup()` registers one `load-<millis>` workspace and logs in once; VUs
then only read (liveness, all-time spend, monthly spend, supplier page,
order page, invoice page). Login/refresh throttles are never exercised by
the loop by design.

The order and invoice pages are tagged (`orders`, `invoices`) so their p95
can be gated separately from the mixed run. Both exercise the page-level
batch enrichment introduced in the resilience phase.

## Database timeouts

The pool and driver bounds live in `backend/src/main/resources/application.yml`:

| Setting | Value | Why |
|---|---|---|
| Hikari `connection-timeout` | 3 s | a saturated pool fails fast instead of pinning request threads |
| Hikari `validation-timeout` | 1 s | dead connections leave the pool quickly |
| Hikari `idle-timeout` | 10 min | trims idle connections between bursts |
| Hikari `max-lifetime` | 30 min | rotates connections under a long-lived pool |
| Hikari `keepalive-time` | 30 s | detects broken sockets before checkout |
| `connectTimeout` (driver) | 5 s | host handshake cannot hang forever |
| `socketTimeout` (driver) | 30 s | a silent peer cannot pin a query forever |

The AI provider has its own HTTP timeouts in `GroqAiProvider`; AI calls run
outside database transactions, so a slow provider never holds a pool
connection.

## Results

| Date | Mix | VUs / duration | p50 | p95 | p99 | Failed | Notes |
|---|---|---|---|---|---|---|---|
| 2026-10-14 | read-mix.js | 5 / 2m | 6.9 ms | 20.5 ms | — | 0 / 2322 | max 2.49 s single cold-start outlier; tiny seed data |

Aggregate only (per-endpoint tags deferred until a bottleneck shows).
Seed data is small (demo-scale), so this is a floor ruler: it proves the
read mix is healthy locally, not that all-time spend scales. The H-3
residual (all-time grouping depth) is still the first suspect at scale.

The 2026-10-14 row predates the resilience phase (provider calls outside
transactions, atomic AI quota, page-level order/invoice enrichment). Re-run
after the change and add a row rather than editing history.

## Debris

Each run leaves one `load-*` tenant + user + a handful of refresh/audit
rows in the dev volume — labeled, bounded, never in `demo`. To drop them:

```sql
-- same dependency order as docs/demo.md reset, scoped to load tenants:
DELETE FROM users WHERE tenant_id IN (SELECT id FROM tenants WHERE slug LIKE 'load-%');
DELETE FROM tenants WHERE slug LIKE 'load-%';
```
