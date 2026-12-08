// Manual documentation capture helper (not part of CI). Boots Chromium
// against the seeded demo stack, signs in, asserts each page heading and
// writes the README/demo screenshots.
//
// Usage: node scripts/capture-docs.mjs
// Override with APP_URL, DEMO_EMAIL and DEMO_PASSWORD when needed.
import { chromium } from 'playwright';
import { mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const base = (process.env.APP_URL ?? 'http://localhost:4200').replace(/\/$/, '');
const email = process.env.DEMO_EMAIL ?? 'admin@demo.test';
const password = process.env.DEMO_PASSWORD ?? 'ProcureFlow-2026!';
const screensDir = fileURLToPath(new URL('../../docs/screens/', import.meta.url));

const pages = [
  { file: '01-dashboard.png', path: '/dashboard', heading: 'Procurement overview' },
  { file: '02-suppliers.png', path: '/suppliers', heading: 'Supplier directory' },
  { file: '03-requests.png', path: '/requests', heading: 'Purchase requests' },
  { file: '04-approvals.png', path: '/approvals', heading: 'Approval inbox' },
  { file: '05-budgets.png', path: '/budgets', heading: 'Budgets & spend' },
  { file: '06-analytics.png', path: '/analytics', heading: 'Analytics & reports' },
  { file: '07-users.png', path: '/admin/users', heading: 'Users & roles' },
  { file: '08-workflows.png', path: '/admin/workflows', heading: 'Approval policies' },
  { file: '09-copilot.png', path: '/copilot', heading: 'ProcureAI copilot' },
];

await mkdir(screensDir, { recursive: true });
const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1440, height: 960 } });
const page = await context.newPage();

const assertHeading = async (expected) => {
  await page.waitForFunction(
    (text) => document.querySelector('h1')?.textContent?.trim() === text,
    expected,
    { timeout: 20000 },
  );
};

const settle = async () => {
  await page.evaluate(() => document.querySelector('.shell__content')?.scrollTo(0, 0));
  await page
    .locator('.pf-loading')
    .first()
    .waitFor({ state: 'detached', timeout: 15000 })
    .catch(() => {});
  await page.waitForTimeout(600);
};

await page.goto(`${base}/login`, { waitUntil: 'domcontentloaded' });
await assertHeading('Sign in to ProcureFlow');
await page.waitForTimeout(400);
await page.screenshot({ path: `${screensDir}/36-login-brand.png`, fullPage: true });

await page.fill('input[type="email"]', email);
await page.fill('input[formcontrolname="password"]', password);
await page.click('button[type="submit"]');
await page.waitForURL('**/dashboard', { timeout: 20000 });

for (const item of pages) {
  await page.goto(`${base}${item.path}`, { waitUntil: 'domcontentloaded' });
  await assertHeading(item.heading);
  await settle();
  await page.screenshot({ path: `${screensDir}/${item.file}`, fullPage: true });
  console.log(`wrote docs/screens/${item.file}`);
}

await browser.close();
console.log('done');
