---
type: design
feature: polish-10-cover-layout-revisit
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-10-cover-layout-revisit
  - polish-backlog
---

# Cover Layout Revisit — Design

> All six tasks shipped 2026-07-04. A visual version of the Task 1 audit (1 px = 1 dp CSS mockups
> of every finding) lives at the "Cover Layout Design Audit" artifact:
> https://claude.ai/code/artifact/c63be61f-314d-4ab4-8cf6-8a20f776b2fb

## Audit (Task 1) — 2026-07-03, code-level @ `3109cb3`

Method: reconstructed every card state from the code (exact dp/alpha values) and computed WCAG
contrast against worst-case (light) cover art. Device screenshots at the three width classes
remain a follow-up confirmation; every finding below is deterministic from the source.

### Corrections to the plan's assumptions

1. **Library series cards never show a progress bar** — the library grid does not pass
   `progressFraction` (`LibraryScreenContent.kt:464`). The plan's "in-progress series card"
   combo does not occur. Series-level progress is hero-only today (recorded as I6 below).
2. **The ⋮ overflow is universal on series detail**, not convertible-only: "Edit metadata" is
   always available, so `ConvertibleCoverCard` is the path for *every* volume. The
   check ↔ overflow collision (C1) hits every completed volume, and the six-overlay card is the
   series-detail norm.

### Overlay combinations that actually occur

| # | Surface (call site) | Overlays |
|---|--------------------|----------|
| A | Library grid series card (`LibraryScreenContent.kt:464`) | overlay title + vol badge + read ▶ + shared element |
| B | Home inline rail + Recently-added screen (`:414`, `RecentlyAddedScreen.kt:132`) | overlay title + vol badge |
| C | Series-detail volume, in progress (`SeriesDetailScreenContent.kt:522`) | overlay title + page badge + ⋮ + grid ▦ + progress — **5 overlays** |
| D | Series-detail volume, completed | C + check — **6 overlays**, check and ⋮ overlapping |
| E | `showCaption` below-art mode | built, production-unused (Option B mechanism) |

### Findings — clashes

| ID | Finding | Sev | Where |
|----|---------|-----|-------|
| C1 | `CoverCheckBadge` (8–28 dp from TopEnd) and 32 dp ⋮ button (0–32 dp) physically overlap; ⋮ glyph strikes the check | HIGH | `CoverCard.kt:165`, `SeriesDetailScreenContent.kt:533` |
| C2 | Overlay title is `fillMaxWidth()` with no end inset → long titles run under the BottomEnd read/grid button (every library series card, every series-detail volume) | HIGH | `CoverCard.kt:128–139` |
| C3 | Progress bar (bottom 8–11 dp, z-topmost) crosses the title's last-line descender zone — 3 dp colored strike-through on g/y/p | MED | `CoverCard.kt:143–153` |
| C4 | API allows `onReadClick` and `onGridClick` simultaneously — but read ▶ (series cards) and grid ▦ (volume cards) belong to different card types and never legitimately co-occur; API-shape concern only, exclusivity lives in convention instead of the type system | LOW | `CoverCard.kt:174,199` |
| C5 | Hero pager dots: 12 dp top padding, no `statusBarsPadding()` → dots sit under the status-bar icons on device | MED | `HeroCarousel.kt:167–182` |
| C6 | Recently-added rail: `SectionHeader` bakes in `top = xl`; caller's `padding(top = 0.dp)` adds rather than replaces → 24 dp trapped space | LOW | `LibraryScreenContent.kt:397`, `SectionHeader.kt:29` |

### Findings — visibility (worst-case light art; WCAG needs 4.5:1 text / 3:1 UI)

| ID | Finding | Measured | Sev |
|----|---------|----------|-----|
| V1 | Overlay-title gradient only reaches full 0.72 in its bottom quarter → line 1 of a 2-line title ≈ **1.8:1** on white art (line 2 ≈ 4.6:1). The scrim mutes art everywhere and protects almost nothing | 1.8:1 | HIGH |
| V2 | ⋮ overflow is white with **no scrim** — 1.0:1 on white art (invisible); the only unprotected glyph, on every series-detail volume. Grid ▦ with its black .60 disc gets 5.7:1 | 1.0:1 | HIGH |
| V3 | Progress track (white .20) ≈ 1:1 on light art; orange fill 2.8:1 (< 3:1 UI) | 1.0/2.8 | MED |
| V4 | Touch targets: ⋮ 32 dp, read/grid 36 dp, search/refresh 40 dp — all < 48 dp minimum | — | MED |
| V5 | ✅ **FIXED 2026-07-17** ([[unified-controls-seed-guardrail-design]]) — `clampSeed` (the 4.5:1 guard) is only applied in the reader; hero CTA/dots/eyebrow use the raw Palette swatch → white CTA text on a pastel seed ≈ **1.4:1**. Hero CTA now derives its label via `onSeedColor` (≥4.58:1 by construction); eyebrow/dots/progress now clamp as ink. Measured on device: 3.13:1 → 6.71:1 | 1.4:1 | HIGH |
| V6 | Light theme: `HeroBackdrop` bottom scrim fades to `background` (`#FAF8F5`) while hero/series bottom strips draw hardcoded white text + white track there ≈ 1.1:1 | 1.1:1 | MED |
| V7 | Overlay title = Bricolage (display face) forced into `labelMedium` at 12 sp with +0.5 sp tracking; caption mode uses Hanken — one element, two typographic voices | — | MED |
| V8 | Check badge: 20 dp, blends into orange-heavy covers; the state collectors most want at a glance is the smallest mark | — | LOW |

### Findings — consistency

| ID | Finding | Sev |
|----|---------|-----|
| I1 | Three sizing strategies. Card widths (dp) at 412/600/840/1200 dp: library `Fixed(2/3/5)` → 182/179/**149**/**221**; series `Adaptive(168)` → 182/179/**190**/181; recently-added `Adaptive(132)` → 182/179/149/**132**; rails hardcoded 132. At 840 dp a volume card is 28 % larger than a series card; the relation inverts by 1200 dp | HIGH |
| I2 | Gutters: library + recently-added `16×24` asymmetric; series detail `16×16` symmetric | MED |
| I3 | Progress color: cards → theme primary (orange dark / **blue light**); series strip → `CoverProgress`'s hardcoded `#FF6B35` default; hero → seed color. Three colors, one signal; brand literal duplicated outside the theme | MED |
| I4 | Five ad-hoc black scrim alphas (`.72 .65 .60 .40 .30`) + surface `.72` — no scrim token | MED |
| I5 | Same black pill = "6 vols" on series cards, "212 pages" on volume cards — one visual, two meanings | LOW |
| I6 | Series cards carry no reading-progress signal (see plan correction 1) — should be a recorded decision, not a missing parameter | LOW |
| I7 | Dead design material: `CoverRail`, `ProgressRing`, `Elevation` tokens unreachable; `showCaption` production-unused; `clampSeed` applied by 1 of 4 seed consumers | LOW |

### Proposed slot contract (input to Task 2)

- **TopStart — information only.** The count badge. Never interactive, max one pill.
- **TopEnd — one interactive affordance.** Overflow / long-press entry on a scrimmed disc
  (same black .60 treatment as the grid button — fixes V2). Interactive always wins the corner;
  read-status never renders here (fixes C1 by construction).
- **BottomEnd — the single primary action.** Read ▶ *or* grid ▦ as one sealed slot (fixes C4),
  48 dp touch target (V4).
- **Bottom strip — one composed unit.** Title (+ relocated read-check) + progress laid out
  against each other: text reserves the action inset (C2); bar sits below the line box, flush
  with the card edge (C3, V3).
- **Cover center — reserved** for [[polish-11-cover-long-press-actions-plan]]. No new permanent
  overlays.

### Recommendation on the central taste call (plan Open Q1/Q2/Q4)

**Option B (below-art captions) for the library and series-detail grids; overlay titles kept on
the 132 dp rails with a flat text-scrim (≈ .55 behind the text box only).** Every HIGH clash and
the worst visibility failure involve the overlay strip; captions kill V1/C2/C3 in one move for
~24 dp of cell height. Count badge stays on-cover in either option (survives the stress test,
carries the at-a-glance value). Read-status moves to the strip/caption row. Confirm on real art
at review.

### Recorded decisions (2026-07-03 review)

- **D1 — Elevation tokens: delete; depth stays tonal.** The `Elevation` object contradicts the
  design language ("no elevation — the art is the surface") and shadows are near-invisible on
  `#0B0C0F`. Depth = `surfaceContainer` tonal ramp + scrims + reader glass blur. The one
  legitimate shadow use on a dark canvas — transient lift while pressed/dragged — is reserved
  for polish-11's long-press pick-up and lands then as a motion token in `Motion.kt`.
  Elevation as an event, not a property.
- **D2 — Iconography: vendor ~14 icons, retire stock Material.** The app uses exactly 14
  distinct `Icons.Filled.*` glyphs — the only generic-looking element left in the app. No
  library dependency: hand-vendor `ImageVector`s in `designsystem/icons/`. First choice
  **Phosphor** (MIT; filled weight on covers, regular stroke in chrome); fallbacks Lucide
  (ISC), Material Symbols Rounded (Apache 2.0). Rule over set: filled on covers, stroked in
  chrome, one family everywhere.
- **D3 — Card face: information persists, interactions move behind press semantics.** Every
  clash and both invisible-element failures involve the *interactive* overlays; the
  informational ones survived the light-art stress test. Face keeps art + badge + read-status +
  progress (+ title per the A/B call); tap opens; polish-11's long-press sheet absorbs the
  rest. Read ▶ **stays** (earned exception: one-tap resume from polish-04, and the only action
  its card type has — read ▶/series and grid ▦/volume never co-occur). Grid ▦ and ⋮ **demote
  to long-press**. TopEnd empties → C1 and V2 dissolve by construction.
  - **Contract delta vs the Task-2 sketch:** TopEnd simplifies from "interactive wins, status
    relocates" to **"status only — never interactive"** (end state). Open item: whether the check
    grows (V8) once it owns a corner.
  - **Sequencing constraint (verified 2026-07-03):** ▦ and ⋮ cannot be removed before the polish-11
    sheet exists — `SeriesPageGridScreen` is only reachable via ▦, convert/edit only via ⋮. So
    polish-10 ships the *interim* contract: ⋮ stays at TopEnd on a scrimmed 48 dp disc (fixes
    V2/V4), ▦ stays at BottomEnd, and the read-check moves to the caption/strip row (fixes C1
    immediately). Polish-11 deletes both on-cover affordances and decides whether the check
    reclaims the then-empty corner or stays in the caption row. D3's "decided card" mockups show
    the end state.
  - **Trade-off recorded for [[polish-11-cover-long-press-actions-plan]]:** long-press is
    undiscoverable; acceptable only because nothing behind it is primary. Add a discoverability
    note there (one-time hint, or mirror the actions in the series-detail header).
- **D4 — One shape language for buttons: fully round ("if you can press it, it's round").**
  Today the hero/series CTAs are pills, card/cluster buttons are circles, back/⋮ are
  containerless ripples, and the + FAB's 20 dp "squircle" token only renders as a circle
  because the button happens to be 40 dp; "pill" is spelled three ways
  (`RoundedCornerShape(50)`, `percent = 50`, `999.dp`) and two screens use
  `MaterialTheme.shapes.*` instead of `YattaShapes`. Decision: **the fully-rounded family, not
  squircles** — pill for labeled buttons, circle for icon-only; geometrically one shape
  (`CircleShape`, aspect decides). Rationale: content owns the squared radius ramp
  (chip 4 → cover 8 → card 12 → hero 16), so squircle buttons would blur into badges/cards;
  full-round makes "interactive" legible at a glance — the shape-level twin of D3's
  info-vs-interaction split — and differentiates from stock M3's squircle-FAB identity.
  - Implementation: one semantic token `YattaShapes.action = CircleShape` replaces `fab` and
    every pill/circle literal; back/⋮ stay containerless in plain app bars but get the
    scrimmed-disc circle whenever over art/backdrop (V2's lesson applied consistently); retire
    the `MaterialTheme.shapes.*` stragglers. M3 Expressive's press shape-morph (which morphs
    from round) stays available as a later flourish.
  - Lands with the §12 **button-uniformisation** backlog item; recorded here so Task 5 doesn't
    re-derive it for the card buttons.

### Quick wins outside the card (this pass or before)

Clamp seed inside `rememberCoverSeedColor` (V5, one-line class of fix) · `statusBarsPadding()`
on hero dots (C5) · theme-derive bottom-strip whites (V6) · scrim tokens (I4) · delete
`CoverRail`/`ProgressRing`/`Elevation` (I7) · fix `SectionHeader` rhythm override (C6).

## Slot contract (Task 2) — shipped 2026-07-04

Implemented as KDoc on `CoverCard` (`ui/designsystem/CoverCard.kt`) matching the audit's proposed
contract, with the interim-state carve-out spelled out:

- **TopStart** — `badgeLabel` only. Never interactive.
- **TopEnd** — reserved for the card's face; interim callers (series-detail's ⋮) may still overlay
  their own interactive affordance here, now on a scrimmed 48 dp `YattaShapes.action` disc instead
  of a bare white glyph (fixes V2/V4). Polish-11 empties this corner for good.
- **BottomEnd** — `primaryAction: CoverPrimaryAction?`, a sealed `Read`/`Grid` union (fixes C4 —
  the type system now forbids both actions on one card, not just convention).
- **Bottom strip** — `CoverBottomStrip` (`ui/designsystem/CoverBadges.kt`) composes title + the
  read-check (relocated off TopEnd, dissolving the check/⋮ collision — C1) + progress as one unit.
  The strip reserves `Spacing.xxxl + Spacing.xs` of end-padding whenever `primaryAction != null`,
  so a two-line title never runs under the button (fixes C2).
- **Cover center** — untouched; still reserved for polish-11.

`CoverCheckBadge` itself (the colored-circle check) was already legible without a scrim (only the
bare ⋮ glyph was the V2 problem), so it moved as-is into the strip's leading position.

## Title treatment (Task 3) — shipped 2026-07-04

Implemented the recorded decision as `CoverTitleStyle { Caption, Overlay }` (default `Caption`):

- **Caption** (library grid, series detail, `RecentlyAddedScreen`) — title renders below the art
  via `CoverBottomStrip(isOverlay = false)`, no scrim, `onSurfaceVariant` text.
- **Overlay** (132→160 dp rails only: the home-screen "recently added" inline rail) — title renders
  over the art via `CoverBottomStrip(isOverlay = true)` with a flat gradient scrim
  (`0.35f→Transparent, 1f→Black·0.55`) reaching further up than the old full-bleed `0.72` gradient,
  so more art shows through.
- **Typeface (V7)** — both modes now render the title in Hanken Grotesk at `labelMedium`; the old
  overlay path's Bricolage-in-a-caption-size mismatch is gone. Bricolage stays reserved for
  headline-and-up styles (series name, hero title).

Confirmed acceptable on the bundled preview art (`CoverCardOverlayRailPreview`,
`SeriesDetailScreenContentMixedReadStatesPreview`); no real-device art swap was in scope for this
pass.

## Geometry unification (Task 4) — shipped 2026-07-04

One token, `CoverCardMinWidth = 160.dp` (`ui/designsystem/CoverCard.kt`), replaces the three
divergent strategies I1 found:

| Surface | Before | After |
|---|---|---|
| `LibraryScreenContent.LibraryGrid` | `GridCells.Fixed(2/3/5)` by width class | `GridCells.Adaptive(CoverCardMinWidth)` |
| `SeriesDetailScreenContent` | `GridCells.Adaptive(168.dp)` | `GridCells.Adaptive(CoverCardMinWidth)` |
| `RecentlyAddedScreen` | `GridCells.Adaptive(132.dp)` | `GridCells.Adaptive(CoverCardMinWidth)` |
| home "recently added" inline rail | `Modifier.width(132.dp)` | `Modifier.width(CoverCardMinWidth)` |

`LibraryGrid`'s width-class column count (and its `currentWindowAdaptiveInfo`/
`WindowWidthSizeClass` dependency) is gone — `GridItemSpan(maxLineSpan)` replaces the old
`GridItemSpan(columns)` for the full-width banner/section items, matching the pattern
`SeriesDetailScreenContent` already used.

Gutters (I2) are now symmetric `Spacing.lg` (16 dp) on both axes in all three grids — library's
old asymmetric `16×24` converged onto series-detail's existing `16×16`. Outer `contentPadding`
(top/bottom insets, which differ legitimately per screen — hero overlap, app-bar inset) was left
alone; only the inter-card `Arrangement.spacedBy` gutter was unified.

**Bonus fix (C6):** `SectionHeader` gained a `topPadding: Dp = Spacing.xl` param so the
"recently added" section header can actually zero out its internal rhythm — the previous
`Modifier.padding(top = 0.dp)` wrapper was a no-op next to `SectionHeader`'s own internal
`padding(top = Spacing.xl)`, trapping 24 dp of dead space above the row.

## API tidy (Task 5) — shipped 2026-07-04

`CoverCard` went from 10 params (`progressFraction`, `progressColor`, `showCaption`,
`overlayTitle`, `sharedElementKey`, `badgeLabel`, `completed`, `onReadClick`, `onGridClick`,
`onClick`) to 9, with the two boolean/lambda pairs that encoded "legal combination" rules folded
into types instead of caller convention:

```kotlin
fun CoverCard(
    coverPath: String?,
    title: String,
    modifier: Modifier = Modifier,
    titleStyle: CoverTitleStyle = CoverTitleStyle.Caption,
    progressFraction: Float = 0f,
    progressColor: Color? = null,
    completed: Boolean = false,
    badgeLabel: String? = null,
    primaryAction: CoverPrimaryAction? = null,
    sharedElementKey: Any? = null,
    onClick: () -> Unit = {},
)
```

- `overlayTitle: Boolean` + `showCaption: Boolean` (two independent, partially-overlapping flags)
  → one `CoverTitleStyle` enum.
- `onReadClick` + `onGridClick` (both nullable lambdas, legal-exclusivity by convention only, C4)
  → one `primaryAction: CoverPrimaryAction?` sealed on `Read`/`Grid`.

`CoverCard.kt` stayed under the 300-line cap by extracting the two new private-turned-shared
helpers — `CoverActionButton` (the 48 dp `YattaShapes.action` disc) and `CoverBottomStrip` — into
`CoverBadges.kt` alongside `CoverBadge`/`CoverCheckBadge`, which they compose with. Final sizes:
`CoverCard.kt` 269 lines, `CoverBadges.kt` 170 lines.

**Call sites updated:** library grid ×2 (main series card + inline recently-added rail),
`SeriesDetailScreenContent` (the plain-`CoverCard` branch and `ConvertibleCoverCard`),
`RecentlyAddedScreen`. `SeriesPageGridScreen` confirmed to not use `CoverCard` (unaffected).
`ConvertibleCoverCard`'s own ⋮ overflow (external to `CoverCard`, series-detail-specific) was
fixed in place to the same scrimmed-48-dp-disc treatment rather than folded into `CoverCard`'s API,
since it's a series-detail concern (convert/edit menu), not a generic card overlay.

**I5 (badge pill ambiguity) — no code change.** The pill background is visually identical for
"volumes" and "pages," but the label text already disambiguates them (`"6 vols"` vs.
`"212 pages"`, via the existing distinct plural string resources) — judged sufficient
differentiation for a LOW-severity finding; not worth an icon or a second badge variant.

**Dead code removed (I7):** `CoverRail.kt`, `ProgressRing.kt`, and the `Elevation` object in
`YattaShapes.kt` — all confirmed unreferenced outside their own file/preview before deletion.

**Out of scope, left for their own backlog items:** `HeroCarousel`/`HeroBackdrop` (V5 seed-color
clamping, V6 light-theme scrim contrast, C5 status-bar dots inset) — explicitly excluded per this
plan's Excluded section; D2 (icon vendoring) and the rest of D4 (app-wide button shape pass beyond
the card) — recorded decisions that land with the §12 button-uniformisation item; I4 (a
cross-file scrim-alpha token) — touches the excluded hero surfaces too broadly for this pass.

## Verification

`assembleDebug`, `test`, and `ktlintCheck` all pass. Previews updated/added to cover the real
combinations: `CoverCard` (caption+read, caption+grid+progress, caption+grid+completed,
overlay+rail), `SeriesDetailScreenContentMixedReadStatesPreview` (unread/in-progress/completed
volumes side by side, each with the ⋮ overflow — the audit's "six overlays" case), and a new
`RecentlyAddedScreenContentLoadedPreview` (previously had none). No androidTest/screenshot
coverage exists for these screens to regress.
