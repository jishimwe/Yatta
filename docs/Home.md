---
type: home
tags:
  - type/home
---

# Yatta — Docs Home

Local-first, tablet-first comic reader for Android. Start at [[../CLAUDE|CLAUDE.md]] for the overview.

## The Plan
- [[comic-reader-android-plan]] — product vision, market analysis, format decisions, phased roadmap.

## Working Docs
- [[process]] — implementation workflow (plan → layers → tests → design doc)
- [[architecture]] — MVVM + the `ComicSource` reader engine and decode pipeline
- [[dependencies]] — tech stack, versions, AGP 9 notes
- [[style-guide]] — project coding conventions
- [[coding-guidelines]] — official Android/Compose/Kotlin guidance
- [[project-history]] — what has shipped, phase by phase (narrative, not state)

## Audits
Point-in-time snapshots of actual behaviour. Only the newest is current:
- [[project-state-2026-08-19]] — **current.** Build/static pass. Found `master` red two ways
  (11 stale goldens, 9 instrumented failures) and the guards that missed them. Issues #63–#77.
- [[project-state-2026-08-10]] — superseded. First audit with an on-device pass (v1.0.6, Tab S11 Ultra);
  still the reference for what was confirmed on hardware.
- [[project-state-2026-07-18]] — superseded
- [[project-state-2026-07-05]] — superseded

Feature-scoped audits, narrower than a full project-state pass:
- [[settings-audit-2026-08-08]] — the settings sheet, read statically then adversarially; 26 findings.
  Narrative only — current status per finding lives in issues, not this doc (see the doc's own banner).

## Outstanding Work
**GitHub Issues is the source of truth for state** — `gh issue list`, or
[github.com/jishimwe/Yatta/issues](https://github.com/jishimwe/Yatta/issues). Labels: `bug`,
`needs-device`, `audit-pass-3`, `polish`, `question`, `chore`. A commit closes an issue with
`Fixes #N`; nothing closes because someone remembered to edit a file.

Docs stay authoritative for *narrative*: a design doc's **Known gaps** section explains the gap and
cites its issue number rather than restating status. [[bug-tracking-plan]] records why it works this
way, and what was verified on 2026-08-09 so it is not re-investigated.

## Phase Tracker
Current phase and next milestone are recorded at the bottom of [[../CLAUDE|CLAUDE.md]]
("Current Status"), which is now orientation only. The make-or-break milestone is **Phase 1**: reader
fidelity must beat Mihon before moving on. What has already shipped is in [[project-history]]; the
most recent evidence about actual behaviour is [[project-state-2026-08-10]].

---

# Feature Index

Every feature lives in `docs/features/<feature-name>/` as `<feature-name>-plan.md` (written and
approved **before** implementation) and `<feature-name>-design.md` (written **after**, documenting
what was actually built). A follow-up plan or supplementary note adds a qualifier —
`<feature-name>-<qualifier>-plan.md`. Status vocabulary is defined in [[../CLAUDE|CLAUDE.md]].

**`status:` is a filing aid, not evidence of shipped state** — Issues hold state. A feature is listed
below by its *design* doc's status where one exists, since the plan may have been re-baselined after
the code shipped.

## Open — planned

| Feature | Docs |
|---|---|
| anchored-modals | [[anchored-modals-plan]] |
| audit-housekeeping | [[audit-housekeeping-plan]] |
| comic-identity | [[comic-identity-plan]] |
| crash-visibility | [[crash-visibility-plan]] |

## Open — in progress

| Feature | Docs |
|---|---|
| floating-glass-chrome | [[floating-glass-chrome-plan]] |
| hero-marquee | [[hero-marquee-plan]] |
| phase5-remainder | [[phase5-remainder-plan]] |
| saf-grant-recovery | [[saf-grant-recovery-plan]] |
| window-adaptivity | [[window-adaptivity-plan]] |

## Implemented

| Feature | Docs |
|---|---|
| archive-formats | [[archive-formats-plan]] · [[archive-formats-design]] |
| bug-tracking | [[bug-tracking-plan]] |
| chapter-aware-matching | [[chapter-aware-matching-plan]] |
| ci-release | [[ci-release-plan]] · [[ci-release-design]] |
| comic-name-parser | [[comic-name-parser-plan]] · [[comic-name-parser-design]] |
| cover-resolution | [[cover-resolution-plan]] · [[cover-resolution-design]] |
| design-language | [[design-language-plan]] |
| design-motion | [[design-motion-plan]] · [[design-motion-design]] |
| hero-fullbleed | [[hero-fullbleed-plan]] · [[hero-fullbleed-design]] |
| library | [[library-plan]] · [[library-design]] |
| library-redesign | [[library-redesign-plan]] · [[library-redesign-design]] |
| match-review-diff | [[match-review-diff-plan]] · [[match-review-diff-design]] |
| metadata-fetch | [[metadata-fetch-plan]] · [[metadata-fetch-design]] |
| metadata-matching-v2 | [[metadata-matching-v2-plan]] |
| modal-grammar | [[modal-grammar-plan]] · [[modal-grammar-design]] |
| motion-grounding | [[motion-grounding-plan]] · [[motion-grounding-design]] |
| page-filters | [[page-filters-design]] · *(plan re-baselined into [[phase5-remainder-plan]])* |
| page-thumbnails | [[page-thumbnails-plan]] · [[page-thumbnails-fix-plan]] · [[page-thumbnails-design]] |
| reader-direction-resolution | [[reader-direction-resolution-plan]] · [[reader-direction-resolution-design]] |
| reader-display-panel | [[reader-display-panel-design]] · *(plan superseded during implementation)* |
| reader-engine | [[reader-engine-plan]] · [[reader-engine-design]] |
| reader-gestures | [[reader-gestures-plan]] · [[reader-gestures-design]] |
| reader-immersion | [[reader-immersion-plan]] · [[reader-immersion-design]] |
| reader-tracker | [[reader-tracker-plan]] |
| settings-language | [[settings-language-plan]] · [[settings-language-design]] |
| settings-truth | [[settings-truth-plan]] · [[settings-truth-design]] |
| ship-to-device | [[ship-to-device-plan]] · [[ship-to-device-design]] |
| test-layer | [[test-layer-plan]] · [[test-layer-design]] |
| unified-controls | [[unified-controls-plan]] · [[unified-controls-design]] · [[unified-controls-seed-guardrail-design]] |
| unified-modals | [[unified-modals-plan]] · [[unified-modals-design]] |

## Polish backlog (closed scheme)

`polish-NN` was the §12 numbered backlog. **The scheme is closed** — new small work goes to GitHub
Issues with the `polish` label, not a new number. These are kept as history.

| Feature | Docs |
|---|---|
| polish-01-drag-to-dismiss-reveal | [[polish-01-drag-to-dismiss-reveal-plan]] |
| polish-02-series-card-cover | [[polish-02-series-card-cover-plan]] |
| polish-03-card-badges | [[polish-03-card-badges-plan]] |
| polish-04-series-read-affordances | [[polish-04-series-read-affordances-plan]] |
| polish-05-series-page-grid | [[polish-05-series-page-grid-plan]] |
| polish-06-recently-added | [[polish-06-recently-added-plan]] |
| polish-07-hero-height | [[polish-07-hero-height-plan]] |
| polish-08-title-standardisation | [[polish-08-title-standardisation-plan]] |
| polish-09-string-externalisation | [[polish-09-string-externalisation-plan]] |
| polish-10-cover-layout-revisit | [[polish-10-cover-layout-revisit-plan]] · [[polish-10-cover-layout-revisit-design]] |
| polish-11-cover-long-press-actions | [[polish-11-cover-long-press-actions-plan]] · [[polish-11-cover-long-press-actions-design]] |
| polish-12-multiple-library-roots | [[polish-12-multiple-library-roots-plan]] · [[polish-12-multiple-library-roots-design]] |
| polish-14-library-search | [[polish-14-library-search-plan]] · [[polish-14-library-search-design]] |
| polish-15-reader-bottom-chrome | [[polish-15-reader-bottom-chrome-design]] |
| polish-16-phosphor-icons | [[polish-16-phosphor-icons-plan]] · [[polish-16-phosphor-icons-design]] |
| polish-17-utility-surfaces | [[polish-17-utility-surfaces-plan]] · [[polish-17-utility-surfaces-design]] |
| polish-18-modal-content | [[polish-18-modal-content-plan]] · [[polish-18-modal-content-design]] |
| polish-19-settings | [[polish-19-settings-plan]] · [[polish-19-settings-design]] |
| polish-20-overlay-title-legibility | [[polish-20-overlay-title-legibility-plan]] · [[polish-20-overlay-title-legibility-design]] |

*(polish-13 shipped and was then retired — see Superseded below.)*

## Superseded — history only

Kept for the reasoning, not for what the code does now. Each carries a banner naming its replacement.

| Feature | Superseded by | Docs |
|---|---|---|
| library-power | [[phase5-remainder-plan]] (5c) | [[library-power-plan]] |
| reader-power | [[phase5-remainder-plan]] (5d) | [[reader-power-plan]] |
| spen-annotation | [[phase5-remainder-plan]] (5e) | [[spen-annotation-plan]] |
| polish-13-metadata-edit-sheet | [[unified-modals-design]] — folded into `ComicSheet` | [[polish-13-metadata-edit-sheet-plan]] · [[polish-13-metadata-edit-sheet-design]] |

<!-- BEGIN FEATURE INDEX (generated by docs/tools/track.py — do not hand-edit) -->

## Open — planned

| Feature | Docs |
|---|---|
| anchored-modals | [[anchored-modals-plan]] |
| comic-identity | [[comic-identity-plan]] |

## Open — in progress

| Feature | Docs |
|---|---|
| audit-housekeeping | [[audit-housekeeping-plan]] |
| floating-glass-chrome | [[floating-glass-chrome-plan]] |
| hero-marquee | [[hero-marquee-plan]] |
| phase5-remainder | [[phase5-remainder-plan]] |
| saf-grant-recovery | [[saf-grant-recovery-plan]] |

## Implemented

| Feature | Docs |
|---|---|
| archive-formats | [[archive-formats-design]] · [[archive-formats-plan]] |
| bug-tracking | [[bug-tracking-plan]] |
| chapter-aware-matching | [[chapter-aware-matching-plan]] |
| ci-release | [[ci-release-design]] · [[ci-release-plan]] |
| comic-name-parser | [[comic-name-parser-design]] · [[comic-name-parser-plan]] |
| cover-resolution | [[cover-resolution-design]] · [[cover-resolution-plan]] |
| crash-visibility | [[crash-visibility-design]] · [[crash-visibility-plan]] |
| design-language | [[design-language-plan]] |
| design-motion | [[design-motion-design]] · [[design-motion-plan]] |
| global-filter-default | [[global-filter-default-design]] · [[global-filter-default-plan]] |
| hero-fullbleed | [[hero-fullbleed-design]] · [[hero-fullbleed-plan]] |
| library | [[library-design]] · [[library-plan]] |
| library-redesign | [[library-redesign-design]] · [[library-redesign-plan]] |
| match-review-diff | [[match-review-diff-design]] · [[match-review-diff-plan]] |
| metadata-fetch | [[metadata-fetch-design]] · [[metadata-fetch-plan]] |
| metadata-matching-v2 | [[metadata-matching-v2-plan]] |
| modal-grammar | [[modal-grammar-design]] · [[modal-grammar-plan]] |
| motion-grounding | [[motion-grounding-design]] · [[motion-grounding-plan]] |
| page-filters | [[page-filters-design]] · [[page-filters-plan]] |
| page-thumbnails | [[page-thumbnails-design]] · [[page-thumbnails-fix-plan]] · [[page-thumbnails-plan]] |
| reader-direction-default-promote | [[reader-direction-default-promote-design]] · [[reader-direction-default-promote-plan]] |
| reader-direction-resolution | [[reader-direction-resolution-design]] · [[reader-direction-resolution-plan]] |
| reader-display-panel | [[reader-display-panel-design]] · [[reader-display-panel-plan]] |
| reader-engine | [[reader-engine-design]] · [[reader-engine-plan]] |
| reader-gestures | [[reader-gestures-design]] · [[reader-gestures-plan]] |
| reader-immersion | [[reader-immersion-design]] · [[reader-immersion-plan]] |
| reader-mode-default | [[reader-mode-default-design]] · [[reader-mode-default-plan]] |
| reader-tracker | [[reader-tracker-plan]] |
| settings-about | [[settings-about-design]] · [[settings-about-plan]] |
| settings-language | [[settings-language-design]] · [[settings-language-plan]] |
| settings-metadata-consent | [[settings-metadata-consent-design]] · [[settings-metadata-consent-fix-plan]] · [[settings-metadata-consent-plan]] |
| settings-truth | [[settings-truth-design]] · [[settings-truth-plan]] |
| ship-to-device | [[ship-to-device-design]] · [[ship-to-device-plan]] |
| test-layer | [[test-layer-design]] · [[test-layer-plan]] |
| unified-controls | [[unified-controls-design]] · [[unified-controls-plan]] · [[unified-controls-seed-guardrail-design]] |
| unified-modals | [[unified-modals-design]] · [[unified-modals-plan]] |
| window-adaptivity | [[window-adaptivity-design]] · [[window-adaptivity-plan]] |

### Polish backlog (closed scheme)

`polish-NN` was the §12 numbered backlog. **The scheme is closed** — new small
work goes to GitHub Issues with the `polish` label, not a new number.

| Feature | Docs |
|---|---|
| polish-01-drag-to-dismiss-reveal | [[polish-01-drag-to-dismiss-reveal-plan]] |
| polish-02-series-card-cover | [[polish-02-series-card-cover-plan]] |
| polish-03-card-badges | [[polish-03-card-badges-plan]] |
| polish-04-series-read-affordances | [[polish-04-series-read-affordances-plan]] |
| polish-05-series-page-grid | [[polish-05-series-page-grid-plan]] |
| polish-06-recently-added | [[polish-06-recently-added-plan]] |
| polish-07-hero-height | [[polish-07-hero-height-plan]] |
| polish-08-title-standardisation | [[polish-08-title-standardisation-plan]] |
| polish-09-string-externalisation | [[polish-09-string-externalisation-plan]] |
| polish-10-cover-layout-revisit | [[polish-10-cover-layout-revisit-design]] · [[polish-10-cover-layout-revisit-plan]] |
| polish-11-cover-long-press-actions | [[polish-11-cover-long-press-actions-design]] · [[polish-11-cover-long-press-actions-plan]] |
| polish-12-multiple-library-roots | [[polish-12-multiple-library-roots-design]] · [[polish-12-multiple-library-roots-plan]] |
| polish-14-library-search | [[polish-14-library-search-design]] · [[polish-14-library-search-plan]] |
| polish-15-reader-bottom-chrome | [[polish-15-reader-bottom-chrome-design]] |
| polish-16-phosphor-icons | [[polish-16-phosphor-icons-design]] · [[polish-16-phosphor-icons-plan]] |
| polish-17-utility-surfaces | [[polish-17-utility-surfaces-design]] · [[polish-17-utility-surfaces-plan]] |
| polish-18-modal-content | [[polish-18-modal-content-design]] · [[polish-18-modal-content-plan]] |
| polish-19-settings | [[polish-19-settings-design]] · [[polish-19-settings-plan]] |
| polish-20-overlay-title-legibility | [[polish-20-overlay-title-legibility-design]] · [[polish-20-overlay-title-legibility-plan]] |

## Superseded — history only

| Feature | Docs |
|---|---|
| library-power | [[library-power-plan]] |
| reader-power | [[reader-power-plan]] |
| spen-annotation | [[spen-annotation-plan]] |
| polish-13-metadata-edit-sheet | [[polish-13-metadata-edit-sheet-design]] · [[polish-13-metadata-edit-sheet-plan]] |

<!-- END FEATURE INDEX -->
