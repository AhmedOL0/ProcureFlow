// Pure session-token helpers: no Angular, no I/O — covered by Vitest.

export interface SessionTokens {
  accessToken: string;
  refreshToken: string;
  /** Seconds the access token lives, from the moment it was obtained. */
  expiresInSeconds: number;
  obtainedAtMs: number;
}

/** Milliseconds until the access token expires, or null when unreadable. */
export function accessExpiresInMs(
  tokens: Pick<SessionTokens, 'accessToken'> | null,
  nowMs: number = Date.now(),
): number | null {
  if (!tokens?.accessToken) {
    return null;
  }
  const parts = tokens.accessToken.split('.');
  if (parts.length !== 3 || !parts[1]) {
    return null;
  }
  try {
    const payload = JSON.parse(base64UrlDecode(parts[1]) ?? 'null') as { exp?: unknown };
    if (typeof payload?.exp !== 'number') {
      return null;
    }
    return payload.exp * 1000 - nowMs;
  } catch {
    return null;
  }
}

/** True when the token plausibly survives the next request (30s skew). */
export function isAccessFresh(
  tokens: SessionTokens | null,
  skewMs = 30_000,
  nowMs: number = Date.now(),
): boolean {
  if (!tokens?.accessToken) {
    return false;
  }
  const parts = tokens.accessToken.split('.');
  if (parts.length !== 3 || !parts[1]) {
    // Opaque token: fall back to the issued lifetime.
    return nowMs - tokens.obtainedAtMs < tokens.expiresInSeconds * 1000 - skewMs;
  }
  try {
    const payload = JSON.parse(base64UrlDecode(parts[1]) ?? 'null') as { exp?: unknown };
    if (typeof payload?.exp !== 'number') {
      // A JWT without an exp claim cannot be judged by clock time; use the
      // issued lifetime instead of treating it as expired (which would
      // refresh on every request).
      return nowMs - tokens.obtainedAtMs < tokens.expiresInSeconds * 1000 - skewMs;
    }
    return payload.exp * 1000 - nowMs > skewMs;
  } catch {
    return false;
  }
}

/**
 * True when the access token is close enough to expiry that the next call
 * should rotate it first. Exact remaining time is used when the JWT carries
 * an exp claim; opaque tokens fall back to the issued lifetime. A missing or
 * empty session never triggers a refresh.
 */
export function accessNeedsRefresh(
  tokens: SessionTokens | null,
  skewMs = 60_000,
  nowMs: number = Date.now(),
): boolean {
  if (!tokens?.accessToken) {
    return false;
  }
  const remaining = accessExpiresInMs(tokens, nowMs);
  if (remaining === null) {
    return !isAccessFresh(tokens, skewMs, nowMs);
  }
  return remaining <= skewMs;
}

function base64UrlDecode(segment: string): string | null {
  try {
    const normalized = segment.replace(/-/g, '+').replace(/_/g, '/');
    const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
    return atob(padded);
  } catch {
    return null;
  }
}
