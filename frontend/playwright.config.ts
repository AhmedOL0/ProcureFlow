import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  // The page-family sweep plus two browsers saturates a laptop; cap the
  // workers and give Firefox's slower cold starts room to finish.
  workers: process.env['CI'] ? 2 : 4,
  timeout: 60_000,
  // No retries: a flaky journey must surface on the first run. Keep the
  // trace from failing tests so triage does not depend on a retry pass.
  retries: 0,
  // Artifacts (traces, error context) default into test-results/, but the
  // dev server watches the project root, so a failing run's own artifacts
  // can trigger a reload. Point PW_OUTPUT outside the tree for live
  // debugging sessions.
  outputDir: process.env['PW_OUTPUT'] ?? 'test-results',
  use: {
    baseURL: 'http://localhost:4200',
    trace: 'retain-on-failure',
  },
  // Two-browser parallel runs occasionally need more than the 5s default
  // for navigation under load; assertions are unchanged, only the wait.
  expect: { timeout: 10000 },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
      testIgnore: /(mobile|reflow)\.spec\.ts/,
    },
    {
      name: 'firefox',
      use: { ...devices['Desktop Firefox'] },
      // Firefox's content process crashes while axe walks the full page
      // family sweep. Chromium owns that gate; Firefox still runs the
      // functional suite plus the theme/language axe tests.
      testIgnore: [/(mobile|reflow)\.spec\.ts/, /a11y\.spec\.ts/],
    },
    {
      name: 'mobile-chromium',
      // Pixel 7 is a Chromium descriptor; iPhone 13 would pull WebKit,
      // which CI does not install. The viewport is pinned to 390x844.
      use: { ...devices['Pixel 7'], viewport: { width: 390, height: 844 } },
      testMatch: /(mobile|reflow)\.spec\.ts/,
    },
  ],
  webServer: {
    command: 'npm run start -- --port 4200',
    url: 'http://localhost:4200',
    reuseExistingServer: !process.env['CI'],
    timeout: 180 * 1000,
  },
});
