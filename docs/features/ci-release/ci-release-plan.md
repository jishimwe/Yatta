---
type: plan
feature: ci-release
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/ci-release
---

# CI & Release Mechanics - Plan

> **Implemented 2026-07-17** — see [[ci-release-design]] for what was built. Built as planned with no
> scope deviations: `verify.yml` (reusable gate), `ci.yml` (push/PR), hardened `release.yml`
> (verify + version/tag drift gate + `apksigner` + checksum + never-cancel concurrency),
> `dependabot.yml`, and the `release.ps1` already-tagged guard. The optional emulator job (§7) was
> not built. The Task 6 end-to-end release dry-run (real/pre-release tag + `RELEASE_*` secrets) is the
> one remaining user-run step.

## Context

[[ship-to-device-design]] built the **release** half of the pipeline — a `v*`-tag-triggered
`release.yml` that signs, R8-shrinks, and publishes an APK + `mapping.txt` to a GitHub Release, plus
a `release.ps1` bump/commit/tag/push helper. What it never built is the **continuous-integration**
half. Today:

- **Nothing runs on push or PR.** The only workflow in `.github/workflows/` is `release.yml`, and it
  only fires on a `v*` tag. Every commit to `master` (this repo is trunk-based — work lands straight
  on `master`, no feature branches) lands with **zero** automated verification. `ktlintCheck`, `assembleDebug`,
  and `test` are run by hand, or not at all.
- **The release ships unverified.** `release.yml`'s job is checkout → build → publish. It never runs
  the unit suite or ktlint, so a red `master` can be tagged and shipped as a signed Release with a
  failing test suite and nobody the wiser.
- **Version drift is unchecked.** `ship-to-device-design.md` explicitly calls this out: `versionName`
  in `app/build.gradle.kts` and the pushed `v*` tag are two independent sources of truth kept "in
  lockstep by convention." Nothing fails the build if they disagree, so the Release page can name
  `v1.0.3` while the installed APK reports `1.0.2`.
- **No integrity/signature gate in CI.** `apksigner verify --print-certs` and the SHA-256 of the APK
  are manual runbook steps, so a mis-signed or corrupted artifact isn't caught before it's published.

This is a single-developer, no-store, sideload-only app (`docs/comic-reader-android-plan.md:21`), so
"proper CI/release mechanics" here does **not** mean Play publishing, staged rollout, or a crash-
telemetry SDK — those are out of scope for the same reasons [[ship-to-device-plan]] excluded them.
It means: **every change is verified before it lands, every release is verified before it ships, and
the version can't drift.**

## Scope

**Included:**

1. **A reusable verify workflow** (`.github/workflows/verify.yml`, `on: workflow_call`) that runs the
   project's own quality gate — `ktlintCheck`, `assembleDebug`, unit `test` (JUnit 5), Android
   `lintDebug` — with Gradle caching, and uploads test/lint reports as artifacts. One definition,
   called by both CI and release, so they can never diverge.
2. **A CI workflow** (`.github/workflows/ci.yml`) that calls `verify` on every push to `master`, every
   PR into `master`, and on-demand (`workflow_dispatch`), with docs-only path filtering and
   cancel-superseded concurrency.
3. **Hardening `release.yml`** so a release **cannot ship red or drifted**: it first calls the same
   `verify` workflow, then gates on a **version/tag consistency check** (the pushed tag must equal
   `versionName`), builds the signed APK, verifies its signature with `apksigner`, and publishes the
   APK + `mapping.txt` + a **SHA-256 checksum file** to the Release. Release-scoped concurrency that
   never cancels a publish mid-flight.
4. **Version single-source-of-truth**: keep `versionName` in `app/build.gradle.kts` authoritative
   (what `release.ps1` already bumps), and enforce it against the tag in CI — no derive-from-tag magic
   that would change local builds.
5. **Dependency hygiene** (`.github/dependabot.yml`): weekly PRs to keep the pinned GitHub Actions and
   Gradle dependencies current, since CI is the only place they're exercised.
6. **Docs**: a `ci-release-design.md` runbook covering the CI/release flow, the version-drift gate,
   the reusable-workflow shape, and how to read a failed CI run.

**Excluded:**

- **Instrumented / `connectedAndroidTest` in blocking CI.** Emulator jobs are slow and flaky, and the
  Baseline Profile must be generated on the physical 120 Hz tablet (an emulator can't reproduce the
  panel — see [[ship-to-device-design]]). Baseline-profile generation stays the manual on-device step
  it already is. An **optional, non-blocking** on-demand emulator job is sketched in Approach §7 but is
  not part of the core deliverable.
- **Play Store publishing, AAB, staged rollout, data-safety form, Fastlane.** No store in the loop —
  same call as [[ship-to-device-plan]].
- **Crash/telemetry SDK (Crashlytics/Sentry/ACRA).** No network egress for crash data; `adb logcat` +
  `retrace` against the published `mapping.txt` stays the mechanism.
- **Branch protection / required-status-checks enforcement.** Trunk-based, single dev — CI is a signal,
  not a merge gate. (The workflows are written so protection *could* be turned on later; see the
  path-filtering caveat in Approach §2.)
- **Any change to app runtime code.** This phase touches only `.github/`, `release.ps1` (optional
  version-read reuse), and docs. No Kotlin, no Gradle dependency versions.

## Approach

### 1. Extract the quality gate into a reusable `verify` workflow

Create `.github/workflows/verify.yml` with `on: workflow_call` and one job. A single job (not one job
per task) keeps the Gradle daemon and configuration cache warm across the four tasks — for a project
this size that's faster than paying per-job cache restore. Tasks run in cheapest-fails-first order so
a formatting slip doesn't wait on a full build.

```yaml
name: Verify

on:
  workflow_call:

permissions:
  contents: read

jobs:
  verify:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    steps:
      - uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "21"

      - name: Make Gradle wrapper executable
        run: chmod +x ./gradlew        # repo authored on Windows — no exec bit tracked

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          # Only master writes the shared cache; PR runs read it (avoids cache poisoning + churn).
          cache-read-only: ${{ github.ref != 'refs/heads/master' }}

      - name: Ktlint
        run: ./gradlew ktlintCheck

      - name: Assemble debug
        run: ./gradlew assembleDebug

      - name: Unit tests
        run: ./gradlew testDebugUnitTest        # JUnit 5 via useJUnitPlatform()

      - name: Android lint
        run: ./gradlew lintDebug                 # abortOnError=false — reports, doesn't block

      - name: Upload reports
        if: always()                              # reports are most useful when something failed
        uses: actions/upload-artifact@v4
        with:
          name: verify-reports
          path: |
            app/build/reports/tests/**
            app/build/test-results/**
            app/build/reports/lint-results-*.*
          if-no-files-found: ignore
```

Notes:
- **No secrets needed.** `assembleDebug`/`testDebugUnitTest`/`lintDebug` never touch the release
  signing config — the fail-loud gate in `app/build.gradle.kts:31-43` only throws for the exact task
  paths `:app:assembleRelease`/`:app:bundleRelease`, so the whole verify job runs on a clean checkout
  with no keystore.
- **`testDebugUnitTest`, not `test`.** `test` also runs `testReleaseUnitTest` over the same source
  set — redundant for CI. (Local `./gradlew.bat test` is unchanged; that's the human loop.)
- **Lint is non-blocking**, matching the intentional `lint { abortOnError = false }` in the build. The
  report is uploaded so regressions are visible without failing the run. (Optional upgrade: emit SARIF
  and push to GitHub code scanning — needs `security-events: write` — deferred, noted in the design
  doc.)

### 2. CI workflow — `ci.yml`

```yaml
name: CI

on:
  push:
    branches: [master]
    paths-ignore: &docs
      - "docs/**"
      - "**/*.md"
      - ".obsidian/**"
      - ".idea/**"
      - ".claude/**"
  pull_request:
    branches: [master]
    paths-ignore: *docs
  workflow_dispatch:

# Supersede an in-flight run on the same ref; a newer commit is what we care about.
concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: true

permissions:
  contents: read

jobs:
  verify:
    uses: ./.github/workflows/verify.yml
```

- **`paths-ignore`** skips CI for docs-only commits — this repo has heavy `docs/**` churn, and
  `paths-ignore` only skips when *every* changed file matches, so a mixed code+docs commit still runs.
  The anchored YAML alias (`&docs`/`*docs`) keeps the push and PR lists identical.
- **Caveat if branch protection is ever enabled:** a required check that is *path-skipped* stays
  "Expected — waiting" forever and blocks the merge. If required checks are turned on later, either
  drop `paths-ignore` or add a companion always-green job. Called out here so the trade-off is a
  decision, not a surprise.
- **Concurrency cancels superseded runs** on the same branch/PR — right for a fast-moving single-dev
  trunk. (Release concurrency is deliberately different — §3.)

### 3. Harden `release.yml`

Three changes, no rewrite:

**(a) Gate the release on `verify` first.** Add a job that calls the reusable workflow, and make the
existing build job `needs` it. A red `master` can no longer be tagged into a shipped Release.

**(b) Version/tag consistency gate** — closes the drift gap `ship-to-device-design.md` flagged. Before
building, parse `versionName` out of `app/build.gradle.kts` and assert it equals the tag minus its
leading `v`; fail loudly otherwise.

```yaml
      - name: Verify tag matches versionName
        run: |
          tag="${GITHUB_REF_NAME#v}"
          name=$(grep -oP 'versionName\s*=\s*"\K[^"]+' app/build.gradle.kts)
          echo "tag=$tag  versionName=$name"
          if [ "$tag" != "$name" ]; then
            echo "::error::Tag v$tag does not match versionName $name in app/build.gradle.kts"
            exit 1
          fi
```

**(c) Verify the signature + publish a checksum.** After `assembleRelease`, run
`apksigner verify --print-certs` (turning the manual runbook step into an automated gate — a
mis-signed APK fails the release) and emit a `SHA256SUMS.txt` so a downloaded APK can be integrity-
checked. Add both to the `files:` list of the existing `softprops/action-gh-release@v2` step.

```yaml
      - name: Verify APK signature
        run: |
          BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
          "$BT/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk

      - name: Checksum
        run: |
          cd app/build/outputs/apk/release
          sha256sum app-release.apk > SHA256SUMS.txt
```

**(d) Release-scoped concurrency that never cancels.** A release must never be interrupted mid-publish.

```yaml
concurrency:
  group: release-${{ github.ref }}
  cancel-in-progress: false
```

The keystore-decode / signed-build / `Clean up keystore` steps and the four `RELEASE_*` secrets are
**unchanged** — this phase only bolts verification, a drift gate, and integrity onto the front and
back of the build that already works.

### 4. Version single-source-of-truth

Keep the existing model: **`versionName` in `app/build.gradle.kts` is authoritative**; `release.ps1`
bumps it (and increments `versionCode`), commits, tags `v$Version`, and pushes. The CI gate in §3(b)
enforces that the tag can't disagree. This is preferred over *deriving* `versionName`/`versionCode`
from the tag in CI, because deriving would make a locally built `assembleRelease` (the documented
fallback loop) report a different version than a CI build of the same commit — more magic, worse
reproducibility, for a single-dev app that already has `release.ps1`. Optional tiny hardening:
`release.ps1` could refuse to bump if `HEAD` is already tagged, and CI could assert `versionCode`
strictly increased vs. the previous tag — both noted as nice-to-haves, not required.

### 5. Dependency hygiene — `dependabot.yml`

```yaml
version: 2
updates:
  - package-ecosystem: github-actions
    directory: "/"
    schedule: { interval: weekly }
  - package-ecosystem: gradle
    directory: "/"
    schedule: { interval: weekly }
    open-pull-requests-limit: 5
```

CI (§2) is exactly what makes these PRs safe to review — each dependency bump is a PR whose `verify`
run tells you whether ktlint/build/tests still pass. Actions are currently tag-pinned (`@v4`, `@v2`);
Dependabot keeps those tags current. (Commit-SHA pinning of third-party Actions is a stricter supply-
chain posture — deferred and noted in the design doc; overkill for a personal repo, and Dependabot
manages it cleanly if ever wanted.)

### 6. Design doc

`docs/features/ci-release/ci-release-design.md` after implementation: the two-workflow shape (why
`verify` is reusable and called by both), the version-drift gate, the deliberately-different
concurrency policies (cancel on CI, never-cancel on release), what each uploaded report is for, the
lint-SARIF and SHA-pinning deferrals, and a "reading a red CI run" pointer.

### 7. (Optional, non-blocking) On-demand instrumented tests

Sketched for completeness, **not** in the core scope. A separate `instrumented.yml` on
`workflow_dispatch` (and/or a nightly `schedule`) using `reactivecircus/android-emulator-runner` with
an API-34 AVD on a KVM-enabled `ubuntu-latest` runner, running `connectedDebugAndroidTest`. Kept off
the per-push path because it's slow/flaky and can't exercise the 120 Hz panel the profile targets.
Baseline-profile generation stays the manual physical-tablet step from [[ship-to-device-design]].

## Tasks

1. Add `.github/workflows/verify.yml` (Approach §1). Verify locally first that the four tasks pass:
   `.\gradlew.bat ktlintCheck assembleDebug testDebugUnitTest lintDebug`.
2. Add `.github/workflows/ci.yml` calling `verify` (Approach §2). Push a trivial code change to a
   throwaway branch / PR and confirm the run goes green and uploads `verify-reports`.
3. Harden `.github/workflows/release.yml` (Approach §3): add the `verify` gate job + `needs`, the
   version/tag consistency step, the `apksigner verify` + `SHA256SUMS.txt` steps and their entries in
   the release `files:` list, and the release-scoped `concurrency` block.
4. Add `.github/dependabot.yml` (Approach §5).
5. (Optional) Small `release.ps1` guard: refuse to bump when `HEAD` is already tagged.
6. Dry-run the release path end-to-end on a **pre-release tag** (e.g. `v0.0.1-ci-test`) with the four
   `RELEASE_*` secrets set, to confirm: `verify` runs first, the drift gate passes for a matching
   tag *and fails for a deliberately mismatched one*, `apksigner` prints the release cert, and the
   Release carries APK + `mapping.txt` + `SHA256SUMS.txt`. Delete the test tag/Release after.
7. Write `docs/features/ci-release/ci-release-design.md` (Approach §6).

## Dependencies

No Gradle dependencies and no app code change. New GitHub Actions (all first-party or already used by
`release.yml`), pinned by major tag and kept current by Dependabot:

| Action | Version | Already in repo? |
|---|---|---|
| `actions/checkout` | `v4` | yes (release.yml) |
| `actions/setup-java` | `v4` | yes |
| `gradle/actions/setup-gradle` | `v4` | yes |
| `actions/upload-artifact` | `v4` | new |
| `softprops/action-gh-release` | `v2` | yes |
| `reactivecircus/android-emulator-runner` | `v2` | new — **optional §7 only** |

## Open questions

Defaults chosen; listed only where the choice is reversible and worth a sentence.

- **Docs-path filtering vs. future required checks.** Defaulting to `paths-ignore` (saves CI on the
  frequent docs-only commits). If branch protection with required checks is ever enabled, revisit per
  the §2 caveat. Low-stakes, easily reverted.
- **Optional emulator job (§7).** Left out of core scope by default; add later on-demand if a reader-
  gesture or DB-migration regression ever needs instrumented coverage in CI.

## Verification

- `verify.yml`, `ci.yml`, `dependabot.yml` are valid workflow YAML (Actions parses them; no red "invalid
  workflow file" banner).
- A PR / branch push with a code change triggers `ci.yml` → `verify`, goes **green**, and attaches a
  `verify-reports` artifact; a docs-only commit triggers **no** run.
- A deliberately introduced ktlint violation, a compile error, and a failing unit test each turn the
  `verify` run **red** at the expected step (proves the gate actually gates).
- `assembleDebug`, `testDebugUnitTest`, and `lintDebug` still succeed with **no keystore/secrets**
  present (the release fail-loud gate stays release-scoped).
- On a **pre-release test tag**: `release.yml` runs `verify` first; the version/tag gate **passes** for
  a tag matching `versionName` and **fails** for a mismatched one; `apksigner verify --print-certs`
  prints the release certificate; the GitHub Release carries the signed APK, `mapping.txt`, and
  `SHA256SUMS.txt`; and `sha256sum -c` against the downloaded APK checks out.
- Release concurrency does **not** cancel an in-flight publish (config inspection + the test-tag run).
- No secret material appears unmasked in any workflow log.