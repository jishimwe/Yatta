---
type: plan
feature: settings-metadata-consent
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/settings-metadata-consent
---

# Metadata Write-Consent Toggle — Fix Plan (#61)

Closes **[#61](https://github.com/jishimwe/Yatta/issues/61)**, filed during [[settings-metadata-consent-design]]'s
device verification. `ComicSheetViewModel.save()` claims edits "still land in Room" when the file
write is withheld by consent (`MetadataWriteResult.SkippedByPreference`), but that is only true for
`series_name`/`issue_number` — the other nine `ComicMetadataForm` fields (Title, Volume, Summary,
Writer, Penciller, Genre, Publisher, Year, Reading direction) exist solely in the current
`ComicSheetViewModel` instance's memory. Closing and reopening the sheet re-parses the untouched
archive and silently shows the pre-edit value again.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] Sequencing decision — claimed `MIGRATION_6_7`; 5c-A Search renumbered to `MIGRATION_7_8`
- [x] Task 1 — schema (`MIGRATION_6_7`, `ComicEntity`, `MigrationTest`)
- [x] Task 2 — domain + DAO plumbing (`Comic`, `ComicWithProgressData`, `updateFullMetadata`)
- [x] Task 3 — `ComicSheetViewModel` (`save()` split, `buildForm()` precedence) + tests
- [x] Task 4 — doc follow-up (`phase5-remainder-plan.md` / `CLAUDE.md` migration numbers)

**What was built** matches the plan, with one correction found by its own test suite: the first
`resolve()` implementation still fell through to the file value when `roomValue` was `null`
(`roomValue ?: fileValue`), which silently reintroduced the exact "cleared field reverts to the stale
file value" bug this plan's Diagnosis warned against. Fixed to `if (roomFirst) roomValue else
fileValue ?: roomValue` — when pending, Room wins outright, `null` included. Everything else (schema,
the two-DAO-method split, `save()`'s branch split, the `series` field's extra tier) landed as specced.

## Diagnosis

`ComicSheetViewModel.loadDetails()` always rebuilds the form from a **fresh file parse**
(`comicDetailLoader.loadFile(comic)` → `source.metadata()`), never from Room — this is deliberate
("fidelity is the product": an external edit to the archive, made outside Yatta, must be picked up on
next open rather than showing a stale Room cache). `buildForm()` only falls back to a `comic: Comic`
(Room-sourced) field when the file has none, and today that fallback exists for exactly three fields:

```kotlin
title = existing?.title ?: comic.title.orEmpty(),
series = existing?.series ?: seriesName ?: comic.seriesName.orEmpty(),
issueNumber = (existing?.issueNumber ?: comic.issueNumber)?.toString().orEmpty(),
```

`comic.title` is genuinely a mirror of `ComicInfo.xml`'s `Title` (populated by `ComicInfoParser` during
scan), so this pattern is correct as far as it goes — the bug is that `ComicDao.updateAfterMetadataWriteBack`
only ever writes `series_name`/`issue_number`, so `comic.title` (and every other field) goes stale the
moment a save is skipped. The other eight fields have no `comic.<field>` fallback to fall back *to* —
`Comic` doesn't carry them, and six of the nine (`volume`, `summary`, `writer`, `penciller`, `genre`,
`publisher`) have no `comics` column at all. **`comics.year` already exists but cannot be reused** — it's
populated by `ComicNameParser` from the filename for medium-aware local naming (hero numeral,
`VolumeMatcher`, digit padding), a different value with a different meaning than `ComicInfo.xml`'s
`Year` field; conflating them would corrupt naming logic that several other features depend on.

**A naive "file wins, Room is the null-fallback" merge is not sufficient**, either. Consider: user
clears the Writer field to blank and saves with consent off. `ComicMetadata.writer` becomes `null`,
which is the correct intent — but the *file* still has the old non-blank value (it was never
touched), and `existing?.writer` (non-null) would win over Room's correctly-cleared `null`, silently
restoring the stale value. The merge needs to know, per comic, whether Room is currently *ahead of*
the file (a save was skipped) — in that case Room must win outright, not just fill gaps.

## Scope

**Included:**
- New `comics` columns for the six fields with nowhere to live (`volume`, `summary`, `writer`,
  `penciller`, `genre`, `publisher`), plus a dedicated `metadata_year` and
  `metadata_reading_direction` (distinct from the existing name-parsed `year` and from
  `read_progress.direction`/`direction_pinned`, which resolve the reader's actual page-turn direction
  and are not touched by this fix).
- A `metadata_pending_writeback` flag recording whether the comic's Room row is currently ahead of its
  file (set on `SkippedByPreference`, cleared on `Success`) — the signal `buildForm()` needs to flip
  merge precedence correctly.
- A new DAO method carrying the *whole* form (11 fields, direct overwrite, nulls included) for
  `ComicSheetViewModel.save()` only. `ComicDao.updateAfterMetadataWriteBack` (`series_name` +
  `COALESCE`d `issue_number`) is left untouched — `MetadataWriteWorker`'s batch series-level apply
  relies on exactly that narrower, non-clobbering shape (see Approach §2).
- `buildForm()` reworked so every field uses the same file-vs-Room precedence, gated by
  `metadata_pending_writeback`.

**Excluded:**
- The scan pipeline (`LibraryScanWorker.collectMetadata`, `ComicDao.upsertComic`) — untouched. These
  nine fields are populated **only** by `ComicSheetViewModel.save()`, never by a scan, so the scan's
  existing `entity.field ?: existing.field` merge (`ComicDao.upsertComic`) already preserves them for
  free via `data class .copy()` defaulting — no new merge logic needed there. 5c-A Search's later scan
  changes (persisting `writer`/`penciller`/`genre` *from the archive* for FTS) are a different,
  additive concern layered on top of the same three column names — see Sequencing below.
- Per-field lock integration for the new pending state (no UI change beyond the sheet correctly
  showing the last-saved value on reopen — no new "unsaved" badge/indicator). The issue's Expected
  section allows either durable persistence or a signal; this plan picks persistence, which is the
  stronger fix and the one #59's acceptance criterion actually asked for.
- Reading direction's *reader-resolution* chain (series/`ComicInfo.xml` → `read_progress` pinning) —
  untouched. This plan only makes the comic sheet's own edit of the metadata field durable.

## Approach

### 1. Schema — `MIGRATION_6_7`

```sql
ALTER TABLE comics ADD COLUMN volume INTEGER;
ALTER TABLE comics ADD COLUMN summary TEXT;
ALTER TABLE comics ADD COLUMN writer TEXT;
ALTER TABLE comics ADD COLUMN penciller TEXT;
ALTER TABLE comics ADD COLUMN genre TEXT;
ALTER TABLE comics ADD COLUMN publisher TEXT;
ALTER TABLE comics ADD COLUMN metadata_year INTEGER;
ALTER TABLE comics ADD COLUMN metadata_reading_direction TEXT;
ALTER TABLE comics ADD COLUMN metadata_pending_writeback INTEGER NOT NULL DEFAULT 0;
```

All nullable except the flag (existing rows: nothing pending, correctly `0`). `ComicEntity` gains the
matching fields; `Comic` (domain) and `ComicWithProgressData` (DAO projection) gain all nine except
the two that stay internal to the merge decision (see §3) — `metadata_pending_writeback` does need to
reach `Comic`, since `buildForm()` reads it from `state.cwp.comic`.

### 2. Two DAO methods, not one widened one

`ComicDao.updateAfterMetadataWriteBack(comicId, seriesName, issueNumber)` stays exactly as-is —
`MetadataWriteWorker`'s series-only batch apply passes `issueNumber = null` on purpose
(`item.applySeriesOnly`) and relies on the existing `COALESCE(:issueNumber, issue_number)` to leave it
alone. That caller has no data for the other nine fields at all; widening the shared query would force
it to either clobber them with `NULL` (regression: a MangaDex batch match would wipe a manually-saved
Writer) or paper over it with more `COALESCE`s — which would then block `ComicSheetViewModel.save()`
from ever *clearing* a field, reintroducing the exact bug this plan fixes for the two fields that
already work today.

Add a second, comic-sheet-only method instead:

```kotlin
/** Full-form persist for the manual edit path (#61) — every field the sheet's form models,
 * overwritten unconditionally, nulls included (a blanked field is a real edit, not a no-op).
 * [pendingWriteback] is false after a write [MetadataWriteResult.Success] (file now agrees with
 * Room; file stays ground truth on next load) and true after [MetadataWriteResult.SkippedByPreference]
 * (Room is the only place holding this edit and must outrank the stale file parse next time). */
@Query(
    """
    UPDATE comics
       SET title = :title, series_name = :seriesName, issue_number = :issueNumber,
           volume = :volume, summary = :summary, writer = :writer, penciller = :penciller,
           genre = :genre, publisher = :publisher, metadata_year = :metadataYear,
           metadata_reading_direction = :readingDirection,
           metadata_pending_writeback = :pendingWriteback
     WHERE id = :comicId
    """,
)
suspend fun updateFullMetadata(
    comicId: Long,
    title: String?,
    seriesName: String,
    issueNumber: Float?,
    volume: Int?,
    summary: String?,
    writer: String?,
    penciller: String?,
    genre: String?,
    publisher: String?,
    metadataYear: Int?,
    readingDirection: String?,
    pendingWriteback: Boolean,
)
```

`LibraryRepository` gets a matching `updateComicFullMetadata(...)` passthrough.

### 3. `ComicSheetViewModel.save()` calls it from both surviving branches

Split the current combined `Success, SkippedByPreference ->` arm so each sets `pendingWriteback`
correctly, still sharing everything else (locked fields, rescan, transition to View mode):

```kotlin
when (result) {
    MetadataWriteResult.Success -> persistAndReturnToView(state, form, metadata, pendingWriteback = false)
    MetadataWriteResult.SkippedByPreference -> persistAndReturnToView(state, form, metadata, pendingWriteback = true)
    ...
}
```

(`persistAndReturnToView` — or inline both arms — calls `updateComicFullMetadata`, then
`setLockedFields` and `enqueueRescan` exactly as today.) The rescan this already enqueues is safe: with
consent off the content signature is unchanged, so `LibraryScanWorker`'s fast path returns cached
`existing.*` values and `ComicDao.upsertComic`'s `existing.copy(...)` leaves every field this plan adds
untouched (not named in that `copy()` call → keeps its current value) — confirmed against the current
`upsertComic` merge, no changes needed there.

### 4. `buildForm()` — one precedence rule for every field

```kotlin
private fun <T> resolve(fileValue: T?, roomValue: T?, roomFirst: Boolean): T? =
    if (roomFirst) roomValue ?: fileValue else fileValue ?: roomValue
```

`roomFirst = comic.metadataPendingWriteback`. Every field switches to this helper, including the three
that already work today (fixes a latent version of the same bug for them too — e.g. clearing Issue
Number today is silently blocked by `updateAfterMetadataWriteBack`'s `COALESCE`; the new method and
this precedence make a clear genuinely stick). `series` keeps its extra middle tier (the `series` table's
canonical name) between the file value and the Room fallback, on whichever side `roomFirst` puts
`comic.seriesName`.

## Sequencing vs. 5c-A Search's planned `MIGRATION_6_7`

[[phase5-remainder-plan]] §5.1 already reserves `MIGRATION_6_7` for 5c-A Search, adding
`comics.writer`/`penciller`/`genre` for FTS. Three of this plan's nine new columns are the same three
columns, for a genuinely compatible reason (both want "the last known value of this `ComicInfo.xml`
field on this comic," just fed from different write paths — this plan from the sheet's save, 5c-A
Search from a fresh archive parse during scan). Recommendation: **this fix claims `MIGRATION_6_7`**
(it's ready first) and 5c-A Search's migration renumbers to `7 → 8` (comic-identity's `MIGRATION_7_8`
shifts to `8 → 9`), reusing the three column names this plan adds rather than re-declaring them. This
needs a small follow-up edit to `phase5-remainder-plan.md` §5.1/§5.4 (drop the three now-redundant
`ALTER TABLE` lines, keep §5.2's scan-persist task as-is targeting the already-existing columns) and to
`CLAUDE.md`'s "Next" section (migration numbers, not sequencing order — 5c-A Search is still next).
Flagged as an open question below since it touches another feature's committed plan, not just this one.

## Tasks

Build (`assembleDebug`) and `ktlintCheck` after each; `test` after the layers that have tests.

1. **Schema** — `MIGRATION_6_7` (§1), `ComicEntity` fields, bump `YattaDatabase` to `version = 7`,
   register the migration. Export `7.json`. `MigrationTest`: add the `6→7` case, extend the full chain.
2. **Domain + DAO plumbing** — add the eight new fields to `Comic` and `ComicWithProgressData`; extend
   the four `ComicWithProgressData`-projecting `@Query` SELECTs in `ComicDao` to include the new
   columns; extend `LibraryRepository.toDomain()`. Add `updateFullMetadata` (§2) +
   `LibraryRepository.updateComicFullMetadata`.
3. **`ComicSheetViewModel`** — split the `save()` result branch (§3); rework `buildForm()` with
   `resolve()` (§4) for all eleven fields. Unit tests: reopen-after-skip round-trip for a representative
   field (Writer), reopen-after-success still trusts a fresh file value over a stale Room one, clearing
   a field with consent off actually shows blank on reopen (the edge case in Diagnosis), the
   two-already-working fields (`series`, `issueNumber`) keep behaving correctly including the
   clear-to-blank case `COALESCE` used to block.
4. **Doc follow-up** — update `phase5-remainder-plan.md` and `CLAUDE.md`'s migration numbers per
   Sequencing above (only if that option is approved — see Open questions).

## Open questions

- **Claim `MIGRATION_6_7` and renumber 5c-A Search's, or let this fix take a slot after it instead?**
  Recommendation above is to claim it now (this fix is ready first, and reusing the three column names
  avoids two migrations touching the same semantic field under different names). Needs explicit sign-off
  since it edits `phase5-remainder-plan.md`'s committed migration table, not just this feature's own plan.
- **Column names `metadata_year` / `metadata_reading_direction`.** Chosen to avoid colliding in meaning
  with the existing name-parsed `comics.year` and the reader-resolution `read_progress.direction`. Open
  to a different naming scheme if you'd rather signal the distinction another way.

## Verification

- `assembleDebug` + `ktlintCheck` clean after each task; `test` green incl. new cases; `MigrationTest`
  covers the full `1→7` chain.
- Manual (repro steps from #61): Settings → Metadata → write-to-files off → edit Writer on a comic →
  Save → close and reopen the sheet → Writer still shows the edited value. Repeat for Genre, Summary,
  Volume, Publisher, Year, Reading direction. Clear a previously-set field to blank with consent off →
  reopen → still blank (not the stale file value). Turn write-to-files back on, edit and save the same
  comic → confirm the file is rewritten (`unzip -l`/checksum) and the sheet still shows the new value
  on reopen (now sourced from the fresh file parse, `metadata_pending_writeback` cleared).
