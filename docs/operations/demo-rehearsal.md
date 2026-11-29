# Demo rehearsal log

## Script

Use the five-minute table in `docs/demo.md`. Narrate the business rule at
each step, not the click: request -> approval four-eyes -> budget hold ->
order -> invoice payment. Keep one backup tab open on the dashboard.

## Rehearsal evidence

2026-11-29, deterministic dry run: the Playwright suite executes the same
journeys against API doubles and passes 116 runs, including request to
approval, order send, invoice payment, budget KPI, admin profiles,
copilot success/failure/history, notifications and session expiry. The
live UI was also exercised through the browser during the audit phases.
This is a script/flow rehearsal, not a recorded five-minute performance;
record the live run date and duration here before presenting.

## Failure fallbacks

1. Backend down: switch to the seeded dev stack (`docker compose up -d
   --build`) and the backup tab; do not debug live.
2. AI disabled or provider down: show the honest disabled/error state and
   explain the provider port; continue with the rest of the flow.
3. Data missing: run the seed command in `docs/demo.md`, then refresh.
4. Browser/network failure: play the recorded video and walk through the
   screenshots in `docs/screens/`.

## Before presenting

- [ ] Demo workspace seeded and every account logs in.
- [ ] Current month has a budget pot with room for the approval.
- [ ] Browser zoom 100%, notifications muted, secrets not visible.
- [ ] Clock checked; 5 minutes rehearsed once with the fallback tab open.
- [ ] Screen recording started (local only, never committed).
