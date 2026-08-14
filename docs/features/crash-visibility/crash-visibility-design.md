---
type: design
feature: crash-visibility
status: in-progress
tags:
  - type/design
  - status/in-progress
  - feature/crash-visibility
---

# Crash Visibility - Design

> This doc covers **Layers 1–5 only** — the crash/ANR/viewer foundation. Layers 6–8 (the
> user-initiated bug-report sheet, #41's Tier 1) are a separate, later implementation pass; the plan
> itself stays `status: in-progress` until they land, and so does this doc.

## Overview

Yatta had no `Thread.UncaughtExceptionHandler` and no ANR/native-crash visibility — a field crash
left no trace beyond the OS "app stopped" dialog. This closes that gap the offline, no-SDK way: a
synchronous crash ring-buffer (`CrashLogStore`, plain JVM, one file per event in
`filesDir/crash-logs/`) written by a handler installed in `YattaApplication.onCreate()`, merged with
`ApplicationExitInfo` history (`AppExitReader`, ANR/native-crash/low-memory/excessive-resource) into
a full-screen Diagnostics viewer reachable from a new row in the existing Settings sheet's About
group. Every crash/ANR/native/low-memory event is expandable to its full trace, individually
shareable (file-backed entries only), and clearable as one ring buffer.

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
