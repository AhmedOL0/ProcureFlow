# ProcureFlow — UI Context

## Stack and conventions

- Angular 21, TypeScript strict, Signals for local state, RxJS for streams,
  Reactive Forms for all input. No `any` in shipped code.
- Feature modules behind lazy routes (`app.routes.ts` + per-feature
  `*.routes.ts`); `core/` (auth, guards, interceptors, config, i18n,
  notifications, theme), `shared/` (components, utils), `features/*`,
  `layout/`.
- API base from runtime config/environments only; the auth token is attached
  by an interceptor; generated API types live in `src/lib/api-types.gen.ts`
  and are regenerated from OpenAPI, never hand-duplicated.
- API errors go through `parseApiFailure` + `userMessageFor`; pages bind a
  `problemText()` computed, never raw `problem.message`. Business codes live
  in the shared `en`/`fr` catalogs under `error.*`, so one formatter owns the
  copy. Unknown codes keep the server's specific message.
- Layout: `.pf-page` is `box-sizing: border-box` with a 1280px max width;
  page padding never widens the content pane. KPI grids stay at 4 columns
  only from 1600px up, 2 columns at 1280-1599px, and 1 column below 768px.
  Test the dashboard at 1280 and 1440 before calling a desktop layout done.
- Controls: product buttons use the 6px control radius (Material's full
  pill is overridden globally); status badges and filter chips stay pills.
  Icons come from `shared/icons.ts` at one optical weight (1.75 stroke);
  sidebar icons are 20px, action icons 16px, and icon-only buttons keep an
  `aria-label`. Prefer product metaphors (Gauge, BadgeCheck, Handshake,
  PackageCheck, ReceiptText, WalletCards, Workflow) over generic dashboard
  and settings glyphs.
- Scroll surfaces: the browser default scrollbar is never the product
  scrollbar. Use the emerald `--pf-scroll-thumb` tokens: a 4px inset thumb
  for the content and table wrappers, and a 4px rail thumb for the sidebar
  nav. The rail pins brand, tenant switcher and account footer; only the
  nav list scrolls, so the content pane owns the only page-height bar.
  Section labels carry a short emerald rule as the rail's identity marker.
- Component library: Angular Material 21 (decided 2026-10-09, recorded in
  `progress-tracker.md`), bridged onto the Obsidian Emerald token system
  in `styles.scss`. No UI dependency for decoration alone.

## Anti-slop design rules (mandatory)

Vibe-coded design is rejected in review. Every screen must pass these:

1. **No generic AI aesthetic.** No purple-blue gradients, no glassmorphism
   soup, no floating blobs, no identical rounded-card grids with emoji
   icons. If the design could belong to any SaaS, it belongs to none —
   redesign it with procurement-specific content and hierarchy.
2. **Real content, real states.** No lorem ipsum, no hardcoded demo rows
   pretending to be data. Every list handles loading, empty, error and
   populated states explicitly. Empty states explain the next action.
3. **Typography with intent.** One UI font + one display font maximum;
   establish a type scale (display/title/body/caption) and reuse it — no
   per-component font-size improvisation.
4. **Color with a system.** Define tokens (surface, primary, accent,
   success, warning, danger, muted text) before styling components; no raw
   hex scattered in templates. Muted text must keep ≥4.5:1 contrast.
5. **Density fits the job.** Procurement is a data-dense back office:
   tables with sorting/filtering beat card grids for operational screens.
   Whitespace serves scanning, not decoration.
6. **Motion is functional.** Transitions explain state changes (drawer,
   dialog, route); nothing bounces, floats or auto-plays. Respect
   `prefers-reduced-motion`.
7. **Accessible by default.** Labels on every input, focus visible,
   keyboard-reachable actions, semantic landmarks, axe-clean before merge.
8. **Responsive from the start.** Desktop-first for back-office tables,
   but nothing may break at 360px; horizontal scroll is a table's right,
   not a layout failure.
9. **AI stays secondary.** No AI promo card in the primary rail, no
   sparkle icon as the product identity. The copilot sits with the other
   tools, cites its sources, and never outranks the procure-to-pay flow.

## Review gate

A UI change merges only with: a screenshot or Playwright trace in the PR,
all four data states covered, no new accessibility violations, and no new
hardcoded colors or font sizes. When in doubt, simpler ships.
