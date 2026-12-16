import { expect, test } from '@playwright/test';

import { expectAxeClean, FULL_AUTHORITIES, signIn } from './support/stubs';

// Firefox's content process crashes when the whole page-family sweep runs
// in parallel workers (axe injects a large script per page). Serial keeps
// one axe page alive at a time; Chromium is unaffected by the setting.
test.describe.configure({ mode: 'serial' });

/**
 * Accessibility gate: axe-core over the login/register screens plus every
 * authenticated page family with deterministic API doubles (no live
 * backend). Any violation fails the run; triage by fixing markup, never by
 * disabling rules.
 */
test.describe('accessibility', () => {
  test('login has no axe violations', async ({ page }) => {
    await page.goto('/login');
    await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
    await expectAxeClean(page);
  });

  test('register modes have no axe violations', async ({ page }) => {
    await page.goto('/register');
    await expect(page.getByText('Create your workspace')).toBeVisible();
    await expectAxeClean(page);
    await page.getByRole('option', { name: 'Join with invite' }).click();
    await expect(page.getByText('Join your workspace')).toBeVisible();
    await expectAxeClean(page);
  });

  test('dashboard has no axe violations', async ({ page }) => {
    await signIn(page);
    await expect(page.getByText('Procurement overview')).toBeVisible();
    await expectAxeClean(page);
  });

  test('suppliers has no axe violations', async ({ page }) => {
    await signIn(page);
    await page.goto('/suppliers');
    await expect(page.getByText('Supplier directory')).toBeVisible();
    await expectAxeClean(page);
  });

  test('requests has no axe violations', async ({ page }) => {
    await signIn(page);
    await page.goto('/requests');
    await expect(page.getByRole('heading', { name: 'Purchase requests' })).toBeVisible();
    await expectAxeClean(page);
  });

  test('new request has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/requests/new');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('settings has no axe violations', async ({ page }) => {
    await signIn(page);
    await page.goto('/settings');
    await expect(page.getByRole('heading', { name: 'Account settings' })).toBeVisible();
    await expectAxeClean(page);
  });

  test('approvals inbox has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/approvals');
    await expect(page.locator('h1')).toBeVisible();
    await expect(page.getByText('Inbox zero')).toBeVisible();
    await expectAxeClean(page);
  });

  test('orders have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/orders');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('invoices have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/invoices');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('budgets have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/budgets');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('analytics have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/analytics');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('copilot has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/copilot');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('notifications have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/notifications');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('workspace has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/workspace');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('admin workspace has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/admin');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('admin users have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/admin/users');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('admin departments have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/admin/departments');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('admin workflows have no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/admin/workflows');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('audit trail has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/admin/audit');
    await expect(page.locator('h1')).toBeVisible();
    await expectAxeClean(page);
  });

  test('route changes move focus to the main region', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.getByRole('link', { name: 'Suppliers' }).click();
    await expect(page).toHaveURL(/\/suppliers/);
    await expect(page.locator('#main-content')).toBeFocused();
  });

  test('supplier import dialog has no axe violations', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    await page.goto('/suppliers');
    await page.getByRole('button', { name: 'Import' }).click();
    await expect(page.getByRole('dialog')).toContainText('Bulk-create');
    // Wait for the theme override to land on EVERY outlined action, not
    // just the first: single-test runs race the cold dev server's style
    // compilation, and axe would otherwise judge the pre-theme azure
    // fallback. This also pins the brand-emerald wiring.
    await expect
      .poll(() =>
        page.evaluate(() => {
          const labels = Array.from(
            document.querySelectorAll('[role="dialog"] .mdc-button--outlined .mdc-button__label'),
          );
          if (labels.length === 0) {
            return '';
          }
          const colors = new Set(
            labels.map((label) => getComputedStyle(label as HTMLElement).color),
          );
          return colors.size === 1 ? [...colors][0] : [...colors].join('|');
        }),
      )
      .toBe('rgb(4, 120, 87)');
    // Let the dialog enter animation settle: axe snapshots computed color,
    // and a mid-fade frame reads the brand emerald at partial opacity as a
    // contrast failure (firefox paces the animation frames slower). Wait on
    // the animation's own completion instead of a wall-clock delay.
    await page.evaluate(async () => {
      const dialog = document.querySelector('[role="dialog"]');
      const host = dialog?.closest('.cdk-overlay-pane') ?? dialog;
      if (!host) {
        return;
      }
      const animations = host.getAnimations({ subtree: true });
      await Promise.all(animations.map((animation) => animation.finished.catch(() => undefined)));
    });
    // Scoped to the dialog: the dimmed page behind a modal fails contrast
    // by construction, and the suppliers page itself is axe-clean above.
    await expectAxeClean(page, '[role="dialog"]');
  });
});
