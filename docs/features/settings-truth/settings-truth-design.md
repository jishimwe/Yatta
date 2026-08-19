---
type: design
feature: settings-truth
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/settings-truth
---

# Settings truth — Design

## Overview

Shipped the plan's full scope (A1, A2, A3, D1, E1, N9, plus the D6 `StorageState` addition) across
five commits (`ba3ff45`, `69cae79`, `654af17`, `7836fda`, `cb22132`), landed on master as two merges
(`3f05826` for the title-language wiring, `27169ab` for storage/scroll/format/tests). No schema
change — the plan's own scope explicitly excluded one, and none was needed: the cover-thumbnail
clear reuses the existing `comics.cover_thumb_path` column.

The two controls that "did nothing" or "measured the wrong thing" now do the right thing: title
language reaches both the write-back path and the match-search path, and the storage group is two
rows that each measure and clear only what their label says.

## What was built

- **`data/scan/CoverThumbnailStore.kt`** (new) — `sizeBytes()`, `clear()`, `thumbFileFor(comicHash)`
  over `@ThumbnailsDir File`, pure `java.io.File` + coroutines, `.tmp`-filtering `entries()` from the
  start (task 1). `CoverThumbnailExtractor` now delegates to it for the path instead of duplicating
  the logic.
- **`ComicDao.clearAllCoverThumbPaths()`** — one `UPDATE comics SET cover_thumb_path = NULL` query,
  app-wide (task 2; open question 2 answered as the plan's default — no per-root variant).
- **`LibraryRepository.clearCoverThumbnails()`** — pairs `CoverThumbnailStore.clear()` with
  `comicDao.clearAllCoverThumbPaths()`, files-then-column, so the two can never drift apart (D4).
- **`ui/settings/StorageState.kt`** (new) — sealed `Calculating` / `Ready(bytes: Long)` / `Failed`,
  one per storage row, replacing the old `storageBytes: Long?` (task 3/D6).
- **`SettingsViewModel.kt`** — `uiState` now combines three flows (`appSettingsStore.settings`,
  a page-cache size flow, a cover-thumbnail size flow) instead of reading sizes once in `init`. Each
  size flow is a cold `flow {}` behind a `MutableSharedFlow<StorageRefreshSignal>` that emits once on
  every fresh subscription (via `onStart`) and again whenever its matching clear finishes — so
  `WhileSubscribed(5_000)` re-runs the disk walk on every reopen (A3/D5) and a clear updates its row
  without the sheet closing. A throw in the read lands as `StorageState.Failed`, never a stuck
  `Calculating`. `ClearCaches` split into `ClearPageCache` / `ClearCoverThumbnails` (task 4).
- **`ui/settings/SettingsStorageSection.kt`** (new) — two `StorageRow`s: page cache (label, size, cost
  line, `YattaTonalButton` Clear, no gate) and cover thumbnails (label, size, cost line,
  `YattaTextButton` Clear behind an inline `AnimatedVisibility` confirm strip, the
  `ManageLibrariesSheet` precedent). Coil's own MangaDex-art disk cache is deliberately left out,
  documented in a comment rather than silently omitted (task 5).
- **`SettingsSheetContent.kt`** — root `Column` gained
  `Modifier.fillMaxWidth().verticalScroll(rememberScrollState())`; the caller supplies
  `Modifier.weight(1f, fill = false)` so the sheet stays content-sized when short and scrolls instead
  of clipping when tall (task 6/D7).
- **Title-language wiring, write-back half** — `MetadataWriteWorker` reads
  `appSettingsStore.settings.first().titleLanguage` once per run (not per item, so a mid-run
  preference change can't split one write-back across two languages) and passes it into
  `MetadataApplier.buildComicMetadata`, which already resolved
  `series.titles?.preferred(titleLanguage, series.originalLanguage)` (task 7).
- **Title-language wiring, match half** — `MetadataProvider.search` gained a `titleLanguage` parameter
  (default `English`); `MangaDexProvider` resolves candidate titles in it instead of a hardcoded
  `English`; `MetadataMatchViewModel` supplies it from the `AppSettingsStore` injection it already held
  unused (task 8).
- **`SettingsFormat.kt`** — `formatBytes` now takes a `ByteUnitLabels` (resolved by the caller via
  `stringResource`, so no hardcoded unit strings) and a `Locale` parameter applied to all four branches
  via `String.format(locale, "%,d %s", …)`, not just the GB one (task 9/N9).
- **`SettingsViewModelTest`** (new) — real `PageExtractionCache`/`PageThumbnailStore`/
  `CoverThumbnailStore` over a `@TempDir`, Room mocked. Covers independent sizing, clear-then-reread
  for both rows, a throwing read yielding `Failed`, and the `settingsLoaded` cold-start/no-revert
  behaviour that task 6 of the *language* pass depends on (task 10/E1).
- **`CoverThumbnailStoreTest`** (new) — size, clear, `.tmp`-file survival, mirroring
  `PageThumbnailStoreTest`.
- **`MetadataApplierTest`, `MangaDexProviderTest`, `MetadataMatchViewModelTest`,
  `MetadataWriteWorkerTest`** — new cases pinning Rōmaji/Native output end to end (the regression lock
  the audit asked for).

## Design decisions

- **Open question 1 resolved as recommended: `canonicalTitle` deleted.** It was dead in every
  production call site (`MetadataApplier.kt` always received `null`), so `<Title>` was always
  `existing?.title` regardless of the lock. Rather than invent a source for it, the parameter and its
  now-pointless `titleLocked` branch were deleted — one less half-built wire, per the plan's own
  recommendation.
- **Open question 2 resolved as the plan's default: cover-thumbnail clear stays app-wide.** No
  per-root variant was added; `ComicDao.clearAllCoverThumbPaths()` nulls every row regardless of
  library. Left for the settings audit's Pass 3 (the Library group) if it turns out to matter.
- **Open question 3 (should `filesDir/thumbs2` live under `filesDir`) left open, as scoped** — noted
  here rather than resolved: it's regenerable cache in the backed-up domain, kept out of Auto Backup
  only by the Auto Backup allowlist from `df34b23`.
- **D5's refresh mechanism is structural, not event-based**, exactly as decided: the size reads live
  in cold `flow {}`s composed with `onStart` + a `MutableSharedFlow` refresh signal rather than a
  `SettingsEvent.Refresh` fired from a `LaunchedEffect`. This makes "read once per process" (A3)
  impossible to reintroduce by a future edit that forgets to fire an event.
- **`storageStateFlow`'s `when` branches are explicitly typed `Flow<StorageState>`** — left to infer,
  the compiler narrows from the first branch alone and the second branch's `Ready`/`Calculating`
  emissions fail to typecheck against it. Recorded as a comment in the source since it's the kind of
  thing a later edit could silently "simplify" back into a bug.
- **The `combine` stays at three flows, not five**, deliberately inside `kotlinx.coroutines`' typed
  overloads rather than the vararg one — the same constraint already documented in
  [[saf-grant-recovery-plan]].

## Tests

`SettingsViewModelTest` (6 cases), `CoverThumbnailStoreTest`, extended `SettingsFormatTest`,
`SettingsSheetContentTest` (rewritten for two storage rows plus a large-font-scale scroll case),
`MetadataApplierTest`/`MangaDexProviderTest`/`MetadataMatchViewModelTest`/`MetadataWriteWorkerTest`
additions, and the `SettingsSheetGoldenTest` two-config golden re-recorded in CI
(`gh workflow run record-goldens.yml`, commit `2aebe2f`). `ktlintCheck assembleDebug testDebugUnitTest`
green, captured via Gradle's own exit code — piping `gradlew` through `tail`/`head` masks a failing
build as exit 0, so read the exit status directly and the ktlint report file.

## Known gaps

- **Device verification — done, 2026-08-10.** Closed. The plan's on-device checklist was run on
  hardware (v1.0.6) and every line held: page cache 528 MB → Clear → 0 B with covers untouched at
  171 MB, regrowing to 7 MB after reading (the sizes are real, refresh per open, and the two clears
  are independent); the cover-clear confirm strip renders with honest copy and Cancel works; the
  sheet scrolls to its last row at `fontScale 2.0` in landscape. The two file-level checks that pass
  deliberately skipped — covers returning after a rescan, and a Rōmaji write-back landing in the
  archive's `ComicInfo.xml` — were closed separately as #29 and #28.
- **The D4 two-step clear risk is still unrehearsed under real failure** — *no issue: accepted.*
  Files-then-column ordering is implemented and unit-tested for the success path, but a genuine
  mid-operation failure (disk full mid-delete, DB write failure after the files are gone) has no
  integration-level rehearsal beyond the `runCatching { }.isSuccess` → `StorageState.Failed` path.
  Forcing those conditions on a device is disproportionate to the blast radius: the worst case is a
  cache that rebuilds itself.
- *No issue — context, not a gap.* This work landed alongside an unrelated forced toolchain move (AGP 9.1.0 / Gradle 9.3.1 / compileSdk 37,
  commits `649cf63`/`0258cd4`) that this plan did not request — since superseded by the 2026-08-10
  bump to AGP 9.3.1 / Gradle 9.5.0. See `CLAUDE.md` for the JDK-21 `JAVA_HOME` requirement that move
  carries.
