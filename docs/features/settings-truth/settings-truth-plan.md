---
type: plan
feature: settings-truth
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/settings-truth
---

# Settings truth — Plan

Make every control on the settings sheet tell the truth, make the surface reachable at any font
scale, and put a test under the one settings class that has logic.

Companion pass: [[settings-language-plan]] (semantics + design language). This plan ships **first** —
see [Decisions](#decisions) D1, which that plan's C2 depends on.

## Context

The settings sheet shipped in [[polish-19-settings-design]] as a `GlassSheet` with three groups. A static
audit of the surface (2026-08-08, read at `2c067f0`, re-read adversarially by a second pass) found
that of its four controls, **one does nothing at all and one measures the wrong directory while its
label names the right one**. Those two are different in kind from everything else the audit found:
the rest is a surface that could be better, these are a surface telling the user something untrue.

1. **Title language is a dead control (A1).** The pill writes `title_language` to DataStore and
   DataStore keeps it. Nothing reads it back. `MetadataApplier.buildComicMetadata` takes a
   `titleLanguage` (`MetadataApplier.kt:18`) defaulting to `English`, and its only production
   caller — `MetadataWriteWorker.kt:130-134` — never passes one. `MangaDexProvider.kt:78-82`
   hardcodes `TitleLanguage.English` for the candidate titles the match sheet shows.
   `MetadataMatchViewModel.kt:44` injects `AppSettingsStore` and never touches it: the intended
   wiring, abandoned half-built. Picking Rōmaji changes a preference file and nothing else.
2. **The storage row says "cover" and means "page" (A2).** The row is labelled
   `settings_storage_cache_label` ("Page & cover cache"). The number under it is
   `PageExtractionCache.sizeBytes() + PageThumbnailStore.sizeBytes()`
   (`SettingsViewModel.kt:91-96`) — `cacheDir/pages` and `cacheDir/page-thumbs`. Cover thumbnails
   are `filesDir/thumbs2` (`DatabaseModule.kt:68-77`, `@ThumbnailsDir`), at
   `COVER_THUMB_TARGET_PX = 960` a piece and for a large library the biggest of the three stores.
   They are counted by neither `sizeBytes()` nor `clear()`. A user who clears to reclaim space
   watches the number drop and the disk not move much.
3. **The size is read once per process, not per open (A3).** The disk walk runs in `init`
   (`SettingsViewModel.kt:73-75`) and the ViewModel outlives the sheet: `hiltViewModel()` inside
   `SettingsSheet.kt:26` resolves against the library's back-stack entry, which is the start
   destination and therefore permanent. Open settings, read twenty volumes, open settings again:
   the same number. The [[polish-19-settings-design]] claim that "the cache-size read only happens while
   the sheet is actually open" holds for the first open only.
4. **The surface cannot scroll, and on a tablet it is capped at 70 % of the window (D1).**
   `SettingsSheetContent.kt:41` is a plain `Column`, and the sheet body it lands in
   (`YattaBottomSheet.kt:183`, `content()` at `:198`) is another plain `Column`. The gear reports an
   anchor, and `GlassSheet.kt:142` dispatches on `anchor != null && windowWidthSizeClass != COMPACT`
   — true on every tablet and every phone in landscape — so the primary presentation is
   `AnchoredGlassSheet`, capped at `ANCHORED_SHEET_MAX_HEIGHT_FRACTION = 0.7f`
   (`AnchoredGlassSheet.kt:51`), whose own KDoc states the outcome: content that doesn't scroll is
   simply clipped to the cap. `YattaBottomSheet`'s `maxHeightFraction` doesn't help — it is one more
   `heightIn` (`:150-156`), never a scroll. Today's four groups fit at default type size; at large
   font scale they do not, and no gesture reaches the clipped content.
5. **`SettingsViewModel` is the only settings class with logic and the only one untested (E1).**
   Coverage elsewhere is good: `SettingsFormatTest`, `AppSettingsStoreTest` plus its instrumented
   sibling, `SettingsSheetContentTest` (five semantics tests) and a two-config Roborazzi golden. The
   combine, the storage refresh and the clear have no test — which is why A3 shipped unnoticed.
6. **`SettingsFormat` hardcodes its units and localises one branch of four (N9).** `B`/`KB`/`MB`/`GB`
   are inline literals; `Locale.US` is applied to the `GB` branch only, and the other three use
   `roundToInt()`, so no locale gets digit grouping or a localised decimal separator and the readout
   changes formatting convention as it crosses 1 GB.

## Scope

**In:** A1, A2, A3, D1, E1, N9, and — as a reasoned addition, see D6 — the audit's D4
(`StorageState`).

**Out:**
- B1, B2, C1–C4, A4 — [[settings-language-plan]]. This plan must not restyle a row, retire
  `YattaSlidingPillToggle`, or touch `GlassSegmentedControl`.
- N1+N5+N6, N2+N3, N4+N8+N10 — already shipped (`ab0fdbd`, `df34b23`, `02428f7`).
- D2 (the hub), D3 (global filter defaults), D5, N7, and the Library/Metadata/About groups — the
  audit's Pass 3. Settings **stays a modal**; only Backup & restore and Diagnostics will graduate to
  routes, and not here.
- Any Room migration. `MIGRATION_6_7` belongs to 5c-A Search and `7_8` to [[comic-identity-plan]];
  nothing in this plan needs a schema change.

## Decisions

> **Numbering.** The audit labels its own findings A1–A4, B1–B2, C1–C4, **D1–D5**, E1, N1–N10, and
> this document's decisions are also D-numbered. They are not the same series. A bare `D1` in the
> Context and Scope sections above means the audit's finding (the sheet cannot scroll); a `D1` below,
> or one written as "this plan's D1", means the decision. [[settings-language-plan]] cites these as
> "[[settings-truth-plan]]'s D7" for the same reason.

### D1 — Wire title language; do not hide the control

The audit offers both ("if it isn't going to be wired this pass, hide the control — a preference
that lies is worse than a missing one"). Wire it: the value already flows to within one argument of
its consumer, the resolution logic exists and is tested (`TitleSet.preferred`), and hiding a control
users have already set is a worse outcome than a two-line wire-up.

Two distinct sites, and both need doing or the setting still half-lies:
- **Write-back** — `MetadataWriteWorker` reads `appSettingsStore.settings.first().titleLanguage`
  once per run and passes it into `buildComicMetadata`, which already re-resolves
  `series.titles?.preferred(titleLanguage, series.originalLanguage)` at `MetadataApplier.kt:38`.
- **Match candidates** — `MangaDexProvider.kt:78-82`'s hardcoded `English` decides
  `SeriesMetadata.title`, which is what the match sheet displays. Thread the language in as a
  **parameter** rather than injecting `AppSettingsStore` into the data layer, so the provider stays
  stateless and testable. `MetadataMatchViewModel` then has a real use for the injection it already
  holds at `:44`.

This decision is what lets [[settings-language-plan]]'s C2 keep the control and fix only its labels,
rather than deleting it.

### D2 — Split the storage row in two; do not widen one number

Page cache is free to clear: it regenerates on the next read. Cover thumbnails cost a re-extract
across the whole library. One number that averages a cheap store and an expensive one cannot say
that, whatever its label. Two rows, each measuring itself and stating its own cost. Coil's own disk
cache holds only fetched MangaDex art and is small enough to leave out — say so in a comment so the
omission reads as a decision.

### D3 — No meter, no budget denominator

P2 proposed "148 MB of a 512 MB budget". Rejected, per the audit's own second pass:
`MemoryBudget.maxDiskCacheBytes` is passed to exactly one consumer, `PageExtractionCache`
(`ReaderModule.kt:66`), while `PageThumbnailStore` gets a separate fixed 32 MB — so the denominator
governs half its own numerator and the fraction can legitimately exceed 100 %. Even corrected it is
derived as `maxPageDimensionPx² × 4 ÷ 2 × 16` with a 64 MB floor, which on a Tab S11-class display
lands near 537 MB: a bar that reads a quarter full forever, varies per device unpredictably, and
never becomes actionable. And a meter asserts that full is a problem, when both stores are LRU
caches for which full is the designed steady state. Each row states its size and its cost in one
line instead.

### D4 — Clearing covers must clear `comics.cover_thumb_path` too

Not in the audit, and the reason the cover row is more than a second `sizeBytes()`. Cover paths are
persisted in Room (`ComicEntity.cover_thumb_path`) and rendered from there. Deleting the files
without nulling the column leaves every row pointing at a path that no longer exists — covers go
blank with no in-app route back except a rescan, which is precisely the dead-end class of bug
[[saf-grant-recovery-plan]] was written to close. So the cover clear is: delete files → null the
column for that scope → let the next scan re-extract. A new DAO write, no schema change.

This is also why the confirm strip goes on **this** row and not the page row (and why
[[settings-language-plan]]'s C4 splits across the two plans): clearing covers is expensive to undo,
clearing pages is a recovery tool that wants no gate in front of it.

### D5 — Refresh structurally, not by event

The audit offers a `SettingsEvent.Refresh` from a `LaunchedEffect(Unit)` or moving the read into a
`flow {}` that `WhileSubscribed` restarts. Take the second: less code, and it makes the staleness
*structurally impossible* rather than dependent on a caller remembering to fire an event. Note that
`WhileSubscribed(5_000)` leaves `replayExpirationMillis` at its `Long.MAX_VALUE` default, so the
replay cache is never dropped — the restart must come from the size flow being cold, not from the
`stateIn` losing its value.

### D6 — Model storage state properly, now rather than in Pass 3

The audit files "Calculating and failed are the same value" as its D4, sequenced into Pass 3. Pull
it forward: this plan turns one row with one clear into **two rows with two clears**, and
`storageBytes: Long?` using `null` for "still scanning" leaves nothing to say when a walk throws,
while `clearCaches()` has no error path at all. Retrofitting a failure state onto two rows later
costs more than modelling it once now, and D4's cover-path clear introduces a genuinely fallible
operation. A small sealed `StorageState` — `Calculating` / `Ready(bytes)` / `Failed` — per row.

*Flagged as a deliberate scope addition beyond the six findings this plan was cut from; drop it if
the pass needs to be smaller, at the cost of doing it later against two rows.*

### D7 — Scroll inside the content column, not as an unconditional wrapper

`verticalScroll(rememberScrollState())` on `SettingsSheetContent`'s column, inside a
`weight(1f, fill = false)`. `AnchoredGlassSheet`'s KDoc explicitly warns against an unconditional
`Modifier.verticalScroll()` wrapper, and `fill = false` keeps a short sheet content-sized instead of
stretching to the cap. Height is bounded in both presentations — the edge sheet measures inside a
`fillMaxSize` box, the anchored one at `maxHeight = maxHeightRounded` — so `weight` resolves in
both. Do it **before** the next group is added, not after.

## Tasks

1. **Cover thumbnail store.** New `data/scan/CoverThumbnailStore.kt`: `sizeBytes()`, `clear()`,
   `thumbFileFor(comicHash)`, constructor-injected `@ThumbnailsDir File`. Pure `java.io.File` +
   coroutines so it unit-tests against a temp dir, mirroring `PageThumbnailStore`'s shape. Have
   `CoverThumbnailExtractor` (`:23`, `:43`) delegate to it rather than duplicating the path logic.
   Iterate a `.tmp`-filtering `entries()` from the start — the same bug fixed in `ab0fdbd`.
2. **DAO: clear cover paths.** `ComicDao` query nulling `cover_thumb_path` (all rows, and per
   library if the per-root variant is cheap), plus the `LibraryRepository` method that pairs it with
   `CoverThumbnailStore.clear()` so the two can never drift apart. No schema change.
3. **`StorageState` + per-row state (D6).** Sealed interface in `ui/settings/`; `SettingsUiState`
   carries one per row. Replaces `storageBytes: Long?` and the
   `enabled = storageBytes != null && storageBytes > 0L` guard at `SettingsSheetContent.kt:117`.
4. **ViewModel: two sizes, two clears, refreshed per open (A3/D5).** Move the reads into cold
   `flow {}`s combined into `uiState` so `WhileSubscribed` restarts them; delete the `init` block at
   `:73-75`. Two clear events replacing `ClearCaches`. Failures land as `StorageState.Failed`, not
   as a value that never moves. Watch the `combine` arity — the 5-flow overload was already a
   constraint in [[saf-grant-recovery-plan]]; fold related values into one upstream flow rather than
   reaching for `combine(vararg)`.
5. **Two storage rows (A2).** Page cache — size, cost line, Clear. Cover thumbnails — size, cost
   line, Clear + inline confirm strip (the `ManageLibrariesSheet` precedent from
   [[polish-18-modal-content-design]], which retired the app's last dialog). New strings for both
   labels and both cost lines; retire `settings_storage_cache_label`. **Row styling and button
   emphasis stay as-is here** — those are [[settings-language-plan]]'s C3/C4.
6. **Scroll (D1/D7).** As decided. Verify at `fontScale = 2.0` in both presentations.
7. **Wire title language, write-back half (A1/D1).** `MetadataWriteWorker` reads the setting once
   per run and passes it into `buildComicMetadata`.
8. **Wire title language, match half (A1/D1).** `MangaDexProvider` takes the language as a
   parameter; `MetadataMatchViewModel` supplies it from the `AppSettingsStore` it already injects.
9. **Localise `SettingsFormat` (N9).** Prefer `android.text.format.Formatter.formatFileSize`, which
   is localised and grouped for free; if the pure-function/unit-test property is worth keeping, move
   the units into `strings.xml` and use `Locale.getDefault()` in all four branches, not one.
10. **`SettingsViewModelTest` (E1).** See Tests.

Tasks 1–6 are one coherent slice (storage + scroll) and 7–9 another (metadata wiring + formatting);
they touch disjoint files and can land as separate commits in either order. Task 10 covers both.

## Tests

- **`SettingsViewModelTest`** (new, JVM) — construct real `PageExtractionCache` /
  `PageThumbnailStore` / `CoverThumbnailStore` over temp dirs rather than mocking them; they are
  pure `java.io.File` by design. Turbine on `uiState`. Cases: both sizes surface independently;
  "clear, then re-read, and report the new size" (the four-line test that would have caught A3); a
  throwing walk yields `Failed`, not a stuck `Calculating`; clearing covers nulls the DB column.
- **`MetadataApplierTest`** — add cases pinning Rōmaji and Native output so the A1 wire cannot come
  loose again. This is the regression lock the audit asks for.
- **`MetadataWriteWorker`** — assert the language reaches `buildComicMetadata` (instrumented; the
  worker is already exercised there).
- **`CoverThumbnailStoreTest`** (new, JVM) — size, clear, and clear-leaves-a-`.tmp`-untouched,
  mirroring `PageThumbnailStoreTest`.
- **`SettingsFormatTest`** — extend for the localisation change; note that asserting on a
  `Formatter.formatFileSize` result makes the test locale-dependent, which is an argument for the
  `strings.xml` route (see task 9).
- **`SettingsSheetContentTest`** — update for two rows; add a large-font-scale case that asserts the
  last group is reachable.
- **Goldens** — this pass changes the storage group's structure, so its two-config golden must be
  **re-recorded in CI** (`gh workflow run record-goldens.yml --ref master`). Never record locally:
  Robolectric renders through per-OS natives and a Windows-recorded PNG poisons the committed set.
  A local `verifyRoborazzi` failure is not evidence — ~58 of 685 fail on a clean tree here.

## Verification

`ktlintCheck assembleDebug testDebugUnitTest` green (capture Gradle's own exit code — never pipe
through `tail`, which reports the pipe's 0 and has produced false greens on this machine).
Instrumented: `pixelTabletApi34DebugAndroidTest`, run synchronously.

On-device, on the Tab S11: the storage numbers move after reading (A3); clearing pages drops the
page number and leaves covers intact; clearing covers blanks them and a rescan brings them back
(D4); the sheet scrolls at `fontScale = 2.0` in both the anchored and edge presentations (D1); and a
write-back with Rōmaji selected produces a Rōmaji `<Series>` in the archive's `ComicInfo.xml` — check
the file, not the UI (A1).

## Open questions

1. **`canonicalTitle` is dead in the same call site as `titleLanguage`** (`MetadataApplier.kt:17`,
   consumed at `:68`), so the written `<Title>` is only ever whatever the file already had. The
   audit calls it "the same one-line class of bug; worth fixing in the same edit" — but there may be
   no legitimate value to pass: `<Title>` is a per-issue title and MangaDex series data carries no
   per-volume one. **Recommendation: delete the parameter as dead** rather than invent a source for
   it, unless a real per-comic title exists in the match plan. Decide before task 7; do not leave a
   third half-built wire behind.
2. **Per-root cover clear.** Task 2 nulls `cover_thumb_path` app-wide. Now that multiple library
   roots exist, is a per-root cover clear worth the extra query — or does it belong to the Library
   group in Pass 3 instead? Default to app-wide.
3. **Does `filesDir/thumbs2` belong under `filesDir` at all?** It is regenerable cache living in the
   backed-up domain, kept out of Auto Backup only by `df34b23`'s allowlist. Out of scope here;
   worth a line in the design doc.

## Risks

- **Task 4 touches the flow that feeds every control**, and `A4` (the first-open animation flash)
  lives in the same `stateIn` that [[settings-language-plan]] will change. Land this plan first and
  let that one rebase, rather than both editing `SettingsViewModel`'s sharing shape.
- **D4's two-step clear can half-fail** — files deleted, column not nulled, or the reverse. Order it
  files-then-column and treat a partial as `Failed`; a rescan heals either way.
- **`Formatter.formatFileSize` needs a `Context`**, which `SettingsFormat` currently does not take.
  That is the real cost of task 9 and the reason the `strings.xml` route may win.
