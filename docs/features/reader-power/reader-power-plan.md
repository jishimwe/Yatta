---
type: plan
feature: reader-power
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/reader-power
---

> **Superseded by [[phase5-remainder-plan]]** — see its §1 for the drift audit against this doc.

# Reader Power Features + Metadata Editor: Plan

The reader "power user" layer. This was **sub-milestone 5d** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent feature. It adds bookmarks,
the per-series settings load cascade, volume-key paging, and app lock + incognito reading.

**The metadata editor / MangaDex auto-fetch scope has shipped separately as [[metadata-fetch-plan]]**
(it shipped standalone, ahead of this feature and of [[library-power-plan]], and took Room migration
`v1 → v2` with its own `SeriesEntity` columns). What follows below no longer includes that work — see
the metadata-fetch design doc for what was actually built.

Sibling Phase-5 features: [[archive-formats-plan]], [[page-filters-plan]], [[library-power-plan]],
[[spen-annotation-plan]].

> **Migration ordering.** [[metadata-fetch-plan]] took `v1 → v2` and [[library-power-plan]] takes
> `v2 → v3`. This feature's bookmarks table therefore lands in `v3 → v4`. Version numbers are assigned
> in **ship order** — renumber if these ship out of the assumed order.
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
- **Metadata editor + MangaDex auto-fetch**: the full scope of [[metadata-fetch-plan]] (its Stages
  A–E) ships here: MangaDex network client (Retrofit + kotlinx.serialization), `MetadataProvider`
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

### Room schema additions (v3 → v4)

A single `Migration(3, 4)` (added to `YattaDatabase.addMigrations(...)`; bump to v4; export schema;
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
```

(`SeriesEntity.summary` — from [[metadata-fetch-plan]]'s `v1 → v2` — joining the FTS index from
[[library-power-plan]] means the FTS rebuild on next scan picks up newly written summaries
automatically; no action needed here.)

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
1. `BookmarkEntity`, `BookmarkDao`, `BookmarkRepository` (CRUD + `getForComic` Flow). The `v3 → v4`
   migration adds the table. Bump `YattaDatabase` + the `MigrationTestHelper` test.
   `ReaderUiState.Loaded` gains `bookmarked`; `ReaderEvent.ToggleBookmark`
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

**4 — Quality + wrap-up**
6. `ktlintCheck` + `test` clean across the feature. Verify no regression in Phase 3.5/4 reader surfaces.
   Write `reader-power-design.md`.

> The metadata editor + MangaDex auto-fetch (previously task 4 here) shipped as its own feature —
> see [[metadata-fetch-plan]] — before this plan was implemented, so it is no longer part of this
> feature's task list.

---

## Dependencies

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| BiometricPrompt | `androidx.biometric:biometric` | Latest stable (≥ 1.2.0-alpha05) | App lock only; check latest stable/RC at impl time; may already be transitive |

Verify the version at implementation time. (The MangaDex client / kotlinx.serialization / Retrofit /
Coil-network dependencies listed in an earlier revision of this doc belong to [[metadata-fetch-plan]],
which already added them — nothing network-related is added by this feature.)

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
