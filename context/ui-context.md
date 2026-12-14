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
- Layout: `.pf-page` is `box-sizing: border-box` with a 1280px max width
  and tight 12/16/24px margins; page padding never widens the content pane.
  KPI rows use the hero pattern (`.pf-kpis--hero`): the lead metric spans the
  full row in `.pf-kpi--primary` with its number in a surface tile, and up to
  three supporting metrics share the next row. Analytics keeps a uniform
  four-card row because its hierarchy lives in the lead column. Test the
  dashboard at 1280 and 1440 before calling a desktop layout done.
- Dossiers: `.pf-columns` is asymmetric (`1.55fr 1fr`) and stacks at ≤1199px.
  Request detail keeps justification/decision/lane in the main column and
  budget/history in the side column, with items full width below. Supplier
  detail pairs contacts with categories and keeps the scorecard table full
  width. Settings uses `.pf-columns--even` for profile and password.
- Analytics: a single currency leads with one hero row (Ordered primary;
  Requested, Invoiced, Paid supporting). Mixed currencies replace the cards
  with a per-currency summary table, never repeated heroes. Period, all-time,
  export and recent months share one control bar; recent months are chips,
  card filters sit inline with the card title, and AI usage by feature
  renders one meter per row.
- Surfaces: cards, panels and table cards use the 16px container radius and
  stay flat (border only). Shadows belong to floating layers only (menus,
  dialogs, selects, autocomplete, the auth card). Controls keep the 6px
  radius; status badges and filter chips stay pills. `.pf-columns` is
  deliberately asymmetric (`1.55fr 1fr`): the lead panel is larger than the
  supporting panel.
- Type case: sentence case for KPI labels, section titles, flow labels,
  analytics facts, dialog legends and the AI disclosure. Uppercase is
  reserved for table headers, status badges and rail section labels.
  Essential UI labels use the 13px label tokens; only rail section metadata
  uses `--pf-label-xs` at 12px. Page descriptions use `--pf-measure`;
  long-form notes use `--pf-measure-prose`.
  Nested content inside a card is a separated list, not a second row card
  (see copilot history). Create forms after a list get their own band with
  a top rule, and paginators sit on a footer rule.
- Charts: the light palette alternates emerald and slate steps, and every
  step clears 3:1 against the card for non-text contrast. The spend series
  is slate (ordered), mid emerald (invoiced) and deep emerald (paid); the
  dark theme uses the light emerald/slate twins.
- Targets: custom rail items, the tenant switcher and the audit action meet
  the 44px target. Material icon buttons and buttons carry their own 48px
  touch targets. Inline links use the WCAG inline exception and are spaced
  apart; do not shrink custom controls below 44px.
- Settings: profile and password forms show an "Unsaved changes" status,
  disable Save while pristine, and reset the dirty state after a successful
  save. Never silently auto-save.
- Icons: one optical weight (1.75 stroke) from `shared/icons.ts`; sidebar
  icons are 20px, action icons 16px, and icon-only buttons keep an
  `aria-label`. Prefer product metaphors (Gauge, BadgeCheck, Handshake,
  PackageCheck, ReceiptText, WalletCards, Workflow) over generic dashboard
  and settings glyphs. Decorative icon tiles are not used in KPI cards; the
  number is the anchor.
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
   hex scattered in templates. One accent wins: emerald carries brand,
   selection, charts and positive state; amber and red appear only as
   semantic warnings and errors; in-progress and neutral states use slate.
   The primary KPI number tile is the only accent surface on a summary row;
   audit notes, AI disclosures and stat pills use neutral surfaces. Mixed
   currencies and unverified email use warning notices, not error red.
   Muted text must keep ≥4.5:1 contrast.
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
