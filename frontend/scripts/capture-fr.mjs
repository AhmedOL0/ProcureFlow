// Manual FR capture helper (not part of CI): boots Chromium against the
// deterministic API doubles, forces French, and writes two screenshots.
// Usage: node scripts/capture-fr.mjs
import { chromium } from 'playwright';
import { mkdir } from 'node:fs/promises';

const ME = {
  id: 'u-admin',
  email: 'boss@acme.test',
  firstName: 'Ahmed',
  lastName: 'Ouarrali',
  status: 'ACTIVE',
  tenantSlug: 'acme',
  roles: ['TENANT_ADMIN'],
};

const b64 = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
const token = `${b64({ alg: 'HS512' })}.${b64({ authorities: [
  'tenant:admin', 'tenant:manage', 'user:manage', 'department:manage',
  'supplier:read', 'supplier:write', 'procurement:request', 'procurement:approve',
  'budget:read', 'budget:manage', 'order:read', 'order:write',
  'invoice:read', 'invoice:write', 'analytics:read', 'ai:use', 'audit:read',
] })}.sig`;
const pageOf = (content = []) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: content.length ? 1 : 0,
});

await mkdir('../docs/screens', { recursive: true });
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1440, height: 960 } });

await page.route('**/api/v1/**', async (route) => {
  const url = route.request().url();
  const json = (body) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
  if (url.includes('/auth/me') || url.includes('/users/me')) return json(ME);
  if (url.includes('/tenants/current')) return json({ id: 't-1', slug: 'acme', name: 'Acme' });
  if (url.includes('/analytics/approvals')) return json({ pending: 0, decided: 0, avgLeadHours: 0, maxLeadHours: 0 });
  if (url.includes('/analytics/suppliers')) return json([]);
  if (url.includes('/analytics/spend')) {
    return json({ requestedMinor: 0, orderedMinor: 0, invoicedMinor: 0, paidMinor: 0, byCategory: [], byPeriod: [], currencies: ['MAD'] });
  }
  if (url.includes('/ai/usage')) return json({ calls: 0, promptTokens: 0, completionTokens: 0, byFeature: [] });
  if (url.includes('/ai/extractions')) return json(pageOf());
  if (url.includes('/notifications')) return json(pageOf());
  return json(pageOf());
});

await page.addInitScript(() => localStorage.setItem('pf-lang', 'fr'));
await page.goto('http://localhost:4200/login');
await page.waitForSelector('form');
await page.screenshot({ path: '../docs/screens/42-login-fr.png', fullPage: true });

await page.addInitScript((accessToken) => {
  localStorage.setItem('pf.session.v1', JSON.stringify({
    accessToken,
    refreshToken: 'capture-only',
    expiresInSeconds: 900,
    obtainedAtMs: Date.now(),
  }));
}, token);
await page.goto('http://localhost:4200/dashboard');
await page.waitForSelector('#main-content');
await page.waitForTimeout(1200);
await page.screenshot({ path: '../docs/screens/43-dashboard-fr.png', fullPage: true });

await browser.close();
console.log('wrote docs/screens/42-login-fr.png and 43-dashboard-fr.png');
