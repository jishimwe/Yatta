---
type: plan
feature: bug-tracking
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/bug-tracking
---

# Bug tracking & in-app reporting — Plan

Where outstanding problems get recorded, and how they get reported from inside the app. Written
2026-08-09 out of a review session; carried that session's still-open items as its seed backlog, so
this file was both the decision and the current list.

> **Resolved 2026-08-10.** Both decisions are taken and the seed backlog is filed. This file is now
> the *record of why*, not a list — the list is [GitHub Issues](https://github.com/jishimwe/Yatta/issues).
> The one piece deliberately not built here is in-app reporting itself: it is Tier 1, and it ships
> with [[crash-visibility-plan]] (#41), not standalone.

## Context

The project had no single place where an unfinished problem lived. It had five, at five fidelities:

1. `CLAUDE.md`'s **Current Status** — ~150 lines of hand-maintained prose, read into context every
   session.
2. Per-feature **design docs**, each with a *Known gaps* section.
3. Plan **frontmatter** `status:` — already recorded as unreliable: it closes only when a human
   remembers to edit a file, so it is not evidence of shipped state (the 2026-07-18 polish-backlog
   pass found several plans whose `status:` had not tracked reality).
4. **KDoc TODOs** in source (e.g. `AnchoredPlacement.kt:75-81`).
5. A published **audit artifact** for the settings surface, whose 26 findings exist nowhere else.

The failure mode is not "there is no list". It is that **status lives in prose that nothing
verifies**. Concrete evidence, found while writing this:

| Source | AGP | Gradle | KSP |
|---|---|---|---|
| `CLAUDE.md` | 9.1.0 | 9.3.1 | 2.3.5 |
| `docs/dependencies.md` (commit `619a16f`) | 9.3.1 | 9.5.0 | 2.3.6 |
| committed `libs.versions.toml` / wrapper | 9.1.0 | 9.3.1 | 2.3.5 |
| working tree (uncommitted) | 9.3.1 | 9.5.0 | 2.3.6 |

Four sources, three answers, and the docs disagreed with the code in both directions at once. A
markdown checklist has exactly the weakness of the frontmatter above: it is a claim someone has to
remember to update, and nothing breaks when they don't.

> **Closed 2026-08-10** by `7e17362`, which commits the bump after re-running the full local gate
> (`ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin`, green on
> JBR 21). All four sources now read AGP 9.3.1 / Gradle 9.5.0 / KSP 2.3.6. The 2026-08-09
> verification runs had used the **uncommitted** toolchain while CI recorded goldens on committed
> master's 9.1.0 — both were green, but that was luck, not coverage.

## Decision 1 — where outstanding work lives

**Decided 2026-08-10: GitHub Issues as the state store; docs stay narrative.**

The decisive property is that an issue closes **mechanically** — `Fixes #12` in a commit — so "open"
means something. Everything else here closes when a human remembers to edit a file.

| Where | Holds | Rule |
|---|---|---|
| **Issues** | anything actionable and unfinished | the single source of truth for *state* |
| **Design docs** | why it was built that way, what is known-broken | each gap cites its issue number |
| **`CLAUDE.md`** | orientation only | loses the backlog prose entirely |

Infrastructure cost was zero: `gh` was already wired, alongside CI, dependabot and tag-driven
releases.

Labels that earn their keep: `needs-device` (the largest category, and a genuinely different kind of
debt from a code defect), `bug`, `polish`, `audit-pass-3`. Two more were added when filing:
`question` (a design call is actionable and unfinished, so it is an issue — just not a defect) and
`chore`.

**The honest counter-argument.** Issues do not participate in the Obsidian `[[wikilink]]` graph, and
they need an explicit `gh` call rather than being read automatically with the docs. That is real. It
is why design docs stay authoritative for *narrative* and issues own only *state* — the two do not
compete. The convention is now written into [[process]] under *Tracking Outstanding Work*.

**The largest single win was independent of which was chosen:** `CLAUDE.md`'s Current Status
shrinking to a pointer. Done — 582 lines → 304. The shipped-work narrative moved verbatim to
[[project-history]]; Current Status is now orientation plus pointers, and carries the standing rule
that it must never become a backlog again.

## Decision 2 — in-app bug reporting

**Decided: build Tier 1 with [[crash-visibility-plan]], never standalone. Tier 2 deferred.**
Tracked as #41.

Roughly 80% of it is already specified by [[crash-visibility-plan]], which commits to:

- a ring buffer of reports in `filesDir/crash-logs/`
- device/build metadata captured once at healthy startup, stamped into every report header
- a **full-screen Diagnostics route** of time-sorted events, each expandable, each with Share
- a **Diagnostics row in `SettingsSheet`** as the entry point
- Share through the existing `FileProvider` pipeline

A user-initiated report is the *same store, same header, same viewer, same share path* — a second
record type plus one compose entry point. Building it separately would mean two stores, two viewers
and two share paths.

Already in the tree and reusable: `INTERNET` permission, `FileProvider`, Retrofit +
kotlinx.serialization, DataStore, WorkManager, the modal grammar, `YattaField`.

### What actually earns its keep

There is one user, who is also the developer, so **transport is not the win** — typing into GitHub on
the tablet already works. The win is **context capture**: comic and series, reading mode, page index,
resolved reading direction, window size class, active `PageFilterSpec`, app version, last N log
lines. That is exactly the data whose absence forced pulling the on-device Room DB over `adb` +
`run-as` to debug `ComicNameParser` (see [[comic-name-parser-design]]).

**If it only moves text to GitHub, skip it.** If it captures state, it pays for itself on the first
bug.

### Tiers

- **Tier 1 — capture + hand off. Small: ~a day on top of crash-visibility, less if built with it.**
  A report sheet (title + description) over an auto-captured context block. Two exits: Share, or an
  `ACTION_VIEW` to a pre-filled `issues/new?title=…&body=…&labels=…` URL, so GitHub opens with
  everything written. **Constraint:** new-issue URLs cap around ~8 KB, so long logs go via Share, not
  in the URL. **Build this.**
- **Tier 2 — direct POST to the Issues API. +half a day to a day. Deferred.** Reuses the Retrofit
  setup. Needs a PAT **entered in settings, never committed** — the APK ships publicly through GitHub
  Releases, so a baked-in token is a leaked credential. Also needs a WorkManager job: a report written
  offline must survive, which is not optional in an offline-first reader.
- **Tier 3 — screenshot attach. The one that can sprawl; hold it.** High value for a visual app, but
  the reader is telephoto tiles over accelerated surfaces. `PixelCopy` on the window is the route and
  wants its own spike.

### The posture question, and how it was settled

[[crash-visibility-plan]] explicitly excludes "any network reporter … offline-personal by design",
consistent with the product plan's §13.1 no-analytics posture. **Tier 2 reverses that.** The reversal
looks defensible — user-initiated, one user, their own repo, nothing automatic — but it should be a
conscious amendment to that plan, not a side effect of a convenience feature.

**Settled by deferring it.** Tier 1's hand-off keeps the no-network posture intact and costs one
`ACTION_VIEW`. Tier 2 is revisited only if the hand-off proves annoying in practice — and if it is, it
arrives as an explicit amendment to [[crash-visibility-plan]], which is the point.

Minor snag either way: `versionName` is `System.getenv("VERSION_NAME") ?: "dev"` and `buildConfig` is
not enabled, so a report from a local build cannot identify itself. [[crash-visibility-plan]] notes
the same gap for a git SHA, and the About row (#37) is blocked on it too — one fix serves three.

## Seed backlog — filed as issues #18–#41

Filed 2026-08-10. Nothing below is carried in prose any more; each line is a live issue.

| # | Item | Labels |
|---|---|---|
| [#18](https://github.com/jishimwe/Yatta/issues/18) | Reader: a spread⇄single rotation round-trip walks back a page | `bug` |
| [#19](https://github.com/jishimwe/Yatta/issues/19) | Manage libraries: two roots both render as "Books" | `bug` `polish` |
| [#20](https://github.com/jishimwe/Yatta/issues/20) | `SettingsSheetContent`'s `key(settingsLoaded)` is a recompose hammer | `bug` `polish` |
| [#21](https://github.com/jishimwe/Yatta/issues/21) | Cover-thumbnail confirm strip can open below the fold | `bug` |
| [#22](https://github.com/jishimwe/Yatta/issues/22) | Arrow-key traversal in the page grid lands on the wrapping `Column` | `bug` |
| [#23](https://github.com/jishimwe/Yatta/issues/23) | N10: anchored placement under an RTL system locale is unverified | `bug` `needs-device` |
| [#24](https://github.com/jishimwe/Yatta/issues/24) | Overpull into the next volume resumes at saved page, not p. 1 | `question` |
| [#25](https://github.com/jishimwe/Yatta/issues/25) | Reader chrome does not survive rotation | `question` `polish` |
| [#26](https://github.com/jishimwe/Yatta/issues/26) | Settings is the app's only accent-filled segmented control | `question` `polish` |
| [#27](https://github.com/jishimwe/Yatta/issues/27) | Device: TalkBack sweep + RTL system-locale pass | `needs-device` |
| [#28](https://github.com/jishimwe/Yatta/issues/28) | Device: Rōmaji write-back lands in the archive's `ComicInfo.xml` | `needs-device` |
| [#29](https://github.com/jishimwe/Yatta/issues/29) | Device: covers return after a rescan | `needs-device` |
| [#30](https://github.com/jishimwe/Yatta/issues/30) | Device: SAF `GrantMissing` → Reconnect flow | `needs-device` |
| [#31](https://github.com/jishimwe/Yatta/issues/31) | Phase 4 Task 10: verification matrix + `window-adaptivity-design.md` | `needs-device` `documentation` |
| [#32](https://github.com/jishimwe/Yatta/issues/32) | Pass 3 · N7: the reader's direction pill writes the app default | `audit-pass-3` `enhancement` |
| [#33](https://github.com/jishimwe/Yatta/issues/33) | Pass 3 · D3: global page-filter default, read-only with a Reset | `audit-pass-3` |
| [#34](https://github.com/jishimwe/Yatta/issues/34) | Pass 3 · Library group moves into Settings with health + Reconnect | `audit-pass-3` |
| [#35](https://github.com/jishimwe/Yatta/issues/35) | Pass 3 · metadata write-consent toggle | `audit-pass-3` |
| [#36](https://github.com/jishimwe/Yatta/issues/36) | Pass 3 · default reading mode setting | `audit-pass-3` |
| [#37](https://github.com/jishimwe/Yatta/issues/37) | Pass 3 · About row | `audit-pass-3` |
| [#38](https://github.com/jishimwe/Yatta/issues/38) | Pass 3 · D4/D5 small cleanups | `audit-pass-3` |
| [#39](https://github.com/jishimwe/Yatta/issues/39) | Mirror the settings audit's findings into the repo | `documentation` |
| [#40](https://github.com/jishimwe/Yatta/issues/40) | Ship v1.0.7 | `chore` |
| [#41](https://github.com/jishimwe/Yatta/issues/41) | Amend crash-visibility-plan to cover user reports, then build Tier 1 | `enhancement` |

Three of these came from the 2026-08-10 audit rather than this plan's original seed list: #18 and #19
are new device-found defects, and #24 is a design question it opened. See
[[project-state-2026-08-10]].

The toolchain item from the original seed backlog is closed by `7e17362` and was never filed.

## Verified during the 2026-08-09 session — do not re-investigate

- **Modal anchoring is not broken.** N4 (rotation) is fixed: `ModalAnchor` is a sealed
  `Live(key)`/`Fixed(rect)` and `AnchoredGlassSheet` resolves it through
  `GlassModalController.anchorFor` at *placement* time. N8 (restore-open-but-anchorless) is fixed for
  the library's settings and manage-libraries sheets via `ModalAnchorKeySaver`
  (`LibraryScreenContent.kt:51`). Every other anchor holder — reader `showComicInfo`/`showDisplay`/
  `showFilters`, series detail `seriesSheetOpen`, the library cover-actions sheet — pairs a plain
  `remember` open flag with a plain `remember` anchor, i.e. one lifetime, so those sheets simply close
  on process death. That is consistent, not the defect. Only N10 (#23) remains, unverified.
  **Confirmed on hardware 2026-08-10**: the settings sheet re-anchors to the gear's new position
  across a portrait⇄landscape rotation.
- **Settings surface corrections shipped**: `4fcb167` (name beside control via new `SheetControlRow`,
  three sections not four, distinct Clear announcements, one-line storage rows), `d2320af` (golden
  pinned at the sheet's real 620 dp width; the two Clear buttons aligned), `93eaadf` (made that clamp
  actually apply). Goldens recorded in CI at `5f8eae7`, `a4eb0c6`, `c29f810`. Detail and the
  superseded design decision are in `[[settings-language-design]]`.

### One process lesson worth keeping

`d2320af` passed `ktlintCheck assembleDebug testDebugUnitTest lintDebug
compileDebugAndroidTestKotlin`, passed 14/14 instrumented, and CI reported "goldens recorded —
success" — while the change it existed to make had **no effect**. `Modifier.widthIn(max = …)` was
inert because Material3's `Surface` lays content out in a `Box(propagateMinConstraints = true)`, so
the ceiling coerced into `[2560, 2560]`. Every automated signal was green on a no-op; only opening the
PNG caught it. **PNG byte-size is a useless proxy for a layout change** — 1 byte when broken, 14 bytes
when fixed, because flat runs compress. The mechanism and the rejected `requiredWidthIn` alternative
are now comments in `SettingsSheetGoldenTest`.

## Next steps

1. ~~Decide Decision 1.~~ **Done 2026-08-10** — Issues. Labels created, #18–#41 filed, `CLAUDE.md`
   shrunk to a pointer, the convention written into [[process]].
2. ~~Commit or revert the toolchain bump, then reconcile `CLAUDE.md`.~~ **Done** — `7e17362`;
   `docs/dependencies.md` already matched.
3. ~~Decide the Tier 2 posture question.~~ **Done — deferred.** Amending [[crash-visibility-plan]] to
   cover user reports and building Tier 1 alongside it is #41, not yet started.
4. Book the Tab S11 session; it clears #27–#30 plus Phase 4 Task 10 (#31).

## Open questions — resolved

1. **Does the settings audit artifact get mirrored into the repo?** *Resolved 2026-08-14, closes
   #39.* Mirrored, not just pointed at — [[settings-audit-2026-08-08]]. A reference-doc pointer would
   have kept the same failure mode this plan's Decision 1 exists to fix: a claim nothing in git
   verifies, sitting behind an account-gated URL. The mirrored doc is explicit that it is narrative
   only — current status per finding still lives in issues (#23, #32–#38 open; the rest closed via
   the settings-truth/settings-language passes and three cross-cutting commits, per the *Verified
   during the 2026-08-09 session* section above) — so it doesn't reopen the state-lives-in-docs
   problem Decision 1 already closed.
2. **Do closed issues need a docs echo?** *No.* GitHub shows the closing commit on the issue, which
   is stronger evidence than a doc sentence. The rule that keeps this honest is the other direction:
   when work closes a gap a design doc names, **the design doc's Known gaps entry is edited in the
   same commit** — so the doc never claims a gap that is fixed. A doc must not be the only place an
   outcome is recorded.
3. **Does Tier 1's pre-filled URL survive the label set?** *Yes, now.* `labels=` requires the labels
   to exist already and silently drops unknown ones rather than erroring. `bug`, `polish`,
   `needs-device`, `audit-pass-3`, `chore` and `question` all exist on the repo as of 2026-08-10, so
   a Tier 1 URL can use them. Noted in #41 so the constraint is not rediscovered.
