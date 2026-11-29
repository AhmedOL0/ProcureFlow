import http from 'k6/http';
import { check, sleep } from 'k6';

// First load measurement: read-heavy mix against the local compose backend.
// One workspace is registered in setup() (labeled load-*, documented debris,
// see README); VUs only read afterwards. Login/refresh throttles are never
// touched by the loop (single setup login, token reused).
//
// Run from the repo root:
//   docker run --rm -i -v "%CD%/infrastructure/load:/scripts" grafana/k6:0.57.0 \
//     run --vus 5 --duration 2m /scripts/read-mix.js
// (PowerShell: ${PWD}/infrastructure/load). Backend must be up on :8081.

const BASE = __ENV.BASE_URL || 'http://host.docker.internal:8081';

export const options = {
  thresholds: {
    // Generous first-pass gates; the recorded numbers, not the gates,
    // are the deliverable. Tighten only from history.
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'],
    // The two list paths that used to enrich each row separately.
    'http_req_duration{name:orders}': ['p(95)<800'],
    'http_req_duration{name:invoices}': ['p(95)<800'],
  },
};

export function setup() {
  const stamp = Date.now();
  const slug = `load-${stamp}`;
  const email = `load@${slug}.test`;
  const reg = http.post(
    `${BASE}/api/v1/auth/register`,
    JSON.stringify({
      email,
      password: 'Load-Probe-2026!',
      tenantSlug: slug,
      tenantName: `Load ${stamp}`,
    }),
    { headers: { 'Content-Type': 'application/json' } },
  );
  check(reg, { 'register 201': (r) => r.status === 201 });

  const login = http.post(
    `${BASE}/api/v1/auth/login`,
    JSON.stringify({ email, password: 'Load-Probe-2026!' }),
    { headers: { 'Content-Type': 'application/json' } },
  );
  check(login, { 'login 200': (r) => r.status === 200 });
  return { token: login.json('accessToken'), slug };
}

const auth = (token) => ({ headers: { Authorization: `Bearer ${token}` } });

const tagged = (token, name) => ({
  headers: { Authorization: `Bearer ${token}` },
  tags: { name },
});

export default function (data) {
  // Liveness baseline (infra, no DB).
  let r = http.get(`${BASE}/actuator/health/liveness`, { tags: { name: 'liveness' } });
  check(r, { 'liveness 200': (x) => x.status === 200 });

  // H-3 path: all-time spend aggregation over full tenant history.
  r = http.get(`${BASE}/api/v1/analytics/spend`, tagged(data.token, 'spend-all'));
  check(r, { 'spend all-time 200': (x) => x.status === 200 });

  // Bounded sibling: single-month spend (period pushdown path).
  r = http.get(`${BASE}/api/v1/analytics/spend?period=2026-10`, tagged(data.token, 'spend-period'));
  check(r, { 'spend period 200': (x) => x.status === 200 });

  // Paged directory read.
  r = http.get(`${BASE}/api/v1/suppliers?page=0&size=20`, tagged(data.token, 'suppliers'));
  check(r, { 'suppliers 200': (x) => x.status === 200 });

  // Order page: lines for the whole page now load in one batch query.
  r = http.get(`${BASE}/api/v1/purchase-orders?page=0&size=20`, tagged(data.token, 'orders'));
  check(r, { 'orders 200': (x) => x.status === 200 });

  // Invoice page: orders, lines and payments now load once per page.
  r = http.get(`${BASE}/api/v1/invoices?page=0&size=20`, tagged(data.token, 'invoices'));
  check(r, { 'invoices 200': (x) => x.status === 200 });

  sleep(1);
}
