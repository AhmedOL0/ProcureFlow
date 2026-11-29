# Security policy

## Reporting a vulnerability

Do not open a public issue for a suspected vulnerability. Use GitHub's
private vulnerability reporting on this repository (Security -> Advisories
-> Report a vulnerability). Include the affected endpoint or file, a
reproduction, and the impact you believe it has. You will get an
acknowledgement, and a fix or a documented risk decision, before any
public disclosure.

## Scope

- The Spring Boot API, Angular SPA, Docker images and compose files in
  this repository.
- Authentication, authorization, tenant isolation, idempotency and the
  audit trail are security-sensitive areas; report regressions there
  first.
- The local production-shape overlay is a reference, not a hosted
  service. Cloud deployment needs an explicit target and an independent
  review.

## Practices in the repository

- Secrets only through environment variables; `.env` is git-ignored and
  `.env.example` carries placeholders only.
- JWT secrets must be at least 64 characters; the app refuses to boot
  below that.
- Refresh tokens are single-use, hashed at rest, and reuse revokes the
  chain.
- Dependencies are monitored by Dependabot, Trivy (filesystem and
  configuration) and `npm audit`; an SPDX SBOM is attached to CI runs.
- Repository settings must keep Dependabot alerts, code scanning and
  private vulnerability reporting enabled; those switches live in GitHub
  settings, not in this file.
- Passwords, tokens, prompt bodies and secrets never reach the audit log
  or application logs.
