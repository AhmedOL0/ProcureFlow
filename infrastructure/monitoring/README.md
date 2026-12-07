# ProcureFlow monitoring (live, opt-in profile)

Prometheus scrapes the backend actuator, Postgres archiver, node-exporter
(disk + backup textfiles) and itself. Alert rules are loaded and routed
through Alertmanager. Grafana serves Prometheus + Loki with the starter
dashboard; Promtail ships every `procureflow-*` container log to Loki with
`level` and `trace` labels. Loki keeps 30 days of logs; Docker keeps 10 MB
x 3 files per container.

Contents:

- `prometheus/prometheus.yml` - scrape topology + Alertmanager target
- `prometheus/alerts.yml` - money, AI, audit, backup, WAL and disk rules
- `alertmanager/alertmanager.yml` - critical/warning routes; blackhole by default
- `loki/loki.yml` - single-node filesystem Loki, 30-day retention
- `promtail/promtail.yml` - docker discovery + level/trace parsing
- `grafana/` - datasources and starter dashboard

## Run

```bash
docker compose --profile observability up -d \
  prometheus alertmanager postgres-exporter node-exporter grafana loki promtail
# Prometheus  http://localhost:9090  (/-/healthy, /targets, /rules, /alerts)
# Alertmanager http://localhost:9093
# Grafana     http://localhost:3000  (admin / $GRAFANA_ADMIN_PASSWORD)
# Loki        http://localhost:3100  (/ready)
```

Requires `GRAFANA_ADMIN_PASSWORD` and `POSTGRES_PASSWORD` in `.env`. The
default stack is unaffected: the profile adds containers only.

## Verify

```bash
curl -s http://localhost:9090/-/healthy
curl -s http://localhost:9090/api/v1/targets | grep -o '"health":"up"' | sort | uniq -c
curl -s http://localhost:9090/api/v1/rules | grep -o '"name":"[A-Za-z]*"' | sort -u
curl -s http://localhost:9093/-/healthy
curl -s http://localhost:3100/ready
curl -s -G http://localhost:3100/loki/api/v1/query_range --data-urlencode \
  'query={container="procureflow-backend",level="INFO"}' \
  --data-urlencode 'limit=2' | grep -o 'trace=[^ "]*' | head -3
```

## Alert runbooks

### budget-overspend-spike
Warning. More than five overspend rejections in 15 minutes. Check the
budget pots and recent approvals; if legitimate, top up the period pot.
If not, inspect the request totals and the approval lane matching.

### backend-5xx
Critical. More than three backend 5xx responses in 10 minutes. Search the
backend logs for `traceId` and the failing route, then `docker compose
restart backend` only if the process is wedged; otherwise roll back the
last image tag (see `docs/operations/release-runbook.md`).

### ai-provider
Warning. AI endpoint 5xx responses. Check `AI_ENABLED`, `GROQ_API_KEY`
and the provider status; disabled mode is a deliberate 503, not an
outage. The app stays up without AI.

### ai-usage
Warning. AI call volume above 500/hour. Check the per-tenant usage
endpoint and the monthly token cap; a runaway feature should be disabled
before the cap is exhausted.

### audit-outbox
Critical. The audit outbox has failed deliveries or a row older than 15
minutes. The trail is durable, but it is not current. Check backend logs
for `Audit outbox delivery failed` and the `audit_outbox` table:
`last_error` and `attempts` name the cause (usually a database fault or a
deleted tenant). Fix the dependency; the relay retries with backoff up to
once an hour and drains automatically. Do not delete outbox rows to clear
the alert unless the tenant no longer exists.

### backup-missed
Critical. No successful `pg_dump` in 25 hours. Inspect
`docker compose --profile backup logs db-backup`, the `pgbackups` volume
free space and Postgres health. Run one dump manually:
`docker compose --profile backup run --rm db-backup sh /backup.sh once`.
The alert clears when the textfile metric is rewritten.

### pitr-base-missed
Warning. No physical base backup in 48 hours. Run
`docker compose --profile backup run --rm db-backup sh /pitr-base.sh once`
and verify the base + WAL archive pair before relying on PITR.

### wal-archive
Critical. Postgres archive_command is failing or no WAL segment reached
the archive for five minutes. Check `pg_stat_archiver`, the `pgwal`
volume permissions and free space. A failing archive means RPO is growing
with every commit; fix before the volume fills.

### disk-low
Critical at 15% free, warning at 25%. Check `docker system df`, the
`pgdata`/`pgwal`/`pgbackups` volumes and Loki retention. Delete old dumps
or WAL only according to the retention policy; never delete the newest
base or unarchived segments.

Receivers are intentionally blackhole until a real integration exists:
rules evaluate and appear in Alertmanager, but nothing is paged. Add a
Slack/mail/webhook receiver to `alertmanager/alertmanager.yml` before
claiming on-call coverage.
