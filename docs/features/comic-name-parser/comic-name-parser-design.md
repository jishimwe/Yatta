---
type: design
feature: comic-name-parser
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/comic-name-parser
---

# Comic Name Parser Hardening — Design

## Overview

Rewrote `ComicNameParser.parse()`'s number-extraction pipeline from a single case-sensitive
`TRAILING_TAGS` strip + flat first-match-wins `NUMBER_PATTERNS` list into a four-step, precedence-aware
pipeline: leading-tag strip, trailing-tag strip-with-harvest, a two-tier bare-pattern scan (chapter/
issue family before volume/tome/book/part family), and the existing loosest mid-string/bare-digit
fallback. The new pipeline recognizes bare `c01`/`t01`/`no. 01`/`S01E05`/`Episode 005`/ranges/mid-title
shapes the old flat list missed entirely, and replaces the old "protect one narrow shape via negative
lookahead" trick with content classification that works for every marker shape, case-insensitively, in
both `(...)` and `[...]`. `ComicNameParserTest.kt` was replaced with a 49-test corpus (one test per
plan-doc corpus row plus the 3 pre-existing regression cases) covering every family named in the plan.

## What was built

- `data/scan/ComicNameParser.kt`: full rewrite of the number/series extraction logic.
  - `LEADING_TAGS`: strips a leading run of `(...)`/`[...]` groups (new — the old parser only ever
    stripped from the end).
  - Trailing-group loop (`TRAILING_GROUP`): walks trailing `(...)`/`[...]` groups right to left,
    classifying each group's trimmed content via `classifyGroupContent()` against 7 marker shapes
    (`GROUP_CLASSIFIERS`: Volume/Chapter/Tome/`#`-Issue/word-Issue/Book/Part) before discarding the
    group. A classified group becomes a "harvested" `(Float, NumberKind)` candidate, kept only if its
    `precedenceRank()` (0 for Chapter/Issue, 1 for everything else) beats the current best — this
    replaces the old single case-sensitive `(?!v...)` lookahead that only ever protected one shape.
  - `TIER1_PATTERNS` (10 patterns, tried in order, first match wins): the Western `v\d+ #N` shape,
    chapter ranges (`ch100-105`, `c001-c005`), `SxxExx`, `issue N`, `no./number N`, `#N`, unified
    `c`/`ch`/`chapter N`, `episode`/`ep. N`, bare numeric ranges, and the `"NNN - Title"` mid-string
    shape (title text discarded).
  - `TIER1_CLEANUP`: after a Tier 1 match, strips dangling volume/tome/book/part-shaped residue
    (handles `One Piece v100 c1005` → Tier 1 claims `c1005`, cleanup removes the orphaned `" v100"`).
  - `TIER2_PATTERNS` (4 patterns): unified `v`/`vol`/`volume`, `t`/`tome`, `book`, `part` — tried only
    if Tier 1 found nothing **and** no harvested chapter/issue candidate exists.
  - `VOLUME_MID_STRING` / `BARE_TRAILING_NUMBER`: unchanged Tier 3 fallback, tried only if nothing
    above set a number.
  - Deleted `VOLUME_IN_PARENS` and `CHAPTER_RANGE_SUFFIX` (both `private`, confirmed via `Grep` to have
    no references outside this file) — their behavior is fully subsumed by the trailing-group harvest
    and Tier 1's chapter-range pattern respectively.
- `data/scan/ComicNameParserTest.kt`: replaced the 3-case file with 49 tests grouped into
  `// region` blocks (volume / tome / chapter / issue / dual-marker / ranges / mid-title / webtoon /
  tag-stripping / no-number), driven through a shared `assertParsed(filename, series, number,
  numberKind, year)` helper. The 3 original cases (`Naruto v01 ...`, `Absolute Batman 011 ...`,
  `Vinland Saga Tome 27 ...`) are kept verbatim as regression guards.

## Design decisions

- **Rank-based precedence, not a boolean flag.** `precedenceRank()` maps `Chapter`/`Issue` → 0 and
  everything else → 1; the harvest loop only overwrites its current best candidate on strictly lower
  rank, so multiple trailing groups (e.g. `(c001) (v01) (Digital)` in either order) always converge on
  the chapter/issue winner regardless of which side of the filename it appears on — this is what the
  plan's "dual-marker precedence" decision required to be order-independent.
- **Harvesting happens in the same pass that would otherwise destroy the data**, rather than protecting
  one shape from deletion (the old `(?!v...)` lookahead). This is what fixes the case-sensitivity bug
  (`(V01)` vs `(v01)`) and the single-shape bug (`(c01)`/`[v05]` were previously unprotected) at the
  same time, from one mechanism instead of two.
- **Regex fragments as `const val` string templates** (`SEP`, `V_WORD`, `C_WORD`, `T_WORD`, `NUM`,
  `NUMB`), assembled per-pattern with Kotlin string interpolation — matches the brief's validated
  regex strings verbatim (one string-concatenation pattern, `"""(?i)$SEP""" + """issue\s+$NUM\s*$"""`,
  was simplified to `${SEP}issue\s+$NUM\s*$` for readability; both produce an identical compiled
  pattern, so this is a syntactic choice, not a behavior change).
- **Test helper asserts 4 fields individually** (`series`/`number`/`numberKind`/`year`, each with a
  message tag) rather than constructing a full `ParsedComicName` and comparing structurally — the
  corpus doesn't specify expected `edition` values (out of scope), and a field-by-field assert gives a
  readable failure message naming exactly which field diverged.

## Known gaps

- **Dot-style scene naming stays unparsed, by design** — *no issue: a deliberate exclusion, locked
  by the `` `dot-style scene naming is deliberately left unparsed` `` test.*
  `Series.Name.v01.Digital-Group.cbz` never matches any pattern because every Tier 1/2/3 pattern
  requires a `SEP` (whitespace or `-`/`–`/`:`) immediately before a marker word, and dots aren't in
  `SEP`'s character class. A safe dot→space normalization needs its own design pass — it conflicts
  with decimal chapter numbers like `c001.5` and abbreviation dots like `Vol.`/`Ch.` — so it stays
  an open question in the plan rather than a tracked defect.
- **Single number/kind slot — dual-marker precedence discards the loser** — *no issue: excluded
  scope per the plan.* When both a chapter/issue and a volume/tome/book/part marker are present,
  only the chapter/issue is kept; `ParsedComicName` still has one `number`/`numberKind` pair (no
  schema change). Storing both is a separate, larger initiative — new columns *and* a
  `VolumeMatcher` rework to consult both — and stays undecided.

## Post-implementation fix: range vs. harvested volume

The first implementation pass applied "chapter/issue always wins over volume" literally, which broke
`FilenameParserTest.kt`'s `` `chapter range with volume in parens parses the volume, for every
volume` `` test (added in `8e0dc9f` after a real "1 of 27 volumes match" investigation — see
`docs/features/chapter-aware-matching/chapter-aware-matching-plan.md`). That test locks in real VIZ
Media digital-release naming (`Claymore - c001-004 (v01) [Digital] [VIZ Media].cbz`, 27 volumes),
asserting the extracted number is the **volume**, not the chapter range's start.

This wasn't a corpus gap so much as a missing distinction in the precedence rule itself: a *single*
bare chapter number (`c1094`) is a reliable per-file identifier and correctly outranks an auxiliary
harvested volume tag, but a *range* (`c001-004`) spans several chapters and can't identify one file
the way a volume tag can — VIZ bundles 4 chapters per digital volume release, so `v01` is the release
identifier and `c001` (the range's start) is not.

Fix: `TIER1_PATTERNS` entries now carry an `isRange` flag (true only for the chapter-range and bare
numeric-range patterns). When the winning Tier 1 match is a range **and** a harvested
volume/tome/book/part candidate exists, the harvested candidate wins instead of the range.
Zero-regression against the 44-case corpus — none of those rows combine a range with a harvested
volume — and restores `FilenameParserTest`'s Claymore case without modifying that file. Locked in by
`ComicNameParserTest`'s `` `harvested volume wins over a bare chapter range, unlike a single bare
chapter` `` (dual-marker region).

`./gradlew.bat test` is clean (all suites, including `FilenameParserTest`).
