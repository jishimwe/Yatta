---
type: reference
tags:
  - type/reference
---

# Yatta — Project State Audit (2026-08-19)

The fourth full-project audit. Static and build-level: the full local gate, the API 36 Gradle
Managed Device suite, the CI run history, the Android lint report, resource and source-tree
sweeps, and a docs-vs-evidence pass. No hardware session — the 2026-08-13 device pass
([[window-adaptivity-design]], #30/#31/#47) is still the most recent on-device evidence, and this
audit does not contradict it, but it does raise one question that only a device can answer.
Findings are filed as **#63–#77**, labelled `audit-2026-08-19`.

## Executive summary

**The code is in good health. The machinery around it is not, and the gap has started costing
real defects.**

The quality signals are strong: 835 unit tests pass, Android lint reports **zero errors**, and
every targeted sweep came back clean — every lazy list carries a stable key, every archive stream
is `use`-closed, there is not one `TODO`/`FIXME` in 281 main sources, and the only three hardcoded
UI strings are inside `@Preview` fixtures.

But `master` is broken in two independent ways that nobody had seen:

- **11 Roborazzi goldens are stale**, red since 2026-08-18, across four consecutive pushes. No
  release can ship.
- **9 instrumented tests fail** in `SettingsSheetContentTest`, red since `36df48c`.

Neither is a subtle regression. Both are the mechanical consequence of settings-sheet work that
landed correctly (#33/#34/#35/#36) — and in both cases the machinery that would have said so
either does not run (`verify.yml` has no instrumented lane) or runs where nobody looks (CI's
golden step, on a Windows dev machine that is told to ignore `verifyRoborazzi` locally). One
commit, `36df48c`, shipped with six stale goldens *and* nine red tests, and CI reported it as a
settings-golden failure.

The same silence produced the documentation half of this audit: `docs/Home.md` serves a stale
feature index above the generated one, `CLAUDE.md` is wrong on five counts (two of them because
dependabot merges invalidated it and nothing reconciles them), #30 was closed while its own
closing comment said the work was unverified, and 25 design docs describe gaps that no issue
tracks.

The 2026-08-10 audit named this exact risk — *"project status lives in prose that nothing
verifies"* — and answered it by moving state into GitHub Issues. **That decision worked.** The
seed backlog #18–#41 is essentially drained and every feature shipped since carries a matched
plan/design pair. What this audit finds is the **next layer of the same problem**: each guard that
was built — `track.py check`, the pre-push hook, CI — has a blind spot precisely where the drift
now lives. The fix is not more prose. It is four small extensions to guards that already exist.

## Evidence

Run 2026-08-19 on JBR 21 (`PyCharm 2025.2.1.1/jbr`; Android Studio's bundled JBR is still broken —
`lib/jvm.cfg` missing, unchanged since 2026-08-12).

| check | result |
|---|---|
| `ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin` | **BUILD SUCCESSFUL** in 1m 54s |
| Unit tests | **835 / 835**, 0 failed, 0 skipped |
| `pixelTabletApi36DebugAndroidTest` | **165 / 174**, **9 failed** — `BUILD FAILED` in 13m 7s |
| Android lint | **0 errors**, 110 warnings, 2 hints |
| `python docs/tools/track.py check` | consistent |
| CI on `master` (`681259e`) | **failure** — `verifyRoborazzi`, 11 goldens |
| Sources | 281 main · 101 unit-test · 28 instrumented · 77 goldens |

Targeted sweeps, all clean: `TODO`/`FIXME`/`HACK` (0), `runBlocking` in main (0),
`printStackTrace`/`println` (0), lazy `items()` without a stable key (0 of 9), hardcoded `Text("…")`
outside previews (0 of 3).

## Actionable points

### P0 — blocking

**1. `master` is red; releases are blocked (#63).** Eleven goldens across four test classes, grown
over four consecutive pushes:

| run | commit | failing |
|---|---|---|
| 32193777445 | `4b8d664` write-consent toggle | 2 |
| 32199545196 | `366d42d` direction-pill default | 2 |
| 32206198605 | `36df48c` library group → Settings | 8 |
| 32288145664 | `681259e` comic sheet edits (#61) | 11 |

`SettingsSheetGoldenTest` ×2, `SettingsLibrarySectionGoldenTest` ×2, `LibraryScreenGoldenTest` ×4,
`RoborazziPreviewParameterizedTests` ×3. `release.yml` is gated on `verify.yml`, so nothing ships
until `record-goldens.yml` is dispatched. #63 previously named only `SettingsSheetGoldenTest` —
under a fifth of the real set — and has been rewritten.

**2. Nine instrumented tests fail in `SettingsSheetContentTest` (#76).** Every failing target sits
in the lower half of the sheet — Appearance, Metadata, About. Nothing above the Library group
fails. Five assert `assertIsDisplayed()` on an off-viewport row; four click one and get `[]` back,
because Compose's `performClick()` does not scroll and dispatches at an off-screen centre.

Cause is `36df48c`: it inserted a sixth group (Library) at the **top** of a sheet capped at
`AnchoredGlassSheet`'s 70%, and renamed `showsAllFiveSectionGroups` → `showsAllSixSectionGroups`
while keeping the bare `assertIsDisplayed()` style. That assertion now requires six section labels
to be simultaneously visible in a viewport that fits about four. The content *is* scrollable
(`SettingsSheetContent.kt:81,97`); the tests never scroll.

**The product question underneath must not be skipped.** The 2026-08-10 pass verified *"the sheet
scrolls at `fontScale 2.0` and the last row is reachable"* — before #34 added a sixth group and
#33/#35/#36 added rows. Whether About/version is still reachable on a real Tab S11 at large font
scales is now **unverified**. Check it alongside #62 before accepting this as test-only.

**3. CI has no instrumented lane (#77).** `verify.yml` runs ktlint → assemble → unit tests →
goldens → baseline profile → lint. The 174 instrumented tests — real Room, real DataStore, real
Workers, every screen's semantics — run only when a human types a 13-minute GMD task. `lintDebug`
catches androidTest *classpath* divergence and `compileDebugAndroidTestKotlin` catches androidTest
*source* errors; neither executes an assertion. Cheapest correct fix is to gate `release.yml` on
an instrumented run, leaving `ci.yml` fast.

**4. Nothing tells you master is red (#64).** The pre-push hook runs `ktlintCheck` +
`track.py check`; neither sees a golden. `verifyRoborazzi` is documented as expected-fail on this
Windows machine, so the one task that would catch it is the one we tell ourselves to ignore
locally. A pre-push warning on touched-composable-with-golden, plus a `workflow_run` notifier on
red, closes the loop.

### P1 — tracking integrity

**5. `Home.md` has two feature indexes (#65).** A hand-written one at lines 50–154 (63 features)
above the generated one at 155–252 (68). **22 rows disagree**; three substantively —
`crash-visibility` planned→implemented, `window-adaptivity` in-progress→implemented,
`audit-housekeeping` planned→in-progress — and five features are absent entirely.
`track.py check` cannot see it: `docs/tools/track.py:398` tests `render_index(...) not in current`,
and containment is satisfied by the generated block alone. The guard is structurally blind to the
105 lines directly above what it guards.

**6. #30 was closed `COMPLETED` over its own "Still unverified — blocked" (#66).** Four SAF
Reconnect checklist lines have never run, because #47 established that unmounting a volume does not
produce `GrantMissing`. That debt now survives only in an unchecked plan box — which is why
`track.py board` reports saf-grant-recovery in-progress at 8/9 with no issue behind it — and in a
`CLAUDE.md` sentence citing the closed issue. Under this project's own rule, invisible.

**7. 25 design docs have Known gaps with no issue number (#67),** against the convention stated in
both `CLAUDE.md` and `Home.md`. Most are stale "not device-verified" notes the 08-10/08-13 passes
already answered. Real and untracked: webtoon scroll-offset resume (now #68), the page-filter
`RenderEffect` perf risk never profiled, mark-series-unread with no undo, the uncovered SAF tree
walk, the `baselineprofile` alpha pin, and window-adaptivity's DeX/split-screen cells.

**8. `CLAUDE.md` is stale on five counts (#74)** — Kotlin 2.2.10 (really 2.4.10), Roborazzi 1.70.0
(really 1.71.0), "v1.0.6 is the latest release; v1.0.7 is pending (#40)" (v1.0.7 shipped
2026-08-12, #40 closed), the #30 citation, and the latest-audit pointer. **Two drifted because
dependabot did its job** — #53 and #55, merged 2026-08-14, silently invalidated the Core Tech Stack
table. The rest of that table verifies clean, Room v7 included. Same shape as #63: a merged commit
invalidates a doc and no check reconciles them. `track.py check` should diff the table against
`gradle/libs.versions.toml`; that alone catches both, locally, on the offending push.

### P2 — code health

**9. A real product gap: webtoon/continuous resume (#68).** Progress is stored per page index —
correct for Single and Spread, wrong for a strip several screens tall, so reopening lands at the
top of the strip. Documented since `reader-engine-design` §1 and never tracked. Sharpened by
[[reader-mode-default-design]]: a Spread/Single seed is inert because window width overrides it, so
`defaultReadingMode` **only** does anything for the two modes carrying this defect. Best folded
into [[comic-identity-plan]]'s `MIGRATION_8_9`, which is already re-keying `ReadProgress`, rather
than spending a schema version of its own — worth deciding before comic-identity starts.

**10. Twenty files break the 300-line cap, and the worst are growing (#69).** `ReaderViewModel.kt`
is **759** (2.5×) and grew in both of the last two reader commits. `ReaderScreenContent.kt` is
**681** — [[reader-display-panel-design]] flagged it at **561** on 2026-08-05, so it gained 120
lines in two weeks while carrying a written note that it was already too big.
`AnchoredGlassSheet.kt` (571) already has [[anchored-modals-plan]] as its fix. `style-guide.md`
states the cap twice as absolute; the codebase breaks it twenty times. Either pay down the top
three or write the exemptions down.

**11. 34 unused resources ship in the APK (#70)** — 24 strings, 7 colors, 2 drawables, 1 plurals.
Mostly fossils: `metadata_edit_*` from the retired `MetadataEditSheet`, `cover_actions_*` from the
retired `CoverActionsSheet`, `home_open_*` from a home screen that no longer exists, six
hero/series eyebrows superseded by `YattaHero`. The colors and drawables are Android Studio
template leftovers (`purple_200`, `teal_700`, `ic_launcher_foreground`) — genuinely dead, since the
adaptive icon references `@color/` and `@mipmap/`, not the same-named drawables. Dead code has been
flagged in three prior audits; this is the mechanical, lint-enumerated part of it.

**12. Eight quantity strings use `%d` + an English noun instead of `<plurals>` (#71).** English
hides it; a locale with `few`/`many` breaks it. Worth doing because the project is not English-only
in spirit — it already ships RTL handling, a title-language setting with Rōmaji write-back, and a
bidi-isolation helper with its own test. Four `<plurals>` already exist, so the pattern is
established.

**13. The launcher icon has no `<monochrome>` layer (#72),** so Yatta opts out of Android 13+
themed icons — on the Tab S11 this is built for, every other icon on the home screen takes the
wallpaper tint and Yatta's does not. `minSdk` 34 means every install sees it. First surface a user
meets, and the only one that renders outside our own theming.

**14. Compiler and lint nits (#73).** Two redundant `!!` the compiler warns about on every CI run
(`ComicNameParser.kt:96`, `ReaderViewModel.kt:372`), an `EmptySuperCall`, three `ObsoleteSdkInt`,
and two judgement calls (a `SdCardPath` false positive inside a preview fixture; the `OldTargetApi`
policy at `targetSdk 36` / `compileSdk 37`).

**15. 31 dependency updates queued (#75).** Dependabot is healthy — five merged 2026-08-14 — but
`open-pull-requests-limit: 5` weekly drains slower than the queue fills. `compose-bom` is seven
releases behind (`2026.01.01` → `2026.08.00`); material3-adaptive, lifecycle and navigation are
each a minor behind. **Do not bulk-bump**: `concurrent-futures` and `exifinterface` are deliberate
`constraints {}` pins whose conflicts surface only at `generateDebugAndroidTestLintModel`, and
`kotlinx-coroutines-test` was already reverted once for it (#56, `0c8ed4e`). Separately, Dependabot
**security** alerts are disabled on the repository.

## Suggested order

1. **#63 then #76** — get master green. Dispatch `record-goldens.yml`, review, pull; then scroll
   the nine settings tests. Everything else is easier once CI is a signal again.
2. **#77 + #64** — the two lanes that should have caught them. Gate `release.yml` on an
   instrumented run; add the golden warning and the red-master notifier. Do these *while* the pain
   from step 1 is fresh, not after it fades.
3. **#74 + #65** — the two doc-drift fixes, each landing its `track.py check` extension in the same
   commit. Cheap, and they stop the next audit re-finding them.
4. **#70 + #73 + #72** — one mechanical cleanup pass; #73's `ObsoleteSdkInt` folder merge and #72's
   monochrome layer edit the same two files, so do them together.
5. **#66 + #67 + the #76 device question** — the tracking reconciliation, staged so the checklist
   is ready for the next hardware session (which also owns #62, #60, #49).
6. **#68 decision** — fold the scroll-offset column into `MIGRATION_8_9` or not. Must be settled
   *before* [[comic-identity-plan]] starts, not after.
7. **#69, #71, #75** — background debt, drawn from as capacity allows.

The queued build order from [[project-state-2026-08-10]] is otherwise unchanged: **5c-A Search →
comic-identity → 5c-D**.

## Verified this session — do not re-investigate

- **The local gate is genuinely green.** All five tasks, 835 unit tests, zero lint errors. CI's
  steps 1–8 pass on the runner too; the CI failure is goldens and nothing else.
- **165 of 174 instrumented tests pass.** The nine failures are confined to one class and one
  cause (#76); real Room, real DataStore, Worker and decode suites are unaffected.
- **Room is consistent at v7.** `version = 7` in `YattaDatabase.kt:13`, seven schema JSONs on disk,
  `MIGRATION_6_7` landed with #61.
- **Resource discipline holds.** No `TODO`/`FIXME`, no `runBlocking` in main, no stray
  `println`/`printStackTrace`, every `ComicSource` stream `use`-closed, every lazy list keyed.
- **Externalisation holds.** 300 strings, 53 files calling `stringResource`; the only literal
  `Text("…")` calls are three preview fixtures.
- **Docs discipline holds where it is generated.** Every feature shipped since 2026-08-08 has a
  matched plan+design pair at `status: implemented`; `track.py check` passes; the generated half of
  `Home.md` is correct. The drift is exactly in the hand-written margins.
- **Dependabot is not broken** — #51–#55 merged 2026-08-14. The queue depth is its configured cap,
  not a failure.

## Method notes

- Static, build and repository evidence only. No `adb`, no hardware. Every claim above traces to a
  command that ran this session; nothing is carried forward from a prior audit as fact.
- `verifyRoborazzi` was **not** run locally — it is documented as expected-fail on this Windows
  machine against CI-recorded Linux goldens. CI's result is the arbiter, and CI's log is what the
  golden findings rest on.
- The instrumented suite ran on the **API 36** GMD only. The API 34 GMD was not exercised, so a
  min-SDK-specific failure would not have been seen.
- The working tree carried two unrelated modifications throughout (`.claude/settings.local.json`, a
  table reflow in `docs/style-guide.md`) from a parallel session; both were left untouched.
