---
type: design
feature: settings-metadata-consent
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/settings-metadata-consent
---

# Metadata Write-Consent Toggle — Design

Closes **#35** (Pass 3 proposition from the 2026-08-08 settings-surface audit). Yatta now has one
place to withdraw consent for the thing the audit called out: an app whose pitch is respecting your
files, silently rewriting them with no off switch.

## What was built

**`AppSettings.writeMetadataToFiles: Boolean = true`** — a new `AppSettingsStore` key
(`write_metadata_to_files`), persisted like every other app-wide preference. Default `true`: this is
a consent *withdrawal*, not an opt-in, so every existing install keeps today's behaviour until the
user finds the switch.

**`GatingMetadataWriter`** (`data/metadata/write/`) is the single choke point both write call sites
now pass through — `MetadataWriteWorker`'s MangaDex batch write-back and
`ComicSheetViewModel.save()`'s manual field edits alike, since both already depended on the plain
`MetadataWriter` interface rather than the concrete `CbzMetadataWriter`. `MetadataWriteModule` moved
`CbzMetadataWriter`'s binding behind a new `@ArchiveMetadataWriter` qualifier and bound the
unqualified `MetadataWriter` to `GatingMetadataWriter`, which checks
`appSettingsStore.settings.first().writeMetadataToFiles` before delegating. Neither call site needed
to change its call shape — only how it interprets the result.

**`MetadataWriteResult.SkippedByPreference`** — a new sealed case rather than silently returning
`Success` for a skipped write, so a reader of the sealed interface can't mistake "skipped" from
"written," and so both call sites had to decide on purpose what a skip means for them. In both, it
means the same thing as `Success`: Room is updated (locked fields, `updateComicAfterMetadataWriteBack`,
rescan enqueued — a harmless no-op there since the file's `contentSignature` never changed), the sheet
returns to View mode. The only thing that doesn't happen is the archive rewrite.

**Settings UI** — a new **Metadata** group between Reading and Appearance, holding Title language
(moved out of Reading, where it had been a single row since the Pass 2 language pass) and the new
toggle as a `SheetToggleRow`, same substrate as Reduce motion, with the same
`key(uiState.settingsLoaded)` cold-start-flash guard (A4) every other DataStore-backed control on
this sheet already carries. The sheet now has five section headings, not four.

## Design decisions

**Decorator over duplicated call-site checks.** Both write paths already consumed the `MetadataWriter`
interface, not the concrete writer — so gating at the DI-bound implementation covers both without
either knowing the gate exists, and covers whatever writer (a folder writer, eventually) drops in
behind the same interface later. The qualifier (`@ArchiveMetadataWriter`) mirrors the existing
`@IoDispatcher`/`@DefaultDispatcher` precedent in `di/Dispatchers.kt`, and keeps `GatingMetadataWriter`
unit-testable against a fake `MetadataWriter` rather than the concrete, Android-`Context`-dependent
`CbzMetadataWriter`.

**A new sealed case, not a silent `Success`.** Returning `Success` for a skipped write would have
needed zero changes anywhere, but it would let `MetadataWriteResult.Success`'s meaning quietly drift
from "the file was written" to "the file was written, unless it wasn't." `SkippedByPreference` costs
one sealed case and two `when`/`if` branches (both already resolved identically to `Success`), and
keeps the result type honest.

> ⚠️ Device verification (#59) found that "both resolved identically to `Success`" is not the same as
> "Room ends up with the same data" — see Known gaps below. The batch write-back path really does
> reconcile Room either way; `ComicSheetViewModel.save()`'s manual-edit path only does for two of ten
> fields.

**Metadata gets its own settings group.** `SettingsSheetContent.kt`'s own doc comment had already
named this destination when the Pass 2 language pass moved title language under Reading: "moves to a
Metadata group when Pass 3 adds the write-consent toggle beside it." Grouping the two together reads
as "how Yatta treats your metadata" rather than two unrelated rows in different places.

## Known gaps

- **Device-verified 2026-08-19** on a Samsung Galaxy Tab S11 Ultra (SM-X930), Android 16 — see
  [#59](https://github.com/jishimwe/Yatta/issues/59). Both directions of the gate work correctly at
  the file level: toggled off, neither a manual `ComicSheet` edit nor a MangaDex apply-to-series
  write-back touches a single archive byte (checksums/mtimes confirmed unchanged, `ComicInfo.xml`
  absent where it was absent before); toggled back on, both paths correctly rewrite the archive
  (`ComicInfo.xml` appears/updates with the edited data). The accessibility semantics also check out
  — the new row's `checkable`/`checked` node matches the already-shipped Reduce motion row exactly.
  TalkBack's own audio announcement wasn't captured (no screen reader on the test device), but the
  underlying `Modifier.toggleable(role = Role.Switch)` contract is identical to Reduce motion's.
  The batch MangaDex write-back path's Room reconciliation (`reconcileSeriesMetadata`) also holds up
  with the gate off — series title/summary/status/MangaDex id land in the `series` table regardless,
  because those are real Room columns already.
- **Found a real defect, filed as [#61](https://github.com/jishimwe/Yatta/issues/61)**: the "edits
  still land in Room" claim above is only true for `series_name`/`issue_number` — the eight other
  `ComicMetadataForm` fields (Title, Volume, Summary, Writer, Penciller, Genre, Publisher, Year,
  Reading direction) have no `comics` column to land in. With the gate off, a manual edit to any of
  them appears to save (the sheet flips to View mode showing the new value) but is only held in the
  current `ComicSheetViewModel` instance's memory; closing and reopening the sheet re-parses the
  untouched archive and silently shows the pre-edit value again, with no indication the edit didn't
  stick.
