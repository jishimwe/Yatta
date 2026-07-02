---
type: plan
feature: metadata-fetch
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/metadata-fetch
---

# Metadata Fetch - Plan

## Context

Yatta groups comics into series by parsing filenames (`FilenameParser`) and reads any embedded
`ComicInfo.xml` during the scan (`ComicInfoParser`, preferred over the parsed name in
`LibraryScanWorker.collectMetadata`). But most personal CBZ collections have **no** `ComicInfo.xml`:
series names are guesswork, there are no summaries/credits/covers-with-context, and reading direction
is heuristic. The product vision calls this out directly — *"Thin metadata support. Few read/write the
`ComicInfo.xml` standard well"* (`docs/comic-reader-android-plan.md` §1) — and lists *"Metadata editor
(write `ComicInfo.xml`); batch edit"* as a library requirement (§8).

The product plan scopes this work into **Phase 5d** ("Metadata editor + MangaDex auto-fetch",
`docs/comic-reader-android-plan.md` §5d), whose original kernel was a **manual** `ComicInfo.xml`
editor. This feature reframes it: an **auto-fetch first pass** that pulls metadata from an online
source and writes it back into the user's CBZ files, with the **manual editor as a correction layer**
on top. The parsed `Series.name` already in Room is the search seed. The feature has no dependency on
the rest of Phase 5 and can ship ahead of 5b/5c — see the migration-ledger note in §6 (Approach) for
the one coordination point.

Primary source: **MangaDex** (`https://api.mangadex.org`) — no API key, public REST, manga-heavy,
returns volume/chapter structure and covers. **Comic Vine** (Western comics, free API key) is designed
for as a second provider behind the same interface but **not built in this pass**.

This is the kind of decision the process doc says to stop and confirm before building — it touches the
Room schema, adds a whole network layer, and (most consequentially) **writes back into the user's
files**. The plan is structured so the irreversible part (file write-back) is isolated, atomic, and
opt-in per match the user has explicitly confirmed.

## Scope

**Included:**

- **Network layer** — Retrofit + kotlinx.serialization client for MangaDex (search, manga detail with
  cover art, volume/chapter aggregate), behind a provider-agnostic `MetadataProvider` interface.
- **Search & disambiguation UI** — a "Find metadata" action on a series; a results screen with cover
  thumbnails, title, year, author, status and a summary snippet so the user confirms the right match.
- **Volume matching** — map each local `Comic` (by `issueNumber`) onto the fetched volume/chapter
  aggregate; produce an editable, reviewable match plan before anything is written.
- **`ComicInfo.xml` write-back for CBZ** — a lossless archive rewrite (`ComicInfo.xml` insert/replace)
  that preserves the original page bytes, runs in WorkManager for a whole series, and never mutates a
  file in place.
- **Room reconciliation** — store enough fetched metadata for immediate display + remember the match
  (`mangadex_id`) for re-runs; an explicit Room migration; verify the next scan re-parses the rewritten
  files correctly.
- **Manual editor (correction layer)** — a form to review/override the fetched fields before write-back
  and to edit metadata standalone later.
- **Error & partial-match handling** — no results, unmatched volumes, different editions, write
  failures, rate limiting.

**Excluded (deferred / explicitly not in this pass):**

- **Comic Vine** and any second provider implementation (the interface is designed for it; only
  MangaDex ships).
- **Write-back for PDF** — out of scope; PDF metadata embedding is a separate problem. Surface as
  "unsupported for this format" rather than failing silently.
- **Write-back for folder comics** — deferred entirely (Decision 3). The `MetadataWriter` seam remains
  so a folder writer (sibling `ComicInfo.xml`, no archive rewrite) can drop in later.
- **CBR/CB7/CBT write-back** — those formats aren't even readable until Phase 5.
- **Automatic/bulk "match my whole library" without confirmation** — every write follows an explicit,
  user-confirmed match. A library-wide flow can come later once the single-series flow is trusted.
- **Cover replacement** — fetching/embedding MangaDex covers into the archive. We *show* MangaDex covers
  for disambiguation but don't overwrite the user's covers in this pass.

## Approach

### Layering (mirrors the existing architecture)

The feature slots into the existing package-by-feature layout and the "one interface" philosophy that
`ComicSource` established — both the remote provider and the file writer are interfaces with a single
production implementation, so Comic Vine and (later) folder/PDF writers drop in without touching the UI.

```
data/metadata/
├── MetadataProvider.kt          # interface: search(query) / detail(id) / aggregate(id)  (domain-facing)
├── remote/
│   ├── MangaDexApi.kt           # Retrofit interface
│   ├── MangaDexProvider.kt      # MetadataProvider impl; maps DTO envelope → domain models
│   ├── dto/…                    # @Serializable response DTOs (data[]/relationships[]/attributes)
│   └── MangaDexInterceptors.kt  # User-Agent + 429 rate-limit backoff
├── write/
│   ├── ComicInfoWriter.kt       # pure Kotlin: ComicMetadata → ComicInfo.xml bytes (mirror of parser)
│   ├── MetadataWriter.kt        # interface: writeMetadata(input, ComicMetadata)
│   └── CbzMetadataWriter.kt     # Commons Compress rewrite over SAF (shares ConvertComicWorker's pipeline)
├── match/
│   └── VolumeMatcher.kt         # pure Kotlin: List<Comic> + aggregate → MatchPlan
model/
├── SeriesMetadata.kt            # fetched series-level result (id, title, author, summary, status, …)
└── (extend) ComicMetadata.kt    # add Genre, Count, Web, Publisher, Year, AgeRating, LanguageISO
di/NetworkModule.kt              # provides OkHttp, Json, Retrofit, MangaDexApi
ui/metadata/                     # MetadataMatchScreen + ViewModel, MetadataEditScreen + ViewModel
data/scan/MetadataWriteWorker.kt # HiltWorker: batch write-back for a series, progress reporting
```

### 1. Network layer — why kotlinx.serialization over Moshi

- **kotlinx.serialization** is Kotlin-native, needs no extra KSP codegen processor, and its Gradle
  plugin version tracks the compiler — for AGP 9's bundled Kotlin 2.2.10 that's plugin **2.2.10**,
  runtime **1.11.0**. Moshi would add a second KSP processor and reflection/codegen ceremony for no
  benefit. The project is already Kotlin-first and uses KSP sparingly (Room, Hilt).
- **Retrofit 3.0.0** ships an official `converter-kotlinx-serialization` (3.0.0) and bundles OkHttp
  4.12 (min API 21, Java 8+ — fine for min SDK 34 / Java 11).
- **Coil 3 needs a network component** to load `http(s)` cover URLs — currently only `coil-compose`
  is present (local files only), and the app runs on Coil's **default singleton `ImageLoader`** (no
  custom loader is configured anywhere). Adding `coil-network-okhttp:3.1.0` (matches the catalog's
  Coil 3.1.0) is enough — the fetcher self-registers via ServiceLoader. Optionally provide a
  `SingletonImageLoader.Factory` that reuses the Retrofit `OkHttpClient`, so the descriptive
  User-Agent rides on cover requests too.

MangaDex specifics (verified against the live API docs):

- **Search:** `GET /manga?title={q}&limit=10&includes[]=cover_art` (no `contentRating[]` param — the
  API default already excludes `pornographic`; Decision 4) → envelope with `data[]` (each
  `{ id, attributes, relationships[] }`). The `cover_art` relationship carries the cover `fileName`.
- **Detail (optional):** `GET /manga/{id}?includes[]=author&includes[]=artist&includes[]=cover_art`.
- **Aggregate (volume/chapter list):** `GET /manga/{id}/aggregate` → `volumes` map keyed by volume
  number, each with a `chapters` map. This is the structure we match local issues against.
- **Cover URL:** `https://uploads.mangadex.org/covers/{mangaId}/{fileName}.512.jpg` (append `.256.jpg`
  / `.512.jpg` for thumbnails). Built client-side from the relationship.
- **Etiquette:** a descriptive `User-Agent` is required; the global limit is ~5 req/s/IP with HTTP 429
  on exceedance. An OkHttp interceptor sets the UA and applies bounded exponential backoff on 429.

### 2. Search & disambiguation UI

- A **"Find metadata"** action (top-bar icon/overflow on `SeriesDetailScreen`) navigates to a new route
  `library/series/{seriesId}/match`.
- `MetadataMatchViewModel` pre-fills the query with `Series.name`, calls `MetadataProvider.search`, and
  exposes results as cards: MangaDex cover (Coil, network), title, year, author, status, demographic,
  and a description snippet — enough to disambiguate "Monster" the manga from a same-named series.
- The query is editable (parsed names are imperfect) and re-searchable. Empty results → empty state with
  a "edit search / enter manually" path into the manual editor.
- Selecting a result advances to the **match-review** step (same screen, second stage, or a second
  route) — it does **not** write anything yet.

### 3. Volume matching

- `VolumeMatcher` (pure Kotlin, unit-testable) takes the series' `List<Comic>` (with `issueNumber`) and
  the fetched aggregate, and produces a `MatchPlan`: per comic, either a matched volume + the fields to
  apply, or `Unmatched`.
- Matching is **best-effort and always shown for review**. Local `issueNumber` is a **`Float?`**
  (fractional issues like `5.5` exist — `ComicMetadata.issueNumber` / `ComicEntity.issue_number`), and
  the aggregate's volume keys are **strings** (`"1"`, `"2"`, …, plus a `"none"` bucket for volume-less
  chapters) — normalize whole floats to their integer key (`5.0f → "5"`); fractional numbers and the
  `"none"` bucket fall out as `Unmatched`. A parsed number can also be a *chapter* count rather than a
  volume (chapter-scanned collections) — one more reason every plan is reviewed, never auto-applied.
  Series-level fields (Series, Author, Summary, Genre, Status, `Manga` direction) come from the manga
  detail and apply to every comic; per-comic fields are Volume number and Count.
- **Honest limitation, stated up front:** MangaDex's aggregate is volume→chapter *structure*, not rich
  per-volume titles/summaries. So write-back mostly fills **series-level** fields plus Volume/Count — it
  is not a per-volume synopsis source. The UI must not imply more than it delivers.
- The review list is **editable**: the user can remap a volume, skip a comic, or choose "apply
  series-level fields only" for unmatched items.

### 4. `ComicInfo.xml` write-back (the irreversible part — isolated and atomic)

- **`ComicInfoWriter`** (pure Kotlin, mirror of `ComicInfoParser`): serialize a `ComicMetadata` to
  canonical `ComicInfo.xml` bytes (ComicRack schema: `Title, Series, Number, Volume, Count, Summary,
  Writer, Penciller, Genre, Web, LanguageISO, Manga, AgeRating, Year, Publisher`). Uses `XmlSerializer`
  (org.xmlpull, already on the Android + test classpath like the parser).
- **`CbzMetadataWriter`** (Android, **reuses the already-present Commons Compress 1.28.0** — and a
  **proven pipeline**: `ConvertComicWorker` (Phase 5a) already does temp-file `ZipArchiveOutputStream`
  assembly + `openOutputStream(uri, "wt")` in-place overwrite for repack-to-CBZ. Extract that
  temp-then-replace scaffold into a shared helper rather than building a parallel one; only the
  raw-entry ZIP→ZIP copy is new code):
  1. Open the original CBZ random-access via the existing `SeekableChannelOpener`/PFD `ZipFile`.
  2. Stream every entry **except** an existing `ComicInfo.xml` into a `ZipArchiveOutputStream` writing
     to a **temp file in app cache**, using `addRawArchiveEntry` so page bytes are **copied without
     recompression** — lossless, fast, fidelity-preserving (a hard rule: never re-encode page images).
  3. Append the new `ComicInfo.xml` as a fresh DEFLATED entry.
  4. Validate the temp archive opens and entry count == original (+/- the ComicInfo entry).
  5. Copy the temp file back over the SAF document with `contentResolver.openOutputStream(uri, "wt")`,
     then verify the document's reported size equals the temp file's (providers have historically
     mishandled truncating modes — fail loudly rather than leave a corrupt tail).
  - The original is never edited in place; a crash mid-write leaves the original intact (temp-then-replace).
- **SAF write permission is the gating blocker.** The library tree is currently persisted **read-only**
  — the `treePicker` launcher in `LibraryScreen.kt` calls
  `takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)`.
  `ACTION_OPEN_DOCUMENT_TREE` *grants* read+write, so the fix going forward is
  `FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION` at pick time. For a library
  already added read-only, we can't retroactively upgrade the grant — detect missing write
  (`contentResolver.persistedUriPermissions.find { it.isWritePermission }`) and prompt a one-time
  folder re-pick (cheap under the single-library model). **This is a required user action.**
  Fixing it also hardens `ConvertComicWorker`, whose in-place overwrite today rides on the
  *non-persisted* session write grant (lost after a reboot) with no permission check of its own.

### 5. Run in WorkManager (not inline)

- A whole-series write-back rewrites N archives (potentially hundreds of MB total), must survive
  process death / screen-off, and should report progress — the exact shape of the existing
  `LibraryScanWorker`. Add **`MetadataWriteWorker`** (`@HiltWorker`), reusing the scan progress-banner
  pattern in `SeriesDetailScreen`.
- WorkData is size-limited, so the resolved `MatchPlan` is **handed off out-of-band**: persist it (a
  small temp JSON in cache, or a transient Room row) and pass only an id + `seriesId` to the worker.
- A **single**-comic write could be inline (ViewModel coroutine), but the series case wants the worker;
  build the worker path and let the single case use it with a one-item plan for consistency.

### 6. Room reconciliation — the rewrite is self-healing on re-scan

- The scan already prefers embedded metadata (`metadata?.series ?: parsedSeries` in
  `LibraryScanWorker.collectMetadata`) and **re-parses a file when its `contentSignature` changes**.
  For archives, `contentSignature` is the **byte size**, which changes when we rewrite the CBZ — so
  the incremental-scan guard treats a written-back file as "changed" and re-reads the new
  `ComicInfo.xml` automatically. (For **folder** comics the signature is the *image count*, which a
  sibling `ComicInfo.xml` would **not** change — one reason the folder writer is a stretch, not a
  freebie; see Decision 3.) `comicHash` is **URI-derived and unchanged**, so resume/progress is
  preserved. This is a clean property worth keeping: *the file is the source of truth; the DB
  reconciles to it.*
- **Series-rename regrouping is the one sharp edge.** The scan groups by
  `seriesName.trim().lowercase()`, `SeriesDao.upsertSeries` keys on that `name_key`, and there is **no
  orphan-series cleanup** (empty series are merely hidden by a `HAVING COUNT > 0`). If write-back
  changes the canonical series name (parsed "berserk deluxe" → fetched "Berserk") without also
  updating the row's `name_key`, the next scan files the comics under a **new** `SeriesEntity` —
  duplicating the series and stranding `mangadex_id`, cover, and direction on the old, now-invisible
  row. So the post-write Room refresh must update `SeriesEntity.name` **and `name_key`** (merging into
  an existing row if the new key collides), plus each `ComicEntity.series_name`, so the next scan
  converges on the same row.
- For **immediate** UI feedback (without forcing a full re-scan), the write-back flow also updates Room
  directly: refresh `ComicEntity` (`series_name`, `title`, `issue_number`) and `SeriesEntity` (canonical
  `name` + `name_key` as above, `reading_direction` from the `Manga` field). A stored direction then
  survives future scans — `upsertSeries` only overwrites it with a non-null value.
- **Schema change (explicit migration — never destructive, per `docs/dependencies.md`):** add
  `mangadex_id`, `metadata_source`, and the two display columns the series header surfaces — `summary`
  and `status` — to `SeriesEntity` (Decision 2). The match is remembered for re-runs and nothing else
  is denormalized: `ComicInfo.xml` stays the source of truth, Room caches what the UI needs now.
- **Migration-ledger coordination.** The DB is at **version 1** today, and the phase-5 plans assign
  migration numbers **in ship order** (the rule [[reader-power-plan]] states): the product plan
  currently parks these columns in 5c's `v1→v2` and reader-power's `v2→v3`. Since this feature ships
  standalone and likely first, it takes **v1→2 with only its own columns**, and the sibling ledgers
  renumber. Shipping this feature therefore includes updating the migration notes in the product plan
  (§5c/§5d) and in [[reader-power-plan]] / [[library-power-plan]] / [[spen-annotation-plan]].

### 7. Manual editor (correction layer)

- `MetadataEditScreen` + `MetadataEditViewModel`: a form over `ComicMetadata` reached **(a)** as the
  final review step before write-back (correct any fetched field), and **(b)** standalone from
  `SeriesDetail`/comic context to edit metadata with no fetch at all.
- Reuses `ComicInfoWriter` + `MetadataWriter` for persistence — same write path, same atomicity, same
  permission requirement. This is what closes the loop on the original Phase-4 "manual editor" scope.

## Tasks

Staged like the project's prior milestones (Phase 2 shipped as sub-milestones 2a–d), but lettered
**A–E** to avoid colliding with the roadmap's Phase 4 (window adaptivity) — in the product plan this
feature is **Phase 5d**. Each stage builds and is verified before the next, per `docs/process.md`.
**Write-back (Stage C+) ships only after the read-only search/UI path (Stages A–B) is proven** — the
safe parts first.

**Stage A — Network layer & MangaDex client (read-only, no UI risk)**
1. Add deps to `gradle/libs.versions.toml` + the serialization plugin to `build.gradle.kts`; confirm a
   clean `assembleDebug`. (Versions in Dependencies below.)
2. `MetadataProvider` interface + domain models (`SeriesMetadata`, volume aggregate model); extend
   `ComicMetadata` with the new ComicInfo fields **and extend `ComicInfoParser` to read them** — today
   it parses only Title/Series/Number/Volume/Summary/Writer/Penciller/Manga, and both the Stage-C
   round-trip test and the rescan reconciliation need parser coverage of every field the writer emits.
3. `MangaDexApi` (Retrofit) + `@Serializable` DTOs for the `data[]/relationships[]/attributes` envelope;
   `MangaDexProvider` mapping DTO → domain, including cover-URL construction.
4. `MangaDexInterceptors` (User-Agent, 429 backoff) + `NetworkModule` (OkHttp/Json/Retrofit/Api) + Coil
   network component (ServiceLoader pickup by the default singleton loader, or a
   `SingletonImageLoader.Factory` sharing the OkHttp client — see Approach §1).
5. Unit tests: DTO deserialization against captured MangaDex JSON fixtures; cover-URL building;
   `VolumeMatcher` against hand-built aggregates (exact, off-by-one, gaps, omnibus, no-match).

**Stage B — Search & disambiguation UI (still read-only)**
6. `MetadataMatchViewModel` (search state, results, query edit) + `MetadataMatchScreen` /
   `…Content`; "Find metadata" action on `SeriesDetail`; nav route + wiring; Coil network cover load.
7. Match-review step UI: render the `MatchPlan`, per-comic mapping, edit/skip/series-only controls — no
   write yet. ViewModel state tests (Turbine).

**Stage C — Write-back engine (the irreversible core, behind confirmation)**
8. `ComicInfoWriter` (+ round-trip unit test: `writer → ComicInfoParser` reproduces the model — depends
   on the task-2 parser extension).
9. `CbzMetadataWriter` over Commons Compress with `addRawArchiveEntry` + temp-then-replace, extracting
   the temp-file/`"wt"`-overwrite scaffold already proven in `ConvertComicWorker` into a shared helper;
   instrumented test on a real CBZ (entry count preserved, page bytes byte-identical, `ComicInfo.xml`
   replaced not duplicated, original intact on simulated mid-write failure).
10. SAF write permission: update the picker to take read+write; detect read-only legacy grants and
    prompt re-pick; surface clearly in the "Find metadata" flow. **(Required user action documented.)**
    Also benefits `ConvertComicWorker`, which today writes on the non-persisted session grant.

**Stage D — Batch write-back + Room reconcile**
11. `MetadataWriteWorker` (`@HiltWorker`) + `MatchPlan` handoff; progress surfaced in `SeriesDetail`
    (reuse the scan banner). Per-file result aggregation + partial-success reporting.
12. Room migration adding `mangadex_id` / `metadata_source` / `summary` / `status` to `SeriesEntity`
    (Decision 2 — v1→2 if this ships first; versions are assigned in ship order, see Approach §6);
    direct Room refresh after a successful write **including `SeriesEntity.name_key`** (merge on
    collision) so a renamed series converges instead of duplicating; surface `summary`/`status` in the
    `SeriesDetail` header; confirm a subsequent scan re-parses rewritten files (content-signature
    change) without duplicating series or losing resume. DAO/repository tests for the migration, the
    refresh, and the rename-regroup path. Update the sibling phase-5 migration ledgers (product plan
    §5c/§5d, [[reader-power-plan]], [[library-power-plan]], [[spen-annotation-plan]]).

**Stage E — Manual editor (correction layer)**
13. `MetadataEditScreen` + `MetadataEditViewModel` over `ComicMetadata`; used as the pre-write review and
    as a standalone edit entry; persists through `MetadataWriter`. State tests.

## Dependencies

New libraries (versions verified for AGP 9.0.1 / Kotlin 2.2.10 / min SDK 34 / Java 11). Add to
`gradle/libs.versions.toml`; never hardcode.

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| Kotlin Serialization plugin | `org.jetbrains.kotlin.plugin.serialization` | **2.2.10** | Must match AGP-bundled Kotlin 2.2.10. Add to `[plugins]` + apply in `app/build.gradle.kts`. |
| kotlinx-serialization-json | `org.jetbrains.kotlinx:kotlinx-serialization-json` | **1.11.0** | Runtime; versioned independently of the plugin. |
| Retrofit | `com.squareup.retrofit2:retrofit` | **3.0.0** | Bundles OkHttp 4.12; min API 21 / Java 8+ — OK. |
| Retrofit kotlinx converter | `com.squareup.retrofit2:converter-kotlinx-serialization` | **3.0.0** | Official converter (was JakeWharton's, now first-party). |
| OkHttp logging interceptor | `com.squareup.okhttp3:logging-interceptor` | **4.12.0** | `debugImplementation` only; aligns with Retrofit 3's transitive OkHttp 4.12. |
| Coil 3 network (OkHttp) | `io.coil-kt.coil3:coil-network-okhttp` | **3.1.0** | Matches the catalog's Coil 3.1.0; lets Coil load MangaDex cover URLs (currently local-only). |

**Already present — reused, no add:**

- **Apache Commons Compress 1.28.0** — already in the catalog, used by `ZipComicSource` for
  random-access reads **and by `ConvertComicWorker` (Phase 5a) for `ZipArchiveOutputStream`
  repacking** — the CBZ rewrite reuses both the library and the converter's temp-then-replace
  pipeline (see Approach §4).
- **WorkManager 2.11.2 + Hilt worker factory** — reused for `MetadataWriteWorker` exactly as the scan
  worker uses them.

**Network/manifest:** the app needs the `INTERNET` permission (first network feature in the project) —
add `<uses-permission android:name="android.permission.INTERNET"/>` in Stage A (the manifest
currently declares no permissions at all).

## Decisions (open questions resolved 2026-07-02)

1. **Legacy read-only library permission → one-time re-pick.** Going forward the picker takes
   read+write; a library already added read-only gets a one-time folder re-pick prompt to gain write
   access (trivial under the single-library model). No other recovery path.
2. **Room denormalization → minimal.** `SeriesEntity` gains `mangadex_id`, `metadata_source`, and the
   two display columns the series header surfaces: `summary` and `status`. Nothing else is cached —
   `ComicInfo.xml` stays the source of truth and the scan reconciles the rest.
3. **Folder-comic write-back → deferred entirely.** CBZ-only is the milestone. The `MetadataWriter`
   seam stays so a folder writer can drop in later, but none ships in this pass. (It wouldn't be the
   freebie it looks like anyway: a folder's `contentSignature` is its **image count**, so a dropped-in
   `ComicInfo.xml` would *not* trigger the incremental-scan re-parse — a future folder writer needs
   its own Room refresh or a signature change.)
4. **Content-rating filter → keep the API default.** MangaDex already excludes `pornographic` by
   default (returns `safe` + `suggestive` + `erotica`); v1 sends no explicit `contentRating[]` param
   and adds no toggle.
5. **Edition mismatch (omnibus v05 ≈ MangaDex volumes 13–15) → manual for v1.** Show the best-effort
   mapping and let the user skip/remap in the match review; no automatic span logic.

## Verification

- `.\gradlew.bat assembleDebug` succeeds after **each** task; `.\gradlew.bat test` and `ktlintCheck`
  clean before each phase boundary.
- **Unit:** DTO deserialization from captured MangaDex JSON; cover-URL construction; `VolumeMatcher`
  (exact / off-by-one / gaps / omnibus / no-match); `ComicInfoWriter` ↔ `ComicInfoParser` round-trip;
  ViewModel state (Turbine) for search and match-review.
- **Instrumented:** `CbzMetadataWriter` on a real multi-page CBZ — page entries byte-identical
  (no recompression), `ComicInfo.xml` inserted then *replaced* (not duplicated), original file intact
  after a simulated mid-write failure; Room migration v1→2 with the migration test harness.
- **Manual (on the Tab S11, against a real folder):**
  1. Open a series with no `ComicInfo.xml`; tap "Find metadata"; confirm the right MangaDex match from
     the cover-thumbnail results.
  2. Review the volume match plan; correct/skip an entry; run write-back; watch progress complete.
  3. Reopen the series — fetched series name/credits/summary now show; reading direction reflects the
     `Manga` field.
  4. Re-scan the library — the rewritten files are re-read (content-signature changed) with **no**
     duplicates and **resume position preserved** (URI-derived `comicHash` unchanged). Do this once
     with a series whose fetched canonical name **differs** from the parsed one — it must converge on
     the same series row (no duplicate series, `mangadex_id` retained).
  5. Revoke/await a network failure mid-search and a write failure mid-batch — both report clearly and
     leave originals untouched.
- **Etiquette:** confirm the descriptive `User-Agent` is sent and 429s back off (no IP ban under normal
  use).
