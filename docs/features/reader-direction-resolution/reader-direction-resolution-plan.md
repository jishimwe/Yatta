---
type: plan
feature: reader-direction-resolution
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/reader-direction-resolution
---

# Reader direction resolution — Plan

> Audit item **F1**: the reader ignores `series.reading_direction`. Five of thirteen series in the
> user's real library (Air Gear, Claymore, Monster, Soul Eater, Vinland Saga) are tagged `Rtl` in
> Room and still open left-to-right. This is the highest-value item in the audit — it makes manga
> read backwards.

## Context

`ReaderViewModel.open()` resolves the reading direction from exactly two places
(`ReaderViewModel.kt:170-171`):

```kotlin
val defaultDirection =
    saved?.direction ?: appSettingsStore.settings.first().defaultReadingDirection
```

Two authoritative sources are never consulted:

- **`series.reading_direction`** (`SeriesEntity.kt:29`, domain `Series.readingDirection`). Written by
  the MangaDex write-back (`MetadataWriteWorker.kt:176` → `reconcileSeriesMetadata`). This is where
  the user's five RTL series live. Nothing in the reader path ever reads it.
- **`ComicInfo.xml`'s `Manga=` tag**, parsed into `ComicMetadata.readingDirection`
  (`ComicInfoParser.kt:96-99`, `parseManga`). The reader *already fetches this metadata* in
  `loadMetadataSummary()` (`ReaderViewModel.kt:205-216`) and copies only `writer`/`year` out of it —
  `readingDirection` is dropped on the floor.

### Why the audit's one-liner is not enough

The audit proposes `saved?.direction ?: seriesDirection ?: sourceDirection ?: appDefault`. Applied
literally, **it would not fix the reported bug**, because `saved?.direction` is almost never null:

1. `ReadProgressEntity.direction` is a **non-null** column. Any comic with a progress row has a
   direction, whether or not the user ever chose one.
2. `persistSettings()` writes `state.direction` on **every page change**
   (`ReaderViewModel.kt:388-407`), so the app-default `Ltr` that rode along at open time becomes a
   persisted "saved direction" the moment the reader turns one page.
3. `LibraryRepository.markComicRead()` **fabricates** `direction = ReadingDirection.Ltr.name` for a
   comic with no prior progress (`LibraryRepository.kt:237`). Marking a series read — an action the
   cover-actions sheet offers — silently stamps `Ltr` onto every volume in it.

So for exactly the comics the user has been reading, rung 1 already holds a junk `Ltr` and shadows
every rung below it. The chain must gate rung 1 on an **explicit user pick**.

This is the same shape as the problem window-adaptivity Pillar A solved for reading *mode*, and it
has the same solution: `read_progress.reading_mode_pinned` (`MIGRATION_2_3`), plus
`ComicSettings.readingModePinned`, plus `resolveReadingMode(…, userPinned)`. Direction gets the
parallel treatment. Following that precedent is deliberate — it keeps one idiom for "persisted value
vs. explicit choice" rather than inventing a second.

## Decisions

### D1 — The precedence chain

```
pinned per-comic pick  >  series.reading_direction  >  ComicInfo.xml Manga=  >  app default
```

Rung 1 is the per-comic direction **only when `directionPinned` is true** — i.e. it came from
`ReaderEvent.SetDirection`, the reader chrome's own toggle. An unpinned persisted direction is a
cache of what was resolved last time, never an input to the resolution.

**Series above ComicInfo** is the audit's stated order and is what ships. It is worth naming the
tension: `ComicInfo.xml` is per-file and is also where the comic sheet's manual direction edit lands
(`ComicSheetViewModel.kt:293` → `ComicInfoWriter` `Manga=`), so by a pure specificity argument it
could outrank a per-series value. Series wins anyway, for two reasons:

- **First paint.** The series direction is one indexed Room read; the `ComicInfo.xml` direction costs
  an archive-entry read and an XML parse. Putting `ComicInfo` above series would mean either delaying
  the first page or letting a per-file value visibly flip the pager after it has drawn.
- **There is an escape hatch.** A user who disagrees flips direction once in the reader chrome; that
  pins it per comic at rung 1 and outranks everything. That escape hatch only works if D2 below is
  implemented, which is why the two ship together.

### D2 — `read_progress.direction_pinned` (Room v5 → v6)

New column, mirroring `reading_mode_pinned` exactly:

```sql
ALTER TABLE read_progress ADD COLUMN direction_pinned INTEGER NOT NULL DEFAULT 0
```

**Existing rows default to `0` (unpinned) on purpose.** There is no way to tell a genuine user pick
apart from a default that rode along with page progress, and defaulting to `1` would preserve the bug
for every comic already in the library — the exact comics the user is complaining about. This is a
deliberate one-time reset of per-comic direction overrides, and it is the mechanism by which the five
RTL series start opening correctly. `MIGRATION_2_3`'s KDoc makes the same argument for mode; say the
same thing here.

### D3 — What blocks the first page, and what does not

`open()` already awaits two async reads before publishing `Loaded` (`settingsStore.load` and
`appSettingsStore.settings.first()`). Rungs 1, 2 and 4 join them:

- **Resolved before `Loaded` is published:** the pinned per-comic direction (rung 1, already loaded),
  the series direction (rung 2 — `comics.file_uri` is a unique index, `series.id` is the PK; two
  point lookups), and the app default (rung 4, already loaded).
- **Applied asynchronously:** the `ComicInfo.xml` direction (rung 3), riding the existing
  `loadMetadataSummary()` call. `loadMetadataSummary`'s KDoc explicitly promises that parsing
  `ComicInfo.xml` "never delays the first page paint" — that contract holds.

Rung 3 therefore lands **after** the pager has drawn, and may flip `reverseLayout`. That is accepted:
it only ever happens when rungs 1 and 2 both produced nothing, the flip preserves
`pagerState.currentPage` (only the layout mirrors), and it is strictly better than the current
behaviour of never applying the file's own direction at all.

To resolve rung 2 without a second DB round-trip, hoist the `getComicByUri` lookup that
`resolveNeighbours()` already performs (`ReaderViewModel.kt:250-254`) into `open()`, and pass the
resolved `Comic` down. Net DB cost of this whole change at open time: **one** extra point query
(`series.getById`).

### D4 — Track which rung won

Rung 3 arrives late, so the VM must know whether it is allowed to overwrite what is on screen: it may
replace the app default, and must never replace a pinned or series value. A `DirectionOrigin` enum
carried as a **VM-private field** records the winner.

VM-private, not in `ReaderUiState` — same idiom as `prevInput`/`nextInput`
(`ReaderViewModel.kt:77-79`), and unlike `readingModeUserPinned`, which is in UI state only because
`resolveReadingMode` is called from the composable. Nothing in the UI needs to know where the
direction came from.

### D5 — Guard the late metadata callback against a comic switch

`loadMetadataSummary()` updates state on `state is ReaderUiState.Loaded` alone. Boundary over-pull
(`openAdjacent`) re-opens a different comic in place, so comic A's in-flight metadata callback can
land on comic B's state. Today that mis-attributes `writer`/`year` — cosmetic. Once direction rides
the same callback it means **the wrong reading direction**, so the guard becomes load-bearing:
compare `state.comicKey` against the `comicId` captured when the job launched, and drop the update on
mismatch.

This is in scope because the new rung requires it, not as a drive-by. Apply the identical guard in
`resolveNeighbours()`'s state update while the function is being touched — the same race
mis-attributes `previous`/`next`/`seriesVolumeLabel` there.

### D6 — Scope boundaries

Not in this change:

- No new UI. The reader chrome's existing direction toggle is the only affordance.
- No change to how `series.reading_direction` is *written*. `LibraryScanWorker.kt:131` passing `null`
  for a freshly scanned series' direction stays as it is; MangaDex write-back remains the only writer.
- No change to where the comic sheet's manual direction edit lands (it keeps writing `ComicInfo.xml`).
- `ReadProgress` (the domain model) does not gain `directionPinned`. Its only consumers are preview
  fixtures; `ComicSettings` is the model the reader actually reads through.

## Implementation

Work bottom-up, building after each layer per [[process]].

### Layer 1 — Schema and persistence

1. **`data/local/ReadProgressEntity.kt`** — add
   `@ColumnInfo(name = "direction_pinned", defaultValue = "0") val directionPinned: Boolean = false`,
   with a KDoc modelled on `readingModePinned`'s: true only when the user explicitly chose the
   direction in the reader; a merely persisted direction leaves it false so the series/`ComicInfo`
   chain can still apply.
2. **`data/local/Migrations.kt`** — add `MIGRATION_5_6` running the D2 `ALTER TABLE`, with a KDoc
   stating the default-`0` rationale.
3. **`data/local/YattaDatabase.kt`** — `version = 6`.
4. **`di/DatabaseModule.kt`** — append `MIGRATION_5_6` to `addMigrations(...)`.
5. **`data/ComicSettingsStore.kt`**:
   - `ComicSettings` gains `val directionPinned: Boolean = false` (KDoc mirroring
     `readingModePinned`).
   - `RoomComicSettingsStore.load/save` read/write the new column.
   - `DataStoreComicSettingsStore.load/save` read/write `booleanPreferencesKey("${comicId}_dir_pinned")`,
     mirroring `_mode_pinned`. (Still live as the lazy-migration fallback; a legacy row loads as
     unpinned, which is the correct default.)
6. **`data/LibraryRepository.kt`** — `markComicRead()` passes
   `directionPinned = existing?.directionPinned ?: false`. Amend its KDoc: the `Ltr` it fabricates for
   a comic with no prior progress is a placeholder for a non-null column, never an authoritative
   choice. This is **load-bearing, not cosmetic** — `ReadProgressDao.upsert` is
   `@Insert(onConflict = REPLACE)` (`ReadProgressDao.kt:10-11`), so omitting the field would silently
   reset a genuine user pin to `false` every time the user marks a comic read.

Run `assembleDebug` at this point so KSP regenerates `app/schemas/…/6.json`. **That file must be
committed** — `MigrationTest` validates against it and CI will fail without it.

### Layer 2 — The repository read

**`data/LibraryRepository.kt`** — add a one-shot accessor next to `getLibraryForSeries`:

```kotlin
/** One-shot `series.reading_direction`, for the reader's open-time direction resolution.
 *  A one-shot (not the `getSeriesById` Flow) because the reader resolves direction once per open. */
suspend fun getSeriesDirection(seriesId: Long): ReadingDirection? =
    seriesDao.getById(seriesId)?.readingDirection
        ?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
```

Reuses the existing `SeriesDao.getById` (`SeriesDao.kt:46`) — no new query, no new index. The
`runCatching` mirrors how every other stringly-typed enum column is decoded in this file
(`LibraryRepository.kt:344-346`, `418-419`).

### Layer 3 — The pure resolver

New file **`ui/reader/ReadingDirectionResolver.kt`**, deliberately mirroring
`ReadingModeResolver.kt` in shape, naming and KDoc density:

```kotlin
/** Which rung of the direction chain supplied the reader's current direction. */
enum class DirectionOrigin { Pinned, Series, ComicInfo, AppDefault }

data class ResolvedDirection(
    val direction: ReadingDirection,
    val origin: DirectionOrigin,
)

fun resolveReadingDirection(
    pinned: ReadingDirection?,
    series: ReadingDirection?,
    source: ReadingDirection?,
    appDefault: ReadingDirection,
): ResolvedDirection
```

KDoc must explain each rung, why an *unpinned* persisted direction is not an input (the three
poisoning paths above), and the D1 series-over-`ComicInfo` call with its rationale.

### Layer 4 — `ReaderViewModel`

1. New private field `private var directionOrigin: DirectionOrigin = DirectionOrigin.AppDefault`,
   assigned on every `open()`.
2. In `open()`, after `settingsStore.load(comicId)`:
   - `val comic = runCatching { libraryRepository.getComicByUri(input.uri.toString()) }.getOrNull()`
     — a failure or a miss must not break opening an unscanned comic.
   - `val seriesDirection = comic?.let { runCatching { libraryRepository.getSeriesDirection(it.seriesId) }.getOrNull() }`
   - `val resolved = resolveReadingDirection(pinned = saved?.direction?.takeIf { saved.directionPinned }, series = seriesDirection, source = null, appDefault = appSettingsStore.settings.first().defaultReadingDirection)`
   - publish `Loaded(direction = resolved.direction, …)`; set `directionOrigin = resolved.origin`.

   Call both repository functions directly on the `open()` coroutine, the way `settingsStore.load`
   already is — Room's `suspend` `@Query`s dispatch to Room's own executor, so no `withContext`
   wrapper is needed or wanted.
3. Move `currentComicDbId` / `currentSeriesId` assignment out of `resolveNeighbours` and into
   `open()`, straight off the hoisted `comic`. They are already reset by `closeSource()`, which
   `open()` calls first, so ordering is safe — and assigning them synchronously closes a latent race
   where `setCoverFromPage` could fire before the neighbour job had populated them.
4. `resolveNeighbours(input)` becomes `resolveNeighbours(comic)` taking the already-fetched `Comic`;
   drop its internal `getComicByUri` call and its now-unnecessary early return. If `comic` is null,
   skip the call entirely (matching today's silent-miss behaviour). Add the D5 `comicKey` guard.
5. `loadMetadataSummary(src)` becomes `loadMetadataSummary(src, comicId)`:
   - add the D5 `comicKey` guard;
   - apply `meta.readingDirection` **only when `directionOrigin == DirectionOrigin.AppDefault`**;
     on applying, set `directionOrigin = DirectionOrigin.ComicInfo` and include `direction` in the
     existing `state.copy(...)` so writer/year/direction land in one emission.
6. `setDirection()` sets `directionOrigin = DirectionOrigin.Pinned` before `persistSettings()`.
7. `persistSettings()` and `onCleared()`'s save both write
   `directionPinned = directionOrigin == DirectionOrigin.Pinned`. This is the anti-pollution
   invariant: a page turn persists the direction as a cache but never pins it.
8. Update the class KDoc's `LibraryRepository` paragraph — it is now queried at open for the series
   direction as well as neighbours.

## Tests

### Unit — `app/src/test/java/com/jpishimwe/yatta/ui/reader/ReadingDirectionResolverTest.kt` (new)

One per rung plus the precedence pairs:

| Case | pinned | series | source | default | expect |
|---|---|---|---|---|---|
| pinned wins over everything | Ltr | Rtl | Rtl | Rtl | `Ltr` / `Pinned` |
| series wins when unpinned | – | Rtl | Ltr | Ltr | `Rtl` / `Series` |
| source wins when no series | – | – | Rtl | Ltr | `Rtl` / `ComicInfo` |
| default is the floor | – | – | – | Rtl | `Rtl` / `AppDefault` |

### Unit — `ReaderViewModelTest` additions

Existing conventions apply: `mockk(relaxed = true)` repository, `UnconfinedTestDispatcher`, Turbine.
`setUp()` gains a default `coEvery { libraryRepository.getSeriesDirection(any()) } returns null`, and
tests that need rung 2 stub `getComicByUri` to return `fakeComicRecord(hash = …, seriesId = …)` —
the existing fixture at `ReaderViewModelTest.kt:589`.

**Assert these with `dispatcher.scheduler.advanceUntilIdle()` then `vm.uiState.value`**, the pattern
the neighbour tests already use (`ReaderViewModelTest.kt:648-652`) — not with Turbine `awaitItem()`.
Turbine will **hang** on cases 2, 4, 5 and 7: `loadMetadataSummary`'s `state.copy(...)` produces a
value equal to the current one whenever direction is unchanged and writer/year are null, and
`StateFlow` drops equal emissions.

1. **`unpinned saved direction is ignored and the series direction wins`** — saved `Ltr` with
   `directionPinned = false`, series `Rtl` ⇒ `Loaded.direction == Rtl`. *This is the reported bug.*
2. **`pinned saved direction beats the series direction`** — saved `Ltr` pinned, series `Rtl` ⇒ `Ltr`.
3. **`ComicInfo direction applies when nothing else supplies one`** — no saved row, series null,
   `metadata()` returns `readingDirection = Rtl` ⇒ state settles on `Rtl`.
4. **`ComicInfo direction never overrides the series direction`** — series `Rtl`, `metadata()`
   returns `Ltr` ⇒ stays `Rtl`.
5. **`direction falls back to the app default`** — nothing anywhere, `AppSettings(defaultReadingDirection = Rtl)`
   ⇒ `Rtl`.
6. **`SetDirection persists directionPinned true`** — `coVerify` the saved `ComicSettings`.
7. **`a page turn persists the direction unpinned`** — open with a series `Rtl`, `PageChanged(1)`,
   `coVerify` the saved `ComicSettings` has `direction == Rtl` **and** `directionPinned == false`.
   This is the regression test for the poisoning path.
8. **`late metadata from a previous comic does not change the current comic's direction`** — the D5
   guard.

Note for tests 3/4: `fakeSource()` stubs `coEvery { metadata() } returns null` precisely so
`loadMetadataSummary` produces no extra emission (see its comment at
`ReaderViewModelTest.kt:123-126`). Give those two tests a source variant that returns a real
`ComicMetadata(pageCount = …, readingDirection = …)` rather than changing `fakeSource`'s default —
several existing tests depend on that default.

### Unit — `LibraryRepositoryTest`

`markComicRead` preserves an existing `directionPinned = true`, and writes `false` for a comic with no
prior progress row.

### Instrumented — `MigrationTest`

- New `migrate5To6_addsDirectionPinned_defaultsToUnpinned`: seed a v5 `read_progress` row, run
  `runMigrationsAndValidate(TEST_DB, 6, true, MIGRATION_5_6)`, assert the column exists, is `0`, and
  that the seeded page/direction survived.
- Extend the existing full-chain test to `1 → 6` and add `MIGRATION_5_6` to its migration list.
- Update the class KDoc's migration inventory (it currently stops at `MIGRATION_4_5`).

## Verification

```bash
.\gradlew.bat ktlintFormat
.\gradlew.bat assembleDebug          # regenerates app/schemas/…/6.json — commit it
.\gradlew.bat test
.\gradlew.bat pixelTabletApi34DebugAndroidTest --tests '*MigrationTest*'
```

`JAVA_HOME` must point at Android Studio's bundled JBR 21 for the JVM test tasks. `verifyRoborazzi` is
not expected to move — no composable signature or default changes, and the reader previews build their
state explicitly — but run it if `assembleDebug` surfaces any recomposition-affecting change.

### Acceptance

- Opening a volume of a series tagged `Rtl` in Room pages right-to-left on first open, **including a
  volume that already has read progress and including one that was marked read** from the cover sheet.
- Flipping direction in the reader chrome survives a close/reopen of that comic, and does not leak to
  its siblings.
- A comic in a series with no stored direction, whose `ComicInfo.xml` says
  `Manga=YesAndRightToLeft`, settles into RTL shortly after opening.
- No regression to first-page latency.

## Working agreement

- Trunk-based: commit straight to `master`. Stage **only** the files this plan names — the working
  tree carries unrelated in-progress changes from parallel sessions (`.claude/settings.local.json`,
  `.obsidian/workspace.json`, `ui/designsystem/HeroGround.kt`) that must not be swept in.
- Commit format per [[../CLAUDE|CLAUDE.md]]: `fix(reader): resolve reading direction from series and ComicInfo`,
  with a body explaining the pinned-vs-persisted distinction and the v5→v6 migration.
- Do not run `git push` — the pre-push hook runs `ktlintCheck`, and pushing is the user's call.
- Piping `gradlew` output through `tail`/`head` masks a failed build as exit 0. Capture Gradle's own
  exit code and read the report files.
- Finish by setting this plan's frontmatter `status:` to `implemented` (and the matching
  `status/implemented` tag), then write a short
  `docs/features/reader-direction-resolution/reader-direction-resolution-design.md` recording what
  actually shipped and anything that diverged from this plan. Keep it brief — the reasoning lives
  here.

## Risks

- **The rung-3 flip is visible.** Accepted per D3; bounded to comics with no pinned and no series
  direction. If it proves objectionable on device, the follow-up is to persist the resolved
  `ComicInfo` direction on first open so the second open resolves it at rung 1-speed — deliberately
  not done now, because it reintroduces a "persisted value that is not a user choice".
- **The default-`0` migration discards genuine past picks.** Accepted per D2, and unavoidable: the
  data to distinguish them was never recorded. Worst case a user re-flips direction once per comic,
  and this time it sticks properly.
- **Series-over-`ComicInfo` can override a manual per-comic edit** made in the comic sheet, for a
  series that has been MangaDex-matched. Documented in D1; the reader chrome toggle is the escape
  hatch.
