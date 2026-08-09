---
type: plan
feature: bug-tracking
status: planned
tags:
  - type/plan
  - status/planned
  - feature/bug-tracking
---

# Bug tracking & in-app reporting — Plan

Where outstanding problems get recorded, and how they get reported from inside the app. Written
2026-08-09 out of a review session; carries that session's still-open items as its seed backlog, so
this file is both the decision and the current list.

## Context

The project has no single place where an unfinished problem lives. It has five, at five fidelities:

1. `CLAUDE.md`'s **Current Status** — ~150 lines of hand-maintained prose, read into context every
   session.
2. Per-feature **design docs**, each with a *Known gaps* section.
3. Plan **frontmatter** `status:` — already recorded as unreliable (see
   `[[project-polish-backlog-closures]]`: "Plan `status:` frontmatter is not reliable evidence of
   shipped state").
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

Four sources, three answers, and the docs disagree with the code in both directions at once. A
markdown checklist has exactly the weakness of the frontmatter above: it is a claim someone has to
remember to update, and nothing breaks when they don't.

> Side effect worth knowing: the 2026-08-09 verification runs used the **uncommitted** toolchain
> (the wrapper in the tree points at Gradle 9.5.0). CI recorded the goldens on committed master's
> 9.1.0/9.3.1 and also passed, so those changes are fine on both — but that is luck, not coverage.
> The bump needs committing or reverting.

## Decision 1 — where outstanding work lives

**Recommendation: GitHub Issues as the state store; docs stay narrative.**

The decisive property is that an issue closes **mechanically** — `Fixes #12` in a commit — so "open"
means something. Everything else here closes when a human remembers to edit a file.

| Where | Holds | Rule |
|---|---|---|
| **Issues** | anything actionable and unfinished | the single source of truth for *state* |
| **Design docs** | why it was built that way, what is known-broken | each gap cites its issue number |
| **`CLAUDE.md`** | orientation only | loses the backlog prose entirely |

Infrastructure cost is zero: `gh` is already wired, alongside CI, dependabot and tag-driven releases.

Labels that earn their keep: `needs-device` (the largest category, and a genuinely different kind of
debt from a code defect), `bug`, `polish`, `audit-pass-3`.

**The honest counter-argument.** Issues do not participate in the Obsidian `[[wikilink]]` graph, and
they need an explicit `gh` call rather than being read automatically with the docs. That is real. It
is why design docs stay authoritative for *narrative* and issues own only *state* — the two do not
compete.

**If staying in-repo is preferred instead:** `docs/backlog.md`, one line per item, and a **commit SHA
required** to strike anything through. Weaker, but it at least ties closure to evidence rather than to
memory.

**The largest single win is independent of which is chosen:** `CLAUDE.md`'s Current Status shrinking
to a pointer. It is already wrong about the toolchain, and because it loads every session its errors
propagate into the work.

## Decision 2 — in-app bug reporting

**Not a large piece of work, provided it is not built standalone.** Roughly 80% of it is already
specified by [[crash-visibility-plan]], which commits to:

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
`run-as` to debug `ComicNameParser` (see `[[project-comic-name-parser]]`).

**If it only moves text to GitHub, skip it.** If it captures state, it pays for itself on the first
bug.

### Tiers

- **Tier 1 — capture + hand off. Small: ~a day on top of crash-visibility, less if built with it.**
  A report sheet (title + description) over an auto-captured context block. Two exits: Share, or an
  `ACTION_VIEW` to a pre-filled `issues/new?title=…&body=…&labels=…` URL, so GitHub opens with
  everything written. **Constraint:** new-issue URLs cap around ~8 KB, so long logs go via Share, not
  in the URL.
- **Tier 2 — direct POST to the Issues API. +half a day to a day.** Reuses the Retrofit setup. Needs
  a PAT **entered in settings, never committed** — the APK ships publicly through GitHub Releases, so
  a baked-in token is a leaked credential. Also needs a WorkManager job: a report written offline
  must survive, which is not optional in an offline-first reader.
- **Tier 3 — screenshot attach. The one that can sprawl; hold it.** High value for a visual app, but
  the reader is telephoto tiles over accelerated surfaces. `PixelCopy` on the window is the route and
  wants its own spike.

**Recommendation: amend [[crash-visibility-plan]] so Diagnostics covers crashes *and* user reports,
then build Tier 1 with it.** Add Tier 2 only if the hand-off proves annoying in practice.

### The decision that is genuinely open

[[crash-visibility-plan]] explicitly excludes "any network reporter … offline-personal by design",
consistent with the product plan's §13.1 no-analytics posture. **Tier 2 reverses that.** The reversal
looks defensible — user-initiated, one user, their own repo, nothing automatic — but it should be a
conscious amendment to that plan, not a side effect of a convenience feature.

Minor snag either way: `versionName` is `System.getenv("VERSION_NAME") ?: "dev"` and `buildConfig` is
not enabled, so a report from a local build cannot identify itself. [[crash-visibility-plan]] notes
the same gap for a git SHA.

## Seed backlog — what is outstanding as of 2026-08-09

The list to open as issues (or to paste into `docs/backlog.md`). Nothing here is recorded anywhere
else except where noted.

### Code defects

- **`SettingsSheetContent`'s `key(uiState.settingsLoaded)` is a recompose hammer.** It tears down and
  rebuilds the whole settings subtree to suppress one indicator animation on the cold-start flip; the
  audit's A4 asked only to skip the animation on the first real value. Also silently resets child
  `remember` state (today just `confirmingCoverClear`, harmlessly).
- **The cover-thumbnail confirm strip can open below the fold.** It renders after the last storage row
  inside the scroll column, with nothing scrolling it into view; against `AnchoredGlassSheet`'s 0.7
  height cap that is ~252 dp on a phone in landscape.
- **Arrow-key traversal in the page grid** — focus lands on the wrapping `Column` rather than a cell.
  Carried in `CLAUDE.md` as a known gap.
- **N10 — anchored placement under an RTL *system locale*** (distinct from the reading-direction
  setting). Never shown to produce a wrong result; the on-screen clamp keeps the panel visible. The
  KDoc at `AnchoredPlacement.kt:75-81` has been narrowed to say it is "not a confirmed guarantee" and
  carries a TODO to check on a device and mirror the alignment if it matters.
- **Toolchain bump uncommitted** — see the table above. Commit it or revert it, then reconcile
  `CLAUDE.md`.

### Device debt (`needs-device`)

None of the following has ever run on hardware. One Tab S11 session could clear the lot, and it pairs
naturally with Phase 4's Task 10 verification matrix.

- settings-truth pass — storage numbers move after reading; page vs cover clears behave
  independently; covers return after a rescan; the sheet scrolls at `fontScale = 2.0` in both
  presentations; a Rōmaji write-back lands in the archive's `ComicInfo.xml` (check the file, not the
  UI)
- settings-language pass — sweep the sheet with TalkBack in both LTR and an RTL system locale, and
  confirm the direction arrows do not mirror
- SAF-grant recovery flow
- reader volume-switch fixes
- modal anchor plumbing (see *Verified* below — fixed in code, unexercised on a device)
- Phase 4 Task 10 verification matrix

### Settings audit Pass 3 (`audit-pass-3`)

Independently valuable; several are entry points other plans already claim, so draw from it rather
than treating it as one unit. N7, D3, the Library group moving in with health + Reconnect, a metadata
write-consent toggle, a default reading mode, About, and the D4/D5/N10 cleanups. Full reasoning is in
the settings audit artifact — one more reason its findings should be issues.

### Design calls, not defects

- Settings is the app's only **accent-filled** segmented control; every other one is cover-seeded. It
  reads as a different app from the reader. `[[settings-language-design]]` argues this is not *new*
  (the old pill also defaulted to `primary`), which is true and does not settle whether it is right.

## Verified during the 2026-08-09 session — do not re-investigate

- **Modal anchoring is not broken.** N4 (rotation) is fixed: `ModalAnchor` is a sealed
  `Live(key)`/`Fixed(rect)` and `AnchoredGlassSheet` resolves it through
  `GlassModalController.anchorFor` at *placement* time. N8 (restore-open-but-anchorless) is fixed for
  the library's settings and manage-libraries sheets via `ModalAnchorKeySaver`
  (`LibraryScreenContent.kt:51`). Every other anchor holder — reader `showComicInfo`/`showDisplay`/
  `showFilters`, series detail `seriesSheetOpen`, the library cover-actions sheet — pairs a plain
  `remember` open flag with a plain `remember` anchor, i.e. one lifetime, so those sheets simply close
  on process death. That is consistent, not the defect. Only N10 above remains, unverified.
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

1. Decide Decision 1 (Issues vs `docs/backlog.md`). If Issues: create the labels, open the seed
   backlog above, then shrink `CLAUDE.md`'s Current Status to a pointer.
2. Commit or revert the toolchain bump, then reconcile `CLAUDE.md` with `docs/dependencies.md`.
3. Decide the Tier 2 posture question, then amend [[crash-visibility-plan]] to cover user reports and
   build Tier 1 alongside it.
4. Book the Tab S11 session; it clears the whole `needs-device` block plus Phase 4 Task 10.

## Open questions

1. **Does the settings audit artifact get mirrored into the repo?** Its 26 findings exist only there.
   Issues would carry the actionable ones; the reasoning would still live at a URL that nothing in
   git references. A `[[reference-]]` memory pointer exists, but the repo has none.
2. **Do closed issues need a docs echo?** The rule above says design docs cite issue numbers, which
   works while an issue is open. After it closes, a reader of the doc has to leave the repo to learn
   the outcome.
3. **Does Tier 1's pre-filled URL survive the label set?** `labels=` requires the labels to exist
   already; a typo silently drops them rather than erroring.
