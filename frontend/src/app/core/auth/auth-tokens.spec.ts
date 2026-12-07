import { describe, expect, it, vi } from 'vitest';

import { accessExpiresInMs, accessNeedsRefresh, isAccessFresh, SessionTokens } from './auth-tokens';

function jwt(expSeconds: number): string {
  const payload = btoa(JSON.stringify({ exp: expSeconds }))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/g, '');
  return `header.${payload}.signature`;
}

function session(accessToken: string, obtainedAgoMs = 0): SessionTokens {
  return {
    accessToken,
    refreshToken: 'refresh',
    expiresInSeconds: 900,
    obtainedAtMs: Date.now() - obtainedAgoMs,
  };
}

describe('auth-tokens', () => {
  it('reads expiry from the JWT exp claim', () => {
    const exp = Math.floor(Date.now() / 1000) + 600;
    const remaining = accessExpiresInMs(session(jwt(exp)));
    expect(remaining).not.toBeNull();
    expect(remaining as number).toBeGreaterThan(590_000);
    expect(remaining as number).toBeLessThanOrEqual(600_000);
  });

  it('returns null for malformed tokens', () => {
    expect(accessExpiresInMs(null)).toBeNull();
    expect(accessExpiresInMs(session('not-a-jwt'))).toBeNull();
    expect(accessExpiresInMs(session('a.b.c'))).toBeNull();
  });

  it('treats near-expiry tokens as stale', () => {
    vi.useFakeTimers();
    try {
      const now = Date.now();
      expect(isAccessFresh(session(jwt(Math.floor(now / 1000) + 600)), 30_000, now)).toBe(true);
      expect(isAccessFresh(session(jwt(Math.floor(now / 1000) + 10)), 30_000, now)).toBe(false);
    } finally {
      vi.useRealTimers();
    }
  });

  it('falls back to issued lifetime for opaque tokens', () => {
    expect(isAccessFresh(session('opaque-token', 0))).toBe(true);
    expect(isAccessFresh(session('opaque-token', 880_000))).toBe(false);
  });

  it('requests a proactive refresh inside the skew window', () => {
    const now = Date.now();
    expect(accessNeedsRefresh(session(jwt(Math.floor(now / 1000) + 30)), 60_000, now)).toBe(true);
    expect(accessNeedsRefresh(session(jwt(Math.floor(now / 1000) + 600)), 60_000, now)).toBe(false);
  });

  it('uses the issued lifetime for opaque tokens when deciding a refresh', () => {
    expect(accessNeedsRefresh(session('opaque-token', 0))).toBe(false);
    expect(accessNeedsRefresh(session('opaque-token', 880_000))).toBe(true);
  });

  it('never refreshes without a session', () => {
    expect(accessNeedsRefresh(null)).toBe(false);
  });

  it('uses the issued lifetime for JWTs without an exp claim', () => {
    const payload = btoa(JSON.stringify({ authorities: ['procurement:request'] }))
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/g, '');
    const noExp = `header.${payload}.signature`;
    expect(accessNeedsRefresh(session(noExp), 60_000, Date.now())).toBe(false);
  });
});
