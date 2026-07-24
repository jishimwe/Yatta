---
type: plan
feature: polish-19-settings
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-19-settings
---

# Settings surface — Plan

> The §12 backlog's "first cut at a settings screen" (2026-07-01), finally scoped. The `ui/settings/`
> package has been reserved in [[architecture]] since Phase 0 and is still empty; nothing in the app
> is user-configurable today.
> Design study (three variations, item map, decisions):
> https://claude.ai/code/artifact/5594df9d-4438-497b-9fd7-7f20230b6e18

## Context

Every user-facing preference in Yatta is currently either a hardcoded constructor default or read
straight from the OS — there is no place for the user to change anything:

- **Theme** is fixed: `MainActivity` calls `YattaTheme { }` with no arguments, so `darkTheme = true`
  / `dynamicColor = false` are effectively constants (`MainActivity.kt:22`, `Theme.kt:27`).
- **Reduced motion** and **high contrast** are read from *system* settings only —
  `rememberIsReducedMotion()` off `ANIMATOR_DURATION_SCALE` (`LocalReducedMotion.kt`) and
  `rememberIsHighContrast()` off `UiModeManager.contrast` (`Theme.kt:80`). The app has no override.
- **Reader defaults** fall back to constants when a comic has no saved state:
  `direction = ReadingDirection.Ltr`, `fitMode = FitMode.Screen` (`ReaderViewModel.kt:178-179`).
  There is no global default the user can set.
- **Storage** grows unbounded within its budget; the two disk caches
  (`PageExtractionCache`, `PageThumbnailStore`) already expose `clear()` and `sizeBytes()` but nothing
  in the UI calls them.

The only DataStore in the app (`data/ComicSettingsStore.kt`) is *per-comic* reading state, now
Room-backed via `RoomComicSettingsStore`; the `PreferencesRepository` [[architecture]] lists for
app-wide settings was never built.

The hard part isn't the screen — it's that **a toggle is only real once a consumer reads it**. The
plumbing (one `AppSettingsStore` + theme wiring + an entry point) is roughly half a day; each
individual setting then has its own tail. This plan therefore ships the *frame* plus the three
settings whose consumers already exist, and defers the rest with pointers.

## The one design rule this fights

[[comic-reader-android-plan]] §4: *"every screen has one focal point and a sense of place. If a screen
could be mistaken for a settings list, it has failed."* The app has also spent the whole polish phase
moving **away** from nav-list destinations toward in-window glass modals ([[unified-modals-design]],
[[polish-13-metadata-edit-sheet-design]], [[polish-17-utility-surfaces-design]]). So this ships as a
**glass sheet**, not a nav destination — Variation A of the study. The full editorial
`SettingsScreen` (Variation B) is the documented graduation path for when the item count outgrows a
sheet (backup / app-lock / about); it is explicitly out of scope here.

## Scope

**Included (the MVP frame + three cheap-end-to-end settings):**

- `AppSettings` model + `AppSettingsStore` (Preferences DataStore, `app_settings`), constructor-injected
  singleton — no interface, no `@Binds` (there is one impl).
- Theme-root wiring so `MainActivity` feeds the settings flow into `YattaTheme`.
- A gear entry point in the library top-bar resting cluster, opening a `GlassSheet`.
- `SettingsViewModel` + `SettingsSheet` / `SettingsSheetContent` (testable-composable pattern).
- **Clear caches** — the two rebuildable decode caches, with live size readout.
- **Default reading direction** (LTR / RTL) — replaces the `ReadingDirection.Ltr` fallback.
- **Reduce motion** — an app-level override that *adds* to the system read.
- `strings.xml` entries for every new label.

**Excluded (deferred, each with its blocker):**

- **Full `SettingsScreen` (Variation B).** Promote when the sheet overflows; not now.
- **Light theme.** The light `ColorScheme` exists but the light *path* was never built or verified;
  a theme toggle that produces an untested surface is worse than none. Its own item.
- **Cover-derived-colour toggle.** Needs a real gate in `CoverPaletteCache` / `rememberCoverSeedColor`
  and a decision on what "off" means (see Open questions). Ships next, not now.
- **Default fit mode.** Same cascade as reading direction and cheap to add, but held back to keep the
  MVP to three verifiable settings; first candidate for the follow-up.
- **Grid density.** Requires threading a value through `CoverCardMinWidth`'s call sites
  ([[polish-10-cover-layout-revisit-design]]). Later.
- **Manage-libraries deep-link.** `ManageLibrariesSheet` already opens from the cluster; a duplicate
  entry in settings is convenience, not need.
- **Backup/restore, app-lock.** Roadmap 5c / 5d ([[library-power-plan]]); they assume this frame exists
  and will land on the graduated screen.
- **High-contrast override.** System-driven today and correct; no request to override it.
- **Clearing cover thumbnails / `CoverPaletteCache`.** Cover thumbs are *depended-on* derived data, not
  a pure cache — clearing them blanks the library until regeneration. Different risk class; excluded.

## Approach

Four stages, cheapest-and-safest first, each independently shippable and verifiable.

- **Stage 0** stands up the store, the theme wiring, and the sheet shell — no user-visible setting
  changes yet, but every later setting becomes a one-line consumer read.
- **Stages 1–3** are one setting each, so any regression is attributable to one surface.

Two rules hold throughout, inherited from the modal work:

- **No new control types.** The segmented pickers use the existing generic `YattaSlidingPillToggle<T>`;
  rows, tray, and header use `YattaActionSheet` / `SheetTray` / `SheetAction` from
  [[unified-controls-design]] and [[polish-17-utility-surfaces-design]]. The sheet is assembly, not
  invention.
- **Glass tokens, not `colorScheme`.** Content on the sheet uses `GlassContentColor` / `GlassMutedColor`
  (the trap logged three times: [[polish-17-utility-surfaces-design]], [[unified-modals-design]],
  [[polish-18-modal-content-design]]).

## Tasks

### Stage 0 — Store, theme wiring, sheet shell *(no setting visible yet)*

1. **`AppSettings` model** in `model/`:
   ```kotlin
   data class AppSettings(
       val defaultReadingDirection: ReadingDirection = ReadingDirection.Ltr,
       val reduceMotion: Boolean = false, // app override; ORs with the system read
   )
   ```
   Note the study mockup showed an **Auto** direction chip — dropped here. Reading *mode* has a real
   window-width signal (`resolveReadingMode`); reading *direction* has no per-content signal, so "Auto"
   would promise one that doesn't exist. The global default is a plain LTR/RTL fallback.
2. **`AppSettingsStore`** in `data/`, mirroring `DataStoreComicSettingsStore`'s shape:
   `private val Context.appSettingsDataStore by preferencesDataStore("app_settings")`; expose
   `val settings: Flow<AppSettings>` (map + `catch { emit(emptyPreferences()) }`) and suspend setters
   `setDefaultReadingDirection` / `setReduceMotion`. `@Singleton`, `@Inject constructor(@ApplicationContext ...)`.
3. **Theme root.** Extract `MainActivity`'s `setContent` body into a `@Composable YattaApp()` that
   injects a root `hiltViewModel` exposing `AppSettings`, collects it with
   `collectAsStateWithLifecycle`, and passes the derived reduce-motion into the theme. The collection
   must sit *above* `YattaTheme` — `YattaApp()` collects, then calls `YattaTheme(reduceMotionOverride =
   …) { … }` — so the root VM never lives inside the theme's `Surface`. Add an optional
   `reduceMotionOverride: Boolean? = null` param to `YattaTheme`; keep `rememberIsReducedMotion()`
   *inside* the theme and compute `effectiveReducedMotion(system = rememberIsReducedMotion(), override)`
   there via a pure helper so the OR semantics are unit-testable away from Compose.
4. **Entry point.** Add `onOpenSettings: (ModalAnchor?) -> Unit` to `LibraryTopBar` and its
   `RestingCluster`; render a gear `FloatingGlassCircle` (new `YattaIcons.Gear` if absent — reuse an
   existing Phosphor glyph otherwise) beside Manage/Rescan, anchored via `modalAnchor` like the manage
   button. Hoist the trigger through `LibraryScreen` to a `GlassSheet` in the host, consistent with how
   `onManageLibraries` is plumbed.
5. **Sheet shell.** `SettingsViewModel` (`@HiltViewModel`, injects `AppSettingsStore` + the two caches),
   `SettingsSheet(onDismiss)` wiring it, and pure `SettingsSheetContent(state, onEvent)`. Build the
   `YattaActionSheet` scaffold with a Bricolage "Settings" title and the grouped-rows layout from the
   study; leave the three groups empty pending stages 1–3. Verify it opens/dismisses.

### Stage 1 — Clear caches

6. **Size readout.** `SettingsViewModel` exposes a `storageBytes: StateFlow<Long?>` computed off the IO
   dispatcher as `pageExtractionCache.sizeBytes() + pageThumbnailStore.sizeBytes()`
   (`PageExtractionCache.sizeBytes()` walks files — must not run on main). Format with a pure
   `formatBytes(Long): String` helper (`148 MB`), unit-tested.
7. **Clear action.** A Storage row: *Page & cover cache · `148 MB`* with a trailing `Clear` mini-button
   dispatching `SettingsEvent.ClearCaches` → VM calls `clear()` on both stores off-thread, then
   re-reads size. Safe because settings opens from the library, never with a comic open (the reader
   repopulates its extraction cache lazily anyway).

### Stage 2 — Default reading direction

8. **Row.** A Reading group row with a `YattaSlidingPillToggle(options = [Ltr, Rtl])` bound to
   `state.defaultReadingDirection`; selection dispatches `SettingsEvent.SetDirection` →
   `store.setDefaultReadingDirection`.
9. **Consumer.** In `ReaderViewModel`, replace the `?: ReadingDirection.Ltr` fallback
   (`ReaderViewModel.kt:178`) with the stored default. Inject `AppSettingsStore` and read
   `settings.first().defaultReadingDirection` in the load path when `saved?.direction` is null. The
   global default is a *fallback only* — a per-comic saved direction and the reader chrome's direction
   flip both still win, exactly as today.

### Stage 3 — Reduce motion

10. **Row.** An Appearance group toggle bound to `state.reduceMotion`; subtitle reflects reality —
    *"On · always reduced"* when set, *"Following system"* when off. It reads *"always reduced"*, not
    *"overrides system"*, because the semantics are additive (`systemReduced || appReduceMotion`, task
    11): the toggle can only *add* reduction, never force motion back on when the system suppresses it.
    Dispatch → `store.setReduceMotion`.
11. **Consumer.** Already wired by task 3: `effectiveReducedMotion = systemReduced || appReduceMotion`
    feeds `LocalReducedMotion`, which all motion code already consults. No per-call-site change. The OR
    (never AND) is deliberate — the app may *add* reduction but must never force animation on when the
    user disabled it system-wide.

### Cross-cutting

12. **Strings.** Every label, group header, and content-description into `strings.xml`
    (`app/src/main/res/values/strings.xml`). No hardcoded UI text ([[polish-09-string-externalisation-design]]).

## Open questions

- **Sheet vs screen — decided: sheet.** Stays a `GlassSheet` (Variation A). The MVP is three groups /
  three rows (four with fit mode) — far short of sheet overflow — so a nav destination would read as a
  list for no reason. The editorial `SettingsScreen` (Variation B) remains the documented graduation
  path for when backup / app-lock / about land, and stays out of scope here.
- **What does "Cover-derived colour: off" mean** (deferred, but decide before the follow-up): the §12
  wording targets the app-wide **cover-palette seeding**, not Material-You `dynamicColor` (already off).
  "Off" = fall back to fixed brand orange everywhere. Confirm that reading.
- **Fit mode in or out of the MVP.** It's the same cascade as reading direction (task 9) and nearly
  free. Left out to keep the first cut to three; pull it in if you'd rather lead with reader defaults.
- **Gear glyph — decided: add one.** No `Gear`/`Settings`/`SlidersHorizontal` is vendored in
  `YattaIcons` today (checked). Add a `ph_gear.xml` drawable + a `YattaIcons.Gear` accessor following
  [[polish-16-phosphor-icons-design]]; no existing glyph is a sensible reuse.

## Verification

- `assembleDebug` succeeds after each stage; `test` and `ktlintCheck` pass.
- New unit tests:
  - `effectiveReducedMotion(system, override)` truth table (the OR, and null-override = system).
  - `AppSettingsStore` round-trip: defaults on first read; write each field; read back; corrupt/empty
    prefs fall back to defaults.
  - `formatBytes` boundaries (0, <1 MB, GB).
  - `ReaderViewModel` uses the stored default direction when a comic has no saved settings, and the
    saved direction still wins when present (MockK `AppSettingsStore`, mirroring the existing
    `settingsStore` mock).
- **Manual, on the tablet** (several prior features remain device-unverified — none optional):
  - Gear opens a glass sheet that refracts the library behind it and dismisses by scrim/back/Done.
  - Clear caches: size shows non-zero after reading a few comics, drops to ~0 after Clear, library
    still renders (covers are a separate store, untouched).
  - Set direction to RTL, open a comic with no prior progress → it opens right-to-left; a comic with a
    saved LTR direction still opens LTR.
  - Toggle Reduce motion on with system animations enabled → route/overlay transitions collapse to the
    reduced path; toggle off → they return.
