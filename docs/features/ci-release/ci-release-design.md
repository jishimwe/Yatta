---
type: design
feature: ci-release
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/ci-release
---

# CI & Release Mechanics - Design

Implemented 2026-07-17. Builds the continuous-integration half of the pipeline [[ship-to-device-design]]
never had, and hardens the release path so a release can't ship red, drifted, or mis-signed. See
[[ci-release-plan]] for the rationale; this doc records what was actually built.

## Overview

Before this, `release.yml` was the only workflow and it only fired on a `v*` tag — every commit to
`master` landed unverified, the release built and published **without** running the test suite, and
`versionName`-vs-tag drift was unchecked. Now a single reusable **verify** gate is the one definition
run by both **CI** (every push/PR) and **release** (before it signs) — six checks as of 2026-08-20:
ktlint → debug build → unit tests → Roborazzi goldens → baseline-profile compile → lint. (This phase
built four of them; the goldens and baseline-profile steps were added later by [[test-layer-design]].
`verify.yml` itself is the authority on the current list.) The release additionally refuses to proceed unless the tag matches `versionName`, verifies
the APK's signature, and publishes a checksum. No app or Gradle-dependency code changed — this phase
is entirely `.github/`, `release.ps1`, and docs.

## What was built

- `.github/workflows/verify.yml` (new): reusable `on: workflow_call` job. Checkout → JDK 21 (temurin)
  → `chmod +x gradlew` → `gradle/actions/setup-gradle@v4` (cache read-only off `master`) →
  `ktlintCheck` → `assembleDebug` → `testDebugUnitTest` → `lintDebug` → upload `verify-reports`
  (test + lint reports, `if: always()`). `permissions: contents: read`, `timeout-minutes: 20`. Needs
  no secrets — none of these tasks touch the release signing config. *(Two more steps landed after
  this phase — `verifyRoborazzi` and `:baselineprofile:compileNonMinifiedReleaseSources`, both from
  [[test-layer-design]] — and the artifact now also collects `outputs/roborazzi/**`. The four above
  are what this phase built.)*
- `.github/workflows/ci.yml` (new): `push` to `master` + `pull_request` into `master` (both with a
  shared `paths-ignore` YAML anchor for `docs/**`, `**/*.md`, `.obsidian/**`, `.idea/**`, `.claude/**`)
  + `workflow_dispatch`. `concurrency: ci-${{ github.ref }}` with `cancel-in-progress: true`. One job:
  `uses: ./.github/workflows/verify.yml`.
- `.github/workflows/release.yml` (hardened, not rewritten): added a `verify` job
  (`uses: ./.github/workflows/verify.yml`) that `build-and-release` now `needs`; a **Verify tag matches
  versionName** step (fails the release when `${GITHUB_REF_NAME#v}` ≠ the `versionName` parsed from
  `app/build.gradle.kts` via POSIX `sed`, with an explicit "couldn't parse" guard); a **Verify APK
  signature** step (`apksigner verify --print-certs` against
  the newest installed build-tools); a **Checksum** step (`sha256sum … > SHA256SUMS.txt`); the
  checksum file added to the Release `files:` list; and top-level `concurrency: release-${{ github.ref
  }}` with `cancel-in-progress: false`. All existing keystore-decode / signed-build / cleanup steps
  and the four `RELEASE_*` secrets are unchanged.
- `.github/dependabot.yml` (new): weekly `github-actions` and `gradle` update PRs
  (`open-pull-requests-limit: 5` on Gradle).
- `release.ps1` (guarded): it now aborts if `HEAD` is already
  tagged (`git tag --points-at HEAD`) or if `v$Version` already exists — so a failed `git tag` can't
  leave a stranded release under two version numbers.

  > **2026-08-08 update**: `release.ps1` no longer mutates `app/build.gradle.kts` at all — see the
  > superseding note on the "Version stays authoritative in `build.gradle.kts`" bullet below.

## Design decisions

- **One reusable verify workflow, called by both CI and release — not duplicated YAML.** The whole
  point of the gate is that CI and the release run *the same* checks; a copy-paste job would let them
  drift. `workflow_call` makes it one definition. Release's `verify` job and CI's `verify` job are the
  identical `uses:` line.
- **A single verify job, not one job per task.** For a project this size, chaining the four tasks in
  one job keeps the Gradle daemon and configuration cache warm across them — faster than paying
  per-job cache restore for four parallel jobs. Order is cheapest-fails-first (ktlint → build → test →
  lint) so a formatting slip doesn't wait on a full build. Verified locally: the four tasks together
  finish in ~50s warm (`BUILD SUCCESSFUL`, exit 0).
- **`testDebugUnitTest`, not `test`.** `test` also runs `testReleaseUnitTest` over the same source set
  — redundant CI time. The human loop's `.\gradlew.bat test` is unchanged.
- **Lint runs but doesn't block.** `app/build.gradle.kts` sets `lint { abortOnError = false }`
  deliberately; CI honors that and surfaces regressions through the uploaded report instead of failing
  the run. SARIF-to-code-scanning was considered and deferred (needs `security-events: write` and
  changes the failure semantics) — see Known gaps.
- **No secrets in the verify path.** The fail-loud signing gate in `app/build.gradle.kts:31-43` throws
  only for the exact task paths `:app:assembleRelease`/`:app:bundleRelease`, so `assembleDebug` /
  `testDebugUnitTest` / `lintDebug` all run on a bare checkout. This is what lets the same verify
  workflow run on untrusted PR forks without exposing the keystore.
- **`cache-read-only` off `master`.** Only `master` runs write to the shared Gradle cache; PR and tag
  runs read it. Avoids cache churn and stops a PR from poisoning the cache the release build reads.
- **Deliberately opposite concurrency policies.** CI cancels superseded runs on the same ref
  (`cancel-in-progress: true`) — the newest commit is all that matters. Release **never** cancels
  (`cancel-in-progress: false`) — interrupting a job mid-publish could leave a half-created Release;
  each tag is its own group so this only guards a duplicate run of the same tag.
- **Version stays authoritative in `build.gradle.kts`; CI enforces the tag, doesn't derive it.**
  Deriving `versionName`/`versionCode` from the tag in CI would make a locally built `assembleRelease`
  (the documented fallback loop) report a different version than the CI build of the same commit. The
  drift gate — parse `versionName`, compare to `${GITHUB_REF_NAME#v}`, fail loudly on mismatch —
  closes the gap `ship-to-device-design.md` flagged without adding that divergence. `release.ps1`
  remains the thing that keeps `versionName`/`versionCode`/tag in lockstep locally.

  > **Superseded 2026-08-08.** This decision was reversed: `app/build.gradle.kts` now reads
  > `versionCode`/`versionName` from `VERSION_CODE`/`VERSION_NAME` env vars (falling back to dev
  > literals), `release.yml` derives both deterministically from the pushed tag
  > (`major*1_000_000 + minor*1_000 + patch`), and `release.ps1` only tags and pushes — it no
  > longer touches the build file at all. The divergence risk this bullet worried about doesn't
  > materialize because the derivation is a pure function of the tag: a local
  > `assembleRelease` with the same `VERSION_CODE`/`VERSION_NAME` set reproduces the exact CI
  > version. See `release.ps1`, `.github/workflows/release.yml`, and `app/build.gradle.kts`'s
  > `defaultConfig` block.
- **The parse is POSIX `sed`, not `grep -P`.** The first version used `grep -oP '…\K…'`; PCRE `grep`
  aborts with "supports only unibyte and UTF-8 locales" on a non-UTF-8 locale and returns an empty
  string — which would block *every* release with a confusing mismatch error if a runner ever came up
  non-UTF-8. Caught locally before any real tag (git-bash here is non-UTF-8, so it reproduced the
  failure directly). Replaced with `sed -n 's/…versionName…"\([^"]*\)".*/\1/p' | head -n1` plus a
  `[ -z "$name" ]` guard so a genuine parse failure is an explicit error, not a silent mismatch.
- **Drift check runs first, before JDK/keystore setup.** Fail fast: a bad tag costs one `sed`, not a
  full toolchain provision + build.
- **Docs-only `paths-ignore`, with the required-checks caveat documented.** This repo has heavy
  `docs/**`/`.md` churn; `paths-ignore` skips CI only when *every* changed file matches, so mixed
  commits still run. **If branch protection with required checks is ever enabled, a path-skipped
  required check stays "Expected — waiting" forever and blocks the merge** — at that point either drop
  `paths-ignore` or add a companion always-green job. Flagged in both `ci.yml` and here so it's a
  decision, not a surprise.
- **`apksigner` located dynamically.** `ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1`
  picks the newest installed build-tools rather than pinning a version that a runner-image update
  could remove.
- **GitHub Actions pinned by major tag, kept current by Dependabot.** Commit-SHA pinning is a stricter
  supply-chain posture but overkill for a personal repo; Dependabot manages the tags cleanly and would
  manage SHAs too if that's ever wanted.

## How to read a red CI run

1. Open the failed run under the repo's **Actions** tab → the `verify` job → the red step names the
   failing task (`Ktlint` / `Assemble debug` / `Unit tests` / `Verify Roborazzi goldens` /
   `Compile baseline profile module` / `Android lint`).
2. Download the **verify-reports** artifact from the run summary for the full test HTML/XML, the
   lint report (`lint-results-debug.html`) and the Roborazzi diffs (`outputs/roborazzi/**`) — the
   same files a local `.\gradlew.bat` run produces under `app/build/`.
3. Reproduce locally with the exact task, e.g. `.\gradlew.bat testDebugUnitTest`. **Exception:
   `verifyRoborazzi`.** It is a CI-only gate and expected-fails on the Windows dev machine against
   CI-recorded Linux goldens, so a local run tells you nothing — use `compareRoborazzi` to eyeball
   the diff, and dispatch `record-goldens.yml` to accept an intended change. A red goldens step is
   the one failure this recipe cannot reproduce locally, which is how it went unnoticed for four
   pushes in 2026-08 (#63, #64).

## Verified

- Local `.\gradlew.bat ktlintCheck assembleDebug testDebugUnitTest lintDebug` → `BUILD SUCCESSFUL`,
  exit 0 (confirms the CI gate is green on current `master`).
- Workflow YAML is well-formed (three workflows + dependabot; the `paths-ignore` anchor resolves).

## Known gaps

- **~~Not yet exercised on GitHub.~~ Closed 2026-07-18.** Both halves have run for real since: every
  push to `master` triggers `ci.yml`, and the release path proved itself end-to-end on **v1.0.4**
  (run 29634376649, 12m45s — keystore decode, signed build, `apksigner` verify, checksum, published
  Release), with v1.0.5 and v1.0.6 following. The plan's Task 6 dry-run was overtaken by the real
  thing; `v1.0.3` remains a dead tag from the pre-green attempt. See [[project-state-2026-07-18]]
  Addendum 2.
- **Lint is report-only** — *no issue: deliberate, and matched to the build config.* No SARIF upload
  or code-scanning integration, and `abortOnError = false` means a new lint warning won't fail CI.
  Revisit if lint noise ever needs a hard gate; the 2026-08-19 audit measured zero lint errors, so it
  doesn't yet.
- **No instrumented / `connectedAndroidTest` coverage in CI — the emulator will not boot on this
  repo's runners.** *(Corrected 2026-08-20. This bullet previously said instrumented CI was skipped
  because emulator jobs are "slow/flaky" and that `instrumented.yml` "was not built". Both are
  wrong, and the mistake matters: it reads as a preference, which invites a fix that has already
  failed.)* The plan's §7 workflow **was** built, dispatched four times across two independent
  mechanisms — GMD and `reactivecircus/android-emulator-runner` — and failed at the same point every
  time: the emulator process never starts. It was deleted at `0e058c3` rather than committed red.
  The attempt table, symptoms and the nested-virtualisation diagnosis are in
  [[test-layer-design]] § *Known gaps*; that section is authoritative here and this doc must not
  restate it. Consequence for any future attempt: adding an instrumented lane is **not** a workflow
  edit — it starts by re-testing whether the emulator boots on the runners this repository gets, and
  a lane on the release path is blocked by exactly the same thing as a lane on push. See #77.
  Baseline-profile generation stays the manual physical-tablet step from [[ship-to-device-design]].
