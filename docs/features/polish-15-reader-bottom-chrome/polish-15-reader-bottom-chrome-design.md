---
type: design
feature: polish-15-reader-bottom-chrome
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-15-reader-bottom-chrome
---

# Reader Bottom Chrome — Design

Fixes the reader's bottom bar on two axes reported together: it was **illegible over bright pages**,
and it was **the last shared container in the app** while every other chrome surface had moved to
floating glass. Discharges task 4 of [[floating-glass-chrome-plan]], diverging from that task's
written shape — see [Divergence](#divergence-from-task-4).

Shipped 2026-07-16 in three commits: material fix → dock → file split.

## The bug: the glass was never anchored

The chrome palette was tuned against a dark backdrop. Comic pages are mostly white paper.

A single `HazeTint(black @ 55%)` **darkens** but does not **floor** luminance: over white paper it
composites to ≈`#737373`, mid-grey. The tracker then drew *fixed* mid-greys onto a surface that had
drifted up to meet them. Measured against the composited surface (WCAG relative luminance):

| Element | Colour | Bright page | Dark page | Needs |
|---|---|---|---|---|
| Total `/533` | `#6B7079` | **1.05:1** | 4.2:1 | 4.5:1 |
| "X left" label | seed on seed@12% | **1.61:1** | 4.9:1 | 4.5:1 |
| Grid icon | `#A8ADB7` | **2.11:1** | 8.9:1 | 3:1 |
| Base rail | white@14% | **1.31:1** | 3.4:1 | 3:1 |
| Current page `11` | `#F2F3F5` | 4.29:1 | 17.9:1 | 3:1 (24sp) |

The same code over a dark page reads fine, which is why this survived to a screenshot. The one
element that held was the only one using the glass system's own `GlassContentColor`.

**The ceiling result.** At a 55% tint over white paper, even pure `#F2F3F5` only reaches 4.29:1 —
so *no* choice of content colour could fix secondary text. The tint had to change; recolouring alone
was mathematically insufficient. This is the load-bearing finding.

### The rule that came out of it

> On glass whose luminance varies with the backdrop, content must be **white-with-alpha**, not a
> fixed grey. An alpha composites *against* the surface and holds a fixed step above it on any
> page; a fixed grey drifts into it.

Encoded as `GlassMutedColor = white@62%` in `FloatingGlass.kt`, replacing `#6B7079` on glass.
(`ScrubCard` keeps `#6B7079` — it sits on a solid `#16171B` card, not on glass, so it is not exposed
to backdrop drift. It reads 3.61:1 at 10sp, which is a real but separate and pre-existing shortfall.)

### Material changes

| Token | From | To | Result on white paper |
|---|---|---|---|
| Glass tint | black@55% | **black@72%** | surface floors at ≈`#474747` |
| Muted text | `#6B7079` | **white@62%** | 1.05:1 → **4.72:1** |
| Grid icon | `#A8ADB7` | **`#F2F3F5`** | 2.11:1 → **8.32:1** |
| Base rail | white@14% | **white@42%** | 1.31:1 → **3.07:1** |
| "X left" chip | seed@12% wash + seed text | **solid seed + black ink** | 1.61:1 → **≥4.5:1** |

The tint is raised in **both** the shared `FloatingGlass` recipe and the reader's duplicate of it, so
the app keeps one material. Every other floating-glass screen benefits: `#F2F3F5` on chrome over
bright cover art goes 4.29:1 → 8.32:1. Over dark backdrops nothing changes — 55% and 72% both
composite to near-black.

**Why black ink on the seed chip is safe.** `ReaderScreen.kt:35` already routes the seed through
`clampSeed()`, whose guarantee *is* ≥4.5:1 against `Color.Black`. The chip leans on exactly that
property, so no luminance branch is needed. This coupling is load-bearing and non-obvious — it is
commented at the call site. If `clampSeed` is ever removed from the reader path, the chip's ink must
become luminance-picked.

> The seed's floor is against **black**, not against the dock's `#474747` glass. A seed sitting at
> `clampSeed`'s minimum lands ≈2:1 against the glass — the chip's *fill* can therefore be a weak
> shape even though its *text* is guaranteed. Typical seeds (`#FF6B35` → 3.26:1) clear it. Not
> addressed; flagged if solid seed fills spread further.

## The dock

The slab was full-bleed with no border, shadow or radius, wrapping the gesture bar, at a 20dp inset
against the top chrome's 18dp, with a 48dp button against the chrome's 44dp module.

It is now one `FloatingGlassPanel`:

- inset to the **same 18dp gutter** as the top chrome, so its edge lines up with the back circle;
- `navigationBarsPadding() + 12dp`, so it **floats clear** of the gesture bar instead of wrapping it;
- `YattaShapes.panel` = `RoundedCornerShape(28.dp)` — deliberately not the pill's 999.dp, which
  would read as a lozenge when the thumbnail grid expands the dock to ~45% of screen height;
- grid button at **44dp**, matching the chrome module.

### `FloatingGlassPanel` — the third primitive

`FloatingGlass.kt` now offers circle → pill → **panel**, all on one `floatingGlassSurface` recipe.
The panel exists for *one continuous control plus the readouts belonging to it*. It provides
`GlassContentColor` via `LocalContentColor` and takes intrinsic height so content can grow into it.

`ReaderControlSurface` became dead — the panel carries the one Haze recipe — so it and its preview
were deleted, and its file, no longer containing its namesake, is now `ReaderTopBar.kt`.

### Row order

The grid button sits **between** the two readouts (user directive), so the row reads
*position → jump → remaining*, mirrored under RTL by swapping the outer two. `SpaceBetween` lands it
within ~2dp of centre because the readouts are near-equal width; it is not pinned to true centre, so
it drifts slightly with extreme page counts. Accepted.

## Divergence from task 4

Task 4 specified fragmenting the numerals row into **three pills** (identity, "X left", grid) plus a
**separate floating rail strip**. Shipped as **one dock** instead, chosen from three costed
directions (Fragment / Dock / Vanish).

The reasoning is that task 4's own principle — *things sharing one gesture stay one piece; things
independently tappable don't* — argues **for** the dock once applied to what the bottom actually
contains. The top bar fragmented because four independently pressable controls were crammed into one
container. The bottom has one drag control, two readouts belonging to it, and one button.
Fragmenting the readouts would add chrome to satisfy a rule whose reason does not apply, and produce
pills that float but can never be pressed.

Two further departures:

- **No identity pill.** Task 4 wanted `seriesVolumeLabel` here too; the top chrome already shows it
  a screen-height above. Numerals kept instead.
- **Rail stays in the container.** It is the dock's reason for existing, not a tenant.

Rejected alternatives, for the record:

- **Fragment** — two stacked floating rows is *more* chrome at the scarcest edge; a full-width
  floating "strip" is a shape the system does not otherwise have.
- **Vanish** — hairline only, numerals via `ScrubCard` on drag. Genuinely attractive (max page area,
  zero shared containers, diagonal symmetry with the top-trailing circle) but trades a known-good
  affordance for a bet, and puts a hairline in the gesture-nav strike zone. Revisit once the dock
  has been lived with.

## File split

`PageTracker.kt` (761 lines) → `PageTracker.kt` (382) + `PageTrackerTrack.kt` (418), verified
byte-identical apart from the two tracks widening `private` → `internal` (Kotlin's `private` is
file-scoped). `ScrubCard` stays `private` — both callers moved with it.

**Still over the 300-line guideline.** Going further would mean separating the two tracks from each
other; the remaining bulk is the per-axis gesture handlers, whose duplication cannot be factored out
without editing the scrub math that [[floating-glass-chrome-plan]] puts out of scope. Left as-is
deliberately — the shared `awaitEachGesture` block is the obvious target if that exclusion lifts.

## Untouched

Scrub math, RTL anchoring, commit-on-release, the drag-up/expand mechanism, `ScrubCard`'s numeric
readout, and the webtoon `VerticalTrack`'s edge placement.

## Verification

`ktlintCheck`, `assembleDebug`, and `test` (36 classes) green after each of the three commits.

**Not verified on device** — no emulator or attached device was available in the implementing
session, matching [[polish-12-multiple-library-roots-design]] and [[polish-13-metadata-edit-sheet-design]]. Every
claim above is either arithmetic or a build result. The following need eyes on a screen:

- the dock over a bright page and a dark page, and over a colour-heavy cover;
- the thumbnail grid expanding into the 28dp-radius dock and collapsing;
- webtoon mode: the dock collapses to a short numerals-only capsule and the vertical rail still
  floats free at the edge;
- RTL: readouts swap, grid stays centre;
- whether **white@42%** on the rail reads as a hairline or as a heavy line — the contrast/restraint
  trade was called at 42% to clear 3:1, and is the most likely thing to want tuning;
- whether **72%** still reads as *glass* over cover art on the library and series-detail screens, or
  starts to look like a flat scrim.
