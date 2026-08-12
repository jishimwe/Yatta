---
type: plan
feature: metadata-matching-v2
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/metadata-matching-v2
---

# Metadata Matching v2 — Plan

> ✅ **Implemented (2026-07-24, `494487a`)** — landed as a combined commit with chapter-aware matching
> and the settings surface, which had become mutually entangled. No separate design doc; the matching
> decisions are recorded in this plan. On-device verification is outstanding.

## Context

The metadata-fetch feature ([[metadata-fetch-design]]) shipped a working MangaDex search →
match-review → write-back pipeline, and [[polish-08-title-standardisation-plan]] shipped a first-cut
display-name formatter. On-device use keeps hitting the edges of both. This pass tackles two related
fronts under one plan — **finding the right series (provider matching)** and **rendering the right
name (local naming/normalization)** — because they share the same normalization core.

### Provider-matching weaknesses

1. **Finding the right series is manual eyeballing.** `MetadataMatchViewModel.runSearch` shows
   MangaDex's own relevance order untouched (`MangaDexApi.search`, `order[relevance]=desc`,
   `limit=10`). The app never compares your local name against the candidates, so when the true match
   isn't #1 you scan the list yourself. There is no confidence signal at all.

2. **The app throws away every title but one.** `MangaDexProvider.bestDisplayTitle()` collapses
   MangaDex's `title` map + `altTitles` list into a single English-preferred string in
   `SeriesMetadata.title`. The native (`ja`), romaji (`ja-ro`), and other-language titles — all in
   the DTO — are discarded, so a folder named `Shingeki no Kyojin` can never be scored against the
   `Attack on Titan` result, and the user can never *display or write* the romaji/native title.

### Naming / normalization weaknesses

3. **Grouping key is naïve.** `LibraryRepository.upsertSeries` derives
   `name_key = name.trim().lowercase()` (`LibraryRepository.kt:148`). No diacritic, punctuation,
   whitespace, or full-width folding — so `JoJo's` vs `JoJos`, `Ōkami` vs `Okami`, and
   trailing-punctuation variants split one series into duplicate rows. The search query
   (`SeriesQueryNormalizer`) is likewise English-regex only, no diacritic/romaji folding.

4. **Display names aren't standardized to a convention.** `FilenameParser.parse` cleanly separates
   `(seriesName, issueNumber)` but **collapses the unit to a bare number** and drops the year,
   edition, and release group. So `ComicDisplayName.label` can only ever emit `Series — Vol. NN`; it
   can't tell a manga volume from a Western issue from a BD tome, and it can't render the medium's
   real convention. The user wants messy release names normalized to canonical, medium-appropriate
   forms:
   - `Naruto v01 (2003) (Digital) (AnHeroGold-Empire)` → **`Naruto Vol. 1`** (manga volume: unit
     word, natural number, year dropped)
   - `Absolute Batman 011 (2025) (Digital) (Shan-Empire)` → **`Absolute Batman Vol. 011 (2025)`**
     (Western issue: zero-padded, year kept)
   This is [[polish-08-title-standardisation-plan]]'s explicitly-deferred "Phase 2" (unit preservation +
   a column) grown into a full medium-aware formatter, and it is the "name translation/normalization"
   the user is asking for on the *local* side.

### Confirmed shaping decisions

- **Title language becomes a user setting** in the in-flight `AppSettings`, defaulting to today's
  English-else-romaji behavior (Romaji and Native the other choices).
- **Matching gains client-side candidate scoring that preselects the best result**, but the user
  still confirms each series (no whole-library auto-apply this pass).

## Scope

Organized into five pillars; A–C are the provider/normalization core, D is the local-naming work, E
is a small gated stretch.

**Included:**
- **Pillar A — Provider matching:** a `TitleSet` model preserving all provider titles; a pure
  `MatchScorer` ranking candidates by similarity of the local name against **all** of a candidate's
  titles; `MetadataMatchViewModel` sorts + preselects the top with a confidence badge.
- **Pillar B — Title language:** a `TitleLanguage` app-setting (English default / Romaji / Native) +
  a Settings control; `SeriesMetadata` and `MetadataApplier` resolve the display/written title
  through it.
- **Pillar C — Grouping normalization:** a shared pure `TextNormalizer` (diacritic/width/case/
  punctuation fold) driving both the grouping key and the match query, plus a one-time series
  **renormalize + merge** so existing libraries adopt it without spawning duplicate rows.
- **Pillar D — Canonical local naming:** a structured `ComicNameParser` (series, number, **number
  kind**, year, edition, release group), persisted via a Room migration; a `Medium` detector
  (manga / comic / BD); and a pure `ComicNameFormatter` that renders each medium's canonical form.
  Non-destructive — display only (plus an optional `<Title>` write-back), never on-disk renaming.
- **Pillar E — Volume-match hardening** (small, gated last): decimal-key folding + a count-sanity
  signal in the review header.
- Unit tests for every pure piece; a migration/renormalize test; an on-device verification checklist.

**Excluded:**
- **On-disk file renaming.** Yatta "respects your files"; canonicalization is display-only (and,
  optionally, a `ComicInfo.xml` `<Title>`/`<Series>` write through the *existing* reviewed write-back
  flow). Renaming files on disk is out of scope this pass.
- **Comic Vine / any second provider** — still designed-for behind `MetadataProvider`, not built.
- **Whole-library auto-apply / "match everything"** — user chose preselect-and-confirm; batch
  auto-accept is deferred.
- **Actual machine translation.** We choose among the localized titles the provider already supplies
  and re-format the local name; no transliteration engine, no translation API, no OCR.
- **Cover embedding**, folder/PDF/CBR/CB7/CBT write-back — unchanged from [[metadata-fetch-design]].

## Approach

Each pillar is a pure, unit-testable unit the ViewModel/UI wires in last — matching the
incremental-build layering. `TextNormalizer` (§C) is the shared core A, C, and D all lean on.

### Pillar A — Preserve all titles + score candidates

**A1. `TitleSet` (the enabler).** New `model/TitleSet.kt`:

```
data class LocalizedTitle(val lang: String, val value: String)
data class TitleSet(val canonical: String, val all: List<LocalizedTitle>) {
    val english: String?; val romaji: String?; val native: String?
    fun preferred(language: TitleLanguage, originalLanguage: String?): String  // fallback chain
}
```

`MangaDexProvider.toDomain()` builds it from `attributes.title` + every `attributes.altTitles` entry;
`bestDisplayTitle()` is replaced by `titles.preferred(...)`. `SeriesMetadata` **gains
`titles: TitleSet` and `originalLanguage: String?`** (additive defaults) and keeps `title: String` as
the resolved display — so old `series.fetched_json` blobs still deserialize (kotlinx additive +
`ignoreUnknownKeys`). This is first because both the scorer and the title-language setting depend on
it.

**A2. `MatchScorer` + preselect.** New `data/metadata/match/MatchScorer.kt`, pure, no dependency
(in-house token-set Dice ⊕ Jaro-Winkler, ~40 lines — a fuzzy-string lib for this is not worth an
AGP-9 compat check). A candidate's score = **max** similarity of the folded local query against each
folded title in `TitleSet.all` — this is what lets a romaji folder score 1.0 against the English
result via that result's own `ja-ro` title. `MetadataMatchViewModel.runSearch` sorts by score, wraps
each result as a `ScoredResult` (High/Medium/Low bucket), and sets `preselectedId` when the top
clears a High threshold **and** beats the runner-up by a margin (no confident auto-pick on ambiguity).
`MetadataMatchUiState.Search` carries `List<ScoredResult>` + `preselectedId`; the search cards show a
confidence badge + "Best match" chip and highlight the preselection. Selection stays an explicit tap.

### Pillar B — Title-language preference

`model/AppSettings.kt` gains `titleLanguage: TitleLanguage = English`; new enum
`TitleLanguage { English, Romaji, Native }`. `AppSettingsStore` gains a
`stringPreferencesKey("title_language")` (same pattern as `defaultReadingDirection`); the `ui/settings/`
screen gets a control. The ViewModel injects `AppSettingsStore`, resolves titles via
`titles.preferred(setting, originalLanguage)` for display + scoring, and `MetadataApplier` writes the
resolved title as `<Series>`; `reconcileSeriesMetadata` renames Room's `series.name` to match. Ride-along:
prefer the matching-language `description` key when present, else English (today's behavior) — no new
guarantee.

### Pillar C — Shared normalization + regroup

**C1. `TextNormalizer`.** New `data/metadata/TextNormalizer.kt`, pure: `fold(s)` = NFKD-decompose →
strip combining marks (diacritics) → full-width→half-width → lowercase → `&`→`and` → collapse
non-alphanumeric runs to single spaces → trim. Grouping key becomes `TextNormalizer.fold(name)` (it
does **not** strip edition qualifiers — `Berserk` and `Berserk Deluxe Edition` are genuinely distinct
local series and must stay separate). Match query becomes
`TextNormalizer.fold(SeriesQueryNormalizer.normalize(name))`. One fold in one place means the dedupe
key and the scorer can never disagree about whether two strings are "the same."

**C2. One-time renormalize + merge (the sharp edge).** Changing `name_key`'s derivation means existing
rows carry old keys and the next scan would create duplicates. A `data/SeriesRenormalizer.kt`
recomputes the folded key for every series row, groups within-library collisions, **merges** them
(reusing the `ComicDao.reassignSeriesId` + delete-emptied-row machinery `reconcileSeriesMetadata`
already uses), and writes the new key. Runs **once**, guarded by an `AppSettingsStore` boolean
(`series_renormalized`), off-main, idempotent. Not a SQL migration: SQLite `lower()` is ASCII-only,
has no diacritic-fold, and "three rows collapse to one" isn't clean as sequential `UPDATE`s.

### Pillar D — Canonical, medium-aware local naming

**D1. Structured parse.** New `model/ParsedComicName.kt`:

```
enum class NumberKind { Volume, Issue, Chapter, Tome, Book, Part, Unknown }
data class ParsedComicName(
    val series: String, val number: Float?, val numberKind: NumberKind,
    val year: Int?, val edition: String?,   // release group parsed then discarded
)
```

New `data/scan/ComicNameParser.kt` extends `FilenameParser`'s existing regex vocabulary to also
capture the **unit word** (`v`/`Vol`→Volume, `Tome`→Tome, `c`/`ch`/`Chapter`→Chapter, `Book`, `Part`,
bare-trailing-number→Issue), the trailing `(YYYY)` year, and the edition (reuse `EditionDetector`).
`FilenameParser.parse` stays as a thin adapter (`ParsedComicName → (series, number)`) so scan grouping
is byte-for-byte unchanged.

**D2. Persist.** Room migration **v4 → v5** adds `number_kind`, `year`, `edition` columns to `comic`;
the scan populates them via `ComicNameParser`. This completes polish-08's deferred Phase-2 column. The
`Comic` model + `comicFacts` carry them through. (`name_key` renormalization from C2 is a *data*
reconcile, not part of this schema migration.)

**D3. Medium detection.** New `model/Medium.kt` (`Manga`, `Comic`, `BD`, `Unknown`) + `MediumDetector`:
- matched series → `SeriesMetadata.originalLanguage` (added in A1): `ja`→Manga, `fr`/`nl`→BD,
  else→Comic; reading direction corroborates;
- unmatched → filename cues: `NumberKind.Tome`→BD; `Volume` + RTL/low-number + no year→Manga;
  zero-padded 3-digit `Issue` + `(YYYY)`→Comic;
- fallback `Unknown` → treated as Comic. (A per-series persisted override is a possible stretch, not in
  this pass — derive-first keeps the migration bounded.)

**D4. Formatter.** New `model/ComicNameFormatter.kt`, pure: `canonical(parsed, medium): String`,
rendering each medium's convention (proposed defaults, matching the user's two examples + community
naming standards — see Open questions for the tunable knobs):

| Medium | Volume / collected | Single issue | Chapter |
|---|---|---|---|
| **Manga** (JP) | `{Series} Vol. {n≥2}` | — | `{Series} Ch. {n≥3}` |
| **Comic** (Western) | `{Series} Vol. {n≥2} ({year})` | `{Series} #{n≥3} ({year})` | — |
| **BD** (Franco-Belgian) | `{Series} Tome {n≥2}` | — | — |

`{n≥k}` = zero-padded to a **minimum** of _k_ digits, expanding naturally for larger numbers — a
108-volume manga reads `Vol. 108`, never a fixed-width `Vol. 108`-vs-`Vol. 001` mismatch, and a common
sub-100 series is never over-padded to `Vol. 001`. Padding is purely cosmetic here (Yatta sorts on the
numeric `issueNumber`, so `padStart` never affects ordering). Year in parens only when known and the
medium keeps it. Western **single issues use the `#` convention** (`#011`), Western **collected volumes**
and manga/BD use their unit word. `ComicDisplayName.label` delegates to this (superseding polish-08's
inline logic); `ComicFacts.volumeNumberText` follows.

**D5. Apply (non-destructive).** The canonical name is a *display* transform everywhere a volume/issue
label renders (library grid, series detail, hero, sheets). Optionally — as a reviewed action inside the
existing metadata write-back — the canonical string can be written to `ComicInfo.xml` `<Title>`; on-disk
file renaming stays out (see Excluded).

### Pillar E — Volume-match hardening (gated last, independent)

Fold provider volume keys through `toFloatOrNull()` so `"1.0"` == `"1"`; expose a per-plan count-sanity
signal (local whole-number volumes contiguous `1..N` vs provider's non-`none` volume count) surfaced in
the review header — informational, doesn't change what's written. `EditionDetector`'s omnibus →
series-only default is unchanged. If this slips, A–D still ship a complete improvement.

## Tasks

Grouped by the [[process]] build layers. `assembleDebug` after each layer.

**Layer 2 — models, pure logic, data:**
1. `model/TitleLanguage.kt`, `model/TitleSet.kt`, `model/Medium.kt`, `model/ParsedComicName.kt`.
2. `data/metadata/TextNormalizer.kt` (`fold`) — pure.
3. `SeriesMetadata` gains `titles`, `originalLanguage` (additive); `title` = resolved display.
4. `MangaDexProvider`: build `TitleSet`; carry `originalLanguage`; drop `bestDisplayTitle`. Update
   `MangaDexProviderTest`.
5. `data/metadata/match/MatchScorer.kt` (token-set ⊕ Jaro-Winkler, max-over-titles, confidence).
6. `LibraryRepository.upsertSeries`: `name_key = TextNormalizer.fold(name)`; `data/SeriesRenormalizer.kt`
   + run-once flag.
7. `data/scan/ComicNameParser.kt` + `FilenameParser` adapter; `model/ComicNameFormatter.kt`;
   `model/MediumDetector.kt`.
8. Room **v4 → v5** migration (`comic.number_kind`, `year`, `edition`) + `ComicEntity`/`Comic`/DAO/scan
   population; bump `YattaDatabase`, register migration, export schema `5.json`.
9. `AppSettings` + `AppSettingsStore`: `titleLanguage` + `series_renormalized`.
10. `MetadataApplier`: write the preference-resolved `<Series>`; optional canonical `<Title>`.
11. (Pillar E) `VolumeMatcher` decimal-key fold + count-sanity on `MatchPlan`.

**Layer 3 — ViewModel:**
12. `MetadataMatchViewModel`: inject `AppSettingsStore`; resolve titles; run `MatchScorer`; sort +
    preselect; extend `MetadataMatchUiState.Search`. Update `MetadataMatchViewModelTest`.
13. Wire `SeriesRenormalizer` to run once at startup, off-main.

**Layer 4 — UI:**
14. `MetadataSearchResultCard` / `MetadataMatchSheetContent`: confidence badge, "Best match" chip,
    preselect highlight. New `strings.xml` resources (no hardcoded text).
15. `TitleLanguage` control in `ui/settings/`.
16. Repoint `ComicDisplayName`/`ComicFacts` consumers (`SeriesDetailGrid`, `HeroCarousel`, comic/series
    sheets) at the medium-aware formatter; review header surfaces the Pillar-E count signal.

**Layer 5 — tests:** `TextNormalizerTest`, `TitleSetTest`, `MatchScorerTest` (romaji→english,
diacritics, punctuation, subtitle, word-order, near-miss ranking), `ComicNameParserTest` +
`ComicNameFormatterTest` (the two worked examples + Tome/Chapter/fractional), `MediumDetectorTest`,
`SeriesRenormalizer` merge test (instrumented, real DB) + `MigrationTest` v4→v5, `AppSettingsStoreTest`,
updated `MangaDexProviderTest` / `MetadataMatchViewModelTest` / `ComicDisplayNameTest`.

## Dependencies

None. `MatchScorer` is in-house; all normalization uses the JDK (`java.text.Normalizer`) and existing
libraries.

## Open questions

- **Canonical templates (Pillar D) — resolved.** (a) **Western issue prefix**: use the scene
  convention `#NNN` for single issues (`Absolute Batman #011 (2025)`); `Vol.` is reserved for collected
  volumes. (b) **Padding**: minimum-width per medium (manga/BD ≥2, issues/chapters ≥3), overflowing
  naturally — no fixed `XXX`, since numeric sort makes padding cosmetic and fixed-width would either
  over-pad the common sub-100 case or misalign the rare >99-volume series.
- **Medium detection confidence when unmatched.** Filename-only detection (no fetch) is heuristic;
  worst case it renders a Western issue as a manga volume. Acceptable because it's display-only and a
  fetch corrects it — but a per-series medium override is the escape hatch if the heuristic annoys in
  practice (flagged as a stretch, not built this pass).
- **Preselect threshold values** — want one on-device tuning pass (default High ≥ ~0.85, margin ≥
  ~0.15), kept as named constants.
- **Renormalize-merge conflicts** — if two merging rows both carry a *different* `mangadex_id`, keep
  the survivor with more comics and log; decide the exact rule during implementation.

## Verification

- `.\gradlew.bat ktlintCheck assembleDebug test` clean after each layer; schema `5.json` exported.
- Manual (on device, real library):
  - `Naruto v01 (…)` renders **`Naruto Vol. 01`**; `Absolute Batman 011 (2025) (…)` renders
    **`Absolute Batman #011 (2025)`**; a `Tome`-named BD renders `… Tome 01`.
  - A romaji-named folder (`Shingeki no Kyojin`) surfaces the correct English series preselected as
    "Best match"; a close runner-up prevents preselect (still confirm every match).
  - A diacritic/punctuation-variant folder no longer produces a duplicate series row after update
    (renormalize merged it).
  - Switching title-language English → Romaji → Native changes the title written on the next
    write-back (verify in the reopened `ComicInfo.xml` and the grid).
  - Existing matched series (pre-update `fetched_json`) still load; reset-to-fetched still works.
