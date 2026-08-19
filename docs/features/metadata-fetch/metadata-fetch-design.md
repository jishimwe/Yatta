---
type: design
feature: metadata-fetch
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/metadata-fetch
---

# Metadata Fetch — Design

Implemented 2026-07-03, Stages A–E of [[metadata-fetch-plan]] in one pass. Adds a MangaDex network
client, a two-step search/match-review UI, a lossless `ComicInfo.xml` write-back engine, a batch
write-back worker with Room reconciliation (`v1 → v2` migration), and a standalone manual editor.
Shipped standalone, ahead of the rest of Phase 5 — see the migration-ordering notes this added to
[[library-power-plan]] / [[reader-power-plan]] / [[spen-annotation-plan]] and
`docs/comic-reader-android-plan.md` §5c/§5d.

---

## What changed

### Stage A — Network layer

- **`model/ComicMetadata.kt`** gained `genre`, `count`, `web`, `publisher`, `year`, `ageRating`,
  `languageIso`. **`data/scan/ComicInfoParser.kt`** parses all seven; `ZipComicSource`/
  `FolderComicSource`'s `metadata()` now pass them through (previously only Title/Series/Number/
  Volume/Summary/Writer/Penciller/Manga made it out of the parser into the returned model).
- **`model/SeriesMetadata.kt`** (fetched series-level result) and **`model/SeriesAggregate.kt`**
  (`AggregateVolume` list) — the domain models the search UI and `VolumeMatcher` use. Both plus
  `ReadingDirection` are `@Serializable` so `SeriesMetadata` can ride inside a `MetadataWritePlan`
  handed to the worker via a cache file (see Stage D).
- **`data/metadata/MetadataProvider.kt`** — `search(query)` / `aggregate(seriesId)` interface.
- **`data/metadata/remote/`** — `MangaDexApi` (Retrofit, `GET /manga` with `includes[]=cover_art,
  author,artist` in one call rather than a separate detail round-trip; `GET /manga/{id}/aggregate`),
  `dto/MangaDexSearchDto.kt` + `dto/MangaDexAggregateDto.kt` (kotlinx.serialization DTOs),
  `MangaDexProvider` (DTO → domain mapping + `mangaDexCoverUrl()`), `MangaDexInterceptors.kt`
  (User-Agent + bounded 429 backoff honoring `Retry-After`).
- **`di/NetworkModule.kt`** wires OkHttp/Json/Retrofit/`MangaDexApi` and binds
  `MetadataProvider → MangaDexProvider`. The debug-only OkHttp logging interceptor is **not**
  referenced directly here (see Design decisions) — `app/src/debug/.../NetworkLoggingModule.kt`
  contributes it via `@IntoSet` into a `@Multibinds Set<Interceptor>`.
- **`data/metadata/match/VolumeMatcher.kt`** — matches a comic's `issueNumber` (whole floats only;
  fractional and the aggregate's `"none"` bucket are always unmatched) onto the aggregate's
  string-keyed volumes. Produces a `MatchPlan`/`MatchEntry` the review UI edits (skip / series-only /
  remap) before anything is written.
- Version catalog: `kotlinx-serialization-json` 1.11.0, `retrofit`/`retrofit-converter-kotlinx-
  serialization` 3.0.0, `okhttp-logging-interceptor` 4.12.0 (`debugImplementation`),
  `coil-network-okhttp` 3.1.0. `INTERNET` permission added (first network feature).

### Stage B — Search & disambiguation UI

- **`ui/metadata/MetadataMatchViewModel.kt`** — `MetadataMatchUiState` is `Search` (query, results,
  loading, error) or `Review` (selected `SeriesMetadata`, per-comic `MatchReviewEntry` list,
  available volume keys). Pre-fills the query with the series' name and auto-searches on open.
- **`ui/metadata/MetadataMatchScreen.kt` / `MetadataMatchScreenContent.kt` / `MetadataSearchResultCard.kt`
  / `MetadataMatchReviewContent.kt`** — search step (text field + result cards with MangaDex cover,
  year/author/status/demographic, summary snippet) and review step (per-entry skip / series-only
  checkboxes + a volume-remap dropdown).
- **`SeriesDetailScreenContent`** gained a "Find metadata" search-icon top-bar action; **`YattaNavHost`**
  gained `library/series/{seriesId}/match`.

### Stage C — Write-back engine

- **`data/metadata/write/ComicInfoWriter.kt`** — mirror of `ComicInfoParser`; serializes
  `ComicMetadata` to `ComicInfo.xml` via `XmlPullParserFactory` (same JVM-testable seam as the
  parser, backed by kxml2 in unit tests).
- **`data/scan/ArchiveWriteBack.kt`** — the temp-then-replace-in-place scaffold (`openOutputStream(uri,
  "wt")` + a post-write size check, since some SAF providers mishandle truncating write modes)
  **extracted out of `ConvertComicWorker`** into a shared helper; `ConvertComicWorker` now calls it
  too instead of duplicating the block.
- **`data/metadata/write/MetadataWriter.kt`** (interface, `MetadataWriteResult` sealed result) +
  **`CbzMetadataWriter`** — the CBZ implementation: `ZipFile.copyRawEntries` copies every entry
  except `ComicInfo.xml` byte-for-byte into a new `ZipArchiveOutputStream` (no recompression), the
  new `ComicInfo.xml` is appended, entry-count is validated (`new == original + 1`) before
  `ArchiveWriteBack.replaceInPlace` swaps it over the original. Non-CBZ formats resolve to
  `MetadataWriteResult.UnsupportedFormat` rather than failing silently.
- **SAF write permission**: `LibraryScreen`'s tree picker now requests
  `FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION`. `data/scan/SafPermissions.kt`
  exposes `hasWritePermission()` for a future re-pick prompt (see Known gaps — the prompt UI itself
  wasn't built).

### Stage D — Batch write-back + Room reconcile

- **`data/local/Migrations.kt`** — `MIGRATION_1_2` adds `mangadex_id`, `metadata_source`, `summary`,
  `status` to `series`. `YattaDatabase` bumped to version 2; `DatabaseModule` registers the migration.
  Since this shipped standalone and first, it took `v1 → v2` — sibling Phase-5 plans renumbered
  around it (see the ledger updates listed at the top of this doc).
- **`data/metadata/write/MetadataWritePlan.kt`** (`@Serializable`, holds `seriesId`, `libraryId`,
  the matched `SeriesMetadata`, and a `MetadataWriteItem` list — skipped entries are simply excluded)
  and **`MetadataApplier.kt`** (pure: builds one comic's `ComicMetadata` — series-level fields
  always apply; Volume/Count only when matched and not "series info only").
- **`data/MetadataWriteRepository.kt`** — persists the plan to a cache-file JSON (WorkData is
  size-limited) and enqueues **`data/scan/MetadataWriteWorker.kt`**, mirroring `ScanRepository`'s
  `WorkInfo`-Flow progress pattern. The worker writes each comic via `MetadataWriter`, updates Room
  immediately per successful write (`ComicDao.updateAfterMetadataWriteBack`), reconciles the series
  row once (`LibraryRepository.reconcileSeriesMetadata`) if at least one write succeeded, then
  enqueues a `LibraryScanWorker` re-scan (the rewritten files' `contentSignature` — byte size —
  changed, so the incremental-scan guard re-parses them).
- **`reconcileSeriesMetadata`** is the "sharp edge" fix from the plan's Approach §6: if the fetched
  canonical name's `name_key` collides with a *different* existing series row, every comic is
  reassigned there (`ComicDao.reassignSeriesId`) instead of renaming in place — otherwise the next
  scan would file the comics under a brand-new row (grouping is by `name_key`), stranding
  `mangadex_id`/summary/status on the old, now-invisible row.
- UI: `MetadataMatchViewModel.ConfirmWriteBack` builds the plan from non-skipped review entries and
  fires a one-shot `writeBackStarted` event; `MetadataMatchScreen` pops back to `SeriesDetail` on it.
  `SeriesDetailViewModel` combines in `MetadataWriteRepository.writeState(seriesId)`;
  `ui/library/MetadataWriteBanner.kt` (new, mirrors `LibraryScreenContent`'s `ScanBanner` shape)
  renders progress/failure in the series-detail grid. `SeriesHeader` now shows `series.status` inline
  with the issue count and `series.summary` as a two-line snippet when present.

### Stage E — Manual editor

- **`ui/metadata/MetadataEditViewModel.kt`** — loads one comic's existing `ComicInfo.xml` (via its
  `ComicSource`, falling back to Room's title/seriesName/issueNumber when the source has none) into
  an all-string `MetadataEditForm` (numeric fields stay strings so free typing never fights the text
  field; parsed best-effort on save). Saves through the same `MetadataWriter` + Room-refresh +
  rescan path as the batch worker, just inline (a single-comic write, as the plan's Approach §5
  anticipated).
- **`ui/metadata/MetadataEditScreen.kt` / `MetadataEditScreenContent.kt`** — a scrolling form (Title,
  Series, Issue number, Volume, Summary, Writer, Penciller, Genre, Publisher, Year, a reading-
  direction `FilterChip` that cycles unset → LTR → RTL → unset) with a pinned Save button.
- **`SeriesDetailScreenContent`**'s `ConvertibleCoverCard` generalized: `onConvert` is now nullable
  (shown only for actually-convertible comics) and it gained `onEditMetadata` (always available) —
  every comic card now has an overflow menu with at least "Edit metadata". `YattaNavHost` gained
  `metadata/edit/{comicId}`.
- **Scope note**: the manual editor is reachable **standalone** from `SeriesDetail`, which is the
  concrete "correction layer" the plan's §7 asked for. It is *not* wired as an inline per-entry
  override inside the Stage B/D match-review flow — see Known gaps.

---

## Design decisions

- **Debug-only logging interceptor via Dagger multibindings.** `okhttp-logging-interceptor` is
  `debugImplementation`-only, so `NetworkModule` (compiled for every variant) can't reference
  `HttpLoggingInterceptor` directly. `NetworkModule` declares `@Multibinds abstract fun
  loggingInterceptors(): Set<Interceptor>` (empty by default — this is what release builds get);
  `app/src/debug/.../NetworkLoggingModule.kt` contributes one via `@Provides @IntoSet`. Verified both
  `assembleDebug` and `compileReleaseKotlin` succeed.
- **MangaDex reading-direction heuristic.** MangaDex has no explicit reading-direction field.
  `originalLanguage == "ja" → Rtl`, everything else → `Ltr`. Manhwa/manhua are usually LTR or
  vertical-scroll, so this is a deliberate simplification, not a guarantee — see Known gaps.
- **`ComicMetadata`/`SeriesMetadata` fields chosen for write-back are conservative.** `Web` is set to
  the MangaDex title URL; `Publisher`, `AgeRating`, `LanguageISO` are left null on auto-fetch writes
  (MangaDex doesn't reliably supply a Western-style publisher, and `LanguageISO` should describe the
  user's actual downloaded translation, which the fetch has no way to know) — only the manual editor
  lets a user fill those in.
- **Room reconcile is not wrapped in a single DB transaction.** `reconcileSeriesMetadata` issues the
  comic-reassignment and the series-row update as two sequential DAO calls rather than one
  `db.withTransaction {}` block. A crash between them is recoverable (re-run write-back, or a rescan
  eventually reconciles) and not atomic-critical the way the archive rewrite is.

---

## Post-ship fixes (2026-07-03)

First on-device use surfaced two problems — search "didn't reliably find the series" and write-back
"seemed to loop." Fixes:

- **Search seed normalization.** The auto-search used the raw parsed `Series.name`, which keeps
  plain-text edition/format qualifiers (`Deluxe Edition`, `Omnibus`, `Full Color`, `Digital`, …) that
  `FilenameParser` doesn't strip. MangaDex indexes the *base* title, so those words were the main
  cause of empty results. New `data/metadata/SeriesQueryNormalizer` (pure, unit-tested) strips
  qualifier vocabulary, leftover bracket groups, and trailing volume/issue tokens;
  `MetadataMatchViewModel` seeds the auto-search with it (the field stays editable).
- **Re-scan churn → unique visible work.** `MetadataWriteWorker` and `MetadataEditViewModel` enqueued
  their post-write re-scan with a bare non-unique `workManager.enqueue(LibraryScanWorker)`, so every
  write stacked an **invisible** full-library scan that never deduped with `ScanRepository`'s
  `library_scan_$id` unique work. Both now call `ScanRepository.startScan` (unique `KEEP`, shown in
  the library banner).
- **Series duplicated after writing.** `reconcileSeriesMetadata` renamed the series' `name_key` to the
  canonical name, but comics the user *skipped* in the match review kept their old parsed name and an
  unchanged content-signature, so the next scan regrouped them under a fresh duplicate row. Reconcile
  now bulk-renames **every** comic under the series (`ComicDao.updateSeriesNameForSeriesId`) so skipped
  entries converge via the scan's reuse path.
- **Issue number reverted after writing.** `MetadataApplier` wrote `<Volume>` only, but the worker set
  Room's `issue_number` to the matched volume — so the re-scan (which reads `<Number>`, not `<Volume>`,
  for the issue) reverted it to the filename-parsed value. `MetadataApplier` now also writes `<Number>`
  = matched volume, so the value round-trips.
- **Read-only library → actionable failure.** A library added before this feature holds a read-only
  SAF grant, so every write returned a generic "storage failed" the user could only retry into. Both
  the batch worker and the manual editor now check `SafPermissions.hasWritePermission` up front and
  fail fast with `error_no_write_permission` ("Re-add the folder … to grant write access"). The picker
  already requests read+write, so re-adding the same folder upgrades the grant. (A proactive in-app
  re-pick launcher is still not built — #88.)

## Known gaps

- **Comic Vine (second provider) not implemented → #87.** `MetadataProvider` is designed for it.
- **Folder / PDF / CBR / CB7 / CBT write-back unsupported → #88.** `CbzMetadataWriter` returns
  `UnsupportedFormat` for anything but `"CBZ"`, surfaced as `MetadataWriteResult`, never silent.
  #88 also carries the missing **proactive SAF write-permission re-pick launcher** — the write path
  checks `SafPermissions.hasWritePermission()` up front and fails fast with an actionable message
  (see Post-ship fixes), but the user still has to re-add the folder from the library screen, which
  is where the picker upgrades the grant to read+write.
- **Bulk "match my whole library" not built** — *no issue: deliberate.* Every write-back is one
  series, explicitly confirmed; a bulk path would rewrite user archives unattended.
- **Cover replacement not implemented** — *no issue: out of scope by design.* MangaDex covers are
  shown for disambiguation only, never embedded into the archive.
- **Manual editor is standalone-only** — *no issue: superseded in practice.* It is not reachable as
  an inline per-entry override inside the Stage B/D match-review screen, whose own
  skip/series-only/remap-volume controls are the correction surface there; per-field editing now
  lives in the ComicSheet's edit mode ([[unified-modals-design]]).
- **Coil `SingletonImageLoader.Factory` reuse of the shared `OkHttpClient` not wired** — *no issue:
  explicitly optional in the plan.* MangaDex cover thumbnails load via Coil's default
  ServiceLoader-registered `coil-network-okhttp` fetcher, which works but doesn't carry the
  descriptive User-Agent.
- **The instrumented tests now run — closed 2026-08-02.** `CbzMetadataWriterTest` (real-file CBZ
  rewrite) and `MigrationTest` (`MIGRATION_1_2`) are part of the 174-test instrumented suite that
  runs on the Gradle Managed Device, no attached device needed ([[test-layer-design]]); 165 pass and
  the 9 failures are confined to `SettingsSheetContentTest` (#76). `MigrationTest` had in fact never
  passed until that pass fixed it — which is exactly why "written but not run" was worth closing.
- **The manual verification steps have since run on device.** The file-level half — a Rōmaji
  write-back landing in the archive's own `ComicInfo.xml` — was verified and closed as #28 (it also
  turned up #45, the untrimmed author names). The search → match → write-back → reopen flow was on
  the 2026-07-18 device pass's burn-down list, which that pass is recorded as having completed
  (user-confirmed). Not re-run since; anything modal-shaped that still wants eyes is in #90.

## Dependencies added

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| Kotlin Serialization plugin | `org.jetbrains.kotlin.plugin.serialization` | 2.2.10 | Matches AGP-bundled Kotlin |
| kotlinx-serialization-json | `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.11.0 | DTOs + `MetadataWritePlan` |
| Retrofit | `com.squareup.retrofit2:retrofit` | 3.0.0 | MangaDex client |
| Retrofit kotlinx converter | `com.squareup.retrofit2:converter-kotlinx-serialization` | 3.0.0 | |
| OkHttp logging interceptor | `com.squareup.okhttp3:logging-interceptor` | 4.12.0 | `debugImplementation` only |
| Coil 3 network (OkHttp) | `io.coil-kt.coil3:coil-network-okhttp` | 3.1.0 | MangaDex cover loading |

`INTERNET` permission added to `AndroidManifest.xml` (first network feature in the project).

---

## Tests

- **Unit**: `ComicInfoParserTest` (new fields), `ComicInfoWriterTest` (round-trip through the parser,
  including the Ltr-must-not-round-trip-as-Rtl case), `MangaDexProviderTest` (captured-JSON DTO
  deserialization, cover-URL construction, reading-direction heuristic), `VolumeMatcherTest` (exact /
  off-by-one / fractional / null / `"none"`-bucket / omnibus-gap / empty-aggregate cases),
  `MetadataApplierTest`, `LibraryRepositoryTest` (`reconcileSeriesMetadata`'s rename-vs-merge
  branching, `updateComicAfterMetadataWriteBack`), `MetadataMatchViewModelTest` (Turbine — search,
  review load, skip/remap/series-only edits, confirm-write-back plan contents), `MetadataEditViewModelTest`
  (Turbine — load/fallback, direction-cycle, save success/failure).
- **Instrumented**: `CbzMetadataWriterTest`, `MigrationTest`. Written here and only compiled at the
  time; both have run on the Gradle Managed Device since 2026-08-02 ([[test-layer-design]]).
- `.\gradlew.bat ktlintCheck assembleDebug test compileDebugAndroidTestKotlin` all clean as of this
  writing; `compileReleaseKotlin` also verified (confirms the debug-only logging interceptor split).
