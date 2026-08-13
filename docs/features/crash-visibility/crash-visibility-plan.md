---
type: plan
feature: crash-visibility
status: planned
tags:
  - type/plan
  - status/planned
  - feature/crash-visibility
---

# Crash Visibility - Plan

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [ ] Amend the plan to cover user-initiated bug reports rather than a second store/viewer (#41)
- [ ] Tier 1: uncaught-exception handler writing a local crash record
- [ ] Crash/ANR log viewer surface
- [ ] Share/export path for a record
- [ ] Settings entry point (Diagnostics)

## Context

Yatta has **no `UncaughtExceptionHandler` and no crash/ANR log** (confirmed: nothing in the tree
sets a default handler; the only "crash" mentions are test comments and the release CI's
`mapping.txt` upload). Today a field crash leaves no trace on the device — you'd see the OS "app
stopped" dialog and nothing else. That's tolerable on the one Tab S11 the developer owns, but the
plan's own §13.3 ranks it the **#1 pre-launch quality blocker**: Play exposes untested device
diversity, and "you'd be blind to every field crash." It is also the **last open bullet of Phase 6**
(§Phase 6: "Keep crash/ANR visibility for yourself — e.g. local logcat or a lightweight self-hosted
crash log").

This closes that bullet the cheap, offline, no-SDK way: a synchronous crash **ring-buffer** written
to app-private storage, plus a **viewer** reachable from the existing settings sheet. No
Crashlytics/Sentry, no network reporter, no accounts — consistent with §13.1's "no analytics" data-
safety posture.

## Scope

**Included:**
- A `Thread.UncaughtExceptionHandler` installed in `YattaApplication.onCreate()` that writes a rich,
  human-readable crash report to `filesDir/crash-logs/` **synchronously** (the process is dying) and
  then **chains to the previously-installed handler** so the OS still shows its dialog / kills / (on
  a published build) reports to Play.
- A **ring buffer**: newest N reports retained (default 20), oldest evicted on each write.
- **ANR + native-crash + low-memory visibility** via `ActivityManager.getHistoricalProcessExitReasons()`
  (`ApplicationExitInfo`, API 30 — safe at min SDK 34). No watchdog thread. This is what actually
  closes the *"/ANR"* half of the Phase 6 bullet — a JVM `UncaughtExceptionHandler` alone can't see
  ANRs, native crashes, or LMK kills.
- A **viewer**: a full-screen nav destination (mirrors `RecentlyAddedScreen`) listing merged, time-
  sorted diagnostic events (handler crashes + `ApplicationExitInfo` entries), each expandable to the
  full trace, with per-entry **Share** (reuse the `FileProvider` pipeline) and a **Clear all** action.
  Reached from a new **Diagnostics** row in `SettingsSheet`.
- Device/build metadata captured **once at healthy startup** (versionName/Code, model, manufacturer,
  Android release + SDK, abi) and stamped into every report header — so a shared report can be matched
  to the right release's `mapping.txt` for offline `retrace`.

**Excluded:**
- Any network reporter / Crashlytics / Sentry / automatic upload (offline-personal by design).
- In-app symbolication/deobfuscation. Release traces are R8-obfuscated; the workflow is **Share →
  offline `retrace` against that version's `mapping.txt`** (already a CI artifact — `release.yml`).
- Native minidump capture beyond what `ApplicationExitInfo` surfaces.
- A push-style "you crashed last time — send report?" dialog on next launch. The viewer is pull-only.
  (An optional "N new events" badge on the Diagnostics row is noted under Open questions, not built.)
- Git SHA in the header — `settings-about-plan` now enables `buildConfig` and adds
  `BuildConfig.GIT_SHA` for its own About row, so the field exists as of that plan; this plan hasn't
  wired it into the crash-report header, and versionCode/Name already pins the `mapping.txt`, so it
  stays excluded here for that reason instead.

## Approach

**Why a synchronous file ring-buffer, not a reporter SDK.** The app is a sideloaded personal build
with one `INTERNET` permission used only for MangaDex metadata. A crash reporter SDK adds a
dependency, a background upload, and a data-safety line for zero benefit when the developer *is* the
only user and can read `filesDir` over adb or in-app. A plain-text file per crash is greppable,
shareable, and survivable.

**Why chain to the previous handler (mandatory).** Android's pre-installed default handler
(`KillApplicationHandler`) is what shows the crash dialog and terminates the process. If we install a
handler that doesn't delegate, the app hangs after a crash (→ an ANR) instead of dying cleanly, and a
published build would stop reporting to Play. So the new handler **must** capture the previous one and
call `previous.uncaughtException(thread, throwable)` last.

**Why the write path must be allocation-light and self-guarded.** The handler runs in a dying,
possibly OOM process. Rules baked into the design:
- The crash directory is created and device metadata is captured **at startup while healthy**, not in
  the handler — the handler does zero binder/service calls and no `PackageManager` lookups.
- `writeCrash` is plain `File.writeText` and is allowed to throw — it does **not** swallow its own
  errors. Exactly one layer owns the `try/catch (Throwable)`: `buildCrashHandler`, wrapped around the
  call to `writeCrash`, so a failure to log never masks the original crash but is still observable
  (task 12 forces it via a stubbed/spied store). Two independent swallow layers would make the outer
  one dead code and the failure path untestable.
- An `AtomicBoolean` guard, held in `buildCrashHandler` (not inside `writeCrash`), claims exclusive
  write access via `compareAndSet`: multiple threads can crash near-simultaneously on Android before
  the process actually dies, and a thread that loses the race skips straight to `previous` rather than
  racing the same file/trim logic.
- No coroutines, no `WorkManager`, no `Room` on the write path.

**Why `filesDir`, not `cacheDir`.** Crash logs must survive the settings sheet's existing "Clear
caches" action (which wipes `PageExtractionCache` + `PageThumbnailStore`, both in `cacheDir`) and OS
cache eviction. So `filesDir/crash-logs/`, shared via a new **`files-path`** entry in
`file_paths.xml` (the reader's page share uses `cache-path`).

**Why `ApplicationExitInfo` for ANR/native.** At min SDK 34 the modern API is free and read-only.
Filtered to `REASON_ANR` (+ its `getTraceInputStream()`), `REASON_CRASH_NATIVE`, `REASON_LOW_MEMORY`,
and `REASON_EXCESSIVE_RESOURCE_USAGE` — deliberately **excluding `REASON_CRASH` (JVM)**, which our own
handler already logs with a full Kotlin stack trace, so the two sources don't duplicate. Read lazily
when the viewer opens (off the main thread), not at startup — the OS retains only a small bounded
history per package (informally ~16 entries), so `MAX` just needs to comfortably cover that rather than
act as a real cap, and re-reading traces on each open is cheap; the allocation-light discipline above
is specific to the dying-process write path, not this read path.

**Why a clear-watermark, not a real delete, for ANR/native entries.** `ApplicationExitInfo` history is
OS-owned — there is no API to delete an entry from `getHistoricalProcessExitReasons()`. If "Clear all"
only emptied `CrashLogStore`'s files, a recent ANR would silently reappear in the merged list on the
very next load, contradicting the feature's own Clear-all action. Instead `deleteAll()` also stamps a
`clearWatermarkMillis` marker, and `AppExitReader.recentEvents(since = ...)` filters to events after it
(tasks 3–5) — the OS history isn't actually erased, just hidden until it ages out of the OS's own
retention window.

**Why `CrashLogStore` stays pure JVM.** `PageExtractionCache` already establishes the pattern for a
disk-backed singleton here: the class takes plain data (a `File`, primitives) and is unit-testable
against a `@TempDir` with no Android `Context`; a Hilt `@Provides` in a module resolves
`context.filesDir`/`PackageManager` once and constructs it (see `ReaderModule.kt`). `CrashLogStore`
follows the same split (task 3), so `CrashLogStoreTest` (task 11) and the `buildCrashHandler` chaining
test (task 12) exercise real file I/O without mocking `Context`/`PackageManager`.

**Why a nav destination, not a nested sheet.** Traces are long and want scroll + expand + share room.
The `RecentlyAddedScreen` / `SeriesPageGridScreen` pattern (a `composable(...)` in `YattaNavHost` with
a floating-glass back button per the Floating Glass Chrome rule) fits exactly. The settings sheet
dismisses itself and navigates; the callback is threaded the same way `onSeeAllRecentlyAdded` already
is (`LibraryScreenContent` → `LibraryScreen` → `YattaNavHost`) — not `onOpenSettings`, which is a
purely local `LibraryScreenContent` lambda that never leaves that file.

**Layering (data → app hook → DI → viewer → nav → tests)** follows `docs/process.md`.

## Tasks

### Layer 1 — Manifest / FileProvider (build config)
1. Add `<files-path name="crash_logs" path="crash-logs/" />` to `res/xml/file_paths.xml` so a report
   in `filesDir/crash-logs/` can be handed to the share sheet via the existing
   `${packageName}.fileprovider` authority. No new dependencies. `assembleDebug`.

### Layer 2 — Model + data layer
2. `model/CrashLogEntry.kt` — display model for one diagnostic event: stable `id` (source filename or
   synthetic ExitInfo key), `timestampMillis`, `title` (e.g. `NullPointerException` or `ANR`),
   `subtitle` (message / reason description), `kind` enum (`UncaughtException`, `Anr`, `NativeCrash`,
   `LowMemory`, `ExcessiveResource`), `filePath: String?` (null for ExitInfo-sourced entries, which
   have no shareable file — see task 5), and `fullText: String?` — the expanded-row trace. File-backed
   entries leave this `null` and the viewer loads it lazily via `CrashLogStore.read(id)` on expand;
   ExitInfo-sourced entries have no file to re-read from, so `AppExitReader` populates `fullText`
   directly at mapping time (task 4).
3. `data/crash/CrashLogStore.kt` — **pure JVM**, no `Context` in the constructor, mirroring
   `PageExtractionCache`'s split (class takes plain data; a Hilt `@Provides` resolves the platform
   bits) so it stays unit-testable against a `@TempDir` the same way `PageExtractionCacheTest` is:
   - `class CrashLogStore(private val crashDir: File, private val deviceInfo: String, private val clock: () -> Long = System::currentTimeMillis)`.
     `init { crashDir.mkdirs() }`.
   - `writeCrash(thread: Thread, throwable: Throwable)` — **synchronous, allocation-light**: builds a
     header (`clock()` timestamp, `deviceInfo`, thread name) + `throwable.stackTraceToString()`
     (includes the causal chain), writes `crash-${clock()}.txt`, then trims the directory to the newest
     `RETENTION` (20) by last-modified. May throw (disk full, etc.) — it does **not** catch its own
     errors; `buildCrashHandler` owns the single try/catch around this call (see Approach).
   - All directory-scanning methods (`list()`, the `RETENTION` trim inside `writeCrash`, `sizeBytes()`,
     `deleteAll()`) share one predicate — `crashDir.listFiles { f -> f.name.startsWith("crash-") && f.name.endsWith(".txt") }`
     — so the marker file below is never mistaken for a report: never listed in the viewer, never
     counted toward `RETENTION` or `sizeBytes()`, never evicted by the ring-buffer trim. (Mirrors
     `PageExtractionCache.entries()` filtering out `.tmp` files.)
   - `list(): List<CrashLogEntry>` (suspend, IO) — parses the file headers into entries.
   - `read(id): String`, `delete(id)`, `sizeBytes()` (not currently wired into Settings' storage total —
     crash-logs is a separate, non-cache concern; exposed for symmetry with the other stores and a
     possible future "Diagnostics: N KB" subtitle).
   - `deleteAll()` — deletes every report file matching the predicate above, **then** writes `clock()`
     to a marker file outside that predicate (`crash-logs/.cleared-at`) so the sweep can never delete
     its own watermark. Get the ordering/exclusion wrong and "Clear all" either misses the marker or
     lets it count as a bogus row/eviction candidate — see the clear-watermark rationale in Approach.
   - `clearWatermarkMillis(): Long` — reads the marker file, `0L` if absent.
   - `buildCrashHandler(previous: Thread.UncaughtExceptionHandler?): Thread.UncaughtExceptionHandler`
     — the pure, testable seam: an `AtomicBoolean.compareAndSet` claims the write (losers skip straight
     to `previous`), the winner calls `writeCrash` inside the **one** `try/catch (Throwable)` in this
     whole path, and `previous?.uncaughtException(thread, throwable)` runs last unconditionally —
     write-success or not, guard-won or not. (`previous` is nullable per the platform signature; in
     practice Android always has one installed — `RuntimeInit`'s `KillApplicationHandler` — before app
     code runs, so a `null` here would itself be unexpected, not a normal case to design around.)
   - A new `di/CrashModule.kt` — `@Module @InstallIn(SingletonComponent::class) object CrashModule`
     (same shape as `ReaderModule`), with `@Provides @Singleton fun provideCrashLogStore(@ApplicationContext context): CrashLogStore`
     resolving `File(context.filesDir, "crash-logs")` and capturing the `DeviceInfo` string once here
     (`Build.MODEL`, `MANUFACTURER`, `VERSION.RELEASE`/`SDK_INT`, `SUPPORTED_ABIS[0]`, and
     `packageManager.getPackageInfo(...).versionName`/`longVersionCode` — the only `PackageManager`
     call, done while healthy). This is the only place `Context` touches the crash-store code path.
4. `data/crash/AppExitReader.kt` (`@Singleton`, `@Inject constructor(@ApplicationContext context)`) —
   unlike `CrashLogStore` this one stays `Context`-injected directly, but the filtering/mapping logic
   must still be pure and separately testable (task 13), so it's split the same way:
   - `selectExitEntries(infos: List<ApplicationExitInfo>, since: Long): List<CrashLogEntry>` — a
     top-level, `ActivityManager`-free function: filters to ANR/native/low-mem/excessive **and**
     `timestamp > since`, then maps each via `toCrashLogEntry()`. This is what task 13 actually tests.
   - `recentEvents(since: Long = 0L): List<CrashLogEntry>` (suspend, IO) — thin wrapper: calls
     `getSystemService(ActivityManager).getHistoricalProcessExitReasons(packageName, 0, MAX)` and hands
     the result to `selectExitEntries` (`since` is `CrashLogStore.clearWatermarkMillis()`, threaded in
     by the merge helper below).
   - `ApplicationExitInfo.toCrashLogEntry()` (pure, reason→title/kind/timestamp/description) populates
     `fullText` per reason: `REASON_ANR`'s `getTraceInputStream()` is a **plain-text** thread dump, but
     `REASON_CRASH_NATIVE`'s is a **protobuf tombstone**, not directly human-readable text. For native
     entries, either decode enough of the tombstone to render something useful or fall back to
     `ApplicationExitInfo.getDescription()` as `fullText` — don't assume both reasons hand back plain
     text.
5. Merge helper (in the ViewModel or a small `domain` function): combine `CrashLogStore.list()` +
   `AppExitReader.recentEvents(since = crashLogStore.clearWatermarkMillis())`, sort by
   `timestampMillis` desc. Entries without a `filePath` (ExitInfo) render their captured text but
   disable the per-entry Share (or share the text as a generated temp file — decide during impl;
   simplest: Share enabled only for file-backed entries). `assembleDebug`.

### Layer 3 — App hook + DI
6. `YattaApplication`: field-`@Inject lateinit var crashLogStore: CrashLogStore`; **adds an
   `onCreate()` override** (none exists today — currently just the `Configuration.Provider` wiring);
   after `super.onCreate()`, call
   `Thread.setDefaultUncaughtExceptionHandler(crashLogStore.buildCrashHandler(Thread.getDefaultUncaughtExceptionHandler()))`.
   (Injection is available post-`super.onCreate()`, same as the existing `workerFactory`. The
   sub-millisecond window before that is uncoverable regardless and acceptable.) `AppExitReader` stays
   constructor-injectable from `@ApplicationContext` with no module needed; `CrashLogStore` needs the
   new `di/CrashModule.kt` `@Provides` (task 3) since its constructor is now plain `File`/`String`, not
   `Context`. `assembleDebug`.

### Layer 4 — ViewModel + viewer UI + nav
7. `ui/settings/CrashLogViewModel.kt` (`@HiltViewModel`) — `StateFlow<CrashLogUiState>`
   (`Loading` / `Loaded(entries)` / `Empty`), `onEvent` for `Delete(id)` / `ClearAll` / `Share(id)`
   (Share emits a one-shot event or exposes the `File`; platform intent stays in the composable, not
   the VM, per the architecture rule). `Delete(id)` is only offered on file-backed entries (same
   `filePath != null` gate as Share — task 5/8); there is no per-entry delete for ExitInfo-sourced
   rows, only the OS-history-wide `clearWatermarkMillis()` path via `ClearAll`. Loads off `IoDispatcher`.
8. `ui/settings/CrashLogScreen.kt` + `CrashLogScreenContent.kt` — `LazyColumn` of expandable rows
   (collapsed: title + relative time + kind chip; expanded: monospace full trace in a horizontally-
   scrollable container), floating-glass back button (`FloatingGlassCircle`, per Floating Glass Chrome
   rule), a Clear-all action, per-entry Share. `EmptyState` when there are none. Testable
   `...Content` split + `@Preview` with fixtures. Keep each file < 300 lines.
9. Wire the entry point: add a **Diagnostics** section + row to `SettingsSheetContent` emitting a new
   `SettingsEvent.OpenCrashLogs`; add `onOpenCrashLogs: () -> Unit` to `SettingsSheet`; thread it
   through `LibraryScreenContent` (dismiss the sheet, then invoke) → `LibraryScreen` →
   `YattaNavHost`. Row icon: reuse `YattaIcons.Info` or vendor a `ph_bug` glyph (Open questions).
10. `YattaNavHost`: add `Routes.CRASH_LOGS = "settings/crash-logs"` and a `composable(...)` rendering
    `CrashLogScreen(onBack = { navController.popBackStack() })`, wrapped in the same
    `CompositionLocalProvider(LocalAnimatedVisibilityScope provides this)` the sibling destinations use.
    Externalise all new strings to `strings.xml`. `assembleDebug`.

### Layer 5 — Tests
11. `CrashLogStoreTest` (JUnit5, `@TempDir`, constructing `CrashLogStore(tempDir, "fake device info")`
    directly — no `Context`/`PackageManager` mocking needed, same shape as `PageExtractionCacheTest`):
    `writeCrash` produces a file whose text contains the exception class, message, causal-chain frames,
    and the device block; the ring buffer trims to `RETENTION` keeping the newest; `deleteAll` empties
    the file list **and** advances `clearWatermarkMillis()` to the clock value at the call; `list()`
    round-trips headers.
12. `buildCrashHandler` test: a fake `previous` handler is always invoked with the same thread/throwable
    (chaining), a write is attempted, and a throw *inside* `writeCrash` — easy to force now that
    `CrashLogStore` takes a plain `File` (point `crashDir` at a non-directory file, or `spyk` a real
    `@TempDir`-backed instance and stub `writeCrash`) — still delegates to `previous` (guard holds — no
    recursion, no swallowed delegation).
13. `AppExitReaderTest`: exercises the two pure top-level functions directly (MockK'd
    `ApplicationExitInfo`, no `ActivityManager`/`Context` involved) — `toCrashLogEntry()` maps each
    reason to the right title/kind/timestamp/`fullText` (including the ANR-vs-native trace-format
    distinction above), and `selectExitEntries()` drops `REASON_CRASH` and drops entries at or before
    the `since` watermark.
14. `CrashLogViewModelTest` (Turbine): `Loading → Loaded`; `ClearAll → Empty` **using a fake
    `AppExitReader` that actually respects the `since` argument it's called with** — a stub that ignores
    `since` would pass this test while the real merge still regresses on-device, so assert the VM
    passes `clearWatermarkMillis()` through, not just that the end state is empty; merge is time-sorted
    desc. Run `test`.

## Dependencies

No new libraries — all platform APIs (`Thread.UncaughtExceptionHandler`, `ActivityManager`,
`ApplicationExitInfo`, `FileProvider`) plus existing DataStore-free file I/O. One manifest-adjacent
change: a `files-path` entry in `res/xml/file_paths.xml` (Layer 1).

## Open questions

*(Recommendations given — none block starting; the request was for a complete plan.)*

1. **Viewer surface** — full-screen nav destination (**recommended**, matches `RecentlyAddedScreen`;
   traces need room) vs. a nested sheet off `SettingsSheet`. Plan assumes the nav destination.
2. **Include `ApplicationExitInfo` (ANR/native) now** (**recommended** — it's the only thing that
   closes the *ANR* half of the Phase 6 bullet, and it's cheap/read-only) vs. crashes-only first,
   ANR later. Plan assumes included.
3. **Retention** — newest **20** files (**recommended**). Add a total-bytes cap too, or is count
   enough? Plan assumes count-only.
4. **Diagnostics row icon** — reuse `YattaIcons.Info`, or vendor a new `ph_bug` / `ph_warning` glyph
   per `YattaIcons`' documented "add an icon" procedure (minor; a bug glyph reads clearer).

## Verification

- `.\gradlew.bat assembleDebug` succeeds after each layer; `.\gradlew.bat ktlintFormat` then
  `.\gradlew.bat ktlintCheck` clean; `.\gradlew.bat test` passes.
- **Manual (debug build):** trigger a deliberate crash (a temporary debug-only throw, or an adb
  `am` broadcast wired only in debug). Confirm: (a) the OS crash dialog still appears (chaining works),
  (b) a `crash-*.txt` appears under `filesDir/crash-logs/`, (c) on relaunch the Diagnostics viewer
  lists it, (d) expanding shows the full trace, (e) Share opens the chooser, (f) "Clear caches" in
  settings does **not** delete it, (g) Clear-all empties the list.
- **Manual (ANR/native):** block the main thread ~10s to force an ANR; after the process is killed and
  relaunched, confirm the ANR appears in the viewer via `ApplicationExitInfo` (with its trace), **then**
  hit Clear-all and relaunch again — confirm the same ANR does **not** reappear (the watermark filter
  holds against real OS-retained history, not just a mocked unit test).
- **Release sanity:** confirm an obfuscated release trace, once shared, deobfuscates with `retrace`
  against that version's `mapping.txt` (versionName/Code in the header identify the right artifact).
