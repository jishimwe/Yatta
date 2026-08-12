---
type: reference
tags:
  - type/reference
---

# Yatta — Project State Audit (2026-08-10)

The third full-project audit, and the first to include an **on-device pass**: release **v1.0.6**
(installed 2026-08-09, tagged at `619a16f`, 8 doc/test-only commits behind master) audited live on
the Tab S11 Ultra (SM-X930, Android 16) over `adb` — uiautomator-verified taps, semantics dumps,
screenshots, and a full-session logcat crash sweep. The build side ran the full local gate on the
working tree. Companion artifact with annotated screenshots: *Yatta audit — 2026-08-10* (published
from this session).

## Executive summary

**The app is in very good shape.** The entire 2026-08-07/08 `needs-device` block that could be
exercised without destructive steps **passed on hardware**: RTL boundary overpull, volume-switch
landing, live modal re-anchoring under rotation, every non-destructive settings-truth check, sheet
scrolling at `fontScale 2.0`, and the semantics groups from the settings-language pass. Zero
crashes or ANRs across the session (~11 k app log lines). The uncommitted toolchain bump passed
the full local gate and just needs committing. Two **new** small defects were found (reader
rotation loses a page; indistinguishable library-root labels), and one design question was opened
(overpull resume target). The biggest structural risk remains what [[bug-tracking-plan]] already
named: project status lives in prose that nothing verifies — this audit found `CLAUDE.md` stale on
the toolchain, the shipped version, *and* the released tags.

## Actionable points

### P0 — do next

1. **Commit the toolchain bump** (`gradle/libs.versions.toml` AGP 9.1.0→9.3.1, KSP 2.3.5→2.3.6;
   `gradle-wrapper.properties` Gradle 9.3.1→9.5.0). Validated this session:
   `ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin` →
   **BUILD SUCCESSFUL, 729/729 unit tests** on JBR 21. CI already proved the committed 9.1.0 side,
   so both states are green — end the divergence. Closes the item flagged in [[bug-tracking-plan]].
2. **Reconcile `CLAUDE.md`** after the commit. Found stale today: Project Essentials + Core Tech
   Stack versions (AGP/Gradle/KSP), "v1.0.4 shipped" (v1.0.5 **and** v1.0.6 are tagged and
   released; v1.0.6 is on the user's device), and the golden count context below. Or better —
   execute point 3 and shrink Current Status to a pointer while doing it.
3. **Decide [[bug-tracking-plan]] Decision 1** (GitHub Issues vs `docs/backlog.md`) and file the
   seed backlog plus this audit's new findings (points 5–7). Every session that defers this decision
   pays the drift tax again; this audit is the third document to re-carry the same open list.

### P1 — defects & corrections

4. **Document `verifyRoborazzi` as CI-only.** Fresh evidence: on this Windows machine all **60**
   screenshot comparisons fail against the CI-recorded goldens with uniform sub-threshold
   antialiasing diffs (diff triptych inspected — no structural change; the other 669 tests pass).
   `CLAUDE.md` lists it beside the local build commands with no warning; add "expected-fail locally
   on Windows — CI is the arbiter", or gate it with a comparison tolerance.
5. **NEW defect — reader rotation round-trip loses a page.** Repro on device: single-page portrait
   at p. 72/205 (RTL comic) → rotate to landscape → spread shows (71, 72) → rotate back → reader is
   on **p. 71**, and the drift persists into resume state (hero and series header then show
   "Resume · p. 71"). The spread→single collapse resolves to the slot's lead page instead of the
   page the reader was on. Suspect the `leadPageForSlot` calibration path in the reader pager
   mapping.
6. **NEW finding — Manage-libraries roots are indistinguishable.** Both real roots render as
   "Books" (two same-named folders on different parents/volumes); rows differ only by counts.
   `ComicFilePath.rootLabel` should disambiguate when leaf names collide (volume name or parent
   segment), and the row could surface it always — this matters more once `GrantMissing` +
   Reconnect ship for real, since the user must know *which* "Books" to re-pick.
7. **Design question — overpull resume target.** Overpull from Vol. 09's last page landed on
   Vol. 10 at its saved progress (p. 72), not p. 1. Defensible as resume semantics, but
   finishing-a-volume-and-continuing usually means "start the next one". Also worth an audit query:
   mid-book progress on unread-looking volumes may be **stale rows written by the pre-2026-08-07
   volume-switch bug** (the reader VM used to report the previous comic's page under the new
   comic's id). Decide the intended behaviour; consider a one-off progress sanity pass.
8. **Carry-over defects from [[bug-tracking-plan]]** — unchanged, still open, none contradicted by
   this session: `SettingsSheetContent`'s `key(settingsLoaded)` recompose hammer; the
   cover-thumbnail confirm strip can open below the fold (strip itself verified working and
   fully visible in the roomy landscape layout; the at-the-fold repro stands); arrow-key traversal
   in the page grid; N10 anchored placement under an RTL system locale.

### P2 — scheduled / structural

9. **Close Phase 4 Task 10.** Half its verification matrix was incidentally evidenced today
   (resize survival with a modal open, window-width spread⇄single flip, portrait/landscape
   library reflow — all screenshotted). Run the remaining matrix cells deliberately, write
   `window-adaptivity-design.md`, flip the phase markers ([[window-adaptivity-plan]]).
10. **Remaining device debt** (not coverable from `adb` alone, still outstanding): a real TalkBack
    sweep (semantics dumps today confirmed group names + checked states — the strongest proxy
    short of TalkBack); an RTL **system locale** pass; a Rōmaji write-back landing in the
    archive's `ComicInfo.xml` (file-level check — write-back mutates user archives, skipped
    deliberately); covers-return-after-rescan (needs the destructive cover clear); SAF
    `GrantMissing` → Reconnect (needs a manual grant revocation or volume unmount).
11. **Ship v1.0.7** once the toolchain commit lands so the device carries `4fcb167`'s
    name-beside-control settings layout (the device currently shows the pre-refactor stacked
    layout — expected, it's v1.0.6).
12. **The queued build order stands:** settings Pass 3 backlog (N7 first — cheapest fix for the
    most-repeated annoyance), [[crash-visibility-plan]] + bug-report Tier 1 (amend the plan per
    [[bug-tracking-plan]] Decision 2), then saf-grant-recovery verification → [[comic-identity-plan]]
    (`MIGRATION_7_8`) → 5c-D restore, with 5c-A Search owning `MIGRATION_6_7`.
13. **Cosmetic, decide-if-intended:** reader chrome does not survive rotation (auto-hides).

## Verified this session — do not re-investigate

Mirroring [[bug-tracking-plan]]'s convention, everything below was **observed working on hardware
(v1.0.6)** this session:

- **RTL boundary overpull → volume switch** (Vol. 09 p. 188 → Vol. 10): both 2026-08-07 reader
  fixes hold on device; progress persisted and consistent across reader chrome, library hero, and
  series header (the 2026-08-07 volume-switch fixes: the Activity-scoped reader VM plus pagers keyed
  on the comic).
- **Spread pair order is correct RTL** (later page left). An initial read of the artwork suggested
  otherwise; the chrome indicator + page-index dumps disproved it. The *position drift* (point 5)
  is the only real defect in this area.
- **Modal anchors resolve live**: settings sheet open across a portrait⇄landscape rotation
  re-anchors to the gear's new position (N4's fix, now device-confirmed, previously code-only).
- **Settings-truth**: page cache 528 MB → Clear → 0 B with covers untouched at 171 MB → regrew to
  7 MB after reading (sizes are real, refresh per open, clears independent). Cover-clear confirm
  strip renders with honest copy; Cancel works. Sheet scrolls at `fontScale 2.0` in landscape and
  the last row is reachable.
- **Settings-language semantics** (uiautomator prox y): segmented controls expose
  "Reading direction, …"/"Title language, …" group names with correct checkable/checked; top-bar
  cluster and covers all carry proper labels.
- **Manage libraries**: per-root stats correct (376 comics · 13 series + 257 · 7 = the library's
  633/20), per-root Rescan/Remove present, healthy state (no false `GrantMissing`).
- **ComicSheet** (view mode): anchored open from its origin cover; full polish-18 content —
  eyebrow/title/format header, glyph cluster, summary, genre chips, credits, folder label,
  progress row + Continue, tray actions.
- **Library surfaces**: hero carousel auto-advance, recently-added rail, 20-series grid with
  badges/read-next, series detail with 34 volumes + read badges.
- **Stability**: zero fatal exceptions, zero ANRs in logcat for the whole session.
- **Build**: full 5-task local gate green on the uncommitted toolchain (JBR 21); the 60 Roborazzi
  failures are cross-OS rendering only (point 4).

## Method notes

- Release builds aren't debuggable: no `run-as`, so file-level assertions (cache dirs, DB, archive
  contents) were out of scope. UI + semantics + logcat only.
- Taps were driven from uiautomator bounds, not screenshots (standing rule: never eyeball tap
  coordinates or focus state off a screenshot — dump the hierarchy and read `bounds`/`focused`);
  the one "missed" tap of the session was the reader's Back button *after chrome had auto-hidden* —
  explained, not a defect.
- Device state perturbed and restored: font scale 2.0→1.0, forced rotations→auto-rotate restored,
  page cache cleared (by design it rebuilds; it had regrown to 7 MB before session end). Reading
  positions: Fire Force Vol. 10 progress moved 72→71 by the defect in point 5; nothing else
  changed; no covers cleared, no rescan triggered, no archives written.
