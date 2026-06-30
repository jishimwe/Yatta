---
type: plan
feature: polish-09-string-externalisation
status: planned
tags:
  - type/plan
  - status/planned
  - feature/polish-09-string-externalisation
  - polish-backlog
---

# Polish 09 — String Externalisation Audit - Plan

> Polish backlog item (§12 → Content & copy): move hardcoded user-facing strings still living in
> Kotlin into `strings.xml`, per CLAUDE.md → "No hardcoded strings".

## Context

The codebase is already largely disciplined here — screens use `stringResource` / quantity strings
throughout. A first sweep for bare `Text("…")` / `contentDescription = "…"` literals in
`app/src/main/java/**` finds only **preview-only** cases (`HeroBackdrop.kt:165` `Text("Hero content")`,
`BoundaryOverpull.kt:319/337` `Text("Page content")`), which are inside `@Preview` composables and
are **not** user-facing.

So this is a **targeted audit**, not a big rewrite: the remaining risk is in subtler shapes that the
naive grep misses — string **concatenation** that builds UI text, `.toString()` / interpolation in
labels, hardcoded format/separator patterns, and any literals introduced by the other polish plans.
The deliverable is confidence that every user-visible string flows through `strings.xml`.

## Scope

**Included:**
- Audit `app/src/main/java/**` for user-facing string literals (direct, concatenated, interpolated)
  in composables and any UI-bound code.
- Move genuine user-facing strings into `strings.xml` (plurals where counts are involved) and
  replace with `stringResource` / `getQuantityString`.

**Excluded:**
- Log messages, exception messages, and other **developer-facing** strings (intentionally Kotlin).
- `@Preview`-only sample text (e.g. `"Hero content"`, `"Page content"`) — not shipped UI.
- Test fixtures and preview fixture data.

## Approach

Sweep with several patterns (not just bare-literal `Text`), triage user-facing vs developer-facing,
then externalise the user-facing ones:

- `Text(` / `contentDescription =` / `placeholder =` / `label =` with string literals;
- string concatenation and `"$…"` interpolation feeding a UI string (e.g. building a label by hand
  instead of a parameterised resource);
- hardcoded separators/units in labels (overlaps [[polish-08-title-standardisation-plan]] — defer
  the `Vol. NN` composition to that plan, just ensure its pieces are resources).

For each genuine user-facing string: add a resource with a clear key, use a placeholder/plural where
a value or count is involved, and replace the literal.

## Tasks

1. Run the audit patterns over `app/src/main/java/**`; produce the candidate list and triage
   user-facing vs developer-facing.
2. For each user-facing literal/concatenation: add a `strings.xml` resource (plural if counted) and
   replace with `stringResource` / `getQuantityString`.
3. Leave log/exception/preview strings in place.
4. `ktlintCheck`, `assembleDebug`, and a visual spot-check that wording is unchanged.

## Verification

- `ktlintCheck` clean; `assembleDebug` succeeds; `test` passes.
- A re-run of the audit patterns over shipped UI code returns only intentionally-excluded cases
  (logs, exceptions, `@Preview` sample text).
- Manual: spot-check the touched screens — wording and formatting unchanged.
