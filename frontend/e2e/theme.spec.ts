import { expect, Page, test } from '@playwright/test';

import { expectAxeClean, fakeJwt, stubApi } from './support/stubs';

/**
 * Theme gate: stored preference applies before first paint, the shell
 * toggle flips and persists it, and the dark theme is axe-clean on the
 * login screen plus an authenticated dashboard (same doubles shape as
 * a11y.spec.ts — no live backend).
 */

async function signInDark(page: Page): Promise<void> {
  await page.addInitScript(() => localStorage.setItem('pf-theme', 'dark'));
  const token = fakeJwt(['tenant:admin']);
  await stubApi(page, token);
  await page.goto('/login');
  await page.getByLabel('Work email').fill('boss@acme.test');
  await page.getByLabel('Password', { exact: true }).fill('x');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/dashboard/, { timeout: 15000 });
}

test('stored dark preference applies before first paint', async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem('pf-theme', 'dark'));
  await page.goto('/login');
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
});

test('shell toggle flips and persists the theme', async ({ page }) => {
  const token = fakeJwt(['tenant:admin']);
  await stubApi(page, token);
  await page.goto('/login');
  await page.getByLabel('Work email').fill('boss@acme.test');
  await page.getByLabel('Password', { exact: true }).fill('x');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/dashboard/, { timeout: 15000 });
  await expect(page.locator('html')).not.toHaveAttribute('data-theme', 'dark');
  await page.getByRole('button', { name: 'Switch to dark mode' }).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await page.reload();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await expect(page.getByRole('button', { name: 'Switch to light mode' })).toBeVisible();
});

test('dark login has no axe violations', async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem('pf-theme', 'dark'));
  await page.goto('/login');
  await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
  await expectAxeClean(page);
});

test('dark dashboard has no axe violations', async ({ page }) => {
  await signInDark(page);
  await expect(page.getByText('Procurement overview')).toBeVisible();
  await expectAxeClean(page);
});
