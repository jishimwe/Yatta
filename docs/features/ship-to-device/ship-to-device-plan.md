---
type: plan
feature: ship-to-device
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/ship-to-device
---

# Ship to the Device (Personal) - Plan

> **Implemented 2026-07-01** — see [[ship-to-device-design]] for what was actually built. Two
> deviations from this plan: signing config reads `RELEASE_KEYSTORE_PATH`/`RELEASE_KEYSTORE_PASSWORD`/
> `RELEASE_KEY_ALIAS`/`RELEASE_KEY_PASSWORD` environment variables, not a `keystore.properties` file
> (matching the user's other project's convention, since local signed builds turned out to be the
> exception rather than the daily loop) — the release-scoped fail-loud gate this plan calls for is
> preserved regardless; and `androidx.benchmark`/`androidx.baselineprofile` are pinned to the
> pre-release `1.5.0-alpha06`, since AGP 9 isn't supported by any stable release yet. See the design
> doc for the runbook covering the remaining user-run steps (real keystore, GitHub secrets, first
> on-device profile + smoke test, first tag push).

## Context

Phase 6 of the roadmap (`docs/comic-reader-android-plan.md:445-448`) is the "usable v1" milestone:
a real, signed release build sideloaded onto the personal tablet, with no Play Store in the loop.
Today's release build is release in name only — `app/build.gradle.kts:32-40` sets
`isMinifyEnabled = false` and `signingConfig = signingConfigs.getByName("debug")`, so an
`assembleRelease` APK is functionally identical to debug (no R8 shrink/obfuscation, signed with the
auto-generated debug key that changes per machine). There's no Baseline Profile, and there's no way
to see a crash after disconnecting from Android Studio other than re-attaching and reproducing it.

Single-developer, no-store distribution (`docs/comic-reader-android-plan.md:21`) means this phase is
narrower than a normal "release engineering" effort: no store listing, no data-safety form, no Play
App Signing enrollment, no staged rollout. It's: sign it for real, shrink it for real, give the
120Hz panel the Baseline Profile payoff the plan calls out (`docs/comic-reader-android-plan.md:24`),
and keep a way to see what broke.

## Scope

**Included:**
- A dedicated release signing key (not the debug key), wired through `app/build.gradle.kts` via a
  local, gitignored properties file — never committed.
- R8 minification + resource shrinking enabled for the `release` build type, with keep rules
  verified against every reflection-sensitive dependency already in the app (Hilt, Room, Coil 3,
  telephoto, commons-compress/XZ, junrar).
- A Baseline Profile generated via Macrobenchmark against representative user journeys (cold start,
  library grid scroll, open reader, page through, pinch zoom) and bundled into the release APK.
- A documented one-time setup + repeatable release loop (bump version → `assembleRelease` → install).
- Crash/ANR visibility via `adb logcat` / `adb bugreport` — no new code, since the device is sideload-
  reachable by definition. **But because this phase turns R8 on, release crash stacks are obfuscated**,
  so this scope also includes: keeping line numbers in the shrunk build (`-keepattributes
  SourceFile,LineNumberTable` + `-renamesourcefileattribute SourceFile`, currently commented out in
  `app/proguard-rules.pro:15-21`) and **retaining the R8 `mapping.txt`** so a logcat stack can actually
  be read back. For CI-built releases the runner workspace is ephemeral, so `mapping.txt` must be
  published as a Release asset alongside the APK or it's gone for good.
- A GitHub Actions workflow that builds a signed release APK on a version-tag push and publishes it
  (plus its `mapping.txt`) as a GitHub Release asset, so a release doesn't require the build machine
  to be at hand.

**Excluded:**
- Any third-party crash/telemetry SDK (Crashlytics, Sentry, ACRA) — no network egress for crash data
  on a personal local-first app.
- Play App Signing, store listing, data-safety form, staged rollout — no Play Store, per the roadmap.
- Fastlane or other release-automation frameworks beyond a plain GitHub Actions workflow — one job is
  enough for a single-developer, single-device release.
- CI-driven Baseline Profile regeneration — generating it needs an instrumented test on a real/emulated
  device, which is slow and flaky in CI for little benefit; it's generated locally (Approach step 3)
  and the resulting `baseline-prof.txt` is committed, so CI just packages whatever's checked in.
- Multiple build flavors (e.g. separate debug/prod `applicationId`) — not needed for a single
  installed copy on one device.
- An on-device crash-log file/handler — `adb logcat` covers it since the release loop already
  requires adb connectivity to install.

## Approach

1. **Release keystore, kept out of the repo.** Generate a dedicated keystore with `keytool`
   (`keytool -genkeypair -v -keystore <path-outside-repo>\yatta-release.jks -keyalg RSA -keysize 2048
   -validity 10000 -alias yatta`). 10000 days matches Play's own default and outlives the device.
   Store path + passwords in `keystore.properties` at the repo root, add it to `.gitignore`
   alongside a committed `keystore.properties.example` placeholder so the shape is documented without
   leaking secrets. `app/build.gradle.kts` reads this file (if present) to populate
   `signingConfigs.create("release")`; if the file is absent, `assembleRelease` should fail loudly
   rather than silently falling back to the debug key — that fallback is exactly the bug this phase
   fixes.
   - **The "fail loudly" must be release-scoped, not a top-level `error()`.** A bare `error(...)` in the
     `signingConfigs` block runs at configuration time and would break Gradle sync, `assembleDebug`,
     and `test` on any clean clone or CI job — contradicting the Verification promise that debug/test
     are unaffected. Instead, when the file is absent leave `signingConfigs.release` unconfigured (or
     null out the release `signingConfig`) so only `assembleRelease` fails with a clear "no signing
     config" error, while debug builds and IDE sync keep working. Optionally guard the throw behind a
     check that a release task is actually in the requested task graph.
   - **This key is permanent for this install.** Losing it means a future update can't overwrite the
     existing app without uninstalling first, which wipes the Room DB / DataStore prefs / SAF grants.
     Back the keystore file up somewhere outside the repo (the plan doesn't prescribe where — that's
     yours to pick, e.g. a password manager attachment or an external drive).

2. **Enable R8 + resource shrinking.** Flip `isMinifyEnabled = true` and `isShrinkResources = true` on
   the `release` block, point `signingConfig` at the new `signingConfigs.release`. Most of the
   dependency stack already ships its own consumer ProGuard rules (Hilt, Room, Coil 3, AndroxX
   generally) — but commons-compress's service-loader-based codec lookup (7z/XZ) and junrar are the
   two highest-risk spots for runtime `ClassNotFoundException`/`NoSuchMethodException` after shrink.
   Also uncomment `-keepattributes SourceFile,LineNumberTable` + `-renamesourcefileattribute
   SourceFile` in `app/proguard-rules.pro` so obfuscated crash stacks still carry line numbers (see
   Scope — crash visibility). Build a real signed release APK and exercise the **full format matrix**
   (CBZ, CBR, CB7, CBT, folder, PDF) plus reader zoom/page-grid/share before calling this done — R8
   keep-rule gaps fail at runtime, not at compile time.
   - **The smoke test must hit the paths that actually fire the at-risk reflection.** Opening a CB7
     only triggers the XZ/LZMA2 `ServiceLoader` lookup if the archive is *LZMA2-compressed* — a
     stored/Deflate CB7 won't exercise it. And these libraries are leaned on hardest by
     `ConvertComicWorker` (repack CBR/CB7/CBT → CBZ), not just on open. So the matrix must include an
     **LZMA2-compressed CB7 fixture** and a run through the **in-app conversion** path for each of
     CBR/CB7/CBT — otherwise an R8 gap in the codec lookup ships even though the smoke test went green.

3. **Baseline Profile.** Add a `:baselineprofile` Gradle module using the
   `androidx.baselineprofile` plugin + `androidx.benchmark:benchmark-macro-junit4`. One
   `BaselineProfileGenerator` instrumented test drives: cold start → library grid scroll → open a
   comic → page forward/back → pinch-zoom → back to library. Runs on the physical tablet (Android 13+
   target devices don't need root with Macrobenchmark ≥ 1.2). AGP then packages the generated profile
   into the release APK automatically. **Confirm the exact committed path and the extra wiring at
   implementation time** — it's more than "just apply the plugin": the `androidx.baselineprofile`
   plugin generates against a non-minified variant (it synthesizes `nonMinifiedRelease` /
   `benchmarkRelease` build types) and the app-under-test needs a profileable manifest entry. With the
   current plugin the committed output lands under `app/src/release/generated/baselineProfiles/`
   (variant-specific), **not** the legacy `app/src/main/baselineProfiles/baseline-prof.txt` location —
   so pin down the real path before wiring the Verification check below to it.

4. **CI release workflow.** Add `.github/workflows/release.yml`, triggered on push of a `v*` tag
   (e.g. `v1.0.0`). Steps: checkout, set up JDK 17 + the project's Gradle wrapper, reconstruct the
   keystore from secrets (`echo "$YATTA_KEYSTORE_B64" | base64 -d > release.jks`, then write
   `keystore.properties` pointing at it from `STORE_PASSWORD`/`KEY_PASSWORD`/`KEY_ALIAS` secrets —
   the same `keystore.properties` shape `app/build.gradle.kts` already reads locally, so no
   CI-specific branching in the build script), run `./gradlew assembleRelease`, then
   `softprops/action-gh-release` (or `gh release create`) to attach the resulting APK **and its
   `app/build/outputs/mapping/release/mapping.txt`** to a GitHub Release tagged with the pushed tag.
   Attaching `mapping.txt` is not optional: it's the only way to deobfuscate a crash from a CI-built
   release, and the runner workspace that produced it is destroyed when the job ends. The job needs
   `permissions: contents: write` (the default `GITHUB_TOKEN` is read-only on many repos, and
   `gh release create` / `action-gh-release` fail silently-ish without it). The keystore file and
   `keystore.properties` are written into the ephemeral runner workspace only — never committed, never
   persisted as a workflow artifact. Four new repo secrets: `YATTA_KEYSTORE_B64`,
   `YATTA_STORE_PASSWORD`, `YATTA_KEY_PASSWORD`, `YATTA_KEY_ALIAS`.

5. **Crash/ANR visibility stays adb-based**, per your call above: `adb logcat -d > crash.txt` (or
   `adb bugreport`) after a crash, since the device is always adb-reachable for the install step
   itself. No new code — but R8 obfuscates the stack, so reading `crash.txt` means deobfuscating it
   against the build's `mapping.txt` (`retrace`/`ndk-stack`-style). Keep the matching `mapping.txt` for
   every release you actually install: local builds leave it at
   `app/build/outputs/mapping/release/mapping.txt`; CI builds attach it to the Release (Approach
   step 4). A logcat stack you can't map back is the failure mode this guards against.

6. **Document the release loop.** A short "How to release" section (in the design doc, not a new
   permanent doc) covering: one-time keystore + GitHub secrets setup, the local repeat loop (bump
   `versionCode`/`versionName` in `app/build.gradle.kts`, `.\gradlew.bat assembleRelease`, `adb
   install -r app\build\outputs\apk\release\app-release.apk`), and the CI loop (bump version, commit,
   tag, `git push --tags`, download the signed APK from the new GitHub Release). Note the version is
   maintained in two places that can drift — the `versionName` in `app/build.gradle.kts` and the
   pushed `v*` tag; either keep them in lockstep by convention or derive `versionName` from the tag in
   CI so the Release name and the APK's reported version can't disagree.

## Tasks

1. Generate the release keystore with `keytool` (you run this — it's a secret-bearing local action,
   not something to script unattended) and create `keystore.properties` (gitignored) +
   `keystore.properties.example` (committed, placeholder values).
2. Add `.gitignore` entry for `keystore.properties` and any `*.jks`/`*.keystore` files.
3. Wire `signingConfigs.create("release")` in `app/build.gradle.kts`, reading from
   `keystore.properties`. When the file is missing, fail **only** the release build (leave the release
   `signingConfig` unconfigured/null, or gate the throw on a release task being in the graph) — do not
   use a top-level `error()` that would also break `assembleDebug`, `test`, and IDE sync.
4. Flip `isMinifyEnabled = true`, `isShrinkResources = true` on the `release` build type; point its
   `signingConfig` at `signingConfigs.release`. Uncomment `-keepattributes SourceFile,LineNumberTable`
   + `-renamesourcefileattribute SourceFile` in `app/proguard-rules.pro` so obfuscated release stacks
   keep line numbers.
5. Add explicit `-keep` rules to `app/proguard-rules.pro` for commons-compress's 7z/XZ codec
   service-loader entries and junrar, after identifying gaps from a real shrunk-build smoke test
   (start with no extra rules, add only what an actual `R8`-caused crash demands — don't pre-guess).
6. Add `androidx.baselineprofile` plugin + `androidx.benchmark:benchmark-macro-junit4` /
   `androidx.profileinstaller:profileinstaller` to `gradle/libs.versions.toml`; create the
   `:baselineprofile` module with one `BaselineProfileGenerator` test covering the journey in
   Approach step 3; apply the consumer side of the plugin to `app/build.gradle.kts`.
7. `assembleRelease`, install on the tablet via `adb install -r`, and smoke-test the full format
   matrix (CBZ/CBR/CB7/CBT/folder/PDF scan + open + zoom + page-grid + share) plus a cold start to
   confirm R8 and the Baseline Profile didn't break anything. The CB7 fixture must be **LZMA2-
   compressed** and the run must include the **in-app conversion** path (CBR/CB7/CBT → CBZ) — that's
   where the commons-compress/XZ `ServiceLoader` codec lookup actually fires; a stored/Deflate CB7 or
   open-only test won't catch an R8 gap there.
8. Base64-encode the keystore (`certutil -encode release.jks keystore.b64` on Windows, strip the
   header/footer lines; CRLF line endings in the output are harmless since the runner's `base64 -d`
   ignores whitespace) and add the four secrets (`YATTA_KEYSTORE_B64`, `YATTA_STORE_PASSWORD`,
   `YATTA_KEY_PASSWORD`, `YATTA_KEY_ALIAS`) to the GitHub repo's Settings → Secrets and variables →
   Actions (you do this step — it's pasting secrets into GitHub's UI, not something to script).
9. Add `.github/workflows/release.yml` implementing Approach step 4: `v*` tag trigger, `permissions:
   contents: write`, reconstruct keystore + `keystore.properties` from secrets, `./gradlew
   assembleRelease`, publish **both the APK and `mapping.txt`** to a new GitHub Release via the pushed
   tag.
10. Tag a real release (e.g. `v1.0.0`) and push it, confirm the workflow runs green and the Release
    has a downloadable, correctly signed APK attached.
11. Write `docs/features/ship-to-device/ship-to-device-design.md` documenting what was built, the
    keystore/secrets convention (local and CI), the final keep-rule list and why each was needed,
    the release loop runbook (local and CI paths), and the **crash-deobfuscation runbook** (where each
    release's `mapping.txt` lives and how to `retrace` a logcat stack against it).

## Dependencies

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| Macrobenchmark | `androidx.benchmark:benchmark-macro-junit4` | Latest stable (~1.4.x) | Verify exact stable (not `-alpha`) on Maven Central at implementation time |
| Profile Installer | `androidx.profileinstaller:profileinstaller` | Latest stable (~1.4.x) | Required for sideloaded APKs (no Play cloud-profile install): applies the bundled baseline profile on first run / next background dexopt — not literally "at install time", but it's why the profile takes effect at all without the Store |
| Baseline Profile Gradle plugin | `androidx.baselineprofile` | Matches `androidx.benchmark` version | Applied to both `app` and the new `:baselineprofile` module |

No change to Room/DataStore/Hilt/Coil/telephoto/commons-compress/junrar versions — this phase
consumes them as-is, it doesn't upgrade them.

## Verification

- `ktlintCheck` passes (the new `:baselineprofile` module's generator test follows existing Kotlin
  style).
- `assembleDebug` and `test` unaffected (this phase only touches the `release` build type and adds a
  new module).
- `assembleRelease` succeeds, produces a signed (non-debug-key) APK.
- Manual, on-device, release build: full format matrix scan + open + zoom + page-grid + share +
  cold start, with no R8-shrink-induced crashes.
- Manual: on a clean clone with no `keystore.properties`, confirm `assembleRelease` fails with a clear
  signing error (not a silent debug-key fallback) **while `assembleDebug` and `test` still succeed** —
  i.e. the failure is release-scoped, not a top-level config-time throw.
- Manual: `BaselineProfileGenerator` run completes and the generated profile (at the plugin's actual
  committed path — `app/src/release/generated/baselineProfiles/` with the current plugin, confirmed in
  Approach step 3, not assumed) is non-empty after the `:baselineprofile` module's generate task.
- Manual: pushing a `v*` tag triggers `release.yml`, the run goes green, and the resulting GitHub
  Release has a signed APK **and a `mapping.txt`** attached; the APK signature matches the local
  release key (`apksigner verify --print-certs` on both the locally built and CI-built APK should show
  the same certificate fingerprint).
- Manual: a deliberately-thrown crash in the release build, captured via `adb logcat`, deobfuscates
  cleanly with `retrace` against that build's `mapping.txt` (proves line numbers were kept and the
  retained map matches the shipped APK).
- Manual: confirm no secret material (keystore bytes, passwords) appears in workflow logs — GitHub
  masks registered secrets automatically, but verify the `base64 -d` and `keystore.properties`-write
  steps don't `echo` them unmasked.
