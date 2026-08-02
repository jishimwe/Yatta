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
| Instrumented (GMD or tablet) | `pixelTabletApi34DebugAndroidTest` / `connectedDebugAndroidTest` | emulator / tablet | **local only** — see Known gaps |

Counts at close: **598 unit**, **80 instrumented**, **60 goldens** (2.0 MB).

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
`PageThumbnailStore` against the real filesystem and JPEG encoder.

**Layer 3 — Compose UI.** `setYattaContent` harness; `LibraryScreenContentTest`,
`SettingsSheetContentTest`, `GlassModalHostTest`. Semantics-based throughout, so **no new testTags
were needed** and `cover_card` / `reader_page` stay byte-identical.

**Layer 4 — Hilt end-to-end.** `LibraryRepositoryAndroidTest` (multi-root union, mark-read scopes),
`AppSettingsStoreAndroidTest` (real DataStore), `MetadataWriteWorkerTest` (locked field honoured,
unlocked overwritten), `ConvertComicWorkerTest` (real CBT/CB7 → CBZ). Shared construction in
`di/TestDatabaseSupport.kt`.

**Layer 5 — visual regression.** The preview sweep (40 previews) plus hand-written screen goldens at
real device qualifiers. `YattaComposePreviewTester` installs Coil determinism.

**Layer 6 — CI.** `verifyRoborazzi` blocking in `verify.yml`; `record-goldens.yml` (dispatch,
`contents: write`); and a `:baselineprofile:compileNonMinifiedReleaseSources` step. A nightly
instrumented workflow was attempted and **abandoned** — see Known gaps.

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
orchestrator's per-test process restart makes ~80 tests take minutes. In the end they stay off CI
entirely — see Known gaps.

**The repo-bloat budget was unnecessary.** The plan argued hard for a single qualifier to protect a
16 MB repo. Reality: 60 goldens weigh 2.0 MB. The constraint was relaxed.

## What the layer found

Five real defects, none of which any existing test could see:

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

## Known gaps

**`LibraryScanWorker`'s SAF tree walk is not covered.** A test-only `DocumentsProvider` is blocked by
two independent platform constraints, both confirmed on-device: `attachInfo()` demands
`MANAGE_DOCUMENTS` (`signature|privileged`, unobtainable by a debug-signed APK), and a provider
declared in the androidTest manifest is hosted in a separate UID from the instrumented code. The
route a future attempt should take is in [[test-layer-plan]] §4c. **Do not describe the scanner as
tested.**

**PNG downscale aliasing — FIXED** (2026-08-02). `BitmapDownscaler` now decodes through
`ImageDecoder.setTargetSize`, which filters during decode for every format; the 1 px checkerboard
that used to return uniformly black (mean 0.0) now returns mean 127.0. `setTargetSampleSize` was
measured too and is **not** a fix — it is the same point-sampling mechanism as `inSampleSize`.
Memory improved rather than regressed: `ImageDecoder` never materialises the full-size bitmap, so the
old up-to-2×-target intermediate (~15 MB for a 960 px cover thumb) is gone. The two-pass
`BitmapFactory` path survives only as a fallback for sources `ImageDecoder` refuses.
`pngSourceIsFilteredNotPointSampled` is now the regression guard.

**Haze's `RenderEffect` blur does not render under Robolectric** — flat tint, no backdrop sampling,
confirmed by eye. Glass goldens still catch layout, type, spacing and colour. Accepted rather than
faked, since a test-only substitute would change what ships.

**`./gradlew test` is green even when composables fail to render** — Roborazzi's capture path is
non-fatal outside record/verify mode. Only `verifyRoborazzi` gates. This is why the CI step is
separate, and why "tests pass" is not evidence that previews work.

**`ComicSettingsStoreAndroidTest`** was dropped; `AppSettingsStoreAndroidTest` proves the DataStore
persistence pattern once. **`MemoryBudgetAndroidTest`** was dropped from the plan outright —
`computeMemoryBudget` is a pure function with no Android types, already covered on the JVM.

### Planned suites not yet written

The infrastructure is complete; the coverage is not. These were specified in [[test-layer-plan]] and
are simply unbuilt — no blocker, just unspent effort. Listed so nobody mistakes "80 tests green" for
"the plan is finished".

**Layer 2 (3 of 6 built).**
- `ExifOrientationReaderAndroidTest` — the pure-JVM parser is unit-tested against hand-built headers,
  but never cross-validated against real encoder output. `DecodeCorpus` already emits JPEGs at
  orientations 1/3/6/8 and **nothing consumes them**.
- `ZipComicSourceAndroidTest` / `FolderComicSourceAndroidTest` — no `ComicSource` is exercised
  end-to-end against real decode; `DecodeCorpus.writeCbz` exists and is currently only used by the
  Layer 4 worker tests.
- `SpreadCompositorAndroidTest` — two-bitmap compositing and RTL ordering are untested.

**Layer 3 (3 of 7 built).** `SeriesDetailScreenContentTest`, `ReaderScreenContentTest`,
`ComicSheetContentTest`, `MetadataMatchSheetContentTest` and the shared accessibility sweep were not
written. Note the reader — the product's core surface — has **no interaction test**; it has goldens
(static) but nothing exercising paging, chrome toggle, the page grid or RTL order.

**Layer 5.** `LibrarySkeleton` is covered; the planned goldens for error states, match mode and a
stacked modal are not.

**No instrumented tests run in CI — the emulator will not boot on this repo's runners.** Four
dispatched attempts, two independent mechanisms, one symptom:

| Attempt | Result |
|---|---|
| GMD (`pixelTabletApi34DebugAndroidTest`) | `Selected GPU option 'auto-no-window' is not valid` |
| GMD + `swiftshader_indirect` | past the GPU check, then the emulator exits silently through all 5 snapshot retries (`Error message from emulator process = []`) |
| `reactivecircus/android-emulator-runner`, `aosp_atd` + `pixel_tablet` | AVD never reachable — `could not connect to TCP port 5554`, then boot timeout |
| same action, vanilla `default` target, no profile | identical timeout |

The `Enable KVM` udev step reports success in every run, so the likely cause is that nested
virtualisation is not actually usable on the runners available to this repository. `instrumented.yml`
was **deleted rather than committed red**: a scheduled job that always fails teaches you to ignore
CI, which costs more than the missing signal.

Instrumented tests therefore run **locally only** — `pixelTabletApi34DebugAndroidTest` on GMD (no
device needed, which is the bulk of the value and works reliably), or `connectedDebugAndroidTest`
against the physical Tab S11. Worth re-testing if GitHub's runner virtualisation changes; the deleted
workflow is recoverable from git history.