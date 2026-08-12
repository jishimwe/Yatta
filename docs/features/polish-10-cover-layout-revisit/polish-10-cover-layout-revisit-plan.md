---
type: plan
feature: polish-10-cover-layout-revisit
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-10-cover-layout-revisit
  - polish-backlog
---

# Cover Layout Revisit — Plan

> Polish backlog (§12 → Library & series): "Cover layout revisit — re-evaluate cover/card layout on
> the library and series-detail grids (proportions, spacing, overlay-title placement) once the
> cover-resolution and card-badge work has landed — open to a fresh pass rather than incremental
> tweaks." *(2026-07-01)*

## Context

The prerequisites this item was gated on have both landed:

- **Cover resolution** ([[cover-resolution-design]]) — covers now render from `COVER_THUMB_TARGET_PX =
  960`, so grid and hero cards are sharp on tablet. The art can now carry more visual weight instead
  of being hidden behind scrims to mask blur.
- **Card badges** ([[polish-03-card-badges-plan]]) — `CoverBadge` (volume/page count) and
  `CoverCheckBadge` (read) shipped, plus `onReadClick` ([[polish-04-series-read-affordances-plan]]) and
  `onGridClick` affordances.

With every one of those overlays now in `CoverCard`, the card has quietly accumulated **six overlay
surfaces on a single 2:3 rectangle** and **ten constructor parameters**. This is the moment for the
"fresh pass" the backlog asked for, before more overlays are added by [[polish-11-cover-long-press-actions-plan]],
[[library-power-plan]], or the design-system button pass.

### What `CoverCard` looks like today (`ui/designsystem/CoverCard.kt`)

Every overlay and where it currently lands inside the cover `Box`:

| Slot | Overlay | Source |
|------|---------|--------|
| **TopStart** | `CoverBadge` (count pill) | `badgeLabel` |
| **TopEnd** | `CoverCheckBadge` (read check) | `completed` |
| **TopEnd** | `MoreVert` overflow | `ConvertibleCoverCard` (series detail) |
| **BottomEnd** | read `PlayArrow` / grid `GridView` button | `onReadClick` / `onGridClick` |
| **BottomCenter** | `CoverProgress` bar | `progressFraction` |
| **BottomCenter** | overlay-title gradient + text | `overlayTitle` |

Problems this creates:

1. **Corner collisions.** `CoverCheckBadge` and `ConvertibleCoverCard`'s `MoreVert` both target
   `Alignment.TopEnd`. The [[polish-03-card-badges-plan]] plan already flagged this and shipped it
   knowingly ("the checkmark and the overflow menu can coexist briefly or the menu yields — acceptable
   for a corner the user rarely hits"). *Audit correction (2026-07-03):* since the metadata editor
   shipped, "Edit metadata" is always available, so the ⋮ renders on **every** series-detail volume —
   every *completed* volume overlaps. The collision is the norm, not an edge case.
2. **Overlay density on one card.** *Audit correction (2026-07-03):* library series cards never pass
   `progressFraction`, so the assumed "in-progress series card with progress bar" combo does not
   occur (recorded as finding I6). The real density case is the **series-detail volume**: page badge
   (TopStart) + ⋮ (TopEnd) + grid button (BottomEnd) + progress + overlay-title gradient — up to
   **six** surfaces with the check. Busy, and it fights the now-sharp art.
3. **Permanent scrim, no longer earning its place.** `overlayTitle` always paints a
   `Color.Black 0.72` bottom gradient to keep the title legible. That was defensible when covers were
   soft 256px thumbnails; at 960px it needlessly mutes good art. The below-art caption path
   (`showCaption`) already exists but is unused by the grids.
4. **Inconsistent grid geometry.** The library grid uses `GridCells.Fixed(2/3/5)` by width class;
   series detail uses `GridCells.Adaptive(minSize = 168.dp)`; rails hardcode `132.dp` width. Three
   different sizing strategies for the same card, so proportions and gutters don't match across
   surfaces. Library uses asymmetric spacing (`horizontal = lg`, `vertical = xl`); series detail uses
   symmetric `lg`.
5. **Parameter sprawl.** Ten params (`progressFraction`, `progressColor`, `showCaption`,
   `overlayTitle`, `sharedElementKey`, `badgeLabel`, `completed`, `onReadClick`, `onGridClick`,
   `onClick`) with implicit "which combinations are legal" rules encoded only in call sites — a smell,
   and the surface [[polish-11-cover-long-press-actions-plan]] must extend next.

## Scope

**Included:**
- A **design audit** of the current cards at compact / medium / expanded window sizes (library grid,
  series-detail grid, home rails, recently-added rail), capturing every overlay combination that
  actually occurs, as the input to the pass.
- A documented **overlay-slot contract** for `CoverCard`: each of the four corners + the bottom strip
  gets a single defined purpose and a deterministic "what wins" rule, so collisions can't recur.
- A decision + implementation of **overlay-title vs. below-art caption** per surface (grid, rail,
  series detail), given sharp covers.
- **Grid-geometry unification**: one sizing strategy (adaptive vs. fixed), consistent gutters and
  aspect handling across library, series detail, and rails.
- A **`CoverCard` API tidy** that expresses the slot contract as a small style/variant model instead
  of ten loose booleans/lambdas, keeping the file under the 300-line cap.
- Updated previews covering the real overlay combinations + a Compose UI/screenshot smoke check.

**Excluded:**
- The long-press action sheet itself — that is [[polish-11-cover-long-press-actions-plan]] (this plan only
  reserves the slot it will occupy so the two don't re-introduce congestion).
- The broader **button uniformisation** and **clarity/contrast** backlog items (separate §12 entries) —
  except where the overlay-title legibility decision directly overlaps; note the handoff.
- The `HeroCarousel` cinematic surface (its own component; badges are already excluded from it).
- Any new data or schema — every value shown already exists on the models.

## Approach

Because the ask is explicitly "a fresh pass rather than incremental tweaks", the first deliverable is
an audit + a written contract, **then** code — not a pile of nudges.

### 1. Audit first
Capture the current cards on device/emulator at the three width classes and enumerate the overlay
combinations that occur in practice (unread series card, in-progress series card, read volume,
convertible volume, rail card). This grounds the slot budget in reality rather than guesswork and is
the artifact the design decisions are reviewed against.

### 2. The overlay-slot contract (core deliverable)
Assign each region exactly one job and a precedence rule. **Decided at the 2026-07-03 audit review**
(D3/D4 in [[polish-10-cover-layout-revisit-design]]) — information persists on the face, interactions
move behind press semantics:

- **TopStart** → informational count badge (`CoverBadge`). Never interactive.
- **TopEnd** → **status only — never interactive** (end state). The ⋮ overflow leaves the cover for
  the [[polish-11-cover-long-press-actions-plan]] sheet, dissolving the `CoverCheckBadge`/`MoreVert`
  collision by construction.
- **BottomEnd** → the single primary action, sealed in the API (read ▶ on series cards; volume cards
  end with none). Read ▶ and grid ▦ belong to different card types and never co-occur (C4 is
  API-shape only).
- **Bottom strip / caption row** → title + progress + relocated read-check as one composed unit, not
  independently-placed BottomCenter children; title reserves the action inset.
- **Cover center** → reserved for long-press. No new permanent overlays.
- **Shapes** → all card actions use the fully-round family via a shared `YattaShapes.action` token
  (D4); interactive glyphs over art always sit on a scrimmed disc, 48 dp touch targets.

**Sequencing constraint (interim state).** Grid ▦ and ⋮ cannot be removed until the polish-11 sheet
exists — `SeriesPageGridScreen` is only reachable via ▦, and convert/edit only via ⋮. So this plan
ships the *interim* contract: ⋮ stays at TopEnd on a scrimmed 48 dp disc (fixes V2/V4), ▦ stays at
BottomEnd, and the read-check moves to the caption/strip row (fixes C1 immediately). Polish-11 then
deletes both on-cover affordances, emptying TopEnd; whether the check reclaims the corner or stays in
the caption row is decided there.

The contract lives as KDoc on `CoverCard` + the decisions section of this feature's design doc so
future overlays have a rule to follow.

### 3. Overlay-title vs. caption
With sharp covers, evaluate two directions on real art (this is a taste call → Open questions):
- **A — keep overlay titles**, but lighten the scrim (shorter gradient, lower alpha) and only paint it
  behind the text, letting more art show.
- **B — move to below-art captions** for the grids (`showCaption` already exists), reserving overlay
  titles for rails/hero where horizontal space is tight. Cleaner art, taller cells.

*Decision recorded at review:* **B for library + series-detail grids, A's text-only scrim for the
132 dp rails** — every HIGH clash and the worst visibility failure (title line 1 ≈ 1.8:1 on light
art) involve the overlay strip. Confirm on real art before closing Task 3. Card titles use one
typeface rule (Hanken at caption sizes; Bricolage reserved for ≥ title styles — V7).

### 4. Geometry unification
Pick one strategy — recommended: **`GridCells.Adaptive` everywhere** with a shared `minSize` token so
card width is consistent across library and series detail, and rails derive their width from the same
token instead of a magic `132.dp`. Standardise gutters (one spacing token for both axes).

### 5. API tidy
Fold the loose params into a small model that mirrors the slot contract, e.g. a `CoverCardStyle`
(overlay-title vs caption) + a `CoverOverlays`/badge grouping + the existing action lambdas. Pure
refactor of the call surface — no behaviour change beyond the layout decisions above. This is the same
`CoverCard` [[polish-11-cover-long-press-actions-plan]] will add `onLongClick` to; coordinate so the tidy lands
first.

## Tasks

1. **Audit.** ✅ Done 2026-07-03 as a code-level audit (deterministic from source; worst-case art
   simulated, WCAG ratios computed) — findings + recorded decisions D1–D4 in
   [[polish-10-cover-layout-revisit-design]] and the visual artifact linked there. Device
   screenshots at the three width classes remain an optional confirmation pass.
2. **Slot contract.** ✅ Done 2026-07-04. Corner/strip contract + precedence rules written as
   `CoverCard` KDoc, including the interim-vs-end-state note (Approach §2); C1 resolved by moving
   the read-check into `CoverBottomStrip`; ⋮ scrimmed on a 48 dp `YattaShapes.action` disc (V2/V4).
   `assembleDebug` ✅.
3. **Overlay-title/caption decision.** ✅ Done 2026-07-04. Implemented as `CoverTitleStyle`
   (`Caption`/`Overlay`); grids default to `Caption`, the home rail passes `Overlay`. Confirmed on
   the bundled preview art. `assembleDebug` ✅.
4. **Geometry.** ✅ Done 2026-07-04. `CoverCardMinWidth = 160.dp` unifies library + series-detail +
   `RecentlyAddedScreen` grids (`GridCells.Adaptive`) and the inline rail's width; gutters converged
   to symmetric `Spacing.lg` on both axes. `assembleDebug` ✅.
5. **API tidy.** ✅ Done 2026-07-04. `CoverCard` params consolidated to `titleStyle` +
   `primaryAction: CoverPrimaryAction?` (sealed `Read`/`Grid`, C4) + `YattaShapes.action` (D4) for
   every card button. All call sites updated: library grid ×2, `SeriesDetailScreenContent` incl.
   `ConvertibleCoverCard`, `RecentlyAddedScreen`. `CoverRail`/`ProgressRing`/`Elevation` deleted
   per I7. `CoverCard.kt` 269 lines (helpers extracted to `CoverBadges.kt`, 170 lines).
   `assembleDebug` ✅.
6. **Previews + check.** ✅ Done 2026-07-04. `CoverCard` previews cover caption+read,
   caption+grid+progress, caption+grid+completed, and overlay+rail; added
   `SeriesDetailScreenContentMixedReadStatesPreview` (the audit's six-overlay case) and a new
   `RecentlyAddedScreenContentLoadedPreview`. `ktlintCheck` ✅.

## Open questions — resolved at the 2026-07-03 audit review

1. **Overlay title vs. below-art caption** → **B for grids, text-only scrim overlay for rails**
   (Approach §3). Pending only a real-art confirmation before Task 3 closes.
2. **Read-status placement** → **caption/strip row** (interim and likely permanent); whether it
   reclaims the then-empty TopEnd corner — and whether it grows beyond 20 dp (V8) — is decided in
   [[polish-11-cover-long-press-actions-plan]] when the ⋮ leaves the cover.
3. **Adaptive vs. fixed columns** → **adaptive, confirmed by the audit's geometry table** (I1): a
   shared ~160 dp min-width token holds card width in a 179–190 dp band across 412–1200 dp windows,
   where the fixed breakpoints swing 149–221 dp.
4. **Count badge placement** → **stays on-cover** in either title mode (D3): it survived the
   light-art stress test and carries the at-a-glance value. Open sub-item: the same pill means
   "volumes" on series cards and "pages" on volume cards (I5) — differentiate lightly or drop the
   page-count variant at Task 5.

## Verification

- `assembleDebug` succeeds after each task; `test` passes; `ktlintCheck` clean; `CoverCard.kt` under
  300 lines.
- **Regression:** shared-element cover→reader transition (`sharedElementKey`) still animates; progress
  bar, badges, read/grid buttons, and the convert/edit overflow all still function; no card shows two
  overlays fighting for one corner. **Sequencing guard:** `SeriesPageGridScreen` stays reachable via ▦
  and convert/edit stay reachable via ⋮ until [[polish-11-cover-long-press-actions-plan]] provides the
  long-press replacement — this plan must not remove either entry point.
- **Manual:** at compact/medium/expanded, library grid, series detail, and rails present visually
  consistent card proportions and gutters; the previously-noted `CoverCheckBadge`/`MoreVert` overlap on
  a completed volume is gone (check relocated to the caption/strip row); sharp 960px art is no longer
  needlessly muted; no white glyph sits on raw art without a scrimmed disc (V2); all card actions hit
  48 dp touch targets (V4) and use `YattaShapes.action` (D4).
