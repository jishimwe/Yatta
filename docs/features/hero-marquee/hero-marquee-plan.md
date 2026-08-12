---
type: plan
feature: hero-marquee
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/hero-marquee
---

> **Build status (2026-07-26).** Implemented, green (`ktlintCheck` / `assembleDebug` /
> `testDebugUnitTest`), and **device-verified on the Tab S11** for checklist items 1, 2, 3 (partly), 4,
> 9 and 10 — the first pass on hardware found five defects that no amount of reading caught, all fixed
> and re-verified; see [[#What the device found]]. Still outstanding: items 5 (unmatched series), 6
> (phone/compact width), 7 (reduce motion), 8 (contrast across palettes), 11 (landscape not broken).
> Deviations from this plan are in [[#As built]]. No design doc written yet.

# Hero Marquee - Plan

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

Implementation is complete and green; the open boxes are the device checklist.

- [x] Layers 2–4 built: `HeroSubject`, `HeroFacts`, `YattaHero`, numeral, fact line, action row, sheet wiring
- [x] Device-verified items 1, 2, 3 (partly), 4, 9, 10 — five defects found on hardware, fixed and re-verified
- [ ] Item 5 — unmatched series
- [ ] Item 6 — phone / compact width
- [ ] Item 7 — reduce motion
- [ ] Item 8 — contrast across palettes
- [ ] Item 11 — landscape not broken
- [ ] Write `hero-marquee-design.md`

## Context

Metadata fetch shipped. Every matched series carries an author, artist, year, demographic, status
and genre list in `series.fetched_json`, and **no hero on either screen renders any of it** — only
`SeriesSheetViewModel` ever decodes that column.

Four problems, all confirmed against the code:

| | |
|---|---|
| **D1** | `HeroTextBlock` sets `subtitle = null` for every `HeroPage.Tome`, so the library hero's *default* state (continue reading) is an eyebrow, a title and a button. A series page shows strictly more than a comic does. |
| **D2** | `HeroForegroundColumn` renders only the text block — no `HeroCoverThumb`. Below 600 dp the cover-forward app shows a blurred, 40 %-dimmed smear and centred text. |
| **D3** | `HeroCarousel` and `SeriesHeader` duplicate backdrop + cover + eyebrow/title/facts + bottom strip with separately-derived cover geometry. `SeriesDetailHeader.kt:105` records fixing that mismatch once already. |
| **D4** | `Series` (the model both heroes receive) carries only `summary`, `status`, `matched`, `completedCount`. The rest of `SeriesMetadata` never reaches the UI. |

A design exploration ran through five directions and four variations of the winner. Everything
below is the settled outcome of that review — the reasoning and the mockups live in the design
artifact, and this plan only records the decisions and how to build them.

**Settled before this plan starts:**

- **The marquee.** No bounded hero band with a cover on one side and a text column on the other.
  The series name is set at poster scale, a faint numeral sits behind it, and the metadata is one
  rotating line rather than a stack of rows.
- **The numeral, not a wordmark.** A ghosted title is a fixed size over a variable string — it works
  at "Pluto" and falls apart at "20th Century Boys". The volume number is 1–3 glyphs by
  construction. Rejected alternatives: a first-word fragment (buys a second heuristic over
  user-supplied titles, a week after rewriting `ComicNameParser`) and no ghost at all (safe, but
  gives up the thing that made the direction worth building).
- **Cover on the left**, matching `SeriesHeader`, the grid, and today's hero. Costs the off-frame
  bleed and the numeral's tuck behind the art; buys consistency, which was the stated requirement.
- **One component, two screens.** Not a resemblance — the same composable with a different subject.
- **Info button beside Resume**, not on the fact line and not in the top-right cluster. The cluster
  is *screen*-scoped (search, manage, rescan, add); an info button there would act on whichever
  hero page is showing, which changes every 5.5 s, and it does not exist on series detail at all.
- **The numeral is qualified inline** — `VOL 11`, not a full word stranded above the digits.

## Scope

**Included:**

- A shared `YattaHero` composable in `ui/designsystem/`, driven by a `HeroSubject` that is either a
  comic or a series, consumed by both the library and series-detail screens.
- **The backdrop hoisted to a screen-level layer** on both screens, behind the grid, fading out over
  scroll distance — so the art is the *page's* ground rather than a panel's fill, with no hard scrim
  edge at the hero's base.
- **The series-detail hero becomes a pinned sibling**, matching the library, replacing today's
  scrolling full-span grid item — so both screens hold the hero still and let the grid scroll
  behind it.
- Marquee composition: near-full-height cover left, faint qualified numeral, poster-scale title,
  one rotating fact line, one action row (seeded primary + quiet info glyph).
- `NumberKind`-aware numeral: `VOL` / `CH` / `#` / `TOME` / `BOOK` / `PT`, and **no numeral at all**
  for `Unknown`.
- The info glyph opens the existing `ComicSheet` / `SeriesSheet`, anchored via `modalAnchor`.
- Metadata plumbed to the hero — `fetched_json` decoded for hero subjects only, never per-row.
- **D2 fixed**: a compact layout that keeps the cover.
- Resume becomes a seeded `YattaPrimaryButton` (design-language §2 Fill role) rather than glass, so
  the info glyph reads as secondary.
- Deleting what this replaces: `HeroForegroundRow`/`HeroForegroundColumn`, `HeroTextBlock`,
  `HeroCta`, `HeroBottomStrip`, `SeriesHeader`'s duplicate cover/text/strip geometry,
  `SeriesHeroCompactMaxWidth`, and `gridHorizontalBleed`.

**Excluded:**

- **A landscape side-by-side layout** (hero as a left column, grid on the right). Decided as the
  eventual answer for wide windows, deliberately *not* designed for here — this pass targets
  portrait and compact, and landscape keeps today's behaviour until that work happens.
- **Collapse-on-scroll** (the "collapsing marquee"). Deferred, and specifically because it is the
  piece most likely to be rewritten by the landscape work: a persistent side panel does not
  collapse, so nested-scroll machinery built now has the worst odds of surviving. Revisit only if a
  permanently-tall hero proves annoying in portrait.
- **The duotone backdrop.** Kept in reserve as the `Unknown` fallback treatment and as a general
  `HeroBackdrop` improvement; not in this pass.
- Any change to `HeroBackdrop`'s blur/drift, the pager's cadence, navigation, or the grid model.
- Series-level *editing* of metadata. Unchanged.

## Approach

**The backdrop does not belong to the hero.** This is the load-bearing correction, and it dissolves
what first looked like a blocker. The art becomes a screen-level layer drawn behind the grid on both
screens; the hero *content* — cover, numeral, title, fact line, action row — is a separate layer
above it. Once those are decoupled, "boundary-less ground" costs nothing on either screen, and the
hero's placement becomes a free choice rather than a constraint the backdrop imposes.

**Both heroes are pinned; the grid scrolls behind.** Series detail converges on what the library
already does — a sibling drawn over the grid, with `topPadding` clearing space for it — rather than
the reverse. Three reasons, in order of weight:

1. **It is the model that survives the landscape rework.** Wide windows will eventually put the hero
   in a left column with the grid beside it; a persistent side panel is a persistent top band
   rotated. A hero that scrolls away is a different model that would have to be discarded, and a
   collapsing hero is machinery a side panel has no use for.
2. **It keeps the primary action and the artwork permanently present**, which is what a
   cover-forward reader wants on the screen whose job is "continue reading".
3. **It is the least change.** The library — the most-looked-at screen — keeps its structure
   entirely; only series detail moves.

The cost is honest and portrait-only: the hero holds ~430 dp forever. On a tablet in portrait that
still leaves ~850 dp, about 3.2 cover rows; on a phone, about 2. `SeriesDetailHeader`'s comment
("a header that never leaves is a header that never stops costing rows") is the counter-argument,
and it is the reason hero height stops being a fixed `0.40f` and becomes something tuned on a
device — see Tasks.

**Hoisting the backdrop deletes `gridHorizontalBleed`.** That modifier exists solely so series
detail's backdrop can escape the grid's `contentPadding` and reach the true screen edges. With the
backdrop at screen level — and the hero no longer a grid item at all — the bleed, along with the
fixed-constraint coercion subtlety documented inside it, goes away.

**A soft base rather than no base.** With the hero pinned, covers scroll up *behind* it, so its
lower edge needs a long dissolve rather than a hard scrim line — content has to visibly go
somewhere. That is still boundary-less in the sense that matters: no visible edge, and at rest the
first row of covers sits on artwork rather than beneath a panel of it.

**The subject is the only branch.** Everything visible falls out of one sealed type:

```kotlin
data class HeroNumeral(val kind: NumberKind, val value: Float)

sealed interface HeroSubject {
    val coverPath: String?
    val title: String
    val numeral: HeroNumeral?
    val metadata: SeriesMetadata?
    val sharedElementKey: String?

    data class Tome(val comic: ComicWithProgress, override val metadata: SeriesMetadata?) : HeroSubject
    data class Collection(val series: Series, val next: ComicWithProgress?, override val metadata: SeriesMetadata?) : HeroSubject
}
```

For a `Tome` the numeral is the volume you are mid-way through; for a `Collection` it is whatever
`selectReadTarget` already resolves, so "the number shown" and "the volume the button opens" can
never disagree. The only other difference between the two screens is the page count (one page means
no dots and no auto-advance — a count, not a branch) and the chrome above the hero, which is not the
hero's business either way.

**Facts stay pure and testable.** `heroNumeralLabel`, `heroFactLines` and the subject resolvers go
in `model/`, Compose-free, alongside the existing `SeriesFacts` / `ComicFacts` extractions and
tested the same way. The rotating line is a `List<String>` the composable indexes into — the
rotation is presentation, the content is data.

**Metadata is decoded for subjects, not for rows.** `Series` stays as it is; adding `fetched_json`
to the four list queries would decode JSON for every series on every emission. Instead the two
ViewModels decode only the ≤5 subjects the hero actually shows, through one new repository method
wrapping the existing `LibraryRepository.getFetchedJson`.

**The rotation stops being load-bearing.** Once the info glyph opens the full sheet, the line is
ambient texture: it pauses on touch and, under `LocalReducedMotion`, shows only the first fact
forever — with the hero losing no information, because everything is one tap away. This also fixes
a pre-existing problem: object sheets are currently reachable only by long-press, which is not an
affordance anyone sees.

## Tasks

### Layer 2 — models and data

1. **`model/HeroSubject.kt`** — the sealed type above plus `HeroNumeral`. Pure, no Compose imports.
2. **`model/HeroFacts.kt`** — `heroNumeralLabel(kind: NumberKind): Int?` returning a string
   resource id (`null` for `Unknown`), and `heroFactLines(subject): List<HeroFactLine>` producing
   the identity / position / genre rotation as data. Follows `seriesFacts` +
   `seriesFactsStrings` — pure extraction here, `stringResource` resolution on the render side, so
   pluralisation stays locale-correct.
3. **`LibraryRepository.getFetchedMetadata(seriesId): SeriesMetadata?`** — decode
   `getFetchedJson` once, in one place. Move `SeriesSheetViewModel`'s existing inline decode onto
   this method so there is a single deserialization path.

### Layer 3 — ViewModels

4. **`LibraryViewModel`** — replace `HeroContent`/`HeroPage` construction with `HeroSubject`
   resolution; decode metadata for the resolved subjects only; expose on `LibraryUiState.Loaded`.
   Keep the existing `selectHeroContent` fallback chain (in-progress → recently-added-by-series →
   all series) and its tests, renamed to match the new type.
5. **`SeriesDetailViewModel`** — expose a single `HeroSubject.Collection` built from the series,
   `selectReadTarget(comics)`, and the decoded metadata.

### Layer 4 — UI

6. **`ui/designsystem/YattaHero.kt`** — the shared composable. Foreground only — it draws no
   backdrop, since that now lives at screen level (task 12): cover plate left at near-full height
   with the correct shared-element key
   (`comic-cover-$hash` for `Tome`, `series-cover-$id` for `Collection` — the existing key families,
   unchanged), numeral, title, fact line, action row.
7. **`HeroNumeral` composable** — abbreviation inline at ~0.15× the digits, riding at cap height,
   `align-items: flex-start` equivalent (`Row` + `Alignment.Top` with a measured top offset).
   Digits at `rgba(ink, .14)`, abbreviation at `.34`. Renders nothing when `numeral == null`.
   Decorative for accessibility; the same fact is spoken by the title's `contentDescription`.
8. **`HeroFactLine` composable** — `AnimatedContent` on `Motion.effects` over the fact list, ~4 s
   dwell, pauses while the hero is touched, first item only under `rememberIsReducedMotion()`
   (motion-grounding §7 rule 6). Never `LinearEasing` (rule 2).
9. **`HeroActionRow` composable** — `YattaPrimaryButton` tinted via `clampSeedFill` +
   `onSeedColor` (§2 Fill role, the guardrail that fixed the 1.4:1 CTA), followed by a quiet
   `YattaIcons.Info` glyph circle carrying `Modifier.modalAnchor(key)`. Mirrors the object sheets'
   own "seeded primary then quiet glyph cluster" grammar.
10. **Sheet wiring** — the glyph opens `ComicSheet(comicId, anchor = …)` for a `Tome` and
    `SeriesSheet(seriesId, anchor = …)` for a `Collection`, through the existing
    `requireGlassModalController()`. No new modal surface.
11. **Compact layout (D2)** — below the medium breakpoint, cover and text stack with the cover
    retained at a fraction of the width; the numeral drops first, then the fact line, then the
    blurb-length facts. Measured against available height, not guessed.
12. **`HeroGround` composable** — the hoisted backdrop, drawn behind the grid on both screens.
    Today's `HeroBackdrop` (blur, seed glow, dim, top scrim) with the hard bottom scrim replaced by
    a long dissolve to canvas that extends past the hero's own height, so the first row of covers
    sits on artwork and scrolled covers fade rather than clip.
13. **Hero height** — replace `rememberHeroHeight()`'s fixed `0.40f` with a marquee-specific
    proportion. Start at `0.46f` with the same 220–600 dp clamp and treat the exact figure as a
    device call: it trades poster presence against rows visible, and polish-07 already established
    that this is judged on hardware, not on paper.
14. **Call sites** —
    - `SeriesDetailScreenContent`: the header stops being a grid item. `HeroGround` + a pinned
      `YattaHero` sibling, grid gains `topPadding = heroHeight`, `gridHorizontalBleed` deleted.
      This is the only structural change in the pass.
    - `LibraryScreenContent`: structurally unchanged — the pinned sibling stays, `HeroCarousel`
      keeps the pager, and only the backdrop hoists out and the foreground swaps to `YattaHero`.
15. **Delete the replaced code** and externalise all new copy to `strings.xml` (kind abbreviations
    included — they are user-visible text, not constants).

### Layer 5 — tests

16. **Pure-function tests** — `heroNumeralLabel` across all seven `NumberKind` values including
    `Unknown → null`; `heroFactLines` with full metadata, with `metadata == null`, and with a
    series that has no progress; subject resolution when `selectReadTarget` returns null (empty
    series).
17. **ViewModel tests** (Turbine) — the hero-subject fallback chain still holds; metadata decodes
    for subjects only; a series with no match still produces a valid subject.

## Open questions

**1. How tall, exactly.**

`0.46f` is a starting figure, not a decision. It trades poster presence against rows visible, and
under a pinned hero that trade is permanent — the same trade polish-07 examined and resolved by
looking at a device rather than reasoning about it. Expect to set this on hardware, and expect the
marquee's larger type to want more height than the current layout does.

**2. Does a permanently-tall hero wear thin in portrait?**

The honest residual risk. ~3 rows on a tablet, ~2 on a phone, forever. If it does wear thin the
designed fix is the collapse — but it is worth waiting for the landscape side-by-side first, since
a hero that becomes a persistent side column may make the question moot rather than answer it.

**3. Does `HeroCarousel` survive as a name?**

After this, `HeroCarousel` is a pager wrapper around `YattaHero` and nothing else. Fold it into
`LibraryScreenContent` as a private composable, or keep it as a thin named file? Leaning fold —
one fewer public surface in `designsystem/` that only one screen uses.

## Verification

- `assembleDebug` succeeds after each layer.
- `ktlintCheck` clean; `test` passes, including the new pure-function and ViewModel tests.
- Files stay under 300 lines — `YattaHero.kt` will need splitting (`YattaHero`, `HeroNumeral`,
  `HeroFactLine`, `HeroActionRow`), which matches how `SeriesDetailScreenContent` was split at 585.
- **Manual, on the tablet** (all of these need a real device — no emulator in the last several
  sessions, and the last three passes shipped unverified):
  1. Library hero on a matched series: numeral reads `VOL 11`, abbreviation clears the cover, title
     crosses the digits, fact line rotates and pauses on touch.
  2. Series detail shows the *same* hero, differing only in the primary label and the absence of
     dots.
  3. Tap the info glyph on both screens — the correct sheet opens, anchored to the glyph, and
     closes with its exit animation.
  4. A chapter-numbered series shows `CH`, a `NumberKind.Unknown` series shows no numeral at all
     and still looks composed.
  5. A series with no MangaDex match: the hero degrades to title + position with no empty rows.
  6. Rotate to portrait and drop to a phone window: the cover is still there (D2).
  7. Enable reduce-motion in Settings: the fact line stops at the first fact, nothing else changes.
  8. Contrast check the seeded primary against three covers with very different palettes.
  9. **Scroll both screens.** The hero holds still, the grid moves behind it, and covers dissolve
     into the hero's base rather than clipping on a line. At rest the first row sits on artwork.
  10. Series detail with a long series (20+ volumes): browsing still feels workable with the hero
      permanently present — this is the judgement call behind open question 2.
  11. Landscape is explicitly *not* a target this pass; confirm only that it is not broken, not
      that it is good.

---

## As built

Where the shipped code differs from the plan above, and why. Everything not listed landed as specced.

**Answers to the open questions**

1. **How tall.** Answered on hardware, and the question turned out to be aimed at the wrong number:
   **`0.40f` with the clamp lowered to 220–520 dp.** On a 1691 dp-tall window every candidate
   proportion clamps (40 % = 676, 46 % = 778), so the pre-marquee 40 % and the marquee's 46 % produced
   an *identical* 600 dp hero — task 13's "start at `0.46f`" was a no-op on the target device, and
   tuning the fraction there tunes a number nothing reads. The ceiling is the control. 520 dp puts the
   grid's first row at 640 dp (`heroHeight + HeroGroundOverhang`), next to the 620 dp the pre-marquee
   hero occupied — the footprint polish-07 had already judged right. Measured on device: hero 523 dp,
   cover plate 302 × 450 dp at a clean 2:3, three volume rows visible on series detail where 1.5 fit
   at 600 dp. The fraction stays at 40 % for the short windows where it still governs.
2. **Does a permanently-tall hero wear thin.** Unanswered; needs the device.
3. **Does `HeroCarousel` survive as a name.** Yes, kept as a file. It is not "a pager wrapper and
   nothing else": it owns the auto-advance, the dots, and — the reason it earns a file — the
   decision that only a `Tome` page may claim a shared-element key, which is a screen-scoped rule
   the shared hero must not bake in.

**Additions the plan didn't call for**

- **`HeroPosterTitle` measures rather than picks.** A poster-scale title is the same "fixed size over
  a variable string" trap the plan used to reject a ghosted wordmark, so the size is *found*: the
  largest rung of a step ladder whose `TextMeasurer` layout actually fits the column at its line
  budget. Holds for long titles, narrow windows and large font scales with no per-title heuristic.
- **The numeral is anchored to the hero's frame, not to the title.** It sits in the top-right corner,
  below a one-button-height clearance for the screen's floating chrome, sized off the content height
  (0.26). This reverses the plan's "a faint numeral sits behind [the name]" and its "title crosses the
  digits" check — see [[#What the device found]] round 2 for the two placements that were tried behind
  the title first and why each failed.
- **The progress seam came back.** The plan's single rotating line would have shown mid-read position
  a quarter of the time, on the screen whose job is "continue reading" — where the pre-marquee hero
  had a permanent bar. A `CoverProgress` seam is a graphic, not a second fact row, so it costs the
  rotation nothing.
- **Cover width is capped by width as well as height** (38 % wide / 32 % compact). A 600×600 window
  hands a full-height 2:3 plate 400 dp and leaves the name 128 dp, at which point no rung fits.
- **`primaryEnabled`** — match mode suppresses the primary, which the pre-marquee `SeriesHeader` did
  via `matchActive` and the plan didn't carry over. Without it, Resume opens the reader on top of an
  in-progress match and discards it.
- **Blank fact slots are impossible by construction.** `heroFactLines` drops any rung that would
  resolve to an empty string (a tome with no page count, an all-blank creator), rather than letting
  the rotation land on nothing and leave the line missing for a dwell.
- **The hero dots moved to the base line, trailing edge.** At `TopCenter` they sat inside the status
  bar and under the library's own floating search cluster.

**Deliberate departures**

- **`HeroGround` does not fade over scroll distance.** The plan asked for it, but the hero is *pinned*
  above the ground: fading the art on scroll would strip the marquee's own backdrop and its text
  contrast with it. The long base dissolve does the work the fade was meant to do — covers dissolve
  into artwork rather than clipping on a line — and the ground stays put under the thing it grounds.
- **`HeroBackdrop` was deleted rather than kept alongside `HeroGround`.** The first implementation
  copied it verbatim, comments stripped, and changed the bottom scrim. `HeroGround` is now the single
  backdrop (its rationale comments intact) and carries `rememberHeroHeight`.
- **`HeroSubject` / `HeroSubjects` / `HeroKind` all live in `model/`.** The plan put the subject in
  `model/` and left the collection type in `designsystem/`, which made a `ui/library` selector return
  a design-system type. They are data.
- **Metadata is layered on after selection, not passed into it.** `selectHeroSubjects` stays pure and
  metadata-free; the ViewModel calls `HeroSubjects.withMetadata(...)` with the decoded map. The first
  implementation ran the whole fallback chain twice per emission — once to discover the series ids,
  once with the metadata.
- **A recently-added hero page nominates the just-added volume as its target**, taken from the
  recency-ordered list the rung was built from. Without a target, every `Collection` page on the
  library had no numeral at all and a CTA reading "Open" — the marquee's hook, missing on the
  most-looked-at screen.
- **`selectFeaturedComic` deleted.** It only ever delegated to `selectReadTarget`, and nothing in
  `main` called it once the header stopped being a grid item; its six tests were duplicates and now
  point at `selectReadTarget` directly.

---

## What the device found

The build was green, ktlint-clean and fully unit-tested before it ever ran on hardware, and it was
still visibly broken. Five defects, in the order they were diagnosed. All fixed and re-verified on
the Tab S11 (1848 × 2960 at density 1.75 → 1056 × 1691 dp, so `rememberHeroHeight()` sits on its
600 dp clamp ceiling of the time and the hero was 600 dp — the *proportion* never gets a say on this
device, which is why the height was later re-tuned at the ceiling instead; see open question 1).

**1. The ground was drawn below the grid, so the hero had no backdrop the moment you scrolled.**
The load-bearing mistake, and it produced every artefact in the first round of screenshots: the
title, the Resume button and the page dots floating on top of whatever cover art happened to be
scrolling past. "Hoist the backdrop to a screen-level layer *behind the grid*" is incompatible with
"the hero is pinned and the grid scrolls behind it" — the two decisions were made in different
sections of this plan and contradict each other. Hoisting was still right (it is what let
`gridHorizontalBleed` go, since a sibling never has the grid's `contentPadding` applied); *below the
grid* was not. The ground has to travel with the thing it grounds.

**2. The grid cleared the hero but not the ground's overhang.** With the ground above the grid,
`topPadding = heroHeight` left the first grid item's top 120 dp painted over. On the library that
hid the recently-added rail's section header and the top half of its cover cards, which read as
cropped art on an orange smear. Now `heroHeight + HeroGroundOverhang`.

The honest cost, recorded because it reverses a stated goal: the plan wanted the first row of covers
to *rest on artwork* at scroll position 0. With a pinned hero and a ground above the grid, that is
occlusion, not layering. The base dissolve still does the work that mattered — no visible edge, and
rows fade into artwork as they scroll under — but at rest the first row now begins where the fade
ends rather than on top of it.

**3. `BlurredEdgeTreatment.Unbounded` needs a clip, and the pre-marquee call sites were providing
it.** The ground's cover is over-scaled to 1.4× and blurred unbounded — deliberately, so the blur
halo can never reach the visible frame — which means it draws far outside its own bounds unless
something crops it. `HeroCarousel` and `SeriesHeader` each wrapped `HeroBackdrop` in their own
`clipToBounds()`; hoisting the backdrop to a screen-level layer dropped that, and the halo bled
~250 px past the base dissolve and over the grid's first row. The clip now lives inside `HeroGround`,
where it cannot be forgotten again.

**4. The numeral was invisible, then absent, for two unrelated reasons.**
- At the exploration's `rgba(ink, .14)` it is simply not perceptible over a blurred cover under a
  40 % black dim. Raised to `.30` / `.58`, keeping the qualifier-to-digits relationship.
- Underneath that: **`number_kind` was null for all 329 comics in the library**, so
  `heroNumeralLabel(Unknown)` returned null and the numeral never rendered at all. Root cause was
  not in the hero — see below.

**5. A rotating fact line clipped itself mid-word.** `AnimatedContent` animates its own bounds, so
each incoming fact was measured against the outgoing one's width and cropped — `Oogure Ito (Oh!grea`,
no ellipsis, for the length of every transition. Fixed with a constant-width container and
`SizeTransform(clip = false)`.

### Two bugs outside this feature, found through it

Both were pre-existing, both silently degraded more than the hero, and the marquee is simply the
first surface that made them visible.

- **`ComicDao.upsertComic`'s update branch never copied `numberKind`, `year` or `edition`.** Those
  columns could therefore only ever be written by the *insert* path: a comic already in the library
  never received a number kind again, no matter how many times it was rescanned. Every row that
  predated the columns stayed null permanently — 329 of 329 on the test device. Beyond the hero's
  numeral this quietly degraded `VolumeMatcher` (which routes volume-vs-chapter on the kind) and
  `ComicNameFormatter`'s digit padding. Fixed with the same `?:` fallback the neighbouring fields
  use, so a scan that can't determine a value never erases one already stored.
- **`LibraryScanWorker`'s unchanged-file fast path propagated the null** rather than re-deriving it,
  so even with the DAO fixed a rescan would have had nothing new to write. It now re-parses the kind
  from the filename when it is missing — pure string work, free on the fast path, and it matches the
  self-healing precedent already in that branch for `format`. `year`/`edition` share the gap and are
  deliberately left alone: nothing observed depends on them.

After both fixes, one rescan took the library from 329 null to **328 `Volume` and 1 `Unknown`**, and
the hero's ghost went from nothing, to `# 1`, to `VOL 1`.

`NumberKind.Unknown` no longer suppresses the numeral either — the plan's "no numeral at all for
Unknown" assumed Unknown is rare, and on real data it was universal. `#` is the honest answer: the
number is parsed and trusted, only its kind is unclaimed. That also makes the feature survive the
next legacy library, which will always exist.

### And one thing the plan got right that the device confirmed

The numeral is load-bearing for the composition, exactly as the exploration argued. With it absent
the hero has a visible hole where its subject should be — ~40 % of the frame empty beside a
bottom-anchored text block. It is also the reason the numeral moved from behind the title's first
letter: 1–3 glyphs is what the plan promised, and a `1` set behind `Air Gear` is a bare stem peeking
above and below the `A`. Where it ended up took two more attempts — see round 2 below.

### Round 2 — a second device pass

Three more, all raised from screenshots after the height came down to 520 dp.

**The numeral's placement, attempt three: the hero's top-right corner, anchored to the frame.**
Behind the title's first letter it was hidden (round 1). Anchored to the *trailing edge of the text
column* it was legible for a short name but collided with the line-ends of a long one and got pushed
flush against the screen edge — `20th Century Boys (The Perfect Edition)` put `VOL` behind `(The` and
left the `1` clipped at the frame. The text block is bottom-anchored, so the region above it is empty
at every title length: that is the only placement that cannot collide, and it balances the cover's
mass on the other side. It needs one button-height of top clearance, because both screens park a row
of 44 dp glass circles in the same strip the hero content box starts in and a bare `TopEnd` numeral
lands underneath them.

This does abandon "a faint numeral sits behind the name" and verification item 1's "title crosses the
digits". Three attempts is enough evidence that a ghost *behind* a variable-length title cannot be
made to work: too short and the name covers it, too long and it fights the name for the same pixels.

**The info glyph was a circle drawn inside a circle**, at 40 dp next to a 44 dp pill. Two faults at
once: `YattaIcons.Info` is itself a ring, and 4 dp short of its neighbour reads as "wrong size"
without looking obviously wrong. The disc now takes `YattaButtonHeight` directly — the same token the
pill uses, so they cannot drift apart again — and the glyph is an overflow mark, which is both
non-circular and the more honest label, since the sheet it opens carries the title's actions as well
as its facts. (`ButtonHeight` went from private to `internal YattaButtonHeight` for this.)

**The base dissolve was banding.** `Brush.verticalGradient` interpolates linearly *between the stops
it is given*, so the original four evenly-spaced stops on a front-loaded ramp (`0 → .55 → .9 → 1`) was
three straight segments with a visible crease at each joint, over a near-black canvas where the whole
ramp lives in a narrow luminance band. Now a **smoothstep** sampled at 16 stops: slope zero at both
ends, so neither the top of the ramp nor the bottom has an edge to see. Measured on device, the
per-10-px luminance step now runs 1.1 → 6.5 → 1.7 across the fade — a clean S with no plateau and no
discontinuity, where the old ramp had its whole transition in the first third.
