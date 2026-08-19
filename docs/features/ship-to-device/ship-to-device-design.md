---
type: design
feature: ship-to-device
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/ship-to-device
---

# Ship to the Device (Personal) - Design

Phase 6 — implemented 2026-07-01, pulled forward ahead of Phase 4/5b–e. Wires a real release
signing key, R8 + resource shrinking, a Baseline Profile generator, and a tag-triggered GitHub
Actions release workflow. See [[ship-to-device-plan]] for the rationale.

---

## Overview

`assembleRelease` used to be release in name only: unsigned (debug key) and unshrunk. This phase
makes it a real release artifact — signed with a dedicated key, R8-minified with verified keep
rules, carrying a Baseline Profile for the 120Hz panel, and reproducible from a clean checkout via
CI on a pushed tag. Everything that can be code- or CI-driven is built and build-verified; what's
left is a short list of secret-bearing or device-bound steps only the user can run (see
**Remaining manual steps** below).

## What was built

- `app/build.gradle.kts`: `signingConfigs.create("release")` reads four environment variables
  (`RELEASE_KEYSTORE_PATH`/`RELEASE_KEYSTORE_PASSWORD`/`RELEASE_KEY_ALIAS`/`RELEASE_KEY_PASSWORD`);
  release build type flips `isMinifyEnabled`/`isShrinkResources` to `true`; `androidx.baselineprofile`
  plugin applied with `automaticGenerationDuringBuild = false`;
  `baselineProfile(project(":baselineprofile"))` + `profileinstaller` dependencies added.
- `app/proguard-rules.pro`: uncommented `-keepattributes SourceFile,LineNumberTable` +
  `-renamesourcefileattribute SourceFile` (keeps line numbers in obfuscated stacks); added
  `-dontwarn` for two R8-detected missing classes (see **Keep rules** below).
- `.gitignore`: added `*.jks`, `*.keystore`.
- `baselineprofile/` (new `:baselineprofile` Gradle module, `com.android.test` type):
  `build.gradle.kts` (plugin + deps), `.gitignore` (`/build`, mirroring `app/.gitignore`),
  `src/main/java/.../BaselineProfileGenerator.kt` — one `@Test` driving cold start → library
  scroll → open a comic → page forward/back → pinch-zoom → back, via `BaselineProfileRule` +
  UiAutomator.
- `app/src/main/java/com/jpishimwe/yatta/MainActivity.kt`: wraps `YattaNavHost()` in
  `Modifier.semantics { testTagsAsResourceId = true }` so `Modifier.testTag` values are exposed as
  accessibility resource-ids — required for UiAutomator to find elements (it has no access to
  Compose semantics directly, only the merged accessibility tree).
- `app/src/main/java/com/jpishimwe/yatta/ui/designsystem/CoverCard.kt`: added
  `.testTag("cover_card")` so the generator can find and tap any cover regardless of its title.
- `app/src/main/java/com/jpishimwe/yatta/ui/reader/ReaderPage.kt`: added
  `.testTag("reader_page")` on the zoomable page surface, for the generator's pinch-zoom step
  (`UiObject2.pinchOpen`/`pinchClose` needs a found object, and the page's content description is
  localized text — a testTag is locale-stable, a `stringResource` isn't).
- `.github/workflows/release.yml`: `v*`-tag-triggered job — checkout, JDK 21, decodes the keystore
  from a repo secret into the ephemeral runner workspace, runs `./gradlew assembleRelease` with the
  four `RELEASE_*` env vars set from secrets, publishes the APK **and** `mapping.txt` to a GitHub
  Release via `softprops/action-gh-release`, then deletes the decoded keystore.
- `build.gradle.kts` / `settings.gradle.kts` / `gradle/libs.versions.toml`: root plugin aliases
  (`android-test`, `androidx-baselineprofile`) and the new module's dependency versions.

## Design decisions

- **Release-scoped fail-loud signing gate, by exact task path.** `gradle.taskGraph.whenReady` only
  throws when `:app:assembleRelease` or `:app:bundleRelease` is actually in the requested task
  graph — not a top-level `error()`, which would also break `assembleDebug`/`test`/IDE sync. The
  first version matched any task name `startsWith("assemble") && endsWith("Release")`, which also
  caught the Baseline Profile plugin's synthesized `assembleNonMinifiedRelease` /
  `assembleBenchmarkRelease` variants — those don't need the production key, so the gate now checks
  exact task paths instead of a name pattern. Caught by actually running
  `./gradlew assembleNonMinifiedRelease` during implementation, not by inspection.
- **Signing config reads environment variables, not a `keystore.properties` file — pivoted mid-
  implementation to match the SyncPlayer project's convention.** The first version read a gitignored
  `keystore.properties` at the repo root (with a committed `.example` placeholder), justified by the
  plan's "no CI-specific branching in the build script" goal — CI would just write the same file
  format a local build would read. The user's other project (SyncPlayer) instead reads
  `RELEASE_KEYSTORE_PATH`/`RELEASE_KEYSTORE_PASSWORD`/`RELEASE_KEY_ALIAS`/`RELEASE_KEY_PASSWORD` via
  `System.getenv(...)`, and the user confirmed they'll mostly release via CI (tag + push), not the
  local loop — so the file's "set once, persists across sessions" advantage doesn't pay for itself,
  and env vars keep both projects' release config shaped the same way. **Not copied wholesale**:
  SyncPlayer's actual signing block (`signingConfig = signingConfigs.getByName(if (hasReleaseKey)
  "release" else "debug")`) silently falls back to the debug key when the env var is absent — exactly
  the bug this phase exists to fix. Yatta keeps the release-scoped fail-loud gate (above) instead;
  only the *source* of the signing values changed from file to env var, not the fail-loud behavior.
  `keystore.properties.example` was deleted (no longer applicable) and `.gitignore`'s
  `keystore.properties` entry was dropped — `*.jks`/`*.keystore` stay ignored regardless of how the
  config is sourced, in case a keystore is ever decoded into the repo root by mistake.
- **`androidx.benchmark`/`androidx.baselineprofile` pinned to `1.5.0-alpha06`, not the latest
  stable (1.4.1).** AGP 9.0.1 removed the `TestExtension` API class that 1.4.1's `com.android.test`
  integration depends on (`Extension of type 'TestExtension' does not exist` at apply time) — only
  AndroidX's `1.5.0` alpha track, which explicitly targets AGP 9, resolves it. This deviates from
  the project's normal "verify exact stable" dependency policy; flagged to the user mid-implementation
  with the alternative (defer the whole Baseline Profile module) before proceeding — see
  [[dependencies]] for the full compatibility note and the two non-obvious DSL placement gotchas
  (`automaticGenerationDuringBuild` lives on `:app`'s `baselineProfile {}` block, not the producer
  module's). Revisit the pin once `1.5.0` stable ships.
- **Keep rules: started empty, added only what a real shrunk build demanded.** Per the plan's "don't
  pre-guess" instruction, `assembleRelease` was run against a throwaway test keystore (generated and
  deleted — not the production key) with no extra rules first. R8 failed with `Missing classes
  detected`: `com.github.luben.zstd.ZstdInputStream` and `org.slf4j.impl.StaticLoggerBinder`, both
  referenced by commons-compress's optional codec/logging paths that this app never exercises (no
  Zstandard 7z support — CB7 here is LZMA2/Deflate/stored only; no SLF4J binding on the classpath,
  commons-compress falls back to its NOP logger). Both are `-dontwarn`, not `-keep` — the classes are
  genuinely absent and never invoked, R8 just needs to be told that's expected. No junrar-specific
  rule was needed. **Not yet exercised:** the LZMA2-compressed-CB7 and in-app-conversion paths the
  plan specifically calls out as the actual risk surface for this codec lookup — the `-dontwarn`
  above came from a R8 *compile-time* analysis pass (which inspects all reachable code, including
  the LZMA2 path), not from running that path at runtime on-device. Runtime confirmation is part of
  the smoke test in **Remaining manual steps**.
- **CI publishes via `softprops/action-gh-release`, matching the SyncPlayer project's
  convention.** The plan's other option was the preinstalled `gh` CLI (no third-party Action
  dependency) — functionally equivalent for this use case (same Release, same attached files), but
  `softprops/action-gh-release` keeps this repo's CI shape consistent with the user's other personal
  project, which was judged worth the one pinned third-party Action. The workflow also picked up
  three more conventions from that project's `release.yml`/`setup-android` composite action:
  `timeout-minutes: 20` on the job, job-scoped (not workflow-wide) `contents: write` permission, a
  `Clean up keystore` step (`if: always()`) at the end, `printf '%s'` instead of `echo` for the
  base64 decode, and JDK 21 instead of 17 (both satisfy AGP 9's 17+ requirement; 21 matches the
  other project). `FORCE_JAVASCRIPT_ACTIONS_TO_NODE24` is also carried over — a runner-compatibility
  workaround the other project needed for its JS-based Actions.
- **`chmod +x gradlew` added to the CI workflow.** `gradlew` is tracked in git as `100644` (no
  executable bit — this repo was authored on Windows, where the bit is meaningless). The
  `ubuntu-latest` runner needs it set explicitly before `./gradlew` will run; caught by reasoning
  about the checkout rather than a failed CI run, since pushing a real tag is one of the remaining
  manual steps. Split into its own step (rather than inlined into the build step) to match the
  other project's `setup-android` composite-action shape.
- **`baselineprofile/.gitignore` added (`/build`), mirroring `app/.gitignore`.** New Gradle modules
  don't inherit the root `.gitignore`'s `/build` entry (it's anchored to the repo root, not
  recursive) — without this, the module's compiled classes and ktlint reports would show as
  untracked. Verified with `git add -n baselineprofile/` before relying on it.

## Release runbook

**One-time setup:**
1. Generate the release keystore (you run this — secret-bearing, not scripted):
   `keytool -genkeypair -v -keystore <path-outside-repo>\yatta-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias yatta`.
   Back the `.jks` file up somewhere outside the repo (a password manager attachment is fine) —
   losing it means a future update can't overwrite this install without uninstalling first (which
   wipes the Room DB / DataStore / SAF grants).
2. For CI: base64-encode the keystore (`certutil -encode release.jks keystore.b64` on Windows,
   strip the header/footer lines — CRLF is harmless) and add four repo secrets under Settings →
   Secrets and variables → Actions: `RELEASE_KEYSTORE` (the base64 text), `RELEASE_KEYSTORE_PASSWORD`,
   `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

**Local release loop** (the exception, not the daily path — see below):
1. Export the `.jks` from wherever it's backed up to a real path on disk (Gradle needs an actual
   file, not a password-manager attachment).
2. Set the four env vars for that shell session — PowerShell:
   `$env:RELEASE_KEYSTORE_PATH = "C:\path\to\yatta-release.jks"; $env:RELEASE_KEYSTORE_PASSWORD = "..."; $env:RELEASE_KEY_ALIAS = "yatta"; $env:RELEASE_KEY_PASSWORD = "..."`.
   They don't persist to the next session by design — see the env-var-vs-file tradeoff in
   **Design decisions** above.
3. *(2026-08-08: this step used to be "bump `versionCode`/`versionName` in
   `app/build.gradle.kts`" — that file no longer carries version literals to bump.)* Set
   `$env:VERSION_NAME` and `$env:VERSION_CODE` for that same shell session, computed the same way
   `release.yml` does — PowerShell: `$env:VERSION_NAME = "1.0.6"; $env:VERSION_CODE = 1*1000000 + 0*1000 + 6`.
4. `.\gradlew.bat assembleRelease`.
5. `adb install -r app\build\outputs\apk\release\app-release.apk`.
6. Keep `app/build/outputs/mapping/release/mapping.txt` for this exact build — see
   **Crash deobfuscation** below.

**CI release loop (the normal path):**
1. *(2026-08-08: this step used to be "bump the version in `app/build.gradle.kts`, commit" +
   "`git tag vX.Y.Z && git push --tags`" — collapsed into one script now that there's no
   build-file commit to make.)* Run `.\release.ps1 X.Y.Z`, which validates HEAD matches
   `origin/master`, tags `vX.Y.Z`, and pushes the tag on confirmation.
2. `release.yml` runs `assembleRelease` and attaches the APK + `mapping.txt` to a new GitHub
   Release tagged `vX.Y.Z`. Download the APK from the Release page.
3. **Version drift note (2026-08-08, supersedes the original note):** `versionName`/`versionCode`
   are no longer literals in `app/build.gradle.kts` at all — the pushed `v*` tag is now the sole
   source of truth. `release.yml` derives both deterministically from the tag
   (`major*1_000_000 + minor*1_000 + patch`) and refuses to publish a release whose computed
   `versionCode` doesn't strictly exceed every prior tagged release's, so there is no longer a
   "keep two places in lockstep by convention" risk to describe.

**Regenerating the Baseline Profile** (after a meaningful change to the cold-start/library/reader
path, on the physical tablet, with the app installed and at least one comic in the library):
`.\gradlew.bat :baselineprofile:generateBaselineProfile` (`automaticGenerationDuringBuild = false`
means this is always explicit, never part of `assembleRelease`). Commit the resulting profile —
confirm and document its exact path the first time this is run; the current plugin generation
lands it under `app/src/release/generated/baselineProfiles/`, not the legacy
`app/src/main/baselineProfiles/baseline-prof.txt` location older guides reference.

## Crash deobfuscation

R8 obfuscates release stacks; line numbers survive (`-keepattributes SourceFile,LineNumberTable`)
but class/method names don't. To read a crash from `adb logcat -d > crash.txt`:
1. Find the `mapping.txt` for the **exact build that crashed** — local builds leave it at
   `app/build/outputs/mapping/release/mapping.txt` (overwritten by the next build, so save it
   somewhere durable per release if you keep multiple installs around); CI builds have it attached
   to that tag's GitHub Release.
2. Run it through `retrace` (bundled with the Android SDK build-tools, or R8's own retrace jar)
   against `crash.txt` and that `mapping.txt`.
3. A logcat stack you can't map back to source is the failure mode this whole step guards against
   — always keep the `mapping.txt` that matches whatever APK is actually installed.

## Remaining manual steps

These are explicitly **not** done by this implementation pass — they're secret-bearing or
device-bound, per the plan's own task breakdown:
- Generate the real (non-test) release keystore (Release runbook step 1 above). A throwaway test
  keystore was used during implementation, with env vars set for that one shell session only, to
  verify the signing/R8/CI pipeline end-to-end — then deleted and the env vars unset.
  `assembleRelease` currently fails loudly on a clean checkout / fresh shell, as designed.
- Register the four `RELEASE_*` GitHub repo secrets (Release runbook step 2).
- Generate the first real Baseline Profile on the physical tablet and commit it.
- Run the full format-matrix smoke test (CBZ/CBR/CB7/CBT/folder/PDF — open, zoom, page-grid, share)
  plus a cold start on a **signed, shrunk** build, including an LZMA2-compressed CB7 fixture and the
  in-app CBR/CB7/CBT → CBZ conversion path, to confirm the `-dontwarn` rules above are actually
  sufficient at runtime (R8's compile-time analysis caught the codec-lookup classes, but compile-time
  reachability isn't the same guarantee as exercising the path).
- Push the first real `v*` tag and confirm `release.yml` goes green, with
  `apksigner verify --print-certs` matching between the locally built and CI-built APK.
- Run the deliberate-crash → `adb logcat` → `retrace` drill once, to confirm the whole
  crash-deobfuscation chain actually works end-to-end before relying on it.

## Known gaps

- **The `androidx.benchmark` / `androidx.baselineprofile` alpha pin → #83.** Still a real,
  acknowledged risk, and it has since drifted: the plugin is on `1.5.0-alpha06` while
  `benchmark-macro-junit4` moved to `1.5.0-beta01`, so generator and library are two prereleases
  apart. Upstream is at `1.5.0-rc01`; there is no stable 1.5.0 yet.
- **No Baseline Profile is committed → #84.** Generation requires the physical tablet (see
  **Remaining manual steps**), and it has never run — so every release to date, v1.0.6 included,
  ships without a profile.
