import { expect, Page, test } from '@playwright/test';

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
 * WCAG 2.2 text-spacing bookmarklet: line height 1.5, letter spacing 0.12em,
 * word spacing 0.16em and paragraph spacing 2em. Injected after load so the
 * page must survive the override without clipping content or hiding it behind
 * a horizontal scrollbar.
 */
const TEXT_SPACING_CSS = `
  * {
    line-height: 1.5 !important;
    letter-spacing: 0.12em !important;
    word-spacing: 0.16em !important;
  }
  p {
    margin-bottom: 2em !important;
  }
`;

async function expectNoDocumentOverflow(page: Page, label: string): Promise<void> {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - window.innerWidth,
  );
  expect(overflow, `${label} overflows horizontally by ${overflow}px`).toBeLessThanOrEqual(1);
}

async function expectNoClippedText(page: Page, label: string): Promise<void> {
  const clipped = await page.evaluate(() => {
    const issues: string[] = [];
    const elements = document.querySelectorAll<HTMLElement>(
      'h1, h2, h3, p, a, button, label, li, td, th, span',
    );
    for (const element of elements) {
      const style = getComputedStyle(element);
      if (style.display === 'none' || style.visibility === 'hidden') {
        continue;
      }
      if (element.clientWidth === 0 || element.clientHeight === 0) {
        continue;
      }
      const hasOwnText = Array.from(element.childNodes).some(
        (node) => node.nodeType === Node.TEXT_NODE && (node.textContent?.trim().length ?? 0) > 0,
      );
      if (!hasOwnText) {
        continue;
      }
      const clipsX =
        (style.overflowX === 'hidden' || style.overflowX === 'clip') &&
        element.scrollWidth > element.clientWidth + 1;
      const clipsY =
        (style.overflowY === 'hidden' || style.overflowY === 'clip') &&
        element.scrollHeight > element.clientHeight + 1;
      const ellipsis =
        style.textOverflow === 'ellipsis' && element.scrollWidth > element.clientWidth + 1;
      if (clipsX || clipsY || ellipsis) {
        const text = element.textContent?.replace(/\s+/g, ' ').trim().slice(0, 40);
        issues.push(`${element.tagName.toLowerCase()} "${text}"`);
      }
    }
    return issues;
  });
  expect(clipped, `${label} clips: ${clipped.join('; ')}`).toEqual([]);
}

/**
 * Reflow and text-spacing gate: a 640 CSS px viewport is a 1280 px desktop
 * at 200% zoom. The document must not scroll horizontally and text must stay
 * readable after the WCAG 1.4.12 spacing override.
 */
test.describe('reflow and text spacing', () => {
  test('login reflows at 200% zoom and survives text spacing overrides', async ({ page }) => {
    await page.setViewportSize({ width: 640, height: 720 });
    await page.goto('/login');
    await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
    await expectNoDocumentOverflow(page, 'login at 200% zoom');

    await page.addStyleTag({ content: TEXT_SPACING_CSS });
    await expectNoDocumentOverflow(page, 'login with text spacing');
    await expectNoClippedText(page, 'login with text spacing');
  });

  test('authenticated pages reflow at 200% zoom', async ({ page }) => {
    await page.setViewportSize({ width: 640, height: 720 });
    await signIn(page, FULL_AUTHORITIES);
    for (const path of PAGES) {
      await page.goto(path);
      await expect(page.locator('h1')).toBeVisible();
      await expectNoDocumentOverflow(page, `${path} at 200% zoom`);
    }
  });

  test('navigation stays reachable at 200% zoom', async ({ page }) => {
    await page.setViewportSize({ width: 640, height: 720 });
    await signIn(page, FULL_AUTHORITIES);
    await page.getByRole('button', { name: 'Toggle navigation' }).click();
    await page.getByRole('link', { name: 'Suppliers' }).click();
    await expect(page).toHaveURL(/\/suppliers/);
    await expect(page.getByText('Supplier directory')).toBeVisible();
  });

  test('authenticated pages survive text spacing overrides', async ({ page }) => {
    await signIn(page, FULL_AUTHORITIES);
    for (const path of PAGES) {
      await page.goto(path);
      await expect(page.locator('h1')).toBeVisible();
      await page.addStyleTag({ content: TEXT_SPACING_CSS });
      await expectNoDocumentOverflow(page, `${path} with text spacing`);
      await expectNoClippedText(page, `${path} with text spacing`);
    }
  });
});
