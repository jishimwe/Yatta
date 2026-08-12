---
type: plan
feature: polish-08-title-standardisation
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-08-title-standardisation
  - polish-backlog
---

# Polish 08 — Title Standardisation - Plan

> Polish backlog item (§12 → Content & copy): normalise displayed names to a clean
> `Series name — Vol. NN` (or `Tome NN` / `Chapter NNNN`) form rather than the raw
> filename-derived string.

## Context

Volume labels are assembled ad-hoc at three call sites, all using the same fallback chain:
`comic.title ?: <volume from issueNumber> ?: <unknown>`:
- `SeriesDetailScreenContent` `CoverCard` branch (`:173-176`);
- `SeriesDetailScreenContent` `ConvertibleCoverCard` (`:391-393`);
- `HeroCarousel.HeroTextBlock` (`:278-283`, `comic.title ?: comic.seriesName ?: fallback`).

`comic.title` comes from `ComicInfo.xml` `<Title>` when present, else the scan leaves it null and the
UI falls back to `series_volume_format` with `issueNumber.toInt()`. `FilenameParser.parse`
(`data/scan/FilenameParser.kt`) already cleanly separates `(seriesName, issueNumber)` from noisy
filenames (it understands `vNN`, `Vol.`, `Tome`, `Chapter`, `#NN`, `ch.NN`, bare numbers) — but it
**collapses the unit to a numeric `issueNumber`**, so whether a file said "Tome 27" or "Vol 27" is
not preserved.

The result is inconsistent display: some volumes show a raw `<Title>` that re-states the series and
volume; others show "Vol. 5"; padding and the unit word vary.

## Scope

**Included (Phase 1, no migration):**
- One shared display-label formatter used by all three call sites.
- A clean `Series — Vol. NN` form (zero-padded) when there's no meaningful distinct title;
  `<Title>` used only when it adds information beyond the series/volume restatement.

**Optional (Phase 2, needs a column + migration):**
- Preserve the **unit** (Vol. / Tome / Chapter) so the label reads `Tome 27` / `Chapter 0001` as the
  file intended.

**Excluded:**
- Re-parsing or re-scanning the library (operate on stored `title` / `seriesName` / `issueNumber`).
- Editing `ComicInfo.xml` (that's the Phase 5d metadata editor).

## Approach

**Phase 1 — formatter (recommended now).** Add a pure `ComicDisplayName.label(comic, seriesName)`:
- if `comic.title` is present **and** not merely a series/volume restatement → use it;
- else → `"$seriesName — Vol. ${issueNumber, zero-padded to 2}"` (drop trailing `.0` for whole
  numbers; keep `.5` etc.);
- else (no series/number) → the cleaned name.
Centralise the three ad-hoc expressions on this one function. Pure Kotlin → unit-tested against the
`FilenameParserTest` corpus shapes.

**Phase 2 — unit preservation (optional, flagged).** To render `Tome`/`Chapter` rather than always
`Vol.`, the unit must be persisted: extend `FilenameParser.parse` to also return the matched unit,
add an `issue_unit` column to `ComicEntity`, and have the formatter pick the word from it (default
`Vol.`). This needs an explicit Room `Migration` — **fold it into the next scheduled migration**
(the Phase 5c v1→v2 migration, per [[library-power-plan]] / [[phase5-remainder-plan]]) rather than
adding a standalone one. Until then, Phase 1 renders `Vol. NN` universally.

## Tasks

1. Add `ComicDisplayName.label(...)` (pure) + unit tests (title-present, title-restates-series,
   no-title-numbered, no-title-unnumbered, fractional issue).
2. Replace the title expressions in `SeriesDetailScreenContent` (both branches) and
   `HeroCarousel.HeroTextBlock` with the formatter.
3. Strings: a `Vol. %d` resource (format the zero-padding in Kotlin; Android plurals/format-strings
   don't do `%02d` cleanly) plus the em-dash join.
4. (Optional / deferred) Phase 2: `FilenameParser` returns the unit, `issue_unit` column folded into
   the Phase 5c migration, formatter honors it.
5. `assembleDebug`, `test`, `ktlintCheck`, manual.

## Open questions

- Whether to do Phase 2 now (preserve Tome/Chapter, needs a migration) or ship Phase 1's universal
  `Vol. NN` and defer the unit to the Phase 5c migration. Recommend Phase 1 now, Phase 2 folded into
  5c.
- Zero-pad width — pad to 2 (`Vol. 05`) as the default; chapters can read wider (`Chapter 0001`)
  once the unit is preserved.

## Verification

- `assembleDebug` succeeds; `test` passes incl. the new formatter tests.
- Manual: series-detail volume cards and the hero show consistent `Series — Vol. NN` labels with no
  redundant filename tails; a comic with a genuine distinct `<Title>` still shows it.
