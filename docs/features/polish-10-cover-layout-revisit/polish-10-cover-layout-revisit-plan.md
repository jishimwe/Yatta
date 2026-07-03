---
type: plan
feature: polish-10-cover-layout-revisit
status: planned
tags:
  - type/plan
  - status/planned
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
   for a corner the user rarely hits"). A convertible **and** completed volume genuinely overlaps.
2. **Overlay density on one card.** An in-progress series card can simultaneously show: count badge
   (TopStart) + read button (BottomEnd) + progress bar + overlay-title gradient (BottomCenter). That's
   four affordances plus the scrim on a small cell — busy, and it fights the now-sharp art.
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
Assign each region exactly one job and a precedence rule. Proposed starting point (to confirm at
review):

- **TopStart** → informational count badge (`CoverBadge`). Never interactive.
- **TopEnd** → **status OR overflow, never both.** Precedence: an interactive overflow affordance
  (the future long-press entry / convert menu) wins the corner; read-status moves to a **corner ribbon
  or a small check tucked into the title strip** rather than a second TopEnd chip. This resolves the
  known `CoverCheckBadge` vs `MoreVert` collision by construction.
- **BottomEnd** → the single primary action button (read *or* grid, mutually exclusive already).
- **Bottom strip** → progress bar and, when in overlay-title mode, the title — as one composed strip,
  not two independently-placed BottomCenter children, so they lay out against each other.

The contract lives as KDoc on `CoverCard` + a short note in this feature's design doc so future
overlays have a rule to follow.

### 3. Overlay-title vs. caption
With sharp covers, evaluate two directions on real art (this is a taste call → Open questions):
- **A — keep overlay titles**, but lighten the scrim (shorter gradient, lower alpha) and only paint it
  behind the text, letting more art show.
- **B — move to below-art captions** for the grids (`showCaption` already exists), reserving overlay
  titles for rails/hero where horizontal space is tight. Cleaner art, taller cells.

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

1. **Audit.** Screenshot library grid, series-detail grid, and both rails at compact/medium/expanded;
   enumerate the occurring overlay combinations. Write findings into the design doc stub. (No code.)
2. **Slot contract.** Write the corner/strip contract + precedence rules as `CoverCard` KDoc; resolve
   the `CoverCheckBadge` ↔ `MoreVert` TopEnd collision per the contract. `assembleDebug`.
3. **Overlay-title/caption decision.** Implement the chosen direction (Option A or B from Open
   questions) in `CoverCard`; if captions win for grids, wire `showCaption` at the grid call sites and
   drop `overlayTitle = true` there. `assembleDebug`.
4. **Geometry.** Unify library + series-detail + rails onto one sizing strategy and shared spacing
   tokens (`LibraryScreenContent.LibraryGrid`, `SeriesDetailScreenContent`, the recently-added rails).
   `assembleDebug`.
5. **API tidy.** Consolidate `CoverCard`'s params into the style/overlay model expressing the
   contract; update every call site (library grid, series detail incl. `ConvertibleCoverCard`, rails,
   `RecentlyAddedScreen`, `SeriesPageGridScreen` if it uses cards). Keep `CoverCard.kt` < 300 lines
   (extract if needed). `assembleDebug`.
6. **Previews + check.** Update `CoverCard` / grid previews to the real combinations; visual pass at
   all three width classes; `ktlintCheck`.

## Open questions

1. **Overlay title vs. below-art caption for the grids** (Option A vs. B in Approach §3). This is the
   central taste call and the reason the item was left "open to a fresh pass" — recommend deciding on
   real art at review, possibly per-surface (rails keep overlay, grids go caption).
2. **Read-status placement** once it vacates the TopEnd corner: corner ribbon, dim/checkmark on the
   title strip, or a subtle full-cover treatment for finished volumes? Affects the slot contract.
3. **Adaptive vs. fixed columns**: adaptive gives consistent card size but variable column count;
   fixed gives a predictable grid but variable card size. Recommend adaptive — confirm.
4. Should the **count badge move below-art with the caption** (Option B), or stay as a cover overlay
   even when the title does not? (Keeping it on-cover preserves the at-a-glance count.)

## Verification

- `assembleDebug` succeeds after each task; `test` passes; `ktlintCheck` clean; `CoverCard.kt` under
  300 lines.
- **Regression:** shared-element cover→reader transition (`sharedElementKey`) still animates; progress
  bar, badges, read/grid buttons, and the convert/edit overflow all still function; no card shows two
  overlays fighting for one corner.
- **Manual:** at compact/medium/expanded, library grid, series detail, and rails present visually
  consistent card proportions and gutters; the previously-noted `CoverCheckBadge`/`MoreVert` overlap on
  a completed convertible volume is gone; sharp 960px art is no longer needlessly muted.
