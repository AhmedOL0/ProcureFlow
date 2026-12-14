import { expect, test } from '@playwright/test';

import { FULL_AUTHORITIES, signIn } from './support/stubs';

const PAGES = [
  '/dashboard',
  '/requests',
  '/suppliers',
  '/approvals',
  '/orders',
  '/invoices',
  '/budgets',
  '/analytics',
  '/settings',
];

/**
 * 390x844 sweep: the product must not create a page-level horizontal
 * scrollbar. Wide tables may scroll inside their own container; the
 * document itself may not.
 */
test.describe('mobile 390x844', () => {
  for (const path of PAGES) {
    test(`${path} does not overflow horizontally`, async ({ page }) => {
      await signIn(page, FULL_AUTHORITIES);
      await page.goto(path);
      await expect(page.locator('h1')).toBeVisible();

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - window.innerWidth,
      );
      expect(overflow, `${path} overflows by ${overflow}px`).toBeLessThanOrEqual(1);
    });
  }
});
