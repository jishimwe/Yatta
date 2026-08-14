---
type: design
feature: crash-visibility
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/crash-visibility
---

# Crash Visibility - Design

## Overview

Yatta had no `Thread.UncaughtExceptionHandler` and no ANR/native-crash visibility — a field crash
left no trace beyond the OS "app stopped" dialog. This closes that gap the offline, no-SDK way: a
synchronous crash ring-buffer (`CrashLogStore`, plain JVM, one file per event in
`filesDir/crash-logs/`) written by a handler installed in `YattaApplication.onCreate()`, merged with
`ApplicationExitInfo` history (`AppExitReader`, ANR/native-crash/low-memory/excessive-resource) into
a full-screen Diagnostics viewer reachable from a new row in the existing Settings sheet's About
group. Every crash/ANR/native/low-memory event is expandable to its full trace, individually
shareable (file-backed entries only), and clearable as one ring buffer.

Layers 6–8 (#41's Tier 1) fold a user-initiated bug-report sheet into the same store rather than
building a second one: a report sheet (title/description over an auto-captured, read-only context
block) reachable from the reader's `PageActionsSheet` (a live context snapshot) and from the
Diagnostics screen (no context), with two exits — Share (the full report, including a best-effort
log tail) and a pre-filled GitHub `issues/new` `ACTION_VIEW` (context only, never the log tail).

## What was built

- `app/src/main/res/xml/file_paths.xml`: a `files-path` entry (`crash_logs` → `crash-logs/`) so a
  crash record can be handed to the share sheet via the existing `${packageName}.fileprovider`.
- `model/CrashLogEntry.kt`: `CrashLogKind` enum (`UncaughtException`/`Anr`/`NativeCrash`/
  `LowMemory`/`ExcessiveResource`/`UserReport` — the last reserved for Layer 6+) and the
  `CrashLogEntry` display model.
- `data/crash/CrashLogStore.kt`: pure-JVM ring buffer. `writeCrash` is synchronous and
  allocation-light; `buildCrashHandler` is the testable seam (`AtomicBoolean` guard, one
  `try/catch(Throwable)`, unconditional delegation to `previous`); `list`/`read`/`delete`/
  `sizeBytes`/`deleteAll`/`clearWatermarkMillis` round out the store. Retention is `RETENTION = 20`.
- `data/crash/AppExitReader.kt`: reads `ActivityManager.getHistoricalProcessExitReasons`, filtered to
  ANR/native-crash/low-memory/excessive-resource (never `REASON_CRASH`, which the handler above
  already covers) via the pure top-level `selectExitEntries`/`ApplicationExitInfo.toCrashLogEntry`.
- `di/CrashModule.kt`: `@Provides` for `CrashLogStore` — resolves `filesDir` and builds the one-line
  device/build string (`Build.*` + `BuildConfig.VERSION_NAME`/`VERSION_CODE`/`BUILD_TYPE`/`GIT_SHA`)
  once here, outside the crash-handler hot path.
- `YattaApplication.kt`: `onCreate()` override installing
  `crashLogStore.buildCrashHandler(Thread.getDefaultUncaughtExceptionHandler())`.
- `ui/settings/CrashLogViewModel.kt`: merges `CrashLogStore.list()` + `AppExitReader.recentEvents(since
  = clearWatermarkMillis())`, time-sorted desc; `onEvent` for `Delete`/`ClearAll`/`Share`/`Expand`.
- `ui/settings/CrashLogScreen.kt` / `CrashLogScreenContent.kt`: the viewer — expandable rows (title +
  relative time + kind chip, monospace scrollable trace on expand), per-entry Share/Delete (file-backed
  only), a Clear-all circle, an `EmptyState`. `shareDiagnosticFile` (task 8) is the one
  `ACTION_SEND`/`FileProvider` helper this layer introduces, ready for Layer 7's report sheet to reuse.
- `ui/settings/SettingsViewModel.kt`, `SettingsSheetContent.kt`, `SettingsSheet.kt`: a Diagnostics row
  under the existing About group (`SettingsEvent.OpenCrashLogs`, intercepted by `SettingsSheet` the
  same way as `OpenLicenses`).
- `ui/navigation/YattaNavHost.kt`, `ui/library/LibraryScreen.kt`, `LibraryScreenContent.kt`: the
  `Routes.CRASH_LOGS = "settings/crash-logs"` destination and the `onOpenCrashLogs` callback threaded
  the same way `onOpenLicenses` already is.
- `app/src/main/res/values/strings.xml`: all new user-facing strings.
- Tests: `data/crash/CrashLogStoreTest.kt` (write/list/read/trim/deleteAll/watermark +
  `buildCrashHandler` chaining, including a forced write failure), `data/crash/AppExitReaderTest.kt`
  (the ANR-vs-native trace-format distinction, reason filtering, watermark filtering),
  `ui/settings/CrashLogViewModelTest.kt` (Loading→Loaded, time-sorted merge, ClearAll threading the
  watermark through to a `since`-respecting fake, Delete/Share/Expand). 24 new tests, all green.
  `SettingsSheetContentTest.kt` gained `tappingDiagnosticsEmitsOpenCrashLogs`, mirroring the existing
  Licenses-row test.

### Layers 6–8 — user-initiated reports (#41)

- `model/ReportContext.kt`: a plain data class (no Android deps) capturing "what I was looking at
  when I noticed the bug" — comic label, reading mode, page index/count, direction, window width
  size class, filter spec — plus `toReportSection()`, the one formatter both the persisted report
  and the GitHub URL builder share.
- `model/PageFilterSpec.kt`: `toReportString()` — `PageFilterSpec.toString()`, except `None`
  (formatted as `"None"` rather than its own ~130-char all-defaults `toString()`).
- `data/crash/CrashLogStore.kt`: `writeReport(title, description, context, logTail, file =
  null)` — the same shared header/body convention `writeCrash` uses, an optional `file` param that
  lets a second exit overwrite the first exit's report instead of writing a second one, and a call
  into the same private `trim()`. The diagnostic-file predicate broadened from `crash-*.txt` only to
  `(crash-|report-)*.txt`, so `list()`/`trim()`/`sizeBytes()`/`deleteAll()` all pick up the report
  population automatically.
- `data/crash/LogTailReader.kt`: a best-effort, timeout-guarded tail of this process's own recent
  logcat output. Its process-launch seam is on an `internal`, non-`@Inject` primary constructor,
  with the real `@Inject constructor()` a zero-arg secondary constructor delegating to it — Dagger
  does not honor Kotlin default parameter values on an `@Inject` constructor, so a defaulted seam
  parameter there would fail the graph rather than degrade quietly.
- `ui/settings/ReportProblemViewModel.kt` (`@HiltViewModel(assistedFactory = ...)`, assisted on
  `ReportContext?`, the same shape `ComicSheetViewModel` uses): title/description state, `Share`/
  `OpenGithub` events, both writing through `CrashLogStore.writeReport` with the written `File`
  memoized by path (not content) so a second exit overwrites rather than duplicates. `OpenGithub`
  builds a `URLEncoder`-encoded `issues/new` URL from title + description + the context block
  (never the log tail) and falls back to the `Share` path when that URL is over a safety-margin
  length guard.
- `ui/settings/ReportProblemSheet.kt` / `ReportProblemSheetContent.kt`: a task-panel-family sheet
  (`YattaActionSheet`) with two `YattaField`s, a read-only context block when non-null, and Share /
  Open-on-GitHub actions — neither dismisses the sheet, so a Share → fix a typo → Open-on-GitHub
  sequence stays on one sheet. The ViewModel is scoped to a fresh `remember { Any() }` token via
  `rememberScopedViewModelStoreOwner`, not to `context` itself (which is nullable).
- Two entry points wired: `ui/reader/GestureDecisions.kt` gained `PageAction.ReportProblem`
  (unconditional, unlike `ComicInfo` — a `ReportContext` needs only `ReaderUiState.Loaded`, not a
  library record); `ui/reader/PageActionsSheet.kt` gained an `onReportProblem` callback and tray
  row; `ui/reader/ReaderScreenContent.kt`'s `LoadedReader` builds the `ReportContext` from
  `state.currentPage` (not the sheet's own `pageIndex` param) at the moment the row is tapped, and
  joins `showReportProblem` to the existing chrome-auto-hide-suppression and
  `PredictiveBackHandler`-disable lists. `ui/settings/CrashLogScreen.kt` / `CrashLogScreenContent.kt`
  gained a **Report a problem** floating-glass circle opening the same sheet with `context = null`.
- Tests: `data/crash/CrashLogStoreTest.kt` gained six `writeReport` cases (header/body content,
  section omission when `context`/`logTail` are both null, the `list()` merge, path-reuse
  overwriting, and the shared-trim proof two ways — a mixed crash/report population, and a
  report-only population that never calls `writeCrash` at all). `data/crash/LogTailReaderTest.kt`
  (3 tests: success, a forced throw, and a `waitFor` timeout that destroys the process and returns
  `null` — exercised with a short test-only timeout, never the real 2s default).
  `ui/settings/ReportProblemViewModelTest.kt` (5 tests: Share emits its file, OpenGithub emits a
  `URLEncoder`-encoded URL, the URL never carries the log tail even when one is available, an
  oversized description falls back to Share, and a Share→retitle→OpenGithub sequence writes the
  *same* file with the corrected title). 14 new tests, all green (822 total).

## Design decisions

- **Merge helper lives in `CrashLogViewModel`, not a standalone domain function** (task 5). The plan
  left this as an implementation choice ("in the ViewModel or a small domain function"); it has
  exactly one caller, so a separate file would be indirection with no test-isolation benefit — the
  ViewModel test already exercises the merge/sort/watermark behavior directly.
- **`trim()` sorts by the header's own `Timestamp:` field, not `File.lastModified()`.** The plan's
  text says "trims the directory to the newest `RETENTION` (20) by last-modified", but OS mtime
  resolution/skew makes "newest" ambiguous for events written in quick succession — exactly the shape
  of a real crash burst, and exactly what task 11's own retention test needs to be deterministic
  rather than flaky. Parsing each file's header during `trim()` ties "newest" to the same clock value
  every other part of the store already treats as ground truth (`list()`'s `timestampMillis`, the
  watermark comparison), at the cost of one extra `readText()` per file in a directory capped at 20.
- **Diagnostics row icon: no new glyph vendored.** The plan's Open Question 4 offered two paths;
  `SheetInfoRow` — the same component the existing Licenses row uses — deliberately has no
  leading-icon slot ("every row in a group built from this component must align on the same left
  edge"), so the Diagnostics row matches it exactly rather than being the one row in About with an
  icon nothing else has.
- **Clear-all has no confirm step**, unlike Settings' cover-thumbnail clear (which gates behind a
  confirm strip because it's expensive to rebuild). Crash/ANR records are low-stakes personal debug
  data with no rebuild cost, so a direct action matches `ClearPageCache`'s un-gated precedent rather
  than `ClearCoverThumbnails`'s gated one.
- **Lazy full-trace loading is state, not a side-channel read.** `CrashLogEvent.Expand(id)` patches a
  `Map<id, String>` (`loadedFullText`) that's `combine`d into the merge output, rather than the
  composable calling a suspend function on the ViewModel directly — keeps the "state flows down,
  events flow up" rule intact for a value that only a few rows ever need.
- **Preview fixture timestamps are `System.currentTimeMillis() - offset`, computed at render time,
  not a fixed literal epoch.** `settings-about-design`'s golden-stability rule (never bake real
  `BuildConfig`/`clock()` values into a golden) generalizes here to relative-time strings for a
  different reason: a *literal* epoch would make the rendered "N hours ago" text drift with calendar
  time and churn the auto-generated Roborazzi golden on every future re-record, while an *offset*
  computed fresh on each render reads identically whenever CI records or verifies it.
- **`CrashLogEntry.title`/`subtitle` for `ApplicationExitInfo`-sourced entries are hardcoded English**
  ("ANR", "Native crash", …), not `stringResource`. These are technical/debug labels in the data
  layer, the same category as `mimeTypeForComicFormat`'s `"PDF"` — the Diagnostics screen separately
  renders a translated kind chip alongside the (English) title.
- **`writeCrash` prefixes the body with the crashing thread's name** (`Thread: ${thread.name}`). The
  plan's task 3 didn't call this out explicitly but the handler signature already carries `thread`
  and a crash report with no indication of which thread died is a real gap in a "rich, human-readable
  crash report" (Approach's own framing) — a one-line addition with no cost to the allocation-light
  discipline.
- **`writeReport` takes an optional `file: File?` param rather than always minting a fresh
  `report-<clock()>.txt`.** Task 18's memoize-by-path requirement ("a second tap of the *other*
  action re-runs `writeReport` and overwrites that same file") can't be satisfied by relying on two
  calls landing on the same `clock()` millisecond — a realistic Share → notice a typo → fix it →
  Open-on-GitHub sequence spans real wall-clock time. The ViewModel passes back the `File` it
  remembered from the first write; the store overwrites that exact path on the second call instead
  of generating a new name. This is a one-parameter addition to task 16's literal signature, not a
  deviation from its intent.
- **`LogTailReader`'s process-launch seam lives on an `internal`, non-`@Inject` primary
  constructor**, with the real `@Inject constructor()` (zero args) a secondary constructor
  delegating to it. Dagger's annotation processor does not understand Kotlin default parameter
  values on an `@Inject`-annotated constructor — it would treat a defaulted seam parameter there as
  an unsatisfiable binding and fail the graph, not fall back to the default. This mirrors
  `CrashLogStore`'s own "plain class + `@Provides`" split in spirit (a real seam for tests, kept out
  of Dagger's view) but via a different mechanism, since `LogTailReader` needs no `Context` and a
  `@Provides` method would be pure boilerplate for a zero-arg real constructor.
- **The report's context block uses plain enum `.name`/`WindowWidthSizeClass.toString()` values**
  (`"Single"`, `"Ltr"`, `"EXPANDED"`), not `stringResource`-translated labels, for the same reason
  `AppExitReader`'s `titleFor(kind)` does (Design decisions, above): this is a technical debug
  context block read by whoever triages the report, not end-user UI copy. The sheet's own read-only
  rendering (`ReportProblemSheetContent`) labels each row with a translated `stringResource`, but the
  *value* stays the raw technical token both there and in the persisted/shared report.
- **The "Report a problem" tray row (`PageActionsSheet`) and the Diagnostics-screen entry point both
  reuse `YattaIcons.Info`, no new glyph vendored.** Open Question 4 left this open; per Layers 1-5's
  own precedent (no icon for the Diagnostics *row*, since `SheetInfoRow` has no icon slot), the
  bar for vendoring a `ph_bug` glyph is "a role no existing icon can honestly stand in for" — `Info`
  ("something worth flagging") reads acceptably for both new surfaces, so nothing new was added.
- **Neither Share nor Open-on-GitHub dismisses `ReportProblemSheet`.** Task 23's own test scenario
  (Share, then edit the title, then Open on GitHub) implies the sheet must survive a Share tap, so
  this was a description-driven inference rather than an explicit plan instruction — flagged here in
  case it reads as a missed dismiss-after-action call rather than a deliberate one.

## Known gaps

- **#56 — `lintDebug`/`compileDebugAndroidTestKotlin` fail to resolve dependencies.** A pre-existing
  conflict on `debugAndroidTestRuntimeClasspath` (`kotlinx-coroutines-core`/`-android`/`-bom` locked
  to 1.10.2 by consistent resolution, but `androidx.test:core:1.7.0`/`androidx.work:work-testing:2.11.2`
  pull 1.11.0 transitively) — confirmed via `git log`/`git merge-base` to already be an ancestor of
  `origin/master`, unrelated to this feature. Blocks running the full local gate's `lintDebug` and
  `compileDebugAndroidTestKotlin` steps for this change (and for anything else touched right now);
  `ktlintCheck`, `assembleDebug`, and `testDebugUnitTest` are unaffected and pass. The new
  `SettingsSheetContentTest.kt` addition (`tappingDiagnosticsEmitsOpenCrashLogs`) could not be run —
  it mirrors the existing, passing `tappingLicensesEmitsOpenLicenses` test exactly, but is unverified
  until #56 closes.
- **Device verification pending** (not a defect — see the plan's own Verification section): crash
  dialog chaining, `ApplicationExitInfo` ANR/native detection against real OS-retained history, the
  watermark holding after a real Clear-all + relaunch, "Clear caches" not deleting `crash-logs/`, and
  an obfuscated release trace deobfuscating with `retrace`. None of this was attempted in this pass —
  it needs a physical device.
- **Layers 6-8 device verification pending** (Open Question 5 + the plan's Verification section,
  report rows): the reader entry point's context block on a real comic, both exits' chooser/browser
  intents actually firing, and — the one genuinely device-dependent unknown —
  `LogTailReader.tail()` actually returning real log lines on the developer's own Tab S11 rather than
  degrading to `null`. The unit tests prove the timeout guard and the fallback-to-`null` path exercise
  correctly against a fake process; they cannot prove whether stock/OEM `logcat`/`ProcessBuilder`
  access behaves as expected on that specific device. None of this was attempted in this pass.
- **The `ACTION_VIEW`/`ACTION_SEND` intents themselves are unverified beyond compiling.** `context
  .startActivity(...)` in `ReportProblemSheet.kt` has no `runCatching` guard around it (unlike
  `showComicInFiles` in `ComicSheetActions.kt`, which does, because no file-manager resolution is
  guaranteed). A browser and a share target are near-universally present on a real device, so this
  wasn't treated as needing the same defensive wrap — flagged here since it's a judgment call, not
  something the plan specified either way.
