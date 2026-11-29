/**
 * Accepts only a same-origin absolute path. Protocol-relative (`//host`),
 * absolute URLs and odd schemes are rejected, so `returnUrl` cannot turn a
 * login into an open redirect. Query and hash survive untouched.
 */
export function safeReturnPath(raw: string | null | undefined, origin: string): string | null {
  if (!raw || !raw.startsWith('/') || raw.startsWith('//')) {
    return null;
  }
  try {
    const url = new URL(raw, origin);
    return url.origin === origin ? `${url.pathname}${url.search}${url.hash}` : null;
  } catch {
    return null;
  }
}
