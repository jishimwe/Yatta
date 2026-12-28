---
type: design
feature: test-layer
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/test-layer
---

# Test layer — instrumented + visual regression — Design

> What was **actually** built, 2026-08-01/02. The plan is [[test-layer-plan]]; where the two differ,
> this document wins. Read the plan for intent and the per-layer task lists.

## Overview

Three test layers, each one command, two needing no device:

| Layer | Command | Device? | CI |
|---|---|---|---|
| Unit / pure logic | `test` | no | blocking |
| Visual regression (Robolectric) | `verifyRoborazzi` | no | blocking |
| Instrumented (GMD or tablet) | `pixelTabletApi34DebugAndroidTest` / `connectedDebugAndroidTest` | emulator / tablet | release gate + nightly + dispatch |

Counts at close: **605 unit**, **129 instrumented**, **67 goldens** (2.5 MB).

> **2026-08-02 follow-up pass.** The entries above describe the state as of 2026-08-01/02's initial
> landing. A follow-up pass the same window closed nearly everything the "Planned suites not yet
> written" section below used to list: Layer 2 went from 3/6 to 6/6 (corpus additions + the three
> remaining suites); Layer 3 gained `ReaderScreenContentTest`, `SeriesDetailScreenContentTest`,
> `ComicSheetContentTest`, the shared accessibility sweep, and finally `MetadataMatchSheetContentTest`
> (7/7); Layer 5's three named gaps (error states, match mode, a stacked modal) all closed. Counts
> moved from 598/80/60 to 605/129/67. **Every suite the plan named is now built** — the two gaps
> remaining at close (the SAF tree walk, instrumented tests in CI) were blocked rather than unbuilt.
> The CI instrumented lane was later unblocked and shipped on 2026-12-28 (#77), leaving only the SAF
> tree walk (#82) blocked.

## What was built

**Layer 0 — infra.** Gradle Managed Devices (`pixelTabletApi34` on `aosp-atd`, `pixelTabletApi36`,
grouped as `tablets`), `HiltTestRunner`, `ANDROIDX_TEST_ORCHESTRATOR` with `clearPackageData`,
Robolectric 4.16.1 + Roborazzi 1.70.0 + the JUnit vintage engine.

**Layer 1 — data.** `MIGRATION_4_5` coverage plus a full `1→5` chain test, and `DaoTest` gaps
(the insert-IGNORE regression, `getAllSeriesWithStats` COALESCE, locked-fields and fetched-json
round-trips).

**Layer 2 — decode fidelity.** `DecodeCorpus` generates fixtures through the real platform encoders
at test time — no committed binaries. Covers two-pass downscale geometry and resampling quality, the
real `PdfRenderer` (asserting rasterised page colour, not merely a non-null bitmap), and
`PageThumbnailStore` against the real filesystem and JPEG encoder. **All 6 planned suites now built**
(2026-08-02 follow-up): four new corpus fixtures — a real-alpha PNG, a genuinely progressive JPEG
(SOF2; the one fixture not producible through an on-device Android encoder — see its own KDoc for
why and how it's sourced), a 16-bit-per-channel grayscale PNG, and a streaming-encoded ~8000×8000
compressible PNG (hand-rolled `Deflater` writer so the *fixture generator* never has to hold a full
ARGB_8888 bitmap of that size) — plus `ExifOrientationReaderAndroidTest`, `ZipComicSourceAndroidTest`,
`FolderComicSourceAndroidTest`, and `SpreadCompositorAndroidTest`.

**Layer 3 — Compose UI.** `setYattaContent` harness; `LibraryScreenContentTest`,
`SettingsSheetContentTest`, `GlassModalHostTest`. Semantics-based throughout, so **no new testTags
were needed** and `cover_card` / `reader_page` stay byte-identical. **All 7 now built** (2026-08-02
follow-up): `ReaderScreenContentTest` (page render, chrome toggle, the page-grid drag-up gesture as a
real `PointerEventPass.Initial` touch gesture rather than a semantics click, RTL spread-order wiring,
the page tracker), `SeriesDetailScreenContentTest` (grid, hero, match mode's bar and per-cover
selection), `ComicSheetContentTest` (view/act/edit, per-field lock toggle, reset-to-fetched, the
error state's retry), and a shared `AccessibilitySweepTest` (every clickable node across four screens
carries a description; `CoverCard`'s primary action button measures the real 48 dp
`YattaShapes.action` promise — deliberately *not* a blanket 48 dp sweep, since `PageTracker`'s
`GridButton` is an intentionally-documented 44 dp control and a blanket check would misreport it).
`MetadataMatchSheetContentTest` closed the set (query round-trip, typing → `QueryChanged`, result
selection → `ResultSelected`, the polish-18 no-match exit, and the error state) — see "Planned suites
not yet written" for the two assertions it deliberately omits and why.

**Layer 4 — Hilt end-to-end.** `LibraryRepositoryAndroidTest` (multi-root union, mark-read scopes),
`AppSettingsStoreAndroidTest` (real DataStore), `MetadataWriteWorkerTest` (locked field honoured,
unlocked overwritten), `ConvertComicWorkerTest` (real CBT/CB7 → CBZ). Shared construction in
`di/TestDatabaseSupport.kt`.

**Layer 5 — visual regression.** The preview sweep (40 previews) plus hand-written screen goldens at
real device qualifiers. `YattaComposePreviewTester` installs Coil determinism. **The three named gaps
closed** (2026-08-02 follow-up): `ComicSheetUiState.Error`/`ReaderUiState.Error` (the app's only two
named error states with dedicated UI — library/series-detail have no comparable `Error` variant to
golden); match mode, split across `MetadataMatchSheetGoldenTest` (the search sheet) and a
`matchMode_tabletLandscape` addition to `SeriesDetailScreenGoldenTest` (the grid half —
`MatchModeBar` + `MatchModeCoverCard`, with matched/unmatched/skipped entries so every badge state
shows in one capture); and `GlassModalHostGoldenTest` for a stacked modal, built from two real
`YattaActionSheet`s composed simultaneously rather than one named production flow (see the design
decision below).

**Layer 6 — CI.** `verifyRoborazzi` blocking in `verify.yml`; `record-goldens.yml` (dispatch,
`contents: write`); and a `:baselineprofile:compileNonMinifiedReleaseSources` step. A nightly
instrumented workflow was originally attempted and abandoned in 2026-08 — see Known gaps. On
2026-12-28 (#77), `.github/workflows/instrumented.yml` shipped as a reusable `workflow_call` gate
on `release.yml` (running in parallel with `verify.yml`), plus a nightly `schedule` and manual
`workflow_dispatch`.

## Design decisions

**Goldens are recorded in CI and only in CI.** Robolectric renders through per-OS native binaries, so
Windows-recorded goldens would fail on `ubuntu-latest` en masse. `record-goldens.yml` records on the
same OS that verifies, which removes the failure class entirely rather than tuning thresholds around
it. It needs `contents: write` — the sole exception in a repo where every other workflow is
`contents: read` — and that elevation works over a read-only repo default.

**Fixtures are generated, not committed.** Binaries can't be diffed or audited and "where did this
JPEG come from" is unanswerable a year on. `DecodeCorpus` round-trips through the same encoders the
app decodes with.

**Instrumented tests stay off the per-push path.** [[ci-release-plan]] §7 already decided this; the
orchestrator's per-test process restart makes ~176 tests take ~5–6 minutes on CI (and longer locally).
They stay off `ci.yml` per-push and instead run via `.github/workflows/instrumented.yml` as a
parallel `release.yml` gate, a nightly `schedule` against `main`, and manual `workflow_dispatch`.

**The repo-bloat budget was unnecessary.** The plan argued hard for a single qualifier to protect a
16 MB repo. Reality: 67 goldens weigh 2.5 MB. The constraint was relaxed.

**A "stacked modal" golden has no real production flow to model, so it tests the mechanism
directly.** (2026-08-02 follow-up.) `GlassModalController` is a general ordered stack — a dialog
opened from within an open sheet lands *on* it, not beside it — but no two-sheets-simultaneously
user journey exists in this app today (`ManageLibrariesSheet`'s remove confirmation is an inline
strip, not a stacked dialog, since polish-18). `GlassModalHostGoldenTest` composes two real
`YattaActionSheet`s at once instead: a regression test of the shared stacking contract every sheet in
the app relies on, not a screenshot of a named screen. Tuning the fixture after eyeballing a first
recording mattered here: both sheets are un-anchored, so they land at literally the same rect, and
Haze's blur doesn't render under Robolectric (flat tint, no backdrop sampling — the same accepted gap
noted elsewhere in this doc) — a same-length title on both, or a taller buried sheet peeking out past
a shorter top one, both read as rendering corruption in the capture rather than "two panels, stacked."
Short, distinct titles and matching row counts on both sheets fixed it.

## What the layer found

Five real defects, none of which any existing test could see, plus one real test-authoring trap
(not a production bug, but worth recording so it doesn't cost someone else the same detour):

1. **`MigrationTest` had never passed** since it was written — `app/schemas/` was never wired as an
   androidTest asset source, so every case threw `FileNotFoundException`. Migration coverage was
   zero, not stale.
2. **Nine broken previews** — eight missing `GlassModalHost`, one throwing `error("preview stub")`
   under capture. Eight were equally broken in Android Studio.
3. **Two fixture bugs** blanking every library/series-detail preview: `heroSubjects`/`heroSubject`
   are ViewModel-computed and defaulted to null, and `fakeComic` pinned `seriesId = 1L` so five
   recently-added entries collapsed to one card. Invisible while previews rendered at a 320×470 crop.
4. **PNG point-sampling in the downscaler** — `BitmapFactory`'s `inSampleSize` averages for JPEG
   (DCT-domain) but point-samples for PNG, so a PNG page reduced 2× or more was aliased, not
   filtered. Measured: a checkerboard at `targetPx = 256` returned uniformly black. **Fixed** —
   see Known gaps.
5. **Coil's preview handler silently no-ops** without `LocalInspectionMode provides true`, proven
   with a byte-identical golden.
6. **Test-authoring trap, not a production bug** (2026-08-02 follow-up):
   `ComicSheetContentTest`'s first draft asserted the sheet's title displayed the fixture's raw
   `"Claymore Vol. 03"` string. It never does — `ComicDisplayName.label(comic, seriesName)` always
   reformats through series + volume, joined with an em dash (`"Claymore — Vol. 03"`), and the
   assertion failure read as a layout/timing race (`"... is not displayed!"`) rather than a string
   mismatch, because `androidx.compose.ui.test`'s `checkIsDisplayed()` reports **zero matches** the
   same way it reports **a match that's off-screen** — confirmed by extracting
   `ui-test-android`'s own sources jar and reading the Android implementation directly rather than
   guessing. `compose.onRoot(useUnmergedTree = true).printToLog(...)` is the fast way to tell the two
   apart the next time this shape of failure shows up.

## Known gaps

**`LibraryScanWorker`'s SAF tree walk is not covered — #82.** A test-only `DocumentsProvider` is blocked by
two independent platform constraints, both confirmed on-device: `attachInfo()` demands
`MANAGE_DOCUMENTS` (`signature|privileged`, unobtainable by a debug-signed APK), and a provider
declared in the androidTest manifest is hosted in a separate UID from the instrumented code. The
route a future attempt should take is in [[test-layer-plan]] §4c. **Do not describe the scanner as
tested** — 835 unit tests and 174 instrumented tests say nothing about the walk.

**PNG downscale aliasing — FIXED** (2026-08-02). `BitmapDownscaler` now decodes through
`ImageDecoder.setTargetSize`, which filters during decode for every format; the 1 px checkerboard
that used to return uniformly black (mean 0.0) now returns mean 127.0. `setTargetSampleSize` was
measured too and is **not** a fix — it is the same point-sampling mechanism as `inSampleSize`.
Memory improved rather than regressed: `ImageDecoder` never materialises the full-size bitmap, so the
old up-to-2×-target intermediate (~15 MB for a 960 px cover thumb) is gone. The two-pass
`BitmapFactory` path survives only as a fallback for sources `ImageDecoder` refuses.
`pngSourceIsFilteredNotPointSampled` is now the regression guard.

**Haze's `RenderEffect` blur does not render under Robolectric** — flat tint, no backdrop sampling,
confirmed by eye. *No issue: accepted rather than faked*, since a test-only substitute would change
what ships. Glass goldens still catch layout, type, spacing and colour.

**`./gradlew test` is green even when composables fail to render** — Roborazzi's capture path is
non-fatal outside record/verify mode. Only `verifyRoborazzi` gates. *No issue: this is Roborazzi's
design, not a defect to fix here.* It is why the CI step is separate, why "tests pass" is not
evidence that previews work, and — since the gate lives only in CI — why golden drift can sit
unnoticed for days (#64).

**`ComicSettingsStoreAndroidTest`** was dropped; `AppSettingsStoreAndroidTest` proves the DataStore
persistence pattern once. **`MemoryBudgetAndroidTest`** was dropped from the plan outright —
`computeMemoryBudget` is a pure function with no Android types, already covered on the JVM. *No
issue: both are deliberate deletions, not missing coverage.*

### Planned suites not yet written

Updated 2026-08-02 (follow-up pass). Every suite [[test-layer-plan]] named is now built. This section is kept as the record of what was
closed and, below, of what remained genuinely uncovered — the SAF tree walk (#82, still blocked) and
CI-side instrumented runs (resolved 2026-12-28, #77).

**Layer 2 — done, 6 of 6.** `ExifOrientationReaderAndroidTest`, `ZipComicSourceAndroidTest`,
`FolderComicSourceAndroidTest`, and `SpreadCompositorAndroidTest` are all built, alongside the four
corpus additions task 2a named (real-alpha PNG, progressive JPEG, 16-bit grayscale PNG, a huge
compressible PNG). Nothing left unbuilt here.

**Layer 3 — done, 7 of 7.** `ReaderScreenContentTest`, `SeriesDetailScreenContentTest`,
`ComicSheetContentTest`, the shared accessibility sweep (`AccessibilitySweepTest`), and
`MetadataMatchSheetContentTest` are all built.

Two notes on the last one, so its scope isn't overread. It covers the **search step**: query
round-trip from state, typing → `QueryChanged` (unscrambled), result tap → `ResultSelected` carrying
the right id, the polish-18 no-match exit, and the error state. It deliberately does **not** assert a
close control — `metadata_match_close` belongs to the series-detail match-mode bar
(`SeriesDetailScreenContent.kt:243`), not this sheet, whose dismissal is `YattaActionSheet`'s own
mechanism and is covered by `GlassModalHostTest`. Nor does it assert the local series' *name*: the
header identifies it with a `SheetCover` plus a `volumeCount · matched` facts line and never renders
the name, so an assertion for it would have been testing a UI that does not exist. (Both were
discovered by writing the assertion, watching it fail, and reading the composable — not by guessing.)

Still unexercised at the UI layer, and worth knowing (*no issue: covered indirectly, and a known
thin spot rather than a defect*): **`MatchModeCoverCard`'s remap dropdown**.
`SeriesDetailScreenContentTest` covers match mode's bar and per-cover selection; the per-volume remap
control is only covered by the golden. `MetadataMatchViewModelTest` / `MetadataMatchStateTest` cover
the state machine on the JVM.

**Layer 5 — done, all three named gaps closed.** Error states (`ComicSheetUiState.Error`,
`ReaderUiState.Error`), match mode (both the search sheet and the grid), and a stacked modal
(`GlassModalHostGoldenTest`, built from two real `YattaActionSheet`s composed at once — see the
design decision above for why there's no single named production flow to golden instead) are all
covered. `LibrarySkeleton` was already covered before this pass.

**~~No instrumented tests run in CI — the emulator will not boot on this repo's runners (#77).~~ RESOLVED (2026-12-28, #77).**
On 2026-08-02, four dispatched attempts failed across two independent mechanisms:

| Attempt | Result |
|---|---|
| GMD (`pixelTabletApi34DebugAndroidTest`) | `Selected GPU option 'auto-no-window' is not valid` |
| GMD + `swiftshader_indirect` | past the GPU check, then the emulator exits silently through all 5 snapshot retries (`Error message from emulator process = []`) |
| `reactivecircus/android-emulator-runner`, `aosp_atd` + `pixel_tablet` | AVD never reachable — `could not connect to TCP port 5554`, then boot timeout |
| same action, vanilla `default` target, no profile | identical timeout |

`instrumented.yml` was deleted at `0e058c3` rather than committed red. After the repo moved to
public (2026-12-20, PR #113), `ubuntu-latest` moved to 4-vCPU AMD-V runners (`Ubuntu 26.04.1 LTS`,
15 GiB RAM, usable `/dev/kvm`). Re-testing on 2026-12-28 confirmed `reactivecircus/android-emulator-runner@v2`
boots cleanly in ~24–26s:

| Re-test configuration | Run | Boot | Result |
|---|---|---|---|
| `api-level: 34`, `target: default` (no profile) | `52299795992` | 26s | 167/176 passed; all 9 failures were viewport/scroll assertions from the 320px-wide phone default profile, confirming `profile: pixel_tablet` is required |
| `api-level: 34`, `target: aosp_atd`, `profile: pixel_tablet` | `52306052841` | 24s | **176/176 passed** (0 skipped, 0 failed), Gradle build + tests in 5m 18s (7m 23s total job time) |

`.github/workflows/instrumented.yml` now runs `connectedDebugAndroidTest` on that configuration as a
reusable `workflow_call` gate on `release.yml` (in parallel with `verify.yml`), plus a nightly
`schedule` (`20 3 * * *`) and manual `workflow_dispatch`. Local `pixelTabletApi34DebugAndroidTest`
(GMD) and `connectedDebugAndroidTest` (physical Tab S11) remain unchanged.