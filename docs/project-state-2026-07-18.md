---
type: reference
tags:
  - type/reference
---

# Yatta — Project State Analysis (2026-07-18)

> **Superseded 2026-08-10** by [[project-state-2026-08-10]], the third pass and the first with an
> on-device leg (v1.0.6 on a Tab S11 Ultra). Read that one for current behaviour; this doc remains
> the record of what was true mid-July and of the scorecard against the 07-05 pass.

The second full-project audit, thirteen days after [[project-state-2026-07-05]]. Same method: what's complete, what's lacking, what's polishable, the blind spots the roadmap doesn't call out, and the amelioration paths that fall out — plus a scorecard against the previous audit's recommendations. Evidence gathered from the codebase, the plan/design docs, git history, the live GitHub Actions history, and a fresh full unit-test run in this session.

## Executive summary

**Yatta grew a design system and a CI safety net — and both were immediately load-bearing.** Thirteen days added 39 commits (82 total): window-adaptivity Pillar A (window-width spreads), a unified control set (`YattaButton`/`YattaField`/action sheets), vendored Phosphor icons, the floating glass reader dock, the de-navigated match flow with match-mode-on-the-grid, a six-rule motion grammar, push CI + dependabot, and the unified glass modal system with per-field metadata locks (Room `v3 → v4`). All 341 unit tests pass (verified today, up from 275). The "1 of 27 volumes match" scare was investigated and **resolved as not-a-bug** (MangaDex strips licensed chapters; tests now lock the honest behaviour in), and write-back gained a real correctness fix (merge into existing `ComicInfo.xml` instead of replacing it).

The three biggest problems, in order of consequence:

1. **The v1.0.3 release is red.** The tag was pushed on a commit that fails its own ktlint gate, so CI (correctly) refused to build it — no v1.0.3 APK exists. A format-fix commit landed this morning; the tag needs re-pointing once CI is green. Silver lining: this is the new push-CI doing exactly its job. *(Resolved later the same day — superseded by **v1.0.4**, the pipeline's first-ever end-to-end green release; see Addendum 2.)*
2. **Device-verification debt is now the dominant risk.** Six waves of visual/UI work — multi-root, window-adaptivity A, polish-17's match flow, motion grounding (its 7-item choreography checklist), the reader dock, unified modals — have shipped since the last session with an emulator. For a product whose thesis is *fidelity and motion*, roughly three weeks of visual work has never been seen running. *(Resolved 2026-07-18 — on-device pass completed, user-confirmed; see Addendum 2.)*
3. **The same structural gaps as last audit**: no settings screen, no screenshot tests, dead code flagged twice and still present, and Phase 4 half-finished with its Pillar B plan known-stale. *(Still the open front.)*

## Headline numbers

| Metric | 2026-07-18 | Δ since 07-05 |
|---|---|---|
| Version | v1.0.3 tagged (versionCode 4) — **release run failed, no APK** *(superseded same day by v1.0.4, shipped — see Addendum 2)* | +1 tag, 0 shipped *(then v1.0.4 ✅)* |
| Commits | 82 over 27 days (39 in the last 13 — 3.0/day, unchanged pace) | +39 |
| Production code | 174 Kotlin files, 20,666 lines | +30 files, +4,031 lines |
| Test code | 41 unit-test files, 6,354 lines (31% of main) + 3 instrumented | +5 files, +1,118 lines |
| Unit tests | **341 passing, 0 failing** (run 2026-07-18) | +66 |
| CI | `ci.yml` (push/PR) + reusable `verify.yml` + hardened `release.yml` + dependabot | **new** |
| Room schema | v4 (v1→2 metadata, v2→3 mode-pin, v3→4 field locks), 3-hop `MigrationTest` | +2 migrations |
| Docs | 74 markdown files; 40 feature dirs | +19 / +7 |
| TODO/FIXME in source | **0** (still) | — |
| Strings | 154 externalised | +5 |

Code distribution: UI layer ≈ 13,787 lines (67%) — reader UI 4,005, **design system 3,963 (more than doubled from 1,728)**, library UI 2,589, new `ui/comic` package 1,707, metadata UI 921 (shrank — the match flow was de-navigated and the standalone editor deleted), theme 361, nav 241; data layer 3,493; reader engine 2,599; models/DI 738. The `domain/` package in the documented structure still has zero files.

## Scorecard — what the last audit asked for vs. what happened

| 07-05 recommendation | Outcome |
|---|---|
| Stand up push CI | ✅ **Done** (07-17): `ci.yml` + `verify.yml` + dependabot. Already earned its keep — it caught the unformatted v1.0.3 push within minutes. |
| Commit multi-root, verify on device | ✅ Committed; on-device verify done 2026-07-18 (the device pass — Addendum 2) |
| Delete the orphaned multi-root dead code | ❌ **Still present** (third audit flagging it — see below) |
| Hide the Bookmark stub | 🔶 Improved: now explicitly `enabled = false` (greyed, documented as a forward seam) rather than an active button doing nothing. Defensible; 5d still owes the real feature. |
| `.gitignore` the churn files | 🔶 `/.idea/` added to `.gitignore`, but ~15 `.idea/` files, 7 `.obsidian/` files, and `.claude/settings.local.json` are still **tracked** (gitignore doesn't untrack) — they need `git rm --cached` |
| Settings screen skeleton | ❌ `ui/settings/` still doesn't exist; the list of features assuming it keeps growing |
| Roborazzi with Phase 4 | ❌ Not adopted; Phase 4B (its natural moment) hasn't started |
| GMD for instrumented tests | ❌ Not configured; the migration chain is now 3 hops deep and `MigrationTest` has likely never run since v2 |
| Crash visibility | ❌ No `UncaughtExceptionHandler` |
| ComicVine second provider | ❌ Not started (metadata work that did happen was correctness-focused — the better priority) |
| 300-line rule decision | ❌ No enforcement decision; count went 13 → **15 files over** (though real splits happened — see Code shape) |
| Baseline-profile alpha pin | — Unchanged (`1.5.0-alpha06`); dependabot now exists to surface a stable bump |

## What shipped in the thirteen days

In commit order, the shape of the fortnight:

- **Metadata edit sheet** (polish-13, 07-08) — the editor became an inline sheet; later superseded entirely by the ComicSheet (below).
- **Window adaptivity Task 0 + Pillar A** (07-15/16) — `configChanges` resize survival, spread ⇄ single driven by window width (landscape-aspect gated, `24e7db8`), reading-mode pin only on explicit pick (`3e7f709`), Room `v2 → v3`. Pillars B/C/D not started; the plan itself documents that Pillar B is written against the old nav model and needs a refresh first.
- **Library top bar on FloatingGlass + search/unified-controls specs** (07-16, `e454b21` — note: this commit reuses the multi-root commit subject verbatim; see Blind spots).
- **Reader bottom chrome** (polish-15, 07-16) — floating glass dock, the glass-tint anchoring fix (the tint was 1.05:1 over white paper), `PageTrackerTrack` split out.
- **Unified controls** (07-16/17) — the shared Yatta button/dialog/sheet set, seed-contrast guardrail V5, the theme-level root `Surface` fix (the `LocalContentColor = Black` trap), `YattaField`, and the vendored Phosphor icon set (24 drawables behind `YattaIcons`).
- **Utility surfaces** (polish-17, 07-17) — match flow de-navigated (search sheet + match mode on the series-detail grid), sheet identity headers, `SeriesDetailScreenContent` split into three files, assisted-injected match VM.
- **Metadata correctness** (07-17) — `9a0e128` write-back now **merges into** an existing `ComicInfo.xml` instead of replacing it (real data-preservation fix), and the "1 of 27 volumes match" report was pinned down with tests: **not a matcher bug** — MangaDex's aggregate for licensed series (the Claymore case: VIZ) only has the volumes the provider kept, and the matcher reports that honestly. `VolumeMatcherTest`, `MetadataApplierTest`, and a hardened `FilenameParserTest` lock it in so nobody "fixes" the matcher into inventing volumes.
- **Motion grounding** (07-17) — six-rule motion grammar, `coverSharedElement` clipping (kills the corner-pop), `YattaTransitions` replacing the 700 ms default nav cross-fade, library skeleton, unified reader exit (`commitExit()`).
- **CI & release** (07-17) — push/PR CI, reusable verify, hardened release workflow (tag/versionName drift check, apksigner verify, checksums), dependabot.
- **Unified modals** (07-18) — in-window `GlassModalHost`/`GlassSheet`/`GlassDialog` with live Haze blur replacing platform `ModalBottomSheet`/`AlertDialog` (zero call-site changes); the combined `ComicSheet` (view · act · edit) retiring `MetadataEditSheet` and `CoverActionsSheet`'s comic case; **per-field metadata locks** (Room `v3 → v4`) shielding user edits from the next MangaDex overlay; reset-to-fetched; `YattaSlidingPillToggle` + segmented read-status toggle.
- **v1.0.3 bump** (07-18) — tagged and pushed; release failed (next section).

## The release incident (07-18) — anatomy and lessons

> **Resolved the same day**: rather than re-pointing the burned tag, **v1.0.4 (versionCode 5)** was bumped, CI went green (6m34s), and the Release run completed end-to-end in 12m45s — keystore decode, signed build, apksigner, checksum, GitHub Release all executed for the first time; the release is live as Latest. Lessons 1–2 below are thereby closed (v1.0.3 remains a dead tag, harmless); lessons 3–4 (local ktlint gate, tag-after-green) remain open recommendations.

Timeline from the Actions history: CI went green on the unified-modals commits (00:05, 01:02), a `v0.0.1-ci-test` tag correctly **failed the drift check** ("Tag does not match versionName 1.0.2" — the gate working as designed, a successful dry-run of the guard), then `b0d885c` + the `16fe851` version bump were pushed with ktlint violations — CI red at 01:40, and the `v1.0.3` Release run died at the same ktlint gate. A format-fix commit (`9e4ff15`) landed at 08:24; its CI run was still in progress as this audit closed.

What this exposes, beyond the immediate fix:

1. **The tag is burned until re-pointed.** `v1.0.3` points at a commit that fails verify. Once CI is green on `9e4ff15`, delete and re-push the tag there (versionName is still 1.0.3, so the drift check passes) — or bump to v1.0.4 if tag immutability is preferred.
2. **The release workflow's happy path has still never completed.** The dry-run died (by design) at the drift check; v1.0.3 died earlier at ktlint. Keystore decode → signed build → apksigner → checksum → GitHub Release has **never executed end-to-end on a runner** — whether the keystore secrets are even configured is unverified. The first green tag will be the real test.
3. **There is no local gate.** Two sessions pushed unformatted code the same night. A git pre-push hook running `ktlintCheck` (or a pre-commit `ktlintFormat`) is ~30 minutes of work and makes this class of red impossible. *(✅ Done later the same day — see Addendum 3.)*
4. **Tag-after-green, not tag-and-hope**: tag only commits whose CI run is already green (`gh run watch` before `git push --tags` — worth encoding in the release script).

## Phase-by-phase completion

| Phase | Scope | Status |
|---|---|---|
| 0 — Foundations | Repo, Hilt/Room/DataStore/Coil, theming, navigation | ✅ Complete |
| 1 — Reader engine | `ComicSource` (Zip/Folder/Pdf), decode pipeline, 4 reading modes, LTR/RTL, resume | ✅ Complete |
| 2 — Library & metadata | SAF scan worker, Room library, series grouping, `ComicInfo.xml` read | ✅ Complete |
| 3 — Design & motion | Brand type/palette, tokens, shared elements, glass chrome, a11y | ✅ Complete |
| 3.5 — Design language & immersion | Hero, melt, over-pull, page selector, gestures, tracker | ✅ Complete |
| 4 — Window adaptivity | Task 0 + Pillar A ✅ (resize survival, window-width spreads, mode pin) · Pillars B/C/D ⬜ — **B's plan is known-stale** (old nav model) and needs a refresh before work starts | 🔶 **In progress — about a third done** |
| 5 — Breadth & power | 5a formats ✅ · metadata-fetch ✅ (+ locks, merge-on-write) · multi-root slice ✅ · 5b/5c-rest/5d ⬜ · 5e optional | 🔶 ~Half done |
| 6 — Ship to device | Signing, R8, baseline-profile module, CI/release workflows | ✅ **Complete** — v1.0.4's release run proved the full pipeline end-to-end (keystore → sign → apksigner → checksum → Release) on 2026-07-18 |
| 7 — Connectivity | OPDS, Kavita/Komga, sync | ⬜ Optional, post-1.0 |

Polish backlog (§12): now 21 items; **~15 shipped or superseded** (button uniformization landed via unified-controls, the clarity pass largely via the seed-contrast guardrail + theme Surface fix, though neither is ✅-flagged in §12 — see Doc drift). Open: drag-to-dismiss reveal (gated on 4B), series-card cover (polish-02), hero height (polish-07), string audit (polish-09), settings screen, and library search (polish-14, specced + in progress).

## What's lacking (functional gaps, ranked)

1. **Device verification** — promoted to #1 this audit. Shipped-but-never-run: multi-root (07-05), window-adaptivity A live-resize behaviour, the de-navigated match flow, the motion grammar (its design doc carries an explicit 7-item manual choreography checklist), the reader dock contrast fix, and the unified glass modals — which do **live Haze blur over animating content, a real GPU-perf question that only hardware answers**. One borrowed device-day burns the whole list down; until then every subsequent UI change compounds unverified work. *(✅ Resolved 2026-07-18 — the device pass happened, user-confirmed; the debt is cleared. The durable lesson stands: don't let six waves accumulate again.)*
2. **Phase 4 remainder.** Pillar B (list-detail two-pane) is the largest chunk and its plan is written against a nav model that no longer exists (the reader is an `AnimatedContent` overlay now, not a route; `RECENTLY_ADDED`/`PAGES` destinations are unaccounted for). The plan says to refresh before starting — do that refresh as its own small task. C (keyboard nav) and D-remainder (max-content-width, re-assert immersion) follow.
3. **Settings screen.** Still zero files. Now also wanted by: reading-mode default (Pillar A added a pin concept), per-series overrides (5c/5d), filter presets (5b), app lock (5d), crash-log viewer, theme toggle, and "Manage libraries" (currently only reachable from the library top bar). The longer it waits, the more homeless features accumulate.
4. **Reader power (5d).** Bookmark seam still greyed out; volume-key paging, incognito, app lock untouched. See [[reader-power-plan]].
5. **Library power remainder (5c).** Collections/tags/FTS5/duplicates/backup — pending behind `v4 → v5` now. Search itself is mid-flight as polish-14 (Glass Morph direction picked, plan in progress) — worth finishing: it's the last library surface on stock Material chrome.
6. **Page filters (5b).** Still the headline differentiator bet, still untouched. See [[page-filters-plan]].
7. **Metadata breadth.** MangaDex-only; western/BD libraries still get nothing from auto-fetch. The Claymore investigation also showed a **quality** ceiling: even matched series can have licensed-stripped aggregates, which a second provider (ComicVine) would partially compensate. Unchanged from last audit; unblocked; not started.

## What's polishable

**Specced, ready:** library search (polish-14, in progress) · series-card cover (polish-02) · hero height (polish-07) · string audit (polish-09, still ~only preview literals) · drag-to-dismiss reveal (polish-01, gated on 4B).

**Known fidelity deltas (unchanged, each with its trigger):** stock `PdfRenderer` (swap to PDFium behind `PdfDocumentRenderer` if profiling shows softness) · EXIF orientation transform (first rotated camera-scan library) · RAR5 (convert-to-CBZ mitigation stands) · webtoon heuristic (adopt ComicInfo v2.1 `ReadingDirection` when stable).

**Code shape:** 15 files over the 300-line rule (was 13). Real splits happened where it mattered — `SeriesDetailScreenContent` 591 → three files, `PageTracker` 756 → 372 + 402 — but growth outpaced them: the new `ComicSheetContent` (396) and `ComicSheetViewModel` (384) arrived over the line, `HeroCarousel` is 614, `LibraryScreenContent` 518 (improved from 596). The rule is still unenforced and still drifting; same recommendation as last audit — either a detekt/lint warning or an amended rule for `*ScreenContent`, but decide.

## Excess & dead code

**✅ Resolved 2026-07-18 (later same day)**, after three audits in a row flagging the same items, all re-verified to have zero call sites before removal:

- Three `LibraryRepository` single-root methods: `searchSeries(libraryId, …)`, `getContinueReading(libraryId, …)`, `getRecentlyAdded(libraryId, …)` — removed.
- The three DAO queries only they wrapped: `SeriesDao.searchSeriesWithStats(libraryId, …)`, `ComicDao.getInProgressComics`, `ComicDao.getRecentlyAddedComics` — removed.
- `ReaderBlack` (`ui/theme/Color.kt`) — removed.
- `espresso-core` in the app module's androidTest deps — removed (the `baselineprofile` module's own declaration correctly kept, since it has a real usage).
- The `@Suppress("UNUSED_PARAMETER") kind` smell in `HeroCarousel.kt` — fixed at the root rather than just deleting the annotation: `kind` was genuinely unused inside `HeroCta`, and tracing its only feeder (`HeroBottomStrip`) showed `kind` was unused there too once removed from `HeroCta` — both parameters removed, threaded up to the one call site that passed it.
- The ~20 orphaned string resources from the 07-05 audit — **still open**, folded into polish-09 (per that plan, closed clean on re-audit with no `strings.xml` changes needed as of the CLAUDE.md changelog — not independently re-verified in this pass).

Verified clean after removal: `ktlintFormat`, `assembleDebug`, and `test` (341 unit tests) all pass.

## Blind spots (things the backlog doesn't capture)

1. **The release pipeline has never proven its happy path** (see the incident section) — the keystore-secret configuration is Schrödinger's until a green tag reaches the decode step.
2. **Parallel-session hygiene is becoming visible in the history.** Same-night unformatted pushes from two sessions; commit `e454b21` reuses the *entire multi-root commit subject* for what is actually the library-top-bar/search-spec work — anyone reading `git log` sees the same feature land twice. Cheap fixes: local ktlint hook; a glance at `git log -1 --format=%s` before reusing a message template.
3. **Doc drift has started** — the discipline that made these audits fast is slipping at the edges: CLAUDE.md's "Next: Phase 4" doesn't acknowledge 4-0/4-A shipped; `window-adaptivity-plan` frontmatter still says `status: planned`; §12 never got polish-11's ✅ (shipped 07-05) nor notes that button-uniformization/clarity were delivered by unified-controls; CLAUDE.md still calls the VolumeMatcher report "a real bug" when it's now a tested not-a-bug. One doc-sync commit restores the invariant.
4. **The visual system still has no regression net** — and the surface grew: the design system doubled to ~4,000 lines and modals were re-implemented in-window. Roborazzi's natural adoption moment (Phase 4B) is close; don't let it slip past again.
5. **Instrumented tests are three schema-hops stale.** `MigrationTest` covers v1→…→v4 but has likely not executed since v2 existed (no device/emulator). GMD in CI closes this permanently.
6. **KSP noise in CI**: verify runs emit `ksp… ApplicationManager.getApplication() is null` annotations (visible in run 29624566916). Cosmetic today; watch it across KSP/AGP bumps.
7. **No crash visibility** (unchanged), **single locale** (unchanged, still a decision not an accident), **empty `domain/` package** in the documented structure (either populate eventually or stop listing it).

## Competition audit — delta since 07-05

Thirteen days changes nothing in the field; the 07-05 audit's table, capability matrix, and thesis stand as written — **local + beautiful + tablet-first on Android remains an open lane** (see [[project-state-2026-07-05]] for the full table). Two Yatta-side deltas worth recording:

- **Per-field metadata locks are a genuine differentiator move.** Komga has field locking (DB-side); Yatta now has it *file-native* — locks that shield hand edits from provider overwrites, stacked on the already-unique lossless write-back. The matrix's "lossless `ComicInfo.xml` write-back — alone in the field" row got stronger (merge-on-write means even non-Yatta fields in an existing XML survive).
- **The Claymore finding sharpens the metadata story**: provider *sparseness* (licensed-stripped aggregates) is a real-world failure mode that a second provider mitigates — upgrading ComicVine from "steal-worthy" to "the fix for a demonstrated user-visible gap".

The ranked steal list is otherwise unchanged: ComicVine provider → filters-as-presets (Panels) → per-series settings (Mihon) → collections-as-queries (Komga) → volume-key/lock/incognito table stakes → guided reading as the post-1.0 frontier → maintenance-as-a-feature.

## Suggestions & amelioration paths

**Immediate — unblock the release (hours):**
- **Green the tag**: confirm CI on `9e4ff15`, then re-point `v1.0.3` (delete + re-push at the green commit; versionName already matches) or cut v1.0.4. Watch the release run all the way through — it's the first time keystore decode → sign → apksigner → checksum → Release will actually execute; expect a secrets surprise. *(✅ Done same day — v1.0.4 path taken; no secrets surprise, full pipeline green.)*
- **Add the local gate**: a pre-push hook running `ktlintCheck` (or pre-commit `ktlintFormat`). Encode tag-after-green in the release script (`gh run watch` before pushing tags). *(✅ Done — see Addendum 3.)*
- **The dead-code commit** — the six methods, `ReaderBlack`, `espresso-core`, the `@Suppress` smell. Third time flagged; 15 minutes. *(✅ Done — commit `d85bd07`.)*
- **Repo hygiene**: `git rm --cached` the tracked `.idea/`, `.obsidian/` (keep themes if wanted), and `.claude/settings.local.json`; add the latter two to `.gitignore`.
- **Doc-sync commit**: CLAUDE.md status (Phase 4 partial, VolumeMatcher resolution), `window-adaptivity-plan` frontmatter → `in-progress`, §12 flags (polish-11 ✅, button-uniformization ✅ via unified-controls, clarity 🔶).

**The big one — a device day.** The single most valuable day available to the project. Burn-down list, in order: release-APK smoke test (installs? R8 keeps hold?) → unified modals (Haze live-blur perf while sheets animate) → motion-grounding's 7-item choreography checklist → match flow end-to-end (search sheet → match mode → write-back with locks) → window-adaptivity A (rotate/split-screen/DeX live resize, no recreate flash) → multi-root add/remove/rescan → bottom-dock legibility over white pages → generate the first real baseline profile. Everything on this list is code-complete and only lacks eyes.

**Structural (pair with Phase 4):**
- **Refresh the Pillar B plan before building it** (the plan itself says so — nav model changed underneath it). Small, bounded, prevents building against a fiction.
- **Settings screen skeleton** — same recommendation, higher urgency: seed with reading-mode default, grid density, theme toggle, Manage Libraries entry, licences; every 5b/5c/5d feature assumes it.
- **Roborazzi with Pillar B** — adopt while the two-pane surfaces are being built; the design system is now 4k lines with zero regression coverage.
- **GMD in CI** for the three instrumented classes — the migration chain will only get deeper (5c wants v5).
- **Crash ring-buffer + viewer row** in the new settings screen — closes Phase 6's last bullet.

**Product:**
- **Finish polish-14 (library search)** — in progress, last stock-Material surface, and the FloatingGlass pinned-cluster migration rides along.
- **ComicVine `MetadataProvider`** — now justified by a demonstrated failure mode, not just breadth.
- **Extend field locks** to series scope and surface lock state in the match-review UI — small follow-on that compounds the differentiator.
- **5b filters as presets, 5c collections as queries** — unchanged advice, still right.

**Code health:**
- **Decide the 300-line rule** (detekt warning vs. amended rule) — the drift is polite but monotonic.
- **Watch the KSP CI annotations** and the `benchmarkMacro 1.5.0-alpha06` pin — dependabot will now surface the bumps; let it.
- **Re-run this audit's dead-code cross-reference at the next big refactor** — the method keeps paying for itself.

## Recommended sequencing

1. **Unblock v1.0.3** (green CI → re-tag → watch the release run to completion) + the local ktlint hook. The project's first CI-verified release artifact is the payoff. *(✅ Done same day as v1.0.4; the ktlint hook itself landed later the same day — see Addendum 3.)*
2. **The hygiene commit** (dead code + untrack churn files) and **the doc-sync commit**. Half a day combined. *(Dead code ✅ done — commit `d85bd07`. Untrack churn files and doc-sync still open.)*
3. **Device day** — burn the verification debt, smoke-test the release APK, generate the baseline profile. *(✅ Done 2026-07-18.)*
4. **Phase 4 remainder** — refresh Pillar B's plan first, then B → C → D-remainder, adopting Roborazzi alongside.
5. **polish-14 library search** (already specced/in-flight) and the **settings skeleton**.
6. **5d bookmarks** (un-grey the seam) → **5b filters** → **5c remainder** (v4→v5 once).
7. **ComicVine** next time the metadata surface opens.

## What's genuinely strong (keep doing this)

- **The correctness instinct under pressure**: the "1 of 27" report was *investigated to ground truth* (MangaDex aggregate vs. licensed stripping) instead of patched, produced three regression tests and a genuine write-back fix, and the not-a-bug is now locked against future "fixes". This is exactly the fidelity-first identity the plan claims.
- **CI paid for itself in under 24 hours** — stood up 07-17, caught a release-breaking push 07-18. The drift-check dry-run (`v0.0.1-ci-test` failing on purpose) shows the guards are real.
- **The design system consolidated instead of sprawling**: one control set, one modal host, one icon language, zero call-site churn for existing sheets — 4k lines that *reduced* per-feature UI cost.
- **Docs discipline is still the moat** (74 files, plan+design per feature) — the drift called out above is edge-wear, not decay; one sync commit restores it.
- **Test growth tracked code growth**: +66 tests alongside +4k lines, with the pure-selector pattern still keeping UI logic testable.

## Addendum — CI status at time of writing

The format-fix commit `9e4ff15` was pushed at 08:24 this morning by a parallel session; its CI run (29633932446) **completed green** (verify in 6m09s) while this audit was being finalised. Master is clean again — step 1 of the sequencing (re-point the `v1.0.3` tag at `9e4ff15` and watch the release run through) is immediately actionable. The KSP `ApplicationManager` annotation noise (blind spot 6) appears on this green run too, confirming it's cosmetic.

## Addendum 2 — resolution pass, later 2026-07-18

Re-checked against the repo and Actions history the same day, after the audit landed:

- **The release is green — as v1.0.4, not a re-tag.** Version bumped to 1.0.4 (versionCode 5), CI green (6m34s), and the Release run (29634376649) completed **end-to-end in 12m45s**: keystore decode, signed build, apksigner verify, checksum, and the GitHub Release (now Latest, published 06:52) all executed for the first time. Blind spot 1 ("the pipeline has never proven its happy path") and the incident's lessons 1–2 are closed; the keystore secrets are confirmed configured. `v1.0.3` remains a dead tag pointing at the ktlint-red commit — harmless, but deletable for hygiene. Phase 6 is now **fully complete**, both halves.
- **The device-verification debt is cleared** — the on-device pass happened (user-confirmed). Gap #1, the scorecard's multi-root row, and sequencing step 3 are resolved. What this audit should carry forward is the *process* lesson, not the debt: six waves accumulated because shipping never waited on hardware; the cheap guard is to end each UI wave with at least a smoke look on a device or emulator.
- **Still open after the resolution pass** (the audit's remaining spine): the hygiene commit (thrice-flagged dead code + untracked churn files), the doc-sync commit, the local ktlint pre-push hook, Phase 4 remainder (refresh Pillar B's plan first, Roborazzi alongside), polish-14 search, the settings skeleton, then 5d → 5b → 5c and ComicVine. *(Dead code and the ktlint hook closed later the same day — see Addendum 3.)*

## Addendum 3 — dead code + local ktlint gate, later 2026-07-18

Two more items off the remaining spine, same day:

- **The thrice-flagged dead code is gone** (commit `d85bd07`): the `LibraryRepository` single-root trio (`searchSeries`/`getContinueReading`/`getRecentlyAdded`) + the three DAO queries only they wrapped, `ReaderBlack`, and the unused `espresso-core` androidTest dep — each re-verified to have zero call sites before deletion. The `HeroCarousel` `@Suppress("UNUSED_PARAMETER") kind` smell was fixed at the root rather than just deleting the annotation: `kind` was dead in `HeroCta`, and tracing its only feeder (`HeroBottomStrip`) showed it was dead there too once removed — both parameters deleted, threaded up to the one call site. Verified via `ktlintFormat`/`assembleDebug`/`test` (341 tests) before committing.
- **The local ktlint gate now exists.** `.githooks/pre-push` runs `ktlintCheck` and blocks the push on violations — the same check `verify.yml` runs first, just moved earlier so red never leaves the machine. Since `.git/hooks/` isn't trackable, the script lives in a tracked `.githooks/` dir wired up via `git config core.hooksPath .githooks` (one-time per clone, documented in CLAUDE.md). Verified both directions with `git hook run pre-push`: exits 0 on a clean tree, exits 1 and prints the fix command when a violation is introduced.
- **Still open**: untracked churn files (`.idea/`, `.obsidian/`, `.claude/settings.local.json`), the doc-sync commit, Phase 4 remainder, the settings skeleton, then 5d → 5b → 5c and ComicVine.
