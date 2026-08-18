---
type: plan
feature: settings-metadata-consent
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/settings-metadata-consent
---

# Metadata Write-Consent Toggle — Plan

Closes **#35**, one of the six Pass 3 propositions from the 2026-08-08 settings-surface audit
(`docs/settings-audit-2026-08-08.md`, "Metadata (the most on-brand missing setting)"). Yatta's
first sentence is that it respects your files and your metadata; today `MetadataWriteWorker` and
`ComicSheetViewModel.save()` both rewrite the user's archive on disk with no global consent surface
— the only gates are per-field locks buried in the comic sheet. This adds one toggle: *Write
metadata into your files* — on (default, today's behaviour), edits update `ComicInfo.xml` inside
each archive; off, edits still land in Room (visible in the app) but the file is never touched.

`SettingsSheetContent.kt`'s own class doc already named this destination: title language "moves to
a Metadata group when Pass 3 adds the write-consent toggle beside it."

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] `AppSettings.writeMetadataToFiles` + `AppSettingsStore` key/getter/setter
- [x] `MetadataWriteResult.SkippedByPreference` + `GatingMetadataWriter` decorator (the single choke
      point both write call sites pass through)
- [x] `MetadataWriteModule` rewired: `@ArchiveMetadataWriter`-qualified `CbzMetadataWriter` binding,
      unqualified `MetadataWriter` binding to the gate
- [x] `MetadataWriteWorker` + `ComicSheetViewModel.save()` treat `SkippedByPreference` as success
      for Room purposes
- [x] Settings UI: new Metadata group (Title language, moved from Reading + the new toggle)
- [x] Unit tests: `GatingMetadataWriterTest`, `AppSettingsStoreTest`, `ComicSheetViewModelTest`,
      `SettingsSheetContentTest` (`SettingsViewModelTest` untouched — it doesn't test any of the
      other trivial `AppSettingsStore` setters either, e.g. `SetTitleLanguage`/`SetReduceMotion`)
- [x] Instrumented test: `MetadataWriteWorkerTest` proves the archive is untouched when the setting
      is off (compiles; not run — no device/GMD this session, tracked as #59)
- [x] Design doc + close #35

## Scope

| # | Item |
|---|------|
| 1 | `AppSettings.writeMetadataToFiles: Boolean = true` (default preserves current behaviour) |
| 2 | A single choke point that both `MetadataWriteWorker` (MangaDex batch write-back) and `ComicSheetViewModel.save()` (manual field edits) pass through, so neither path can bypass consent |
| 3 | Settings UI: a fourth-becomes-fifth group, **Metadata**, holding Title language (moved out of Reading) and the new toggle |

**Explicitly out of scope**: the other five Pass 3 propositions (library health, reading-mode
default, global-filter read-only row, keep-offline pinning, cover rebuild) — each is its own unit of
work per the audit's sequencing note ("Larger, and divisible").

## Approach

**Choke point.** `MetadataWriter` is already a one-method interface with a single production
implementation (`CbzMetadataWriter`), injected via `@Binds` in `MetadataWriteModule`. Rather than
duplicating an `if (!settings.writeMetadataToFiles) return` at both call sites, `CbzMetadataWriter`
moves behind a qualifier (`@ArchiveMetadataWriter`) and a new `GatingMetadataWriter` becomes the
unqualified `MetadataWriter` binding:

```kotlin
class GatingMetadataWriter @Inject constructor(
    @ArchiveMetadataWriter private val delegate: MetadataWriter,
    private val appSettingsStore: AppSettingsStore,
) : MetadataWriter {
    override suspend fun writeMetadata(uri: Uri, format: String, metadata: ComicMetadata) =
        if (appSettingsStore.settings.first().writeMetadataToFiles) {
            delegate.writeMetadata(uri, format, metadata)
        } else {
            MetadataWriteResult.SkippedByPreference
        }
}
```

Both call sites already consume the interface, not the concrete class, so this needs **zero**
changes to their call shape — only to how each interprets the result. `MetadataWriteResult` gains a
`SkippedByPreference` case (rather than silently returning `Success`) so a reader of the sealed
interface can't mistake "skipped" for "written," and so both call sites have to decide on purpose
what a skip means for them. In both, it means the same thing as `Success`: Room is updated (locked
fields, `updateComicAfterMetadataWriteBack`, rescan enqueued — harmless no-op there since the file's
`contentSignature` didn't change), the sheet returns to View mode. The only thing that doesn't
happen is the archive rewrite.

Using a qualifier (precedent: `@IoDispatcher`/`@DefaultDispatcher` in `di/Dispatchers.kt`) rather
than injecting the concrete `CbzMetadataWriter` class into the gate keeps `GatingMetadataWriter` unit
-testable against a fake `MetadataWriter`, matching how `ComicSheetViewModelTest` already mocks the
interface.

**Default.** `true` — this is a consent *withdrawal*, not an opt-in; every existing install keeps
today's behaviour until the user finds the switch and turns it off.

**UI placement.** A new **Metadata** group between Reading and Appearance. Title language moves out
of Reading (its docstring already anticipated this) so the group reads as "how Yatta treats your
metadata" as a whole, not two unrelated rows in different places. The toggle is a `SheetToggleRow`,
same substrate as Reduce motion (B2/C3 precedent), wrapped in `key(uiState.settingsLoaded)` for the
same cold-start-flash reason (A4) as every other DataStore-backed control on this sheet.

## Tasks

1. **Model + store** — `AppSettings.writeMetadataToFiles`, `AppSettingsStore` key/getter/setter.
   `assembleDebug`.
2. **Write path** — `MetadataWriteResult.SkippedByPreference`, `GatingMetadataWriter`, the
   qualifier, rewired `MetadataWriteModule`, updated `MetadataWriteWorker`/`ComicSheetViewModel`
   branches. `assembleDebug`.
3. **Settings UI** — `SettingsUiState`/`SettingsEvent`/`SettingsViewModel` wiring, the Metadata
   group in `SettingsSheetContent`, four new strings. `assembleDebug`.
4. **Tests** — `GatingMetadataWriterTest` (JVM), `AppSettingsStoreTest` case, `SettingsViewModelTest`
   case, `ComicSheetViewModelTest` case for the `SkippedByPreference` branch,
   `SettingsSheetContentTest` updated for the fifth heading + new toggle, `MetadataWriteWorkerTest`
   instrumented case proving the archive's bytes are unchanged when the setting is off. `test`.

## Verification

- `ktlintCheck`, `assembleDebug`, `test` all green.
- New instrumented test run alongside the existing `MetadataWriteWorkerTest` suite (not run here —
  no attached device/GMD in this session; flagged for the next on-device/GMD pass).
- No device verification in this pass (matches how most of this settings surface has shipped so
  far, per `project-settings-audit` memory).
