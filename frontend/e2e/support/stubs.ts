import AxeBuilder from '@axe-core/playwright';
import { expect, Page } from '@playwright/test';

/** Deterministic signed-looking JWT for route guards and the shell. */
export function fakeJwt(authorities: string[]): string {
  const b64 = (value: object): string => Buffer.from(JSON.stringify(value)).toString('base64url');
  return `${b64({ alg: 'HS512' })}.${b64({ authorities })}.sig`;
}

export const ME = {
  id: 'u-admin',
  email: 'boss@acme.test',
  firstName: '',
  lastName: '',
  status: 'ACTIVE',
  tenantSlug: 'acme',
  roles: ['TENANT_ADMIN'],
};

/** Every route gate used by the a11y and mobile sweeps. */
export const FULL_AUTHORITIES = [
  'procurement:request',
  'procurement:approve',
  'supplier:read',
  'supplier:write',
  'order:read',
  'order:write',
  'invoice:read',
  'invoice:write',
  'budget:read',
  'analytics:read',
  'ai:use',
  'user:manage',
  'department:manage',
  'tenant:admin',
  'audit:read',
];

const page = (content: unknown[] = []): Record<string, unknown> => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: content.length === 0 ? 0 : 1,
});

/**
 * Empty but shape-correct API doubles for the accessibility and mobile
 * sweeps. Unknown routes abort so a forgotten stub shows up as a failed
 * page state instead of silently passing axe.
 */
export async function stubApi(pageUnderTest: Page, token: string): Promise<void> {
  await pageUnderTest.route('**/api/v1/**', async (route) => {
    const request = route.request();
    const url = request.url();
    const method = request.method();
    const json = (body: unknown, status = 200): Promise<void> =>
      route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

    if (method === 'POST' && url.includes('/auth/login')) {
      await json({ accessToken: token, refreshToken: 'r', expiresInSeconds: 900, user: ME });
    } else if (method === 'GET' && url.includes('/auth/me')) {
      await json(ME);
    } else if (method === 'GET' && url.includes('/users/me')) {
      await json(ME);
    } else if (method === 'GET' && url.includes('/tenants/current')) {
      await json({ id: 't-1', slug: 'acme', name: 'Acme' });
    } else if (method === 'GET' && url.includes('/analytics/spend')) {
      await json({
        requestedMinor: 0,
        orderedMinor: 0,
        invoicedMinor: 0,
        paidMinor: 0,
        byCategory: [],
        byPeriod: [],
        currencies: ['MAD'],
      });
    } else if (method === 'GET' && url.includes('/analytics/approvals')) {
      await json({ pending: 0, decided: 0, avgLeadHours: 0, maxLeadHours: 0 });
    } else if (method === 'GET' && url.includes('/analytics/suppliers')) {
      await json([]);
    } else if (method === 'GET' && url.includes('/ai/usage')) {
      await json({ calls: 0, promptTokens: 0, completionTokens: 0, byFeature: [] });
    } else if (method === 'GET' && url.includes('/ai/extractions')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/purchase-orders')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/invoices')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/budgets')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/purchase-requests')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/supplier-categories')) {
      await json([]);
    } else if (method === 'GET' && url.includes('/suppliers/summaries')) {
      await json([]);
    } else if (method === 'GET' && url.includes('/suppliers')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/notifications')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/departments')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/memberships')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/users')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/invites')) {
      await json([]);
    } else if (method === 'GET' && url.includes('/audit-events')) {
      await json(page());
    } else if (method === 'GET' && url.includes('/workflows')) {
      await json([]);
    } else if (method === 'GET' && url.includes('/delegations')) {
      await json([]);
    } else {
      await route.abort('failed');
    }
  });
}

export async function signIn(
  page: Page,
  authorities: string[] = ['procurement:request'],
): Promise<void> {
  const token = fakeJwt(authorities);
  await stubApi(page, token);
  await page.goto('/login');
  await page.getByLabel('Work email').fill('boss@acme.test');
  await page.getByLabel('Password', { exact: true }).fill('x');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/dashboard/, { timeout: 15000 });
}

export async function expectAxeClean(page: Page, include?: string): Promise<void> {
  let builder = new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']);
  if (include) {
    builder = builder.include(include);
  }
  const results = await builder.analyze();
  expect(results.violations).toEqual([]);
}
