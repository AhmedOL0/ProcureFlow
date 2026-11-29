# ADR-013: Refresh token transport for the web SPA

- Status: Accepted
- Date: 2026-11-29

## Context

The API issues a 15-minute JWT access token plus a single-use, rotating
refresh token. The Angular SPA needs to survive a reload, and a future
mobile client needs the same endpoints. The security doc previously
described an `HttpOnly` cookie while the implementation returned both
tokens in the JSON body and stored them in `localStorage`.

`HttpOnly` cookies keep the refresh token out of JavaScript, but they also
require CSRF protection, credentialed CORS and a same-site deployment or
a BFF. Those are deployment decisions we cannot verify without a real
edge, and the SPA plus a future mobile client share one contract today.

## Decision

Keep the body-carried refresh token for now:

- Login, register and refresh return `accessToken` and `refreshToken` in
  the JSON body.
- The SPA stores the pair in `localStorage` and sends the access token as
  `Authorization: Bearer`.
- The refresh endpoint rotates the token server-side, stores only its
  SHA-256 hash, and revokes the whole chain when a spent token is reused.

The XSS exposure is accepted and bounded by the existing client hygiene:
strict CSP with no inline scripts, Angular's contextual escaping, no
`innerHTML` on untrusted content, and server-side authorization on every
request. A stolen refresh token is single-use and theft-detected.

## Consequences

- A future `HttpOnly` cookie variant is additive: the API can set the
  cookie and keep the body field for mobile, behind a feature flag.
- CSRF work is deferred until that cookie variant exists.
- The security documentation and frontend comments describe the body
  transport, not a cookie.
- Revisit when a real deployment edge or a BFF exists, or when a customer
  security review requires cookie-only sessions.
