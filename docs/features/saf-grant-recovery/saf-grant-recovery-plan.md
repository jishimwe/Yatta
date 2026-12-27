---
type: plan
feature: saf-grant-recovery
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/saf-grant-recovery
---

# SAF grant recovery — Plan

> **Implemented 2026-08-07** — all 8 tasks built, `ktlintCheck`/`assembleDebug`/`test` green.
> Two things are outstanding and neither is code: the new `ManageLibrariesSheetGoldenTest` has **no
> recorded golden** (goldens are CI-only here — dispatch `record-goldens.yml`), and none of it has
> **run on a device**. Task 8 shipped as sheet-first per its own escape clause; the reader's error
> string is the discovery path. Status flips to `implemented` after the device pass.

> Scoped out of a live incident on 2026-08-07: uninstall → reinstall produced a library that rendered
> perfectly and could not open a single page. The manifest half of the fix **already landed** (see
> §Context); this plan covers the half that cannot be fixed by configuration.
>
> This plan **owns SAF re-link**. [[phase5-remainder-plan]] §5c-D previously specified it as a task
> inside the `.yattabak` backup slice (D18); that slice now *consumes* this one instead. Amend there,
> do not re-specify here.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] 1. `SafPermissions.hasReadGrant` + unit tests
- [x] 2. Sentinel write/read helper in `noBackupFilesDir`, called from `YattaApplication`
- [x] 3. `LibraryHealth` model + repository health flow into `LibraryUiState.Loaded`
- [x] 4. `LibraryRepository.relinkLibrary(id, newRootUri)`
- [x] 5. `ManageLibrariesSheet` health row + "Re-link folder"
- [x] 6. Post-relink rescan of that root only
- [x] 7. Reader `SecurityException` -> named error string
- [x] 8. Library-level affordance for `GrantMissing`
- [x] Device: verify the `GrantMissing` -> Reconnect flow end to end (#30, #66)

## Context

A persisted SAF grant belongs to the *install*, not to the app's data. It is an entry in the system's
grant table keyed to the package's UID, and it dies with the uninstall. Nothing can carry it across —
not Auto Backup, not D2D transfer, not the app's own backup format.

Everything else survives. That asymmetry is the bug: the library renders from `files/thumbs2` cover
thumbnails with no SAF access at all, so a grantless install looks *completely healthy* until the
first tap.

The incident was Google Auto Backup, on by default at both layers — `android:allowBackup` defaults to
`true`, and the device-wide toggle defaults on when signed into a Google account. `dumpsys backup` on
the Tab S11 logged **25 `Start restore at install` events** for `com.jpishimwe.yatta`, three of them
within four minutes during the debugging session itself. `Auto-restore is enabled` means this fires on
sideloaded `adb install` too, with no prompt.

**Already landed** (commit alongside this plan): `data_extraction_rules.xml` became an allowlist
carrying only `filesDir/datastore`; `backup_rules.xml` and `android:fullBackupContent` were deleted as
dead at minSdk 34. That stops Auto Backup from ever restoring the library DB again.

It does not fix the general problem, because backup is only one of four ways a grant dies:

| Cause | Fixed by the manifest change? |
|---|---|
| Auto Backup / D2D restore | Yes |
| User revokes the grant in system Settings | **No** |
| SD card or USB volume unmounted / remounted | **No** |
| Folder moved or renamed at the OS level | **No** |

In all four the app reaches the same dead end, and in all four the only way back is
`ACTION_OPEN_DOCUMENT_TREE`. There is no programmatic recovery: `takePersistableUriPermission` can
only persist a grant the picker already returned. **A rescan cannot self-heal, because the rescan
itself needs the grant it is trying to recover.** The ceiling is: detect automatically, heal in one
tap.

Today the app does neither. `ComicSourceFactory.open` is wrapped in `runCatching`
(`ReaderViewModel.kt:242`), the `SecurityException` is swallowed, and `errorMessageFor`
(`ReaderViewModel.kt:638`) has no branch for it — every comic falls through to the generic
`reader_error_open_failed`. `SecurityException` appears nowhere in the codebase.

### The identity landmine

`comicHash` is **SHA-256 of the document URI string**, not of file content:

```kotlin
// ComicInput.kt:44
fun comicIdFor(uri: Uri): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
```

`ReadProgressEntity` is primary-keyed on it; `comics` carries unique indices on both `file_uri` and
`comic_hash`. This splits recovery into two cases with very different outcomes:

- **Re-pick resolves to the same tree URI** — every child URI is byte-identical, every hash matches,
  the existing rows are valid the instant the grant returns. Read progress, locked fields, fetched
  metadata all intact. A rescan afterwards is pure reconciliation.
- **Re-pick resolves to a different URI** (new device, SD card with a different volume UUID, moved
  folder) — every hash changes, **every read-progress row orphans**, and a rescan inserts a parallel
  set of comic rows beside the stale ones.

The first case is the common one and this plan makes it work. The second is an open question (§Open
questions) because fixing it is a schema decision, not a UI one.

## Scope

**Included:**

- Restore detection via a `noBackupFilesDir` sentinel.
- Per-root grant validation, surfaced as library health rather than swallowed.
- A "Re-link folder" action in `ManageLibrariesSheet` that re-picks a tree and updates
  `LibraryEntity.rootUri` in place, keeping the library id so series/comics stay attached.
- A degraded-but-honest library state: covers still render, taps explain the problem and offer the
  fix instead of a generic error.
- `SecurityException` mapped to a real reader error string.

**Excluded:**

- The `data_extraction_rules.xml` allowlist — already landed, not a task here.
- The `.yattabak` backup/restore feature — [[phase5-remainder-plan]] §5c-D, which will consume this.
- Content-derived comic identity — §Open questions, needs a decision before it can be planned.
- Automatic re-linking without user interaction. Not possible; see §Context.

## Decisions

### D1 — Detect restore with a `noBackupFilesDir` sentinel, not a `BackupAgent`

`context.noBackupFilesDir` is excluded from backup by definition, so a sentinel written there at first
run cannot be restored. **DB present + sentinel absent ⇒ this data arrived by restore.**

Chosen over `BackupAgent.onRestoreFinished()`, which would work but requires declaring
`android:backupAgent` and subclassing `BackupAgent` purely for a callback. The sentinel is a few lines,
needs no manifest surface, and is testable on the JVM.

The sentinel is a *hint for messaging*, not the enforcement mechanism — D2 is what actually gates
behaviour. It only decides whether the user is told "restored from a backup" or "lost access".

### D2 — Grant validation is the source of truth, and it runs on every library load

Extend the existing `SafPermissions` object (which today only answers `hasWritePermission`) with a
read-grant check, and evaluate it per root whenever libraries are read — not only after a detected
restore. This is what covers revocation and unmounted volumes, which produce no sentinel signal at all.

```kotlin
fun hasReadGrant(contentResolver: ContentResolver, rootUri: Uri): Boolean
```

### D3 — Health is per-root, and lives in `LibraryUiState.Loaded`

`LibraryUiState.Loaded` already carries `libraries: List<Library>` and a per-root
`libraryStats: Map<Long, LibraryStats>` (`LibraryViewModel.kt:38-49`). Health follows that shape:
`Map<Long, LibraryHealth>` keyed by `Library.id`, `LibraryHealth` a sealed interface of
`Healthy` / `GrantMissing`. Multi-root means one dead root must not condemn the others.

### D4 — Re-link updates `rootUri` in place; it never deletes and re-adds

`removeLibrary` cascades and would destroy every series, comic, lock and progress row under the root.
Re-link must be a targeted `UPDATE` on `libraries.root_uri` preserving `LibraryEntity.id`.

Note `addLibraryRoot` is already idempotent on URI (`LibraryRepository.kt:55-56`), so re-picking the
*same* folder via the existing Add-library path happens to work today by accident. Re-link makes it
explicit, and is the only path that can handle a *changed* URI.

**No schema change.** `libraries.root_uri` already exists and is uniquely indexed; the unique index is
worth a thought in the task (re-linking root A onto root B's path must fail cleanly, not crash).

### D5 — Degrade honestly, do not hide the library

A root with no grant keeps rendering its covers — they are local and still valid. What changes is that
taps into it stop producing a generic failure. The reader gets a `SecurityException` branch in
`errorMessageFor`, and the library surfaces an inline re-link affordance on the affected root.

Rejected: blanking the library on grant loss. It destroys the user's sense of what they own over a
condition that is one tap from fixed.

## Tasks

1. `SafPermissions.hasReadGrant` + unit tests.
2. Sentinel write/read helper (`noBackupFilesDir`), called from `YattaApplication`; pure logic split
   out for JVM test.
3. `LibraryHealth` model + `LibraryRepository` health flow; fold into `LibraryUiState.Loaded` as
   `Map<Long, LibraryHealth>`.
4. `LibraryRepository.relinkLibrary(id, newRootUri)` — in-place `UPDATE`, unique-index collision
   handled.
5. `ManageLibrariesSheet`: per-root health row + "Re-link folder" launching
   `ACTION_OPEN_DOCUMENT_TREE`, taking read+write persistably (mirror `LibraryScreen.kt:43-46`).
6. Post-relink rescan of that root only.
7. Reader: map `SecurityException` in `errorMessageFor` to a new string that names the cause and
   points at Manage libraries.
8. Library-level affordance for the `GrantMissing` case (banner or per-root marker — sheet-first is
   acceptable if the banner proves noisy).

## Tests

- **Unit** — `SafPermissionsTest` (grant present / absent / write-only), sentinel logic
  (fresh install vs restored vs normal launch), `LibraryHealth` mapping, relink URI collision.
- **Instrumented** — `relinkLibrary` preserves `Library.id` and leaves series/comics/progress attached;
  a rescan after relink to an identical URI is a no-op (no duplicate rows).
- **Roborazzi** — `ManageLibrariesSheet` with one healthy and one `GrantMissing` root.

## Verification

- `ktlintCheck`, `assembleDebug`, `test`, `verifyRoborazzi`.
- **Manual, on the Tab S11** — this is the part that matters and cannot be faked in CI:
  1. `adb shell bmgr wipe com.google.android.gms/.backup.BackupTransportService com.jpishimwe.yatta`
     to clear the existing server dataset, then uninstall/reinstall and confirm **no** library is
     restored (proves the landed manifest change).
  2. Force `GrantMissing` using the `BuildConfig.DEBUG`-gated **Revoke folder permission (debug)**
     lock icon in `SettingsLibraryRow` (`SafPermissions.releasePersistedGrants`, added in `c4a4e4c`)
     → confirm the notice appears only on the affected row and its **Rescan** swaps to
     **Reconnect** (verified on Tab S11, 2026-12-27, #66).
  3. Re-link to an already-linked root → confirm `AlreadyLinked` is reported inline without
     violating the unique index (verified on Tab S11, 2026-12-27, #66).
  4. Re-link to the same folder → confirm `libraries.id`, series/comic IDs, and read progress
     survive and only that root rescans (verified on Tab S11, 2026-12-27, #66: `id=2`, 7 series,
     257 comics, 38 progress rows preserved; `LibraryScanWorker` ran only `1B45-B9F0:Books`).

## Open questions

**Q1 — Should comic identity become content-derived?** — **RESOLVED 2026-08-07: yes, option (b)**, a
content-derived key alongside the URI hash. Planned as its own slice: [[comic-identity-plan]].

That slice does **not** block this one. This plan works today for the same-path case, which is the
common one; re-link handles a changed URI correctly at the *library* level regardless, and the
identity work is what makes read progress survive it at the *comic* level. **Ship this first.**

One finding from planning it that matters here: the content key cannot be byte-derived, because
`CbzMetadataWriter` rewrites archives in place on every metadata write-back and
`ConvertComicWorker` repacks on convert — so a byte-derived key would orphan progress during ordinary
use. See [[comic-identity-plan]] D1.

**Q2 — Should the library DB go back into Auto Backup once re-link exists?** With re-link, a
same-device restore becomes genuinely useful (progress and locks survive). It stays harmful
cross-device until [[comic-identity-plan]] lands. Revisit only after both.

## Risks

- **The picker may not return the same URI even for the same folder** on some OEM document providers.
  Re-link must therefore handle a changed URI as the normal case, not the exception — which is why D4
  is an in-place update rather than an equality check.
- **Sentinel false-positives** if `noBackupFilesDir` is cleared by something other than a fresh
  install. Consequence is a wrong *message*, not wrong behaviour — D2 still governs. Acceptable.
- The existing server-side dataset outlives the manifest change until it is overwritten or wiped, so
  the first verification step above is a prerequisite for trusting any of the others.
