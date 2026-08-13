---
type: plan
feature: settings-about
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/settings-about
---

# Settings About Row - Plan

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] Layer 1 — `buildConfig` + `GIT_SHA` build field + `licenses/` assets sourceSet
- [x] Layer 2 — `BundledLicense` list + `SettingsUiState` build-info fields + `SettingsEvent.OpenLicenses`
- [x] Layer 3 — `SheetInfoRow` + the About group in `SettingsSheetContent`
- [x] Layer 4 — `AboutLicensesScreen`/`AboutLicensesViewModel` + nav wiring
- [x] Layer 5 — Tests, goldens, doc hygiene (record-goldens.yml dispatch still outstanding — see design doc)

## Context

Issue #37 (settings audit Pass 3): the settings sheet has no About row — no version, no build
identity, and no surface for the three third-party licenses already vendored at repo-root
`licenses/` (`bricolage-grotesque-OFL.txt`, `hanken-grotesque-OFL.txt`, `phosphor-icons-MIT.txt`,
documented in `docs/dependencies.md` and `README.md`). Two things currently make even "Version"
unreliable to display:

- `app/build.gradle.kts` sets `versionName = System.getenv("VERSION_NAME") ?: "dev"` — real only
  for a `release.yml`-cut build; every local/CI build reports "dev".
- `buildFeatures.buildConfig` is not enabled, so there is no `BuildConfig` class at all — nothing
  in the app can read `VERSION_NAME`/`VERSION_CODE`/`BUILD_TYPE` today, and there is no field
  identifying *which* "dev" build this is.

The issue explicitly ties this to `crash-visibility-plan` (#41), which separately wants a git SHA
in its crash-report header and excluded it from scope for the same reason ("would need
`buildConfig` + a build field"). This plan enables `buildConfig` and adds the `GIT_SHA` field once,
so both consumers can use it — #41 remains responsible for its own consumption of the field, and
its Excluded-bullet premise needs a one-line correction once this lands (task 19).

**Scope confirmed with the user:** "licenses" means the three files already committed at
`licenses/` — the only third-party assets actually redistributed as raw files in the APK (fonts,
icon paths). It does **not** mean a full enumerated list of every Gradle dependency's OSS license
(that needs a new plugin — e.g. `mikepenz/aboutlibraries` — a real new dependency decision out of
scope for a Pass-3 polish item and not what the issue asked for).

**This revision incorporates an Opus verification pass** against the real source, the real Gradle
9.5 API surface, and this repo's own build intermediates — see the callouts below where a claim
was checked rather than assumed. Two things the first draft got wrong would have broken the build
or silently broken CI (`sourceSets { main { ... } }` doesn't compile via the Kotlin DSL's
`NamedDomainObjectContainer`; three *existing* Roborazzi goldens change shape and need an explicit
re-record step, one of which — a hand-written golden test, not a `@Preview` — would otherwise keep
re-reading the live git SHA). Both are fixed below.

## Scope

**Included:**
- `buildFeatures.buildConfig = true` in `app/build.gradle.kts`, giving every variant
  `BuildConfig.VERSION_NAME` / `VERSION_CODE` / `BUILD_TYPE` for free.
- A custom `BuildConfig.GIT_SHA` field, computed from `git rev-parse --short=8 HEAD` at
  configuration time via Gradle 9's `providers.exec` (verified against the real
  `gradle-core-api-9.5.0.jar` — see Approach), falling back to `"unknown"` if git is unavailable or
  produces no output.
- The repo-root `licenses/` directory wired into the app module's `main` assets source set (no file
  duplication — see Approach) so the three `.txt` files package into the APK and are readable at
  runtime via `context.assets`.
- A new **About** group at the bottom of `SettingsSheetContent`, below Appearance (making it the
  sheet's **fourth** group — the KDoc currently says "three" and must be updated, task 10):
  - One info row: `"<versionName> (<versionCode>) · <buildType> · <gitSha>"`
    (e.g. `1.0.6 (142) · release · a1b2c3d`, or `dev (1000) · debug · a1b2c3d` locally).
  - One tappable "Licenses" row that opens a new full-screen nav destination listing the three
    bundled licenses in full.
- `AboutLicensesScreen` (mirrors `RecentlyAddedScreen`'s shape: `FloatingGlassCircle` back +
  `FloatingGlassPill` title over a scrollable body, reached via a new `Routes.ABOUT_LICENSES =
  "settings/licenses"` destination in `YattaNavHost`) showing all three license texts in full,
  flat-scrolled (no expand/collapse — three short/medium texts don't earn that state).
- Test coverage for the row itself (not just the data layer it reads) and a golden re-record pass
  covering every existing capture this change touches, not only the new one (task 17).
- Small edits to two other docs this change makes stale: `crash-visibility-plan.md`'s Excluded
  bullet (task 19) and `docs/dependencies.md`'s "vendor a new license" procedure (task 20).

**Excluded:**
- Full OSS dependency license enumeration (user decision above).
- git SHA appearing in crash-visibility's (#41) report header — that plan owns its own consumption
  of `BuildConfig.GIT_SHA` once it exists; this plan only makes the field exist.
- Copy-to-clipboard / long-press affordances on the version row, changelog, update checks — not
  asked for by the issue.
- Expand/collapse per-license (flat scroll instead — see Approach).
- Gating the git SHA's visibility behind `BuildConfig.DEBUG`. Considered and rejected: Roborazzi's
  `verifyRoborazzi`/`recordRoborazzi` run against the **debug** variant (confirmed — `VERSION_NAME`/
  `VERSION_CODE` env vars appear only in `release.yml`), so hiding the SHA in debug specifically
  would not avoid the golden-stability question at all, only relocate it. The real fix is the
  explicit-literal-fixture discipline below, which fully neutralizes it regardless of visibility —
  so there's no remaining reason to hide a field that's genuinely useful for telling two local
  "dev (1000)" builds apart.

## Approach

**`providers.exec` — verified, not assumed.** Decompiled against the actual
`gradle-core-api-9.5.0.jar` in this project's wrapper distribution:
`ProviderFactory.exec(Action<? super ExecSpec>): ExecOutput` →
`ExecOutput.getStandardOutput(): ExecOutput.StandardStreamContent` →
`.getAsText(): Provider<String>`. Neither is `@Incubating` or `@Deprecated`. The process runs when
the provider is queried (i.e. at the `.get()` below), so wrapping that whole chain in `try/catch`
genuinely catches a missing `git` binary (process fails to start). It does **not** catch "git ran,
exited non-zero, printed nothing to stdout" on its own — `isIgnoreExitValue = true` inside the
`exec {}` block avoids the exception on a bad exit code, and `.ifEmpty { "unknown" }` after `.trim()`
catches the resulting empty string (git writes errors to stderr, not stdout):

```kotlin
val gitSha: String =
    try {
        providers.exec {
            commandLine("git", "rev-parse", "--short=8", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim().ifEmpty { "unknown" }
    } catch (e: Exception) {
        "unknown"
    }
```

Config cache isn't enabled in this repo today (no `org.gradle.configuration-cache` in
`gradle.properties`), so this is future-proofing rather than a present requirement — but the
`isIgnoreExitValue` addition above is cheap insurance for the day it is: value-source providers can
be re-executed during config-cache fingerprint validation, outside this script's own `try/catch`,
so a build in a `.git`-less tree should degrade via the exec spec's own settings rather than by
throwing where nothing is there to catch it.

**Why `assets.srcDirs` at repo-root `licenses/` instead of copying files into
`app/src/main/assets/` — verified against this repo's own build output, not just precedent.**
`licenses/` is already the established, documented vendoring location — `docs/dependencies.md`,
`README.md`, and three design docs all point at it, and "vendor a new license" is already a
standing procedure that adds files there (task 20 keeps that procedure honest once this ships).
Duplicating the three files into an app-module copy creates a second copy that silently drifts the
moment a fourth asset is vendored and only one location gets updated.

This mirrors an existing pattern in the same file (`sourceSets { androidTest { assets.srcDirs(
files("$projectDir/schemas")) } }`) closely enough that it was checked directly rather than taken
on faith: `app/build/intermediates/assets/debugAndroidTest/mergeDebugAndroidTestAssets/
com.jpishimwe.yatta.data.local.YattaDatabase/1.json` proves the *contents* of `schemas/` land at
the assets root with no source-dir-name prefix, regardless of where that source dir sits on disk —
`$rootDir` vs. `$projectDir` makes no difference to how AGP merges or tracks it. Runtime access is
therefore `context.assets.open("bricolage-grotesque-OFL.txt")` — no `licenses/` prefix.

**One correction to the DSL, though: `sourceSets { main { ... } }` does not compile.**
`android.sourceSets` is a plain `NamedDomainObjectContainer<AndroidSourceSet>`, not a Gradle
extension, so the Kotlin DSL generates no type-safe `main { }` accessor for it — which is exactly
why the existing `androidTest` block already spells it `getByName("androidTest") { }` rather than
bare `androidTest { }`. The new block must match:

```kotlin
sourceSets {
    getByName("main") {
        assets.srcDirs(files("$rootDir/licenses"))
    }
    getByName("androidTest") {
        assets.srcDirs(files("$projectDir/schemas"))
    }
}
```

**Robolectric sees the assets — verified, not assumed.** `unitTests.isIncludeAndroidResources =
true` (already set, for resource-touching tests) also merges assets for `testDebugUnitTest`:
`app/build/intermediates/unit_test_config_directory/.../test_config.properties` names both
`android_merged_assets=…mergeDebugAssets` and an `android_resource_apk` whose `.ap_` already
contains `assets/PublicSuffixDatabase.list` (pulled in transitively via okhttp). Main-sourceSet
assets do reach the unit-test classpath through the same path — task 16's
`AboutLicensesViewModelTest` is what actually proves this for the three license files specifically
(the same role `MigrationTest` already plays for the schema-export assets, per that file's own
comment).

**Why `BuildConfig.*` becomes `SettingsUiState` *default parameter values*, not fields threaded
through `SettingsViewModel`'s `combine()`.** Version/build/git-SHA are compile-time constants —
they cannot change while the process is alive, unlike `reduceMotion`/`defaultReadingDirection`
which come from `AppSettingsStore`'s cold `DataStore` flow and need the `settingsLoaded` /
`WhileSubscribed` machinery to avoid a stale-read window. Kotlin re-evaluates a default parameter
value on every constructor call via the synthetic `$default` bridge (verified — this is not
memoized), so giving `SettingsUiState`'s four new fields defaults of `BuildConfig.VERSION_NAME` /
`VERSION_CODE` / `BUILD_TYPE` / `GIT_SHA` means every `SettingsUiState(...)` construction — both
the real `combine()` output and the synthetic pre-`stateIn` initial value — carries the correct
real build identity with no additional plumbing. `BuildConfig`'s `String`/`Int` fields being
constant-inlined by the compiler doesn't change this reasoning (it only means a change to
`BuildConfig.GIT_SHA` forces recompilation of everything referencing it — see task board note in
Layer 1 — not that the value goes stale within a running process).

**⚠️ The golden-stability landmine, corrected: it has a second location the first draft of this
plan missed entirely.** `generateComposePreviewRobolectricTests` turns every `@Preview` under `ui/`
into an auto-generated golden, but `app/src/test/java/com/jpishimwe/yatta/roborazzi/
SettingsSheetGoldenTest.kt` is a **hand-written** Roborazzi golden (two captures, `phone` and
`tabletLandscape`) that constructs a real `SettingsUiState(...)` and renders the real
`SettingsSheetContent` — it is not a `@Preview` and sits entirely outside "just fix the previews."
Left untouched, both of its captures re-render the live `BuildConfig.GIT_SHA` and churn on every
commit — exactly the flake this section exists to prevent, in the one file that isn't a `@Preview`.
There are three settings goldens on disk today, all of which change shape once the About group
exists, plus a fourth this plan adds with no golden at all:

```
app/src/test/screenshots/com.jpishimwe.yatta.roborazzi.SettingsSheetGoldenTest.phone.png
app/src/test/screenshots/com.jpishimwe.yatta.roborazzi.SettingsSheetGoldenTest.tabletLandscape.png
app/src/test/screenshots/com.jpishimwe.yatta.ui.settings.SettingsSheetContentKt.SettingsSheetContentPreview.png
```

`versionName` ("dev"), `versionCode` (`devVersionCodeFallback` = 1000) and `buildType` ("debug")
are all confirmed stable across CI's `verifyRoborazzi`/`recordRoborazzi` runs (both run the debug
variant; `VERSION_NAME`/`VERSION_CODE` env vars appear only in `release.yml`). `GIT_SHA` is not,
by definition. **The rule, stated generically rather than per-file: every composable under
`com.jpishimwe.yatta.ui` that renders a `SettingsUiState` or an `AboutLicensesUiState.Loaded` —
whether reached via `@Preview` or a hand-written Roborazzi test — must pass explicit literal
values for `versionName`/`versionCode`/`buildType`/`gitSha` (and license body text), never the live
`BuildConfig`/asset-reading defaults.** That covers `SettingsSheetContentPreview`,
`SettingsSheetGoldenTest`, the new `SheetInfoRow` preview if one is added (`SheetInfoRow` lives
under `ui/designsystem/`, inside the scanner's `packages` filter), and
`AboutLicensesScreenContentPreview`. Task 10 and task 17 both restate this at their point of use so
it isn't lost.

**Because three existing goldens change and one new one is added, this change cannot pass CI
without an explicit re-record step** (`CLAUDE.md`: goldens are recorded in CI only, via dispatching
`record-goldens.yml`; `verify.yml` runs `verifyRoborazzi` as a hard gate). Task 17 makes this an
explicit task rather than something task 21's `assembleDebug`/`test` pass would silently skip.

**Why the About group is two rows, not three, and why both share one new component instead of
reusing `SheetAction`.** The issue lists "version, build, licenses" as three *facts*, not three UI
rows — design-language §6 already argues against a settings surface reading as a stack of captioned
rows, so version and build collapse into one info row, composed via `stringResource(...)`
interpolation exactly like `SettingsStorageSection.kt`'s existing `settings_storage_size_and_cost`
(`"%1$s · %2$s"`) — no new pure-Kotlin formatter needed, since there's no unit-scaling branching
logic to unit-test the way `formatBytes` has.

The first draft of this plan put the Licenses row on `SheetAction`, reasoning that a
clickable-icon-plus-label row is exactly what `SheetAction` is for. That's true of `SheetAction` in
the reader/library long-press sheets it was written for, but not in this one: **no row in the
settings sheet today has a leading icon** (`StorageRow`, `SheetControlRow`, `SheetToggleRow` are
all icon-less), and `SheetAction`'s `icon` parameter is required and non-null, so it indents the
row's headline text. Shipping the About group as an icon-less info row directly above an
icon-indented action row would be the only such misalignment on the surface. The fix removes a
component rather than adding one: give the new row an optional `onClick` + `trailingContent`
instead of introducing it *and* reusing `SheetAction`. Both About rows then share one anatomy and
align on the same left edge; the Licenses row's affordance is just a trailing `CaretRight` chevron
(already documented as "a plain forward chevron... for disclosure"), no leading icon at all — which
also sidesteps `YattaIcons.Info` already being a three-way-collision risk (it's the reader's
page-info glyph and `CoverCard`'s metadata-diff action; `BookOpen` exists specifically because an
earlier collision on it needed fixing).

```kotlin
/**
 * A settings-style fact row: [label] on the left, [supporting] prose beneath it — the same
 * label/value recipe `SettingsStorageSection.kt`'s private `StorageRow` already uses (this is the
 * first caller outside that file, so it's promoted here rather than adding a second private
 * copy — a future pass could fold `StorageRow` onto this, out of scope for this change).
 *
 * Non-interactive by default: no `.clickable`, so a static fact (e.g. the app's version) is never
 * announced to TalkBack as a button. Passing [onClick] makes the whole row tappable for a row that
 * both states a fact *and* opens something (e.g. "Licenses"); [trailingContent] is where that row
 * hangs its disclosure chevron. Deliberately no leading-icon slot, unlike [SheetAction] — every row
 * in a group built from this component must align on the same left edge, interactive or not.
 */
@Composable
fun SheetInfoRow(
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
)
```

**Why `AboutLicensesScreen` is a nav destination, not a nested sheet.** Same reasoning
`crash-visibility-plan` already used for Diagnostics (also a settings-row destination): license
text is long-form and wants scroll room, matching the `RecentlyAddedScreen` /
`SeriesPageGridScreen` shape (a `composable(...)` in `YattaNavHost`, `FloatingGlassCircle` back
button per the Floating Glass Chrome rule). `Routes.ABOUT_LICENSES = "settings/licenses"` reuses
the exact `"settings/..."` prefix `crash-visibility-plan` already chose for
`Routes.CRASH_LOGS = "settings/crash-logs"`.

**Where this event threads through, corrected.** The first draft of this plan claimed the
"`SettingsSheet` intercepts the navigation event, dismisses itself, then invokes the nav callback"
design was already what `crash-visibility-plan` task 9 specified for `OpenCrashLogs`. Checked
against that plan's actual text and it is not: task 9 puts the dismiss in **`LibraryScreenContent`**
("thread it through `LibraryScreenContent` (dismiss the sheet, then invoke) → `LibraryScreen` →
`YattaNavHost`"), and says nothing about `SettingsSheet` intercepting the event or about a
ViewModel no-op branch — only the "add a new `SettingsEvent.OpenX`" half is shared between the two
plans. This plan keeps the intercept-in-`SettingsSheet` design anyway — it's the better
encapsulation, since `LibraryScreenContent` shouldn't need to know that navigating away implies
dismissing the sheet underneath — but states that plainly as **this plan's own refinement**, not a
citation of the sibling. #41 should follow this shape when it lands Diagnostics, but that's a note
for whoever picks up #41, not a claim about what's already written there today.

```kotlin
// SettingsSheet.kt
SettingsSheetContent(
    uiState = uiState,
    onEvent = { event ->
        if (event is SettingsEvent.OpenLicenses) {
            onDismiss()
            onOpenLicenses()
        } else {
            viewModel.onEvent(event)
        }
    },
    modifier = Modifier.weight(1f, fill = false),
)
```

`SettingsViewModel.onEvent`'s `when` still needs an explicitly-commented no-op branch for
`OpenLicenses` — verified against Kotlin 2.2.10's actual exhaustiveness rules (non-exhaustive `when`
*statements* over a sealed subject have been a hard compile error since Kotlin 1.7, and `onEvent`'s
signature accepts the whole `SettingsEvent` type regardless of which branch the real UI wiring ever
forwards to it).

**Why `AboutLicensesViewModel` reads assets off `ioDispatcher` instead of a synchronous
`remember{}` read.** Consistent with the rest of this codebase's discipline (`SettingsViewModel`
already reads two on-disk sizes via `withContext(ioDispatcher)`), not because three few-KB asset
reads are meaningfully slow. `RecentlyAddedViewModel`'s `Loading`/`Loaded` shape is the template —
`AboutLicensesUiState` skips an `Empty` case since the three entries are a fixed constant list, not
data that can come back empty. Use `@param:ApplicationContext` (not a bare `@ApplicationContext` on
the parameter) for the constructor annotation, matching `SettingsViewModel`'s own
`@param:IoDispatcher` and the newer call sites in this codebase (`ComicSourceFactory`,
`RestoreDetector`) rather than the older bare style still present elsewhere mid-migration.

**Layering (build config → data → DI-free ViewModel → UI → nav → tests)** follows
`docs/process.md`.

## Tasks

### Layer 1 — Build config
1. `app/build.gradle.kts`: add the `gitSha` val (exact snippet in Approach, including
   `isIgnoreExitValue = true` and `.ifEmpty { "unknown" }`) near `devVersionCodeFallback`.
2. `buildFeatures { compose = true; buildConfig = true }`.
3. `defaultConfig { ...; buildConfigField("String", "GIT_SHA", "\"$gitSha\"") }`, with a short
   comment explaining the `"unknown"` fallback and that #41 (crash-visibility) also consumes this
   field.
4. `sourceSets { getByName("main") { assets.srcDirs(files("$rootDir/licenses")) };
   getByName("androidTest") { assets.srcDirs(files("$projectDir/schemas")) } }` — **use
   `getByName`, not a bare `main { }` block** (see Approach: the Kotlin DSL has no type-safe
   accessor for `android.sourceSets`). Comment explaining why the source lives outside `app/` and
   that the three filenames become the assets' root-level names with no `licenses/` prefix.
5. `.\gradlew.bat assembleDebug`. Confirm `com.jpishimwe.yatta.BuildConfig` now exists with
   `VERSION_NAME`/`VERSION_CODE`/`BUILD_TYPE`/`GIT_SHA`, and that the three `.txt` files appear
   under the built APK's `assets/` (check `app/build/intermediates/.../assets/debug/` or `unzip -l`
   the APK).

### Layer 2 — UI-local model + state
6. `ui/settings/AboutLicenses.kt` — `data class BundledLicense(val title: String, val spdxId:
   String, val assetFileName: String)` + `val BUNDLED_LICENSES: List<BundledLicense>` with exactly
   three entries: Bricolage Grotesque / OFL-1.1 / `bricolage-grotesque-OFL.txt`; Hanken Grotesk /
   OFL-1.1 / `hanken-grotesque-OFL.txt`; Phosphor Icons / MIT / `phosphor-icons-MIT.txt`. Filenames
   must match `licenses/*.txt` exactly (case-sensitive on the packaged assets zip even though the
   dev filesystem may not be) — this is what task 16 tests.
7. `SettingsViewModel.kt`: add four fields to `SettingsUiState` —
   `versionName: String = BuildConfig.VERSION_NAME`, `versionCode: Int = BuildConfig.VERSION_CODE`,
   `buildType: String = BuildConfig.BUILD_TYPE`, `gitSha: String = BuildConfig.GIT_SHA` — as
   **default parameter values**, not `combine()` inputs (see Approach). Add
   `data object OpenLicenses : SettingsEvent` to the sealed interface, and a branch in `onEvent`'s
   `when`: `SettingsEvent.OpenLicenses -> Unit // intercepted by SettingsSheet before reaching here`.
   `.\gradlew.bat assembleDebug`.

### Layer 3 — About group UI
8. `ui/designsystem/SheetInfoRow.kt` — new component per the exact shape in Approach (label +
   optional supporting/onClick/trailingContent, no leading icon, `GlassContentColor`/
   `GlassMutedColor`, `.clickable` only when `onClick != null`).
9. `strings.xml`: add (after `settings_reduce_motion_off`) —
   `settings_section_about` = "About";
   `settings_about_version_label` = "Version";
   `settings_about_version_value` = "%1$s (%2$d) · %3$s · %4$s" (with a leading comment naming the
   four positional args: versionName, versionCode, buildType, gitSha);
   `settings_about_licenses_label` = "Licenses".
10. `SettingsSheetContent.kt`: after the Appearance group's `SheetToggleRow`, add
    `SheetGroupLabel(title = stringResource(R.string.settings_section_about), modifier =
    Modifier.padding(top = Spacing.lg))` (named parameters, matching this file's existing call
    style), then:
    ```kotlin
    SheetInfoRow(
        label = stringResource(R.string.settings_about_version_label),
        supporting = stringResource(
            R.string.settings_about_version_value,
            uiState.versionName, uiState.versionCode, uiState.buildType, uiState.gitSha,
        ),
    )
    SheetInfoRow(
        label = stringResource(R.string.settings_about_licenses_label),
        onClick = { onEvent(SettingsEvent.OpenLicenses) },
        trailingContent = {
            Icon(YattaIcons.CaretRight, contentDescription = null, tint = GlassMutedColor)
        },
    )
    ```
    **No `key(uiState.settingsLoaded)` wrapper** — unlike the Reading/Appearance controls above it,
    this group has no cold-start default-vs-settled animation to suppress (its values are constant
    from the first frame). Update the file's KDoc, which currently reads "**three** sections
    (Storage · Reading · Appearance)", to name the fourth. Update `SettingsSheetContentPreview`
    **and** `app/src/test/java/com/jpishimwe/yatta/roborazzi/SettingsSheetGoldenTest.kt` to pass
    explicit literal `versionName`/`versionCode`/`buildType`/`gitSha` — see the golden-stability
    warning in Approach; the golden test is easy to miss because it isn't a `@Preview`.
11. `app/src/androidTest/java/com/jpishimwe/yatta/ui/settings/SettingsSheetContentTest.kt`: this
    suite exists specifically to catch "a control that renders correctly but reports nothing" (per
    its own KDoc) — the new Licenses row is exactly that kind of control and needs the same
    treatment as every other event-emitting row in this file:
    - Add a case asserting a tap on the Licenses row emits `SettingsEvent.OpenLicenses`.
    - Add a case asserting the version row renders the composed `settings_about_version_value`
      string from explicit fixture `uiState` values.
    - `showsAllThreeSectionGroups()` (name and internal assertion message, e.g. "the sheet should
      have exactly three section headings, not four") needs updating for the real count now that
      About is a fourth section — reword rather than leaving a passing test with a false name.
    - `lastGroupIsReachableAtLargeFontScaleEvenWhenHeightIsConstrained` currently scrolls to the
      reduce-motion row on the (soon incorrect) assumption that it's the sheet's last control;
      retarget it at the new actual last row (`settings_about_licenses_label`) so it keeps testing
      what its name claims.
    `.\gradlew.bat assembleDebug`.

### Layer 4 — Licenses screen + nav
12. `ui/settings/AboutLicensesViewModel.kt` — `data class LicenseText(val title: String, val
    spdxId: String, val body: String)`; `sealed interface AboutLicensesUiState { data object
    Loading; data class Loaded(val licenses: List<LicenseText>) }`; `@HiltViewModel class
    AboutLicensesViewModel @Inject constructor(@param:ApplicationContext private val context:
    Context, @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher) : ViewModel()` — in
    `init`, `viewModelScope.launch { val licenses = withContext(ioDispatcher) {
    BUNDLED_LICENSES.map { entry -> LicenseText(entry.title, entry.spdxId,
    context.assets.open(entry.assetFileName).bufferedReader().use { it.readText() }) } };
    _uiState.value = AboutLicensesUiState.Loaded(licenses) }`. No error handling around the read —
    a missing bundled asset is a build defect (task 16 catches it), not a runtime condition to
    design around.
13. `ui/settings/AboutLicensesScreen.kt` + `AboutLicensesScreenContent.kt` — mirrors
    `RecentlyAddedScreen`/`RecentlyAddedScreenContent`'s shape exactly: `Loading` →
    `CircularProgressIndicator` centered; `Loaded` → a `LazyColumn` with, per license, a header item
    (title + spdxId, e.g. `SheetGroupLabel`-weight text) followed by a monospace `Text` item for the
    full body (flat scroll, no expand/collapse), `FloatingGlassCircle` back button +
    `FloatingGlassPill` title (reusing `settings_about_licenses_label` for the pill text, matching
    how `RecentlyAddedScreen` reuses `library_section_recently_added` for both its section header and
    its own pill). Keep each file under 300 lines — split further if the `LazyColumn` item content
    grows past a clean inline lambda. `@Preview` (private, per style-guide) with a `Loaded` fixture
    using **fixed literal fixture text**, not a real asset read — this also happens to dodge the
    golden-stability question entirely, since fixture license text doesn't change per-commit, but
    keep it fixed on principle (previews stay pure of I/O) regardless.
14. `YattaNavHost.kt`: add `ABOUT_LICENSES = "settings/licenses"` to `Routes`; add
    `composable(Routes.ABOUT_LICENSES) { CompositionLocalProvider(LocalAnimatedVisibilityScope
    provides this) { AboutLicensesScreen(onBack = { navController.popBackStack() }) } }`; wire
    `onOpenLicenses = { navController.navigate(Routes.ABOUT_LICENSES) }` into the existing
    `LibraryScreen(...)` call under `Routes.LIBRARY`.
15. Thread the callback down, with exact parameter placement (Kotlin default-argument ordering
    matters here — `LibraryScreen.onFindMetadata`'s default value `= onSeriesTap` references an
    earlier parameter and must stay after it):
    - `LibraryScreen.kt`: add a **required** `onOpenLicenses: () -> Unit` parameter, placed after
      `onSeeAllRecentlyAdded` and before `modifier: Modifier = Modifier` (matches
      `onSeeAllRecentlyAdded`'s own no-default style — a real nav destination should never silently
      no-op). Pass straight through to `LibraryScreenContent`.
    - `LibraryScreenContent.kt`: add `onOpenLicenses: () -> Unit = {}` (default matches
      `onFindMetadata`'s style, so existing preview call sites keep compiling), placed among the
      other optional callbacks. Pass it into `SettingsSheet(... onOpenLicenses = onOpenLicenses)`.
    - `SettingsSheet.kt`: add `onOpenLicenses: () -> Unit` **after `onDismiss`, before
      `modifier`**; change its `onEvent` wiring to the intercept shown in Approach.
    `.\gradlew.bat assembleDebug`.

### Layer 5 — Tests, goldens, doc hygiene
16. `AboutLicensesViewModelTest` (Robolectric — needs a real merged `Context`/`AssetManager`,
    confirmed available under `testDebugUnitTest` via `unitTests.isIncludeAndroidResources = true`;
    `ApplicationProvider.getApplicationContext()`, no new test dependency needed — `androidx.test:
    core` is already a transitive `compile`-scope dependency of `ui-test-junit4-android`): asserts
    `uiState` reaches `Loaded` with exactly three entries in `BUNDLED_LICENSES`' order, each
    `title`/`spdxId` correct, and each `body` contains an expected marker substring (`"SIL OPEN FONT
    LICENSE"` for both OFL entries, `"MIT License"` for Phosphor). This is what actually proves the
    Layer 1 `sourceSets` wiring works end-to-end for these specific files.
17. **Re-record and verify goldens — not optional, and not covered by a plain `test` run.** This
    change alters three existing Roborazzi goldens (`SettingsSheetGoldenTest.phone`,
    `.tabletLandscape`, `SettingsSheetContentPreview`) and adds a fourth
    (`AboutLicensesScreenContentPreview`) with none recorded yet. Per `CLAUDE.md`, goldens are
    recorded in CI only: dispatch `record-goldens.yml`, review the committed diff (expect exactly
    those three changed images plus one new one — anything else changing is a signal the literal-
    fixture discipline in tasks 10/13 was missed somewhere), then confirm `verifyRoborazzi` passes
    on CI. This cannot be verified locally on Windows (`CLAUDE.md`'s standing caveat), so treat a
    green local `test` run as necessary but not sufficient here.
18. `.\gradlew.bat ktlintFormat` then `ktlintCheck`; `.\gradlew.bat test`.
19. `docs/features/crash-visibility/crash-visibility-plan.md`: its Excluded bullet — "Git SHA in
    the header (would need `buildConfig` + a build field; versionCode/Name already pins the
    `mapping.txt`)" — has a premise this change makes false (the field now exists). Reword to note
    `BuildConfig.GIT_SHA` exists as of this plan but #41 hasn't wired it into the crash-report
    header (still genuinely excluded from that plan's original scope, just for a different reason
    now).
20. `docs/dependencies.md`: its "vendor a new license" procedure (around the vendored-assets table)
    needs one added line — a fourth vendored license must also be added to
    `ui/settings/AboutLicenses.kt`'s `BUNDLED_LICENSES`, or it packages into the APK without ever
    appearing in the Licenses screen.
21. `python docs/tools/track.py fix` (indexes the new `docs/features/settings-about/` doc into
    `docs/Home.md`, which `track.py check` enforces in the pre-push hook), then
    `python docs/tools/track.py check` to confirm clean.

## Dependencies

None — `buildConfig`/`buildConfigField` and `providers.exec` are AGP/Gradle built-ins already on
the classpath; no `libs.versions.toml` entry needed.

## Open questions

*(Recommendations given — none block starting.)*

1. **`GIT_SHA` length** — `--short=8` (**recommended**, matches most tools' default disambiguation
   margin for a repo this size) vs plain `--short` (git's own default, usually 7). Low-stakes either
   way for a solo repo.
2. **Licenses screen density** — flat-scrolled full text for all three (**recommended**, simplest,
   avoids inventing a new expand/collapse interaction for content this short) vs. expandable rows
   per entry (defers scroll cost but adds state). Plan assumes flat-scrolled.

## Verification

- `.\gradlew.bat assembleDebug` succeeds after each layer.
- `.\gradlew.bat ktlintFormat` then `ktlintCheck` clean.
- `.\gradlew.bat test` passes, including the new `AboutLicensesViewModelTest` and the two new
  `SettingsSheetContentTest` cases.
- Manual (debug build, on the attached tablet or an emulator): open Settings → the About group
  shows a real version/build/git-SHA line (not "dev (1000) · debug · unknown" unless genuinely built
  outside a git checkout) → tap Licenses → all three license texts render in full, scrollable, with
  correct titles → back returns to the library with the settings sheet **closed** (by design —
  `SettingsSheet` dismisses itself before navigating away; it does not reopen on pop-back).
- Dispatch `record-goldens.yml` and confirm CI's `verifyRoborazzi` passes with exactly the expected
  set of changed/new goldens (task 17) — this is the step a plain local `assembleDebug`/`test` pass
  cannot substitute for.
- `python docs/tools/track.py check` clean (task 21).
