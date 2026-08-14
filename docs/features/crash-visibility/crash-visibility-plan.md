---
type: plan
feature: crash-visibility
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/crash-visibility
---

# Crash Visibility - Plan

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] Amend the plan to cover user-initiated bug reports rather than a second store/viewer (#41)
- [x] Uncaught-exception handler writing a local crash record
- [x] Crash/ANR log viewer surface
- [x] Share/export path for a record
- [x] Settings entry point (Diagnostics)
- [x] User-initiated report capture: title/description over an auto-captured context block + best-effort log tail
- [x] Report entry points: reader `PageActionsSheet` and the Diagnostics screen
- [ ] Two report exits: Share, and a pre-filled GitHub `issues/new` `ACTION_VIEW`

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

**Amended for #41.** [[bug-tracking-plan]] Decision 2 decided that a user-initiated bug report is
the *same store, same header, same viewer, same share path* as a crash record — a second record
type plus two entry points, not a second feature. Built standalone it would mean two stores, two
viewers, and two share paths. This amendment folds bug-tracking's **Tier 1** (report sheet: title +
description over an auto-captured context block, two exits — Share or a pre-filled GitHub
`issues/new`) into this plan's Layer 6, reusing `CrashLogStore`, the device/build header, the
Diagnostics viewer, and the existing `FileProvider` share pipeline verbatim. Tier 2 (direct POST via
a PAT) stays deferred per that decision — nothing here reverses this plan's no-network posture.
**"Tier 1" below always means bug-tracking's report-sheet tier**, not a phase of this plan's own
build — the task board intentionally dropped the leftover "Tier 1" label from the crash-handler line
to avoid the two meanings colliding.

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
- Device/build metadata captured **once at healthy startup** (versionName/Code, build type, git SHA,
  model, manufacturer, Android release + SDK, abi) and stamped into every report header — so a shared
  report can be matched to the right release's `mapping.txt` for offline `retrace`, and a report from
  a local/debug build still identifies itself instead of reading `dev (1000)`.
- **A user-initiated report sheet** (bug-tracking Tier 1): two fields (title, description) over an
  auto-captured, read-only context block. Reachable two ways — a new **Report a problem** row in the
  reader's `PageActionsSheet` (captures a live snapshot: comic/series label, reading mode, page
  index/count, reading direction, window width size class, the active `PageFilterSpec`) and a
  **Report a problem** action on the Diagnostics screen (no reader open, so no context block). Both
  routes go through the same sheet and the same `CrashLogStore.writeReport(...)` call.
- **The report is persisted into the same ring buffer** as crash/ANR records (`report-*.txt`
  alongside `crash-*.txt`), so it appears in the merged, time-sorted Diagnostics list, is expandable,
  shareable, and deletable the same way, and counts toward the same retention trim and Clear-all.
- **A best-effort log tail**: the last ~200 lines of this process's own logcat output
  (`ProcessBuilder("logcat", "-d", "-t", "200", "--pid", <own pid>)` — no `READ_LOGS` permission
  needed for a regular app's own-UID entries), appended to the persisted report and to its Share
  text. Never included in the GitHub URL (see below); on any failure the block is silently omitted,
  never blocks or fails the report.
- **Two exits**, per #41's spec: **Share** (existing `FileProvider` pipeline, same as a crash entry)
  of the full report including the log tail; and an **`ACTION_VIEW`** to a pre-filled
  `https://github.com/jishimwe/Yatta/issues/new?title=…&body=…&labels=bug` — title, description, and
  the context block only, **never the log tail** (new-issue URLs cap around ~8 KB; long logs go via
  Share, never in the URL — already known per #41 and bug-tracking-plan's Tier 1 spec). Label is a
  single hardcoded `bug` (Open questions), not a picker — `labels=` silently drops labels that don't
  exist, and `bug` is confirmed to exist on the repo.

**Excluded:**
- Any network reporter / Crashlytics / Sentry / automatic upload (offline-personal by design).
- In-app symbolication/deobfuscation. Release traces are R8-obfuscated; the workflow is **Share →
  offline `retrace` against that version's `mapping.txt`** (already a CI artifact — `release.yml`).
- Native minidump capture beyond what `ApplicationExitInfo` surfaces.
- A push-style "you crashed last time — send report?" dialog on next launch. The viewer is pull-only.
  (An optional "N new events" badge on the Diagnostics row is noted under Open questions, not built.)
- **Tier 2** (direct POST to the Issues API with a PAT entered in settings) — deferred per
  bug-tracking-plan Decision 2. It reverses this plan's own "no network reporter … offline-personal
  by design" line above, so it needs its own conscious amendment, not a side effect of this one.
- **Tier 3** (screenshot attach via `PixelCopy`) — deferred per the same decision; the reader's
  telephoto tiles over accelerated surfaces make this its own spike.
- **A label picker.** The `ACTION_VIEW` URL always carries `labels=bug`; there is no in-sheet
  Bug/Question/Polish selector. The user can still change labels on the GitHub form itself before
  submitting — this only sets the default.
- **A "you crashed last time" prompt tying the report sheet to a specific crash entry.** The report
  sheet is a general-purpose "something's wrong, right now" tool; it does not pre-fill from or link
  to a specific `CrashLogEntry`. (Sharing a specific crash entry already works today via its own
  per-entry Share, Layer 4.)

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

**Why `writeReport` reuses `CrashLogStore` rather than a parallel `ReportStore`.** This is the whole
point of #41's amendment (Decision 2 above): one ring buffer, one retention trim, one Clear-all, one
viewer, one Share pipeline. The only new surface is a second filename prefix (`report-*.txt` beside
`crash-*.txt`) so `list()`'s directory scan and the `RETENTION` trim treat both as one population —
getting this wrong (e.g. a report subdirectory, or a second `RETENTION` counter) would silently
reintroduce the two-stores problem Decision 2 exists to avoid.

**Why the report's own write path does not inherit `writeCrash`'s allocation-light/synchronous
discipline.** That discipline (Approach, above) exists because the crash handler runs in a *dying*
process where allocations and binder calls can themselves fail. A report is composed from a live,
healthy UI on a coroutine — ordinary `IoDispatcher` suspend code, same as `PageThumbnailStore` or
`CbzMetadataWriter`. Only the on-disk *format* (plain text, same header) needs to match; the
*write-path constraints* don't transfer, and forcing them onto `writeReport` would just make normal
UI code harder to write for no safety benefit.

**Why the log tail is a separate best-effort component (`LogTailReader`), not folded into
`CrashLogStore`.** Shelling out to `logcat` is the one piece of this amendment with real device risk
— OEM logging restrictions vary, and it has no analogue anywhere else in the codebase to pattern-match
against. Isolating it behind its own small, injectable seam (task 17) means a device that blocks it
degrades to "report has no log tail," never to "report fails to persist." `CrashLogStore.writeReport`
takes the tail as an already-resolved nullable string, not a reader it invokes itself — the read
happens in the ViewModel, off the main thread, before the write.

**Why the report's context block excludes app version.** #41's spec lists "app version" as part of
the auto-captured context block, but the shared device/build header (already written by every crash
and every report, task 3) already carries `versionName`/`versionCode`/`buildType`/`gitSha`. Repeating
it in the context block would duplicate the one field every report already has for free; the header
already satisfies that part of #41's spec.

**Why two entry points, not one.** A report opened from the reader (`PageActionsSheet`) can capture a
live, rich context snapshot — that's the whole "context capture is the win" argument in
bug-tracking-plan. A report opened from Diagnostics (no comic open) cannot, and forcing every report
through the reader would make "the app itself won't open" or "I can't find a comic in the library"
unreportable from the sheet. Both routes open the identical sheet/ViewModel with `context: ReportContext?`
either populated or `null` — no second sheet, no second ViewModel.

**Why the context snapshot is captured at the call site, not read live by the sheet.** `ReportContext`
is built once, from `ReaderUiState.Loaded` + `currentWindowAdaptiveInfo()`, at the moment the **Report
a problem** row is tapped in `PageActionsSheet` (task 20) — a plain data class passed into the sheet's
assisted-injected ViewModel, the same shape as `ComicSheetViewModel`'s assisted injection
([[unified-modals-design]] established this pattern). A report describing "what I was looking at
when I noticed the bug" should freeze that moment, not keep tracking the reader underneath a sheet the
user is actively typing into.

**Why the `ACTION_VIEW` body omits the log tail (mandatory, not a preference).** GitHub's `issues/new`
query-string URL is capped around 8192 characters (over it, GitHub returns `414 URI Too Long`); ~200
log lines can exceed that alone. Silently truncating a log tail into the URL would hand back a
corrupted, hard-to-notice partial capture. Excluding it entirely from the URL and keeping the
**Share** exit as the only path for the full report (including the tail) is #41's own explicit
constraint, not a shortcut taken here. Excluding the tail is **necessary but not sufficient**: `title`
and `description` are user-typed and unbounded, and percent-encoding a newline costs 3 characters
(`%0A`), so a long description can still blow the ceiling on its own. Task 18 therefore builds the
full URL first and checks its length before emitting the `OpenGithub` event; over budget, the sheet
falls back to prompting **Share** instead of handing back a browser 414 with no in-app signal.

**Why `URLEncoder`, not `Uri.Builder`, for the query string (task 18).** Two independent reasons.
First, this repo runs `unitTests.isReturnDefaultValues = true` (`app/build.gradle.kts`), so the
mockable `android.jar` used by plain JUnit5 tests returns `null` from `android.net.Uri` methods —
`Uri.Builder().appendQueryParameter(...)` NPEs inside `ReportProblemViewModelTest` (task 23), which
runs as a plain JVM test, not Robolectric. Second, `URLEncoder.encode(value, StandardCharsets.UTF_8)`
(the `(String, Charset)` overload, available since API 33 — safe at min SDK 34, and avoids the
deprecation warning on the older `(String, String)` form) must be applied **per query-string value**
and the results concatenated into the URL template — encoding the whole assembled URL string instead
would percent-escape the `https://` and `?`/`&`/`=` delimiters themselves and produce a dead intent.
One more thing worth writing down so nobody "fixes" it later: `URLEncoder` emits `+` for a space
(`application/x-www-form-urlencoded` semantics), not `%20` — that is correct here, because GitHub
parses this as a form-style query string and decodes `+` back to space the same way. It would stop
being correct the moment a value moved into a URL *path* segment instead of the query string, which
this design never does.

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
   `LowMemory`, `ExcessiveResource`, `UserReport` — the last added for #41, task 16),
   `filePath: String?` (null for ExitInfo-sourced entries, which have no shareable file — see task 5),
   and `fullText: String?` — the expanded-row trace. File-backed
   entries leave this `null` and the viewer loads it lazily via `CrashLogStore.read(id)` on expand;
   ExitInfo-sourced entries have no file to re-read from, so `AppExitReader` populates `fullText`
   directly at mapping time (task 4).
3. `data/crash/CrashLogStore.kt` — **pure JVM**, no `Context` in the constructor, mirroring
   `PageExtractionCache`'s split (class takes plain data; a Hilt `@Provides` resolves the platform
   bits) so it stays unit-testable against a `@TempDir` the same way `PageExtractionCacheTest` is:
   - `class CrashLogStore(private val crashDir: File, private val deviceInfo: String, private val clock: () -> Long = System::currentTimeMillis)`.
     `init { crashDir.mkdirs() }`.
   - Every written file (crash or report, task 16) shares **one line-oriented header** the store both
     writes and parses in a single pass: `Kind:` / `Title:` / `Subtitle:` / `Timestamp:` / `Device:`,
     then a `---` separator, then the free-form body (stack trace for a crash; the report sections for
     task 16). `list()` reads only the header lines; the body is loaded lazily via `read(id)` on expand
     — this is what makes "parsed the same way" in task 16 literally true instead of two hand-rolled
     parsers.
   - `writeCrash(thread: Thread, throwable: Throwable)` — **synchronous, allocation-light**: builds that
     header (`Kind: UncaughtException`, `Title:`/`Subtitle:` from the exception's class/message,
     `clock()` timestamp, `deviceInfo`) + `throwable.stackTraceToString()` as the body (includes the
     causal chain), writes `crash-${clock()}.txt`, then calls the private `trim()` below. May throw
     (disk full, etc.) — it does **not** catch its own errors; `buildCrashHandler` owns the single
     try/catch around this call (see Approach).
   - `private fun trim()` — trims the directory to the newest `RETENTION` (20) by last-modified,
     scanning the shared predicate below. Extracted as its own function (not inlined at the end of
     `writeCrash`) specifically so `writeReport` (task 16) can call the identical trim after its own
     write — see Approach's "why `writeReport` reuses `CrashLogStore`" for why a second trim path would
     silently reopen the two-stores problem.
   - All directory-scanning methods (`list()`, `trim()`, `sizeBytes()`, `deleteAll()`) share one
     predicate — `crashDir.listFiles { f -> f.name.startsWith("crash-") && f.name.endsWith(".txt") }`
     — so the marker file below is never mistaken for a report: never listed in the viewer, never
     counted toward `RETENTION` or `sizeBytes()`, never evicted by the ring-buffer trim. (Mirrors
     `PageExtractionCache.entries()` filtering out `.tmp` files.) Task 16 broadens this exact predicate
     to also match `report-*.txt` — `trim()`/`list()`/`sizeBytes()`/`deleteAll()` all pick up both
     prefixes automatically from that one change; nothing else in this task needs to change.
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
     resolving `File(context.filesDir, "crash-logs")` and capturing the `DeviceInfo` string once here:
     `Build.MODEL`, `MANUFACTURER`, `VERSION.RELEASE`/`SDK_INT`, `SUPPORTED_ABIS[0]`, plus
     `BuildConfig.VERSION_NAME`/`VERSION_CODE`/`BUILD_TYPE`/`GIT_SHA` — all four are compile-time
     constants as of `settings-about-plan` enabling `buildConfig = true` (see
     [[settings-about-design]]), so **no `PackageManager` call is needed at all**; `Context` is used
     only to resolve `filesDir`. This is the only place `Context` touches the crash-store code path.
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
     text. `getTraceInputStream()` can also return `null` for **either** reason (the platform contract
     only says a trace is "typically" available — a process killed early may have none), so both
     branches null-guard it and fall back to `getDescription()`, not just the native one.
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
   `...Content` split + `@Preview` with fixtures. Keep each file < 300 lines. Per-entry Share goes
   through a new small `shareDiagnosticFile(context: Context, file: File)` helper (`type =
   "text/plain"`, `ACTION_SEND` + `FileProvider`, mirroring `ComicSheetActions.kt`'s existing
   `ACTION_SEND`/`ACTION_VIEW` blocks) — written once here and reused verbatim by
   `ReportProblemSheet`'s Share action (task 18/19), rather than each sheet growing its own
   near-duplicate `ACTION_SEND` block the way `PageActionHandoff.kt` (hardcodes `type = "image/*"`,
   wrong for a text report) and `ComicSheetActions.kt` already have.
9. Wire the entry point: add a **Diagnostics row to the existing About group** in
   `SettingsSheetContent` — **not a fifth section**. `SettingsSheetContentTest.kt` hard-asserts
   `showsAllFourSectionGroups()` / `titleLanguageIsARowUnderReadingNotASectionOfItsOwn()` count exactly
   four section headings (Storage/Reading/Appearance/About); a new `SheetGroupLabel` would break that
   assertion the same way an extra section broke it before, and both tests need updating regardless
   (rename/extend them to account for the new row). This mirrors exactly how `settings-about-plan`
   added its own Licenses row to About rather than inventing a fifth section — same precedent, same
   reason.
   Emits a new `SettingsEvent.OpenCrashLogs`. `SettingsEvent` is a sealed interface and
   `SettingsViewModel.onEvent`'s `when` is a non-exhaustive-fails-to-compile statement (no `else`), so
   `onEvent` needs an explicit no-op branch for `OpenCrashLogs` — same as the precedent left at
   `SettingsViewModel.kt`'s `OpenLicenses -> Unit` branch, with the same comment
   (`// Intercepted by SettingsSheet before reaching here.`). **`SettingsSheet` itself intercepts and
   dismisses** (not `LibraryScreenContent`) — the shipped pattern per `settings-about-design.md`'s
   explicit decision ("`LibraryScreenContent` shouldn't need to know that opening Licenses implies
   closing the modal underneath it"): add `onOpenCrashLogs: () -> Unit` to `SettingsSheet`, intercept
   `OpenCrashLogs` there (dismiss, then invoke), thread the callback up through `LibraryScreenContent`
   → `LibraryScreen` → `YattaNavHost` unchanged. Row icon: reuse `YattaIcons.Info` or vendor a
   `ph_bug` glyph (Open questions) — `SheetInfoRow` (no forced leading icon, per the Licenses row) is
   the right row type if the icon question resolves toward "skip it"; `SheetAction` if not.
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

### Layer 6 — User reports: data layer (#41)
15. `model/ReportContext.kt` — plain data class, no Android/`Context` deps: `comicLabel: String?`
    (from `ReaderUiState.Loaded.seriesVolumeLabel`), `readingMode: String`, `pageIndex: Int`,
    `pageCount: Int`, `direction: String`, `windowWidthSizeClass: String`, `filterSpec: String` —
    `PageFilterSpec` is a `data class`, so its own `toString()` is reasonable (prints every named
    field, not a hash) and needs no bespoke formatter, **except** the overwhelmingly common
    `PageFilterSpec.None` case: format that one specifically as `"None"` rather than the ~130-char
    all-defaults `toString()`, both because it's pure noise in every report from an unfiltered comic
    and because it eats into the `ACTION_VIEW` URL's ~8 KB ceiling (task 18's length guard). Built
    at the reader composable layer (task 20), never constructed inside a ViewModel.
16. Extend `CrashLogStore` (task 3): `writeReport(title: String, description: String, context:
    ReportContext?, logTail: String?): File` — builds the **same shared header** task 3 defines
    (`Kind: UserReport`, `Title:` = the user's title, `Subtitle:` = the description's first line,
    `clock()` timestamp, `deviceInfo`), then a body of `description`, a `## Context` section only if
    `context != null`, and a `## Recent log lines` section only if `logTail != null`; writes
    `report-${clock()}.txt`, then calls the same private `trim()` task 3's `writeCrash` calls — this is
    what makes the ring buffer genuinely shared rather than only shared-on-paper (a report-only device
    that never crashes would otherwise never trim, see Approach). Runs on a live process from
    `IoDispatcher` — ordinary suspend I/O, **not** subject to `writeCrash`'s allocation-light/
    synchronous rules (see Approach). Broaden the one shared predicate from task 3
    (`startsWith("crash-")`) to `(startsWith("crash-") || startsWith("report-")) && endsWith(".txt")` —
    `trim()`, `list()`, `sizeBytes()`, and `deleteAll()` all pick this up automatically, since they
    already read the predicate rather than hardcoding a prefix (task 3). `list()` maps `report-*.txt`
    files to `CrashLogEntry(kind = UserReport, ...)` using the exact same header-line parser as crash
    entries — there is only one parser now (task 3's fix), not two.
17. `data/crash/LogTailReader.kt` (`@Singleton class`, constructor-injectable, no `Context` — reads
    `android.os.Process.myPid()` directly) — `suspend fun tail(lines: Int = 200): String?`, all wrapped
    in `runCatching { }.getOrNull()`, but **`runCatching` alone only guards against a throw, not a
    hang** — `Process` stdout is a bounded OS pipe, and this call sits directly ahead of both report
    exits (task 18), so a blocked read means Share/Open-on-GitHub silently never fire. The
    implementation must therefore: build with `ProcessBuilder("/system/bin/logcat", "-d", "-t",
    lines.toString(), "--pid", pid.toString()).redirectErrorStream(true)` (absolute path — a stripped
    `PATH` would otherwise silently fail to launch `"logcat"`; `redirectErrorStream` so stderr can't
    fill unread and deadlock the pipe), fully drain stdout, then `process.waitFor(2,
    TimeUnit.SECONDS)` — on a `false` (timeout) result, `process.destroyForcibly()` and return `null`.
    No manifest permission needed: a regular (non-privileged) app only sees logcat entries tagged to
    its own UID by default (no `READ_LOGS`), which is exactly the own-process tail wanted here, and
    `-t N` is applied *after* the pid filter so `N` lines means N lines from this process, not N raw
    buffer lines filtered down to near-nothing. Some OEM builds may still sandbox `exec`/
    `ProcessBuilder` entirely, which is why every failure mode — throw, timeout, or missing binary —
    degrades to `null` (Open questions — device verification pending). `assembleDebug`.

### Layer 7 — User reports: ViewModel + sheet UI + entry points (#41)
18. `ui/settings/ReportProblemViewModel.kt` — the *exact* shape `ComicSheetViewModel` uses (see
    [[unified-modals-design]]): `@HiltViewModel(assistedFactory = ReportProblemViewModel.Factory::class)`
    over an `@AssistedInject` constructor, with a nested `@AssistedFactory interface Factory { fun
    create(context: ReportContext?): ReportProblemViewModel }` — a bare `@HiltViewModel` over an
    `@AssistedInject` constructor fails Dagger validation; the assisted-factory form is mandatory, not
    a style choice. Consumed via `hiltViewModel<VM, VM.Factory>(viewModelStoreOwner = owner,
    creationCallback = …)`, `owner` from `rememberScopedViewModelStoreOwner(key = ...)` — that helper's
    `key` parameter is **non-null `Any`**, so it cannot be keyed on the nullable `ReportContext?`
    itself (breaks at the Diagnostics entry point, where `context = null`); key it on a
    `remember { Any() }` token instead, scoped to the sheet's own lifetime — the context is captured
    once at open time and never changes while the sheet is up (task 15/Approach), so it needs no
    richer key.
    `title`/`description` string state, `onEvent` for `TitleChanged`/`DescriptionChanged`/`Share`/
    `OpenGithub`. Both actions call `crashLogStore.writeReport(...)`, reading `logTailReader.tail()`
    first, off `IoDispatcher` — **memoize the written `File` reference, not its content**: the first
    action tapped writes `report-${clock()}.txt` and remembers that `File`; a second tap of the
    *other* action re-runs `writeReport` and **overwrites that same file** with the then-current
    title/description, rather than skipping the write. (Memoizing content instead would let a
    Share → notice a typo → fix it → Open-on-GitHub sequence hand GitHub the corrected text while the
    already-shared `report-*.txt` — still sitting in the Diagnostics list — silently keeps the stale
    one.) `Share` emits a one-shot event carrying the written `File` (reuses the existing crash-entry
    Share plumbing — same `FileProvider` authority, and the same `shareDiagnosticFile(context, file)`
    helper task 8 introduces, `type = "text/plain"` — not `PageActionHandoff`'s `sharePageFile`, which
    hardcodes `image/*`). `OpenGithub` emits a one-shot event carrying a `URLEncoder`-encoded
    `https://github.com/jishimwe/Yatta/issues/new?title=…&body=…&labels=bug` built from title +
    description + the context block **only** — never the log tail (Approach). Platform `Intent`s stay
    in the composable, not the VM. See Approach for the `URLEncoder`-vs-`Uri.Builder` reasoning and
    the URL length-guard/fallback-to-Share behavior.
19. `ui/settings/ReportProblemSheet.kt` + `ReportProblemSheetContent.kt` — task-panel-family sheet
    (Modal Grammar) with two `YattaField`s (title single-line, description `singleLine = false`) and a
    read-only rendering of the captured `ReportContext` when non-null, plus Share / Open on GitHub
    actions. Testable `...Content` split + `@Preview` fixtures (with and without a `ReportContext`).
    Externalise all new strings to `strings.xml`. Keep each file < 300 lines.
20. Wire both entry points:
    - Reader: `PageActionsSheet` itself cannot build a `ReportContext` — its parameters are flattened
      primitives (`pageIndex, pageCount, comicId, seriesVolumeLabel, comicKey, writer, year,
      thumbnailFile, onDismiss, onEvent, onOpenComicInfo, getPageFile, modifier, anchor`), with no
      `readingMode`/`direction`/`filterSpec` and no window info — those only coexist in
      `ReaderUiState.Loaded` at the `LoadedReader` composable in `ReaderScreenContent.kt` (where
      `windowWidthSizeClass` is already computed). So mirror `onOpenComicInfo` exactly: add
      `onReportProblem: (ModalAnchor?) -> Unit` to `PageActionsSheet`'s params, and build the
      `ReportContext` one level up, in `LoadedReader`, from `state: ReaderUiState.Loaded` +
      `currentWindowAdaptiveInfo()` — the same place task 15 already says it's built.
      Three concrete wiring steps this needs, all in the existing sealed-interface/registry pattern:
      (a) add a `ReportProblem` case to the `PageAction` sealed interface in `GestureDecisions.kt`;
      (b) add it to the `pageActions(comicId)` list-builder in the same file; (c) `PageActionsSheet.kt`
      currently filters its tray to `SetAsCover || ComicInfo` — add `ReportProblem` to that filter, or
      the row silently renders nothing. Add the new **Report a problem** tray row in the same quiet-
      glyph language as the existing "Comic info…" row. **Context snapshot content:** use
      `state.currentPage`, not `PageActionsSheet`'s own `pageIndex` param — those two differ when the
      sheet was opened from the page grid on a different page than the one currently being read, and
      "what I was looking at when I noticed the bug" (Approach) means the latter. Reader sheet-opening
      itself mirrors the existing `showComicInfo`/`showDisplay`/`showFilters` plain-`remember`
      open-flag-plus-anchor pattern already in `ReaderScreenContent` (Approach, Layer 4 discussion
      above) — a new `showReportProblem` flag + anchor, not a new pattern.
    - Diagnostics: add a **Report a problem** action to `CrashLogScreen` (top bar or empty-state),
      opening the same sheet with `context = null`.
    `assembleDebug`.

### Layer 8 — User reports: tests (#41)
21. `CrashLogStoreTest` additions: `writeReport` produces a `report-*.txt` file whose text contains
    the device header, title, description, and (when supplied) the context and log-tail sections;
    that file is merged into `list()` with `kind = UserReport`; the ring-buffer trim spans both
    `crash-*.txt` and `report-*.txt` as one population — assert this **two ways**: a mixed population
    (write `RETENTION + 1` files alternating both prefixes, assert the oldest regardless of prefix is
    evicted) **and** `writeReport` called `RETENTION + 1` times alone with no `writeCrash` call at all
    (proves task 16's `trim()` call actually fires from the report path — this is the case that was
    silently unenforced before task 16 called the shared `trim()`).
22. `LogTailReaderTest`: inject a fake command runner (extract the `ProcessBuilder` call behind a small
    seam so the test never shells out for real) — asserts `tail()` returns the captured lines on
    success, `null` on a forced throw, and — the case task 17's timeout guard exists for — `null`
    (not a hang) when the fake process never completes, exercised with a short test-only timeout so
    the suite doesn't actually wait 2 seconds.
23. `ReportProblemViewModelTest` (Turbine): `Share` and `OpenGithub` each emit their one-shot event
    with the expected content; the GitHub URL is `URLEncoder`-encoded per value, excludes the log tail
    even when `logTailReader.tail()` returns a non-null value, and a deliberately oversized
    description falls back to a Share prompt instead of an `OpenGithub` event over the length guard
    (Approach); tapping `Share`, changing the title, then tapping `OpenGithub` writes to the **same**
    file path both times (task 18's memoize-the-path fix) and the file's final content reflects the
    *second* (corrected) title, not the first — proving a post-Share edit isn't silently lost.
    Run `test`.

## Dependencies

No new libraries — all platform APIs (`Thread.UncaughtExceptionHandler`, `ActivityManager`,
`ApplicationExitInfo`, `FileProvider`, `ProcessBuilder`, `java.net.URLEncoder`) plus existing
DataStore-free file I/O. One manifest-adjacent change: a `files-path` entry in
`res/xml/file_paths.xml` (Layer 1).

## Open questions

*(Recommendations given — none block starting; the request was for a complete plan.)*

1. **Viewer surface** — full-screen nav destination (**recommended**, matches `RecentlyAddedScreen`;
   traces need room) vs. a nested sheet off `SettingsSheet`. Plan assumes the nav destination.
2. **Include `ApplicationExitInfo` (ANR/native) now** (**recommended** — it's the only thing that
   closes the *ANR* half of the Phase 6 bullet, and it's cheap/read-only) vs. crashes-only first,
   ANR later. Plan assumes included.
3. **Retention** — newest **20** files (**recommended**), now spanning both crashes and reports.
   Add a total-bytes cap too, or is count enough? Plan assumes count-only.
4. **Diagnostics row icon** — reuse `YattaIcons.Info`, or vendor a new `ph_bug` / `ph_warning` glyph
   per `YattaIcons`' documented "add an icon" procedure (minor; a bug glyph reads clearer). The new
   **Report a problem** rows (task 20) reuse whichever glyph this resolves to.
5. **`logcat -d --pid=<self>` reliability (#41)** — no `READ_LOGS` permission is needed for a regular
   app's own-UID log entries on stock AOSP behavior since API 16, and this is a well-worn technique
   (e.g. ACRA's `LogCatCollector`), but some OEM ROMs sandbox `Runtime.exec`/`ProcessBuilder` further,
   and this repo has no device-tested precedent for it. **Recommended:** ship it as designed —
   best-effort, already degrading to a silently omitted section on failure — and confirm on the
   developer's own Tab S11 during Verification below rather than blocking the plan on it. If it proves
   unreliable there, the report still works with the log-tail section simply absent.
6. **Default label** — a single hardcoded `bug` on the `ACTION_VIEW` URL (**recommended** — simplest,
   matches Tier 1's "small" sizing in bug-tracking-plan, and the user can still change it on GitHub's
   own form) vs. an in-sheet Bug/Question/Polish picker. Plan assumes hardcoded.
7. **Report entry points** — both the reader's `PageActionsSheet` and the Diagnostics screen
   (**recommended** — covers a live in-context report and a cold no-comic-open one) vs. only one.
   Plan assumes both. Note this consciously exceeds bug-tracking-plan's own "~a day" sizing for
   Tier 1, which pictured one entry point — that estimate should not be read as still binding once
   this question is decided in favor of both.

## Verification

- `.\gradlew.bat assembleDebug` succeeds after each layer; `.\gradlew.bat ktlintFormat` then
  `.\gradlew.bat ktlintCheck` clean; `.\gradlew.bat test` passes.
- **Roborazzi goldens are expected to go red, budget for it.** Task 9's Diagnostics row changes three
  already-committed goldens (`SettingsSheetGoldenTest.phone`, `.tabletLandscape`,
  `SettingsSheetContentPreview`), and `generateComposePreviewRobolectricTests` auto-generates a new
  golden from every `@Preview` tasks 8 and 19 add — so `verifyRoborazzi` stays red locally and in CI
  until a human dispatches `record-goldens.yml` (by design — CLAUDE.md documents this as the standing
  process for every visual change, not a defect). Per `settings-about-design.md`'s design decision,
  carried forward here: **every** `@Preview`/golden that renders the device/build header (git SHA,
  version, timestamp) must use fixed literal fixture values, never the real `BuildConfig`/`clock()`
  values — those change on every commit, and a golden built from real values passes today and flakes
  on the *next* commit, invisible to a local `test` run.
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
- **Manual (report, reader entry point):** open a comic, long-press → Comic actions → **Report a
  problem**; confirm the context block shows the right comic/series label, reading mode, page index,
  direction, window size class, and filter spec. Fill title/description. Tap **Share** — confirm the
  chooser opens with a `report-*.txt` containing the header, title/description, context block, and a
  log-tail section. Tap **Open on GitHub** on a *different* report — confirm the browser opens
  `issues/new` pre-filled with title, description, and the context block, the `bug` label pre-selected,
  and **no** log-tail content in the URL/body.
- **Manual (report, Diagnostics entry point):** Settings → Diagnostics → **Report a problem** with no
  comic open; confirm both exits work with the context section simply absent from the report.
- **Manual (merged store):** confirm a persisted report appears in the Diagnostics list alongside
  crash/ANR entries, correctly time-sorted, expandable, individually shareable/deletable, and that
  Clear-all removes it the same way it removes a crash record.
- **Manual (log tail, device-dependent — Open question 5):** confirm the Share'd report's log-tail
  section contains real recent log lines on the developer's Tab S11; if the device blocks it, confirm
  the report still writes and shares successfully with that section omitted.
