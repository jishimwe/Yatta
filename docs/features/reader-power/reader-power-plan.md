---
type: plan
feature: reader-power
status: planned
tags:
  - type/plan
  - status/planned
  - feature/reader-power
---

# Reader Power Features + Metadata Editor: Plan

The reader "power user" layer plus the metadata editor. This was **sub-milestone 5d** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent feature. It adds bookmarks,
the per-series settings load cascade, volume-key paging, app lock + incognito reading, and the full
metadata editor with `ComicInfo.xml` write-back and MangaDex auto-fetch.

Sibling Phase-5 features: [[archive-formats-plan]], [[page-filters-plan]], [[library-power-plan]],
[[spen-annotation-plan]]. The metadata editor scope is specified in detail in [[metadata-fetch-plan]]
and imported here rather than duplicated.

> **Migration ordering.** This feature owns the **second** Phase-5 Room migration, `v2 → v3` (bookmarks
> table + the `SeriesEntity` metadata columns required by [[metadata-fetch-plan]]). It assumes
> [[library-power-plan]]'s `v1 → v2` has shipped. If this feature ships *first*, it takes `v1 → v2`
> instead — assign migration versions in **ship order**.
>
> **Cross-feature dependency.** The per-series settings load cascade below consumes
> `SeriesSettingsStore`, which is **built in [[library-power-plan]]**. If reader-power ships first,
> bring `SeriesSettingsStore` with it.

---

## Context

### Phase 4 deferrals landing here

- **Volume-key paging** (Phase 4 decision D8): opt-in, via an Activity `dispatchKeyEvent` intercept
  (outside Compose's key pipeline, which doesn't reliably receive hardware volume events).
- **Per-series settings persistence** (Phase 4 decision D2): reading mode / direction / fit pinned per
  series rather than resetting on every open. The store is `SeriesSettingsStore` ([[library-power-plan]]);
  this feature wires the **load cascade** into `ReaderViewModel.open()`.

### What's already in place (leverage points)

- `ComicSettingsStore` per-comic persistence is the existing first level of the load cascade.
- `CbzMetadataWriter`'s raw-byte SAF write-back path is the template for `ComicInfo.xml` write-back.
- The library root picker currently takes a read grant; the metadata write-back needs a write grant
  (SAF permission upgrade — see Tasks).

---

## Scope

**Included:**
- **Bookmarks**: `BookmarkEntity(id, comicHash, pageIndex, label TEXT?, createdAt LONG)` in Room.
  `BookmarkRepository` (CRUD + `getForComic(comicHash)` Flow). Bookmark icon in the reader top-bar
  (filled when the current page is bookmarked; tap to toggle). A "Bookmarks" sheet listing all bookmarks
  in the open comic with tap-to-seek + swipe-to-delete. `SeriesDetailScreen` shows an aggregate count.
  `ReaderUiState.Loaded` gains `bookmarked: Boolean` for the current page. No per-comic limit.
- **Per-series settings cascade**: in `ReaderViewModel.open()`, load per-comic settings → else
  per-series (`SeriesSettingsStore`) → else window-derived default (Phase 4). On a manual mode change,
  save per-comic, and offer a one-time-per-series "Apply to all issues?" prompt that promotes to
  `SeriesSettingsStore`.
- **Volume-key paging** (D8): opt-in in Settings → Reader. `MainActivity.dispatchKeyEvent` intercepts
  `KEYCODE_VOLUME_DOWN` (next) / `KEYCODE_VOLUME_UP` (prev) and **consumes** the event **only when** the
  preference is on **and** the reader is the top destination (`navController.currentDestination`). It
  emits to `ReaderViewModel` via a `@Singleton MutableSharedFlow<ReaderKeyAction>`.
- **App lock / incognito**: an "App lock" toggle in Settings. When on, a `LockScreen` (wrapping
  `YattaNavHost`) shows on `ON_RESUME` if the session is locked; unlock via `BiometricPrompt`
  (fingerprint / face / device credential). Lock state is **in-memory only** (`StateFlow<Boolean>` in a
  `@Singleton LockViewModel`) and re-locks on `ON_STOP`. "Incognito mode" is a second toggle that
  suppresses `ReadProgress` writes and hides the current comic from "Continue reading" — nothing is
  persisted while active. Neither stores PII.
- **Metadata editor + MangaDex auto-fetch**: the full scope of [[metadata-fetch-plan]] (its Phases
  4a–4e) ships here: MangaDex network client (Retrofit + kotlinx.serialization), `MetadataProvider`
  interface, search + match-review UI, `ComicInfo.xml` write-back (`CbzMetadataWriter` + the SAF write
  permission upgrade), `MetadataWriteWorker`, the `SeriesEntity` metadata columns (folded into this
  feature's `v2 → v3` migration), and the manual editor correction layer. See [[metadata-fetch-plan]]
  for the implementation spec.

**Excluded:**
- **Panel-by-panel guided reading**: needs panel detection; too complex for v1.
- **Annotations (drawing on pages)**: see the optional [[spen-annotation-plan]].
- **Cross-device progress sync**: Phase 7.
- **Configurable app-lock grace period**: see Open questions Q1 (v1 re-locks immediately on background).

---

## Architecture

### Room schema additions (v2 → v3)

A single `Migration(2, 3)` (added to `YattaDatabase.addMigrations(...)`; bump to v3; export schema;
`MigrationTestHelper` coverage):

```sql
CREATE TABLE IF NOT EXISTS bookmarks (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    comic_hash TEXT NOT NULL,
    page_index INTEGER NOT NULL,
    label TEXT,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bookmarks_hash ON bookmarks(comic_hash);

-- SeriesEntity metadata columns required by [[metadata-fetch-plan]]:
ALTER TABLE series ADD COLUMN mangadex_id TEXT;
ALTER TABLE series ADD COLUMN metadata_source TEXT;
ALTER TABLE series ADD COLUMN summary TEXT;
ALTER TABLE series ADD COLUMN status TEXT;
```

(If the FTS index from [[library-power-plan]] is present, `summary` joining the FTS columns means the
FTS rebuild on next scan picks up newly written summaries automatically.)

### Per-series settings load cascade

In `ReaderViewModel.open()`:
```
1. per-comic settings (ComicSettingsStore)            — existing
2. else per-series settings (SeriesSettingsStore)      — from library-power
3. else window-derived default                          — Phase 4 logic
```
The runtime preference is the DataStore entry, not the `SeriesEntity.*_override` Room columns (see the
single-source-of-truth note in [[library-power-plan]]). This avoids a Room query on every page read.

### Volume-key intercept

`onPreviewKeyEvent` in Compose does not reliably receive hardware volume events, so the intercept lives
in `MainActivity.dispatchKeyEvent`. It is guarded twice — preference on **and** reader is top
destination — and consumes the event so the system volume UI does not appear while paging. Note this
means no media/ring volume control while the reader is foreground with the option enabled; it is opt-in
to make that trade explicit.

### App lock

`LockViewModel` (`@HiltViewModel`, `@Singleton`): `locked: StateFlow<Boolean>` starts true when app
lock is enabled; set false on successful biometric auth; set true again on `ON_STOP`. `MainActivity`
wraps `YattaNavHost` with a `LockScreen` gate keyed on `locked`. `BiometricManager.from(context)
.canAuthenticate(...)` is checked before showing the prompt. No biometric prompt is shown when app lock
is disabled.

---

## Tasks

Follows the [[process]] incremental-layer pattern.

**1 — Bookmarks**
1. `BookmarkEntity`, `BookmarkDao`, `BookmarkRepository` (CRUD + `getForComic` Flow). The `v2 → v3`
   migration adds the table (+ the metadata columns above, used by task 4). Bump `YattaDatabase` + the
   `MigrationTestHelper` test. `ReaderUiState.Loaded` gains `bookmarked`; `ReaderEvent.ToggleBookmark`
   updates + persists; bookmark icon in `ReaderChrome`. `assembleDebug`.
2. `BookmarkSheet` (bottom sheet): list, tap-to-seek, swipe-to-delete; series-detail badge count.
   `assembleDebug`.

**2 — Per-series cascade + volume-key + incognito**
3. Wire the per-series load cascade into `ReaderViewModel.open()` (consumes `SeriesSettingsStore`); add
   the one-time "Apply to all issues?" promote. Add a "Volume keys for paging" `Boolean` to
   `PreferencesRepository`; Settings → Reader toggle; `MainActivity.dispatchKeyEvent` guarded intercept →
   `@Singleton MutableSharedFlow<ReaderKeyAction>` → `ReaderViewModel`. `assembleDebug`.
4. Incognito toggle in the reader chrome: `ReaderViewModel.incognitoActive` skips
   `settingsStore.save()` and `ReadProgressDao.upsert` while active. `assembleDebug`.

**3 — App lock**
5. "App lock" `Boolean` in `PreferencesRepository`. `LockViewModel` (`@Singleton`): starts locked when
   enabled; unlock on biometric success; re-lock on `ON_STOP`. `LockScreen` composable (lock icon +
   "Unlock" → `BiometricPrompt`, `canAuthenticate` checked first). `MainActivity` wraps `YattaNavHost`
   with the gate. `assembleDebug`.

**4 — Metadata editor + MangaDex fetch**
6. Implement Phases 4a–4e of [[metadata-fetch-plan]] verbatim (network layer, search UI, volume
   matcher, write-back engine, Room reconcile, manual editor). The `mangadex_id` / `metadata_source` /
   `summary` / `status` columns are already in this feature's `v2 → v3` migration. Add the SAF **write**
   permission upgrade (library root picker takes `FLAG_GRANT_READ_URI_PERMISSION or
   FLAG_GRANT_WRITE_URI_PERMISSION`; detect + re-prompt read-only grants) and the
   `android.permission.INTERNET` permission. See [[metadata-fetch-plan]] for the full task breakdown.

**5 — Quality + wrap-up**
7. `ktlintCheck` + `test` clean across the feature. Verify no regression in Phase 3.5/4 reader surfaces.
   Write `reader-power-design.md`.

---

## Dependencies

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| BiometricPrompt | `androidx.biometric:biometric` | Latest stable (≥ 1.2.0-alpha05) | App lock only; check latest stable/RC at impl time; may already be transitive |
| Kotlin Serialization plugin | `org.jetbrains.kotlin.plugin.serialization` | **2.2.10** | Metadata editor; matches AGP-bundled Kotlin; add to `[plugins]` + `app/build.gradle.kts` |
| kotlinx-serialization-json | `org.jetbrains.kotlinx:kotlinx-serialization-json` | **1.11.0** | Metadata editor DTOs |
| Retrofit | `com.squareup.retrofit2:retrofit` | **3.0.0** | MangaDex client |
| Retrofit kotlinx converter | `com.squareup.retrofit2:converter-kotlinx-serialization` | **3.0.0** | Official converter |
| OkHttp logging interceptor | `com.squareup.okhttp3:logging-interceptor` | **4.12.0** | `debugImplementation` only |
| Coil 3 network (OkHttp) | `io.coil-kt.coil3:coil-network-okhttp` | **3.1.0** | MangaDex cover loading; matches catalog Coil core |

**Network permission** (first network feature):
```xml
<uses-permission android:name="android.permission.INTERNET"/>
```
Verify all versions at implementation time.

---

## Open questions

1. **App lock timeout**: v1 re-locks on `ON_STOP` (immediate). Add a configurable grace period (e.g.
   re-lock after 5 min in background)? Most biometric-lock apps lock immediately — confirm.

---

## Verification

`ktlintCheck` + `test` clean at the feature boundary.

- **Unit**: `BookmarkRepository` CRUD (Turbine); `LockViewModel` (starts locked when enabled, unlocks on
  auth success, re-locks on `ON_STOP`); volume-key dispatch guard (only fires when reader is top
  destination); incognito (verify `persistSettings` not called); `Migration(2, 3)` via `MigrationTestHelper`.
- **Manual**: bookmark page 12, reopen → icon filled, sheet lists it; volume-key paging (Book Cover
  Keyboard in DeX) pages; app lock: enable, background, re-open → lock screen → biometric → unlocks;
  metadata editor: fetch from MangaDex, confirm match, write back → `ComicInfo.xml` inside the CBZ
  updated, re-scan reflects it, original intact if the write fails mid-way.
- **Regression**: Phase 3.5 immersion + Phase 4 adaptivity reader surfaces unchanged.
