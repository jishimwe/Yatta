---
type: plan
feature: comic-name-parser
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/comic-name-parser
---

# Comic Name Parser Hardening — Plan

## Context

A filename-convention audit of `ComicNameParser` (`data/scan/ComicNameParser.kt`) found that most of
its regexes are structurally too narrow for real-world comic/manga/BD/webtoon naming. This isn't a
handful of one-line bugs — the root cause is architectural: `TRAILING_TAGS` tries to *protect* a
volume marker from deletion via a single case-sensitive negative lookahead that only covers the
`(v01)` shape, and `NUMBER_PATTERNS` is a flat, end-anchored, first-match-wins list with no concept
of "two markers present, which one is authoritative" or "a marker followed by a chapter title."

Confirmed failures (verified by running the actual regexes against real filenames, not just reading
them — see the corpus in [Approach](#approach)):

- `Bleach [v05] [Digital].cbz` → volume silently destroyed (`[v05]` has zero protection; only the
  `(...)` branch has any).
- `Naruto (V01) (2003).cbz` → volume silently destroyed (the protective lookahead is
  case-sensitive; capital `V` isn't recognized).
- `One Piece (c01) (Scanlation).cbz` → chapter silently destroyed (the lookahead only protects
  `v`-prefixed parens, never `c`/`ch`/`chapter`).
- `[ScanGroup] Naruto - c001.cbz` → leading group tag never stripped (`TRAILING_TAGS` is
  end-anchored only), and `c001` isn't recognized by any pattern at all.
- `One Piece c1094 (v106) [Deezer-Empire].cbz` — arguably **the single most common modern
  scanlation naming shape** — mis-parses as `series="One Piece c1094"`, `number=106 (Volume)`: the
  chapter leaks into the series name and the volume wins by accident.
- `Demon Slayer - 001 - Cruelty (2019).cbz` (the "NNN - Chapter Title" shape used by most
  scanlation/Tachiyomi-style downloads) → no pattern is anchored anywhere but the end, so this
  extracts nothing; `"001"` and `"Cruelty"` both sit in the series field.
- `One Piece ch100-105.cbz`, `One-Punch Man 001-005.cbz` → issue/chapter ranges extract nothing.
  `CHAPTER_RANGE_SUFFIX` (`ComicNameParser.kt:94`) is dead code for this — it only runs *after*
  another pattern already set `number`, so it never gets a chance to fire for a pure range.
- `One Piece Chapter 1.cbz`, `One Piece Issue 1.cbz` (no leading dash) → the full-word `issue`/
  `chapter` patterns require a mandatory `-`/`–` prefix that the abbreviated `ch`/`v` patterns don't
  require — an unexplained inconsistency. Falls through to the bare-digit catch-all, which correctly
  grabs the number but leaves `"Chapter"`/`"Issue"` glued onto the series name.
- `One Piece c01.cbz`, `One Piece t01.cbz`, `One Piece no. 01.cbz` → bare manga chapter (`c01`),
  bare BD tome (`t01`), and `no.`-prefixed issue markers aren't recognized at all.

The full evidence — every case traced through the actual `java.util.regex`-equivalent engine — is in
the chat history that preceded this plan. This plan fixes the structural issue (not just the
individual regex bugs) and documents the complete filename-convention corpus the new implementation
is designed and tested against.

## Scope

**Included:**
- Rewrite `TRAILING_TAGS` into a content-aware, case-insensitive **trailing tag-group pass** that
  harvests a volume/chapter/issue/tome/book/part marker out of a `(...)`/`[...]` group before
  discarding the group, instead of only ever refusing to touch one narrow shape.
- Add a **leading tag-group strip** (scanlator/publisher tags at the front of the filename) —
  today's parser only strips from the end.
- Rewrite `NUMBER_PATTERNS` into a two-tier, precedence-ordered set (chapter/issue-family tried
  before volume/tome/book/part-family) that covers the full convention corpus below, including bare
  `c01`/`t01`, ranges, `S01E05`, `no. 01`, `episode`/`ep.`, and the "NNN - Chapter Title" mid-string
  shape.
- A documented, tested **precedence rule** for filenames carrying two markers at once (e.g.
  `c1094 (v106)`, `v100 c1005`): chapter/issue always wins as the stored number, and the losing
  marker is cleanly removed from the series text rather than left as residue.
- A full parameterized test corpus replacing/extending `ComicNameParserTest.kt`, organized by
  convention family, doubling as the living spec for future contributors.

**Excluded:**
- **No `ParsedComicName` / `ComicEntity` / Room schema change.** The model keeps a single
  `number`/`numberKind` pair. When two markers are present, only one is kept (see the precedence
  rule) — the other is discarded, matching today's behavior and `VolumeMatcher`'s existing
  single-slot routing design (`[[chapter-aware-matching-plan]]`). Storing both a volume *and* a chapter
  number per comic is a real, larger feature (new columns, a `VolumeMatcher` rework to consult both)
  — flagged as an open question, not decided here.
- **No range-end storage.** `One Piece ch100-105.cbz` extracts `100` (the start) as the number; the
  `105` is discarded. `ParsedComicName` gains no new field for it.
- **No dot-style "scene" naming** (`Series.Name.v01.Digital-Group.cbz`). Normalizing dots to spaces
  safely conflicts with decimal chapter numbers (`c001.5`) and abbreviation dots (`Vol.`, `Ch.`) —
  needs its own design pass, not a regex tweak. Stays unparsed, same as today.
- **No "Annual"/"Special"/"Omake"/"One-Shot" qualifier stripping.** These already degrade gracefully
  (the whole title is kept, no wrong data is extracted) — a cosmetic nicety, not a correctness bug.
- **No UI, DI, or dependency changes.** This is a pure `data/scan/ComicNameParser.kt` rewrite;
  `FilenameParser` (its thin `Pair<String, Float?>` adapter) and every downstream consumer
  (`LibraryScanWorker`, `ComicNameFormatter`, `MediumDetector`) keep their current call sites and
  contracts unchanged.

## Approach

### The filename-convention corpus

This is the "complete string analysis" — every convention family the new parser is designed against,
each with its current (buggy) behavior and the target behavior. All of these were run against the
actual regex engine to verify the *current* column; the *target* column was verified against a
prototype implementation of the design below (44/44 cases pass).

| Family | Example | Current | Target |
|---|---|---|---|
| Volume (spaced) | `Naruto v01 (2003) (Digital).cbz` | ✅ `Naruto`, Vol 1 | unchanged |
| Volume (bracket) | `Bleach [v05] [Digital].cbz` | ❌ number lost | ✅ `Bleach`, Vol 5 |
| Volume (paren, caps) | `Naruto (V01) (2003).cbz` | ❌ number lost | ✅ `Naruto`, Vol 1 |
| Volume (`Vol.`/`volume`) | `Attack on Titan Vol. 5.cbz` | ✅ | unchanged |
| Tome (word) | `Vinland Saga Tome 27 (2023).cbz` | ✅ | unchanged |
| Tome (bare `t01`) | `One Piece t01.cbz` | ❌ unrecognized | ✅ `One Piece`, Tome 1 |
| Tome (bare, parens) | `Series (T01).cbz` | ❌ unrecognized | ✅ `Series`, Tome 1 |
| Chapter (paren) | `One Piece (c01) (Scanlation).cbz` | ❌ number lost | ✅ `One Piece`, Ch 1 |
| Chapter (bare `c01`) | `One Piece c01.cbz` | ❌ unrecognized | ✅ `One Piece`, Ch 1 |
| Chapter (`ch`/`Ch.`) | `One Piece Ch. 01.cbz` | ✅ | unchanged |
| Chapter (full word, no dash) | `One Piece Chapter 1.cbz` | ❌ `"Chapter"` leaks into series | ✅ clean |
| Chapter (fractional) | `One Piece c001.5.cbz` | ❌ unrecognized | ✅ Ch 1.5 |
| Chapter range | `One Piece ch100-105.cbz` | ❌ unrecognized | ✅ Ch 100 (start) |
| Issue (bare digits) | `Absolute Batman 011 (2025).cbz` | ✅ | unchanged |
| Issue (`#N`) | `One Piece #01 (2020).cbz` | ✅ | unchanged |
| Issue (word, no dash) | `One Piece Issue 1.cbz` | ❌ `"Issue"` leaks into series | ✅ clean |
| Issue range (bare) | `One-Punch Man 001-005.cbz` | ❌ unrecognized | ✅ Issue 1 (start) |
| Issue (`no.`/`number`) | `One Piece no. 01.cbz` | ❌ `"no."` leaks into series | ✅ clean |
| Western volume-year + issue | `Spider-Man v2021 #05.cbz` | ✅ Issue 5 (year-volume ignored) | unchanged |
| Leading scanlator tag | `[ScanGroup] Naruto - c001.cbz` | ❌ tag kept, `c001` unrecognized | ✅ `Naruto`, Ch 1 |
| Combined chapter+volume | `One Piece c1094 (v106) [Group].cbz` | ❌ `"c1094"` leaks into series, Volume 106 wins | ✅ `One Piece`, Ch 1094 |
| Combined volume+chapter (bare) | `One Piece v100 c1005.cbz` | ❌ Volume 100, chapter silently dropped | ✅ `One Piece`, Ch 1005 |
| Mid-string number + title | `Demon Slayer - 001 - Cruelty (2019).cbz` | ❌ unrecognized, `"001 - Cruelty"` in series | ✅ `Demon Slayer`, Issue 1, year 2019 |
| Webtoon episode (word) | `Tower of God Episode 005.cbz` | ❌ `"Episode"` leaks into series | ✅ clean, Ch 5 |
| Webtoon episode (`Ep.`) | `Tower of God Ep.05.cbz` | ❌ unrecognized | ✅ Ch 5 |
| Webtoon `SxxExx` | `Tower of God S01E05.cbz` | ❌ unrecognized | ✅ Ch 5 |
| No number at all | `One Piece.cbz` | ✅ series only | unchanged |
| Year-range, no number | `One Piece (2020-2021).cbz` | ✅ series only, no false number | unchanged |
| Dot-style scene naming | `Series.Name.v01.Digital-Group.cbz` | ❌ unrecognized | **excluded**, unchanged |
| Non-numeric qualifiers | `One Piece Omake.cbz`, `...One-Shot.cbz` | ✅ series only (graceful) | unchanged (excluded) |

### Restructured algorithm

Replace the single `TRAILING_TAGS` + flat `NUMBER_PATTERNS` list with four steps:

**1. Leading tag strip** — new `LEADING_TAGS` regex removes a contiguous run of `(...)`/`[...]`
groups from the *start* of the name (`^(?:\s*(?:\([^)]*\)|\[[^\]]*\]))+\s*`). Pure removal, no
content classification — real-world leading tags are group/publisher noise, never a number marker.

**2. Trailing tag strip with harvesting** — walk contiguous trailing `(...)`/`[...]` groups
right-to-left (as today), but for each group, classify its *content* against the marker shapes
(volume/chapter/tome/book/part/issue/`#`) case-insensitively, regardless of bracket vs. paren. If it
matches, remember it as a **harvested candidate** (keeping the highest-precedence one if more than
one trailing group carries a marker); either way, the group is still removed from the name. This
replaces the fragile "don't touch this one, so a *later* pass can catch it" lookahead design — the
harvesting happens directly in the same pass that would otherwise destroy the data.

**3. Two-tier bare-pattern scan** over what's left:
   - **Tier 1 (chapter/issue family, tried first):** `v\d+ #N` → Issue (the Western
     volume-year-prefix case, unchanged) · chapter range (`c/ch N-M`) → Chapter · `issue N` → Issue ·
     `no.`/`number N` → Issue · `#N` → Issue · unified `c`/`ch`/`chapter N` → Chapter · `episode`/
     `ep. N` → Chapter · `SxxExx` → Chapter (using the E-value) · bare numeric range (`N-M`) → Issue
     · mid-string `N - <title>` → Issue (title text discarded, not folded into series).
   - **Tier 2 (volume family, tried only if Tier 1 found nothing):** unified `v`/`vol`/`volume N` →
     Volume · unified `t`/`tome N` → Tome · `book N` → Book · `part N` → Part.
   - **Tier 3 (loosest fallback, unchanged from today):** volume anywhere mid-string, then a bare
     trailing digit run → Issue.

   The `c(?:h(?:apter)?)?` / `v(?:ol(?:ume)?)?` / `t(?:ome)?` fragments are shared regex building
   blocks so `c01`, `ch01`, `Ch. 01`, and `Chapter 1` are one pattern, not four.

**4. Precedence + cleanup.** If Tier 1 matched, additionally strip any now-dangling Tier-2-shaped
   text left in the remaining name (handles `One Piece v100 c1005` → Tier 1 finds `c1005` as
   Chapter 1005, then a cleanup pass removes the orphaned `" v100"` so the series is clean `One
   Piece`, not `One Piece v100`). If Tier 1 found nothing but step 2 harvested a chapter/issue-kind
   candidate from a tag group, that wins outright (Tier 2 is skipped). Otherwise Tier 2 / harvested
   volume-kind / Tier 3 apply in that order — this exactly preserves today's `VOLUME_IN_PARENS` and
   `VOLUME_MID_STRING` fallback behavior for volume-only filenames.

This gives one explainable rule for the dual-marker case — **chapter/issue always wins over
volume/tome/book/part when both are present** — rather than the current accidental "whichever regex
happens to be in the list first" outcome. It matches observed real-world convention: in the extremely
common `c1094 (v106)` scanlation shape, the volume is auxiliary context and the chapter is the
authoritative number.

### `NumberKind` reuse, not extension

`episode`/`ep.`/`SxxExx` map onto the existing `NumberKind.Chapter` — no new enum value. This is a
judgment call (episodic webtoon numbering is conceptually closer to "chapter" than "issue" for later
matching purposes) flagged in [Open questions](#open-questions) rather than assumed silently.

## Tasks

Layer 2 only (pure data/scan logic, no deps/DI/UI touched). `.\gradlew.bat assembleDebug` after each.

1. `data/scan/ComicNameParser.kt`: add `LEADING_TAGS`, rewrite `TRAILING_TAGS` → the harvesting
   trailing-group walk, replace `NUMBER_PATTERNS` with the Tier 1 / Tier 2 list, add the Tier-1→Tier-2
   cleanup strip, keep `VOLUME_MID_STRING` and the bare-digit catch-all as Tier 3 exactly as today.
2. Delete now-dead `VOLUME_IN_PARENS` / `CHAPTER_RANGE_SUFFIX` standalone regexes once their
   behavior is subsumed by steps 2–4 above (`CHAPTER_RANGE_SUFFIX` in particular was already
   unreachable for the range case it looks like it targets — confirm nothing else relies on it before
   deleting).
3. `app/src/test/java/com/jpishimwe/yatta/data/scan/ComicNameParserTest.kt`: replace the 3-case file
   with the full corpus table above as parameterized/individual `@Test`s, grouped by family
   (volume / chapter / issue / tome / dual-marker / ranges / mid-title / tag-stripping / no-number),
   plus the 3 currently-passing cases kept as regression guards.

## Open questions

- **Dot-style scene naming** (`Series.Name.v01.Digital-Group.cbz`) — worth a dedicated pass later if
  it shows up in real libraries; deliberately excluded here since a safe dot→space normalization
  needs to coexist with decimal chapter numbers and abbreviation dots.

### Decided (confirmed, no longer open)

- **Dual-marker precedence: chapter/issue always wins over volume, single number slot.** No
  `ParsedComicName`/`ComicEntity`/`VolumeMatcher` change. Matches the real-world `c1094 (v106)`
  scanlation convention; the volume half of a `v100 c1005`-style name is discarded, same as today.
  Dual storage (both numbers retrievable) stays a separate, larger future initiative if it turns out
  to be needed — not scoped here. [[chapter-aware-matching-plan]]
- **Episode/`Ep.`/`SxxExx` → `NumberKind.Chapter`, no new enum value.** Webtoon episode numbers
  route through `VolumeMatcher`'s chapter-index lookup, consistent with how providers usually index
  webtoons.

## Verification

- `.\gradlew.bat ktlintCheck assembleDebug test` clean.
- Every row in the filename-convention corpus table becomes a passing unit test with the stated
  target `series`/`number`/`numberKind`/`year`.
- Regression: the 3 existing `ComicNameParserTest` cases (`Naruto v01 (2003)...`, `Absolute Batman
  011 (2025)...`, `Vinland Saga Tome 27 (2023)...`) still pass unchanged.
- Manual: rescan a real mixed library (Western + manga + BD naming) and spot-check that series
  grouping in the library grid didn't fragment (e.g. `One Piece c1094 (v106) [Group].cbz` and `One
  Piece c1093 (v106) [Group].cbz` still fold into one `One Piece` series, not two).
