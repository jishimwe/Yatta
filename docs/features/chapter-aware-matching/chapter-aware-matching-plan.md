---
type: plan
feature: chapter-aware-matching
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/chapter-aware-matching
---

# Chapter-Aware Matching — Plan

> ✅ **Implemented (2026-07-24, `494487a`)** — landed as a combined commit with matching-v2 and the
> settings surface, which had become mutually entangled. No separate design doc; the routing
> decisions are recorded in this plan. On-device verification is outstanding.

## Context

[[metadata-matching-v2-plan]] shipped the parse side of the fix: `ComicNameParser` classifies a
filename's number as `NumberKind` (Volume / Issue / Chapter / Tome / Book / Part / Unknown), and
Room **v5** persists it — `comics.number_kind` (`ComicEntity.kt:44`) flows through
`LibraryRepository.toDomain()` (`LibraryRepository.kt:348`) into `Comic.numberKind`
(`Comic.kt:15`). That data is already in memory at match time.

But **`VolumeMatcher` ignores it.** It treats every local number as a *volume key*:
`volumesByKey[issue.toInt().toString()]` (`VolumeMatcher.kt:56`). MangaDex's
`/manga/{id}/aggregate` is a `volume → chapters` tree whose top-level keys are volume numbers, so
a library filed by **chapter** (most manga) cannot match by construction — `One Piece 1050.cbz`
looks up volume "1050", which does not exist. The nested chapter numbers that *would* answer
"which volume contains chapter 1050?" are parsed in `AggregateVolumeDto.chapters`
(`MangaDexAggregateDto.kt:31`) and then **discarded** — `SeriesAggregate` keeps only
`chapterCount` (`SeriesAggregate.kt:19`).

This pass closes both gaps, exactly the two fixes scoped by the request:

1. **Plumb `NumberKind`** into `VolumeMatcher` so it routes volume-numbers to the volume tree and
   chapter-numbers to a chapter lookup.
2. **Keep the chapter index** in `SeriesAggregate` so a chapter-numbered comic can find its
   containing volume.

It is the deeper version of metadata-matching-v2's deliberately-gated **Pillar E** ("volume-match
hardening"), which only shipped the decimal-key fold + count-sanity signal.

## Scope

**Included:**
- `AggregateVolume` carries its chapter-number keys (additive; the provider already parses them).
- `VolumeMatcher` routes by `Comic.numberKind` and builds a chapter → volume index; chapter- and
  bare-number files now match their containing volume.
- The write path stops conflating Number and Volume: a chapter file writes `Volume` = containing
  volume while **keeping its chapter number as `Number`** (today the applier overwrites `Number`
  with the matched volume — correct for volume files, corrupting for chapter files).
- Unit tests for every changed pure unit; existing locked-in behavior preserved.

**Excluded:**
- **No schema change / migration.** `number_kind` already exists (v5); `SeriesAggregate` is a
  live-fetched in-memory model, never persisted.
- **No new provider, no `Medium`-based routing.** The overloaded `Issue` kind is handled with a
  volume-first-then-chapter fallback, not by consulting `MediumDetector` (flagged as a future
  refinement).
- **No UI redesign.** The review sheet already renders `matchedVolume`; "Ch. N → Vol. V" affordance
  is an optional nicety, not required.
- **No auto-apply.** Still preselect-and-confirm through the existing review flow.

## Approach

Pure, unit-testable core first; the ViewModel wires it in last (matches [[process]] layering). Note
the matcher's **public signature does not change** — `match(comics, aggregate)` already receives
`Comic`, which already carries `numberKind`.

### 1. Keep the chapter index — `SeriesAggregate` (`model/SeriesAggregate.kt`)

```kotlin
data class AggregateVolume(
    val volume: String,
    val chapterCount: Int,
    val chapterNumbers: List<String> = emptyList(), // raw provider chapter keys: ["1","2","10.5"]
)
```

Additive default → existing constructors (`AggregateVolume("1", chapterCount = 8)` in
`VolumeMatcherTest`) still compile. `MangaDexProvider.aggregate` (`MangaDexProvider.kt:52`)
populates it from `v.chapters.keys.toList()`. When the provider returned only a `count` with no
`chapters` map (the empty-map case), `chapterNumbers` is empty → no chapter-level match for that
volume, which is honest (we can't index what we weren't given).

### 2. Route by `NumberKind` — `VolumeMatcher` (`data/metadata/match/VolumeMatcher.kt`)

Build a chapter index alongside the existing volume maps:

```kotlin
// Exclude "none": a chapter known only in the volume-less bucket tells us no volume.
// Sort ascending + putIfAbsent so a real, lower volume wins a duplicated chapter number
// (group/language fragmentation can list the same chapter under several volumes).
val chapterToVolume: Map<Float, AggregateVolume> = buildMap {
    aggregate.volumes
        .filter { it.volume != "none" }
        .sortedBy { it.volume.toFloatOrNull() ?: Float.MAX_VALUE }
        .forEach { v -> v.chapterNumbers.forEach { k -> k.toFloatOrNull()?.let { putIfAbsent(it, v) } } }
}
```

Routing per comic (volume-key lookup stays whole-number-only; chapter lookup allows fractional
keys like 10.5):

| `numberKind` | Strategy |
|---|---|
| `Volume`, `Tome`, `Book` | volume-key only |
| `Chapter` | chapter-index only |
| `Issue`, `Part`, `Unknown`, `null` | volume-key **then** chapter-index fallback |

Rationale for the fallback row: `ComicNameParser` labels a bare trailing number `Issue`
(`ComicNameParser.kt:107`), so `One Piece 1050.cbz` parses as `Issue 1050`. Volume-first preserves
every current match (a `null`-kind comic still resolves against volume keys — this is what keeps
all existing `VolumeMatcherTest` cases green), and the chapter fallback recovers the bare-chapter
case that volume-key matching drops today.

`MatchEntry` gains one field so the write path can tell a volume file from a chapter file:

```kotlin
data class MatchEntry(
    ...,
    val matchedByChapter: Boolean = false, // match came from the chapter index; issueNumber is a chapter
)
```

Default `false` keeps existing constructors and the manual-remap path (`RemapVolume`) unchanged —
a manual volume pick stays a volume assignment.

### 3. Stop conflating Number and Volume — write path

`MetadataApplier` currently sets **both** `issueNumber` and `volume` to the matched volume
(`MetadataApplier.kt:41-46`). Correct for a volume file; wrong for a chapter file, whose `Number`
must remain the chapter number.

- `MetadataWriteItem` (`MetadataWritePlan.kt:22`) gains `val chapterNumber: Float? = null` — set
  (from the local `issueNumber`) only when `matchedByChapter`.
- `MetadataApplier` writes `Number` from `chapterNumber` when present, else the volume (today's
  behavior):

```kotlin
val number = if (includeVolumeFields) (item.chapterNumber ?: volume?.toFloat()) else null
...
issueNumber = if (volumeLocked) existing?.issueNumber else number ?: existing?.issueNumber,
volume      = if (volumeLocked) existing?.volume      else volume ?: existing?.volume,
count       = if (volumeLocked) existing?.count       else (if (includeVolumeFields) item.chapterCount else null) ?: existing?.count,
```

Backward compatible: every existing `MetadataApplierTest` item leaves `chapterNumber` null, so
`number = volume?.toFloat()` — unchanged. `applySeriesOnly` and per-field `Volume` locks still gate
exactly as before.

### 4. Wire it in — `MetadataMatchViewModel`

`selectResult` (`MetadataMatchViewModel.kt:140`) already calls `VolumeMatcher.match(comics, aggregate)`
with `Comic`s that carry `numberKind` — **no call-site change**. Only the two places that build a
`MetadataWriteItem` (`openDiff` line 221, `confirmWriteBack` line 248) add:

```kotlin
chapterNumber = reviewEntry.entry.matchedByChapter.takeIf { it }?.let { reviewEntry.entry.issueNumber },
```

## Tasks

Grouped by [[process]] build layers. `.\gradlew.bat assembleDebug` after each layer.

**Layer 2 — models / pure logic / data:**
1. `model/SeriesAggregate.kt`: `AggregateVolume.chapterNumbers` (additive).
2. `data/metadata/remote/MangaDexProvider.kt`: populate `chapterNumbers` from `v.chapters.keys`.
3. `data/metadata/match/VolumeMatcher.kt`: chapter index, `NumberKind` routing, `MatchEntry.matchedByChapter`.
4. `data/metadata/write/MetadataWritePlan.kt`: `MetadataWriteItem.chapterNumber` (additive; note it
   serializes into the plan JSON — kotlinx additive default is safe).
5. `data/metadata/write/MetadataApplier.kt`: write `Number` from `chapterNumber` when present.

**Layer 3 — ViewModel:**
6. `ui/metadata/MetadataMatchViewModel.kt`: set `chapterNumber` on the two `MetadataWriteItem` builds.

**Layer 5 — tests:**
7. `VolumeMatcherTest`: give the `comic()` helper a `numberKind` param (default `null`); add
   populated-`chapterNumbers` fixtures and cases:
   - `Chapter`-kind comic → matches its containing volume; `chapterCount` = that volume's count.
   - `Issue`/bare number that is not a volume key but is a chapter → volume miss, chapter hit,
     `matchedByChapter == true`.
   - `Volume`-kind comic whose number also exists as a chapter key → **only** the volume tree is
     consulted (no cross-match).
   - Fractional `Chapter` (10.5) present in the index → matched.
   - Chapter present only in the `"none"` bucket → unmatched.
   - Duplicate chapter number across two volumes → lower real volume wins.
   - **All nine existing cases stay green** (they use `null` numberKind + empty `chapterNumbers`).
8. `MetadataApplierTest`: add `chapterNumber`-set cases — `Volume` = matchedVolume while `Number` =
   chapterNumber (not the volume); `applySeriesOnly` still omits volume fields; a `Volume` lock
   still shields all three.
9. `MangaDexProviderTest`: extend the two aggregate tests (lines 153, 170) to assert
   `chapterNumbers` is populated / empty as expected.

## Dependencies

None — no new libraries, no schema change.

## Open questions

- **`Issue`-kind ambiguity (accepted).** A low bare number that is *both* a valid volume and a valid
  chapter (e.g. `5`) resolves volume-first. This preserves today's behavior and is the safer default;
  the escape hatch is the existing manual `RemapVolume`. A `Medium`-aware route (`MediumDetector`
  already exists) could disambiguate later — deliberately out of scope here.
- **Count-sanity for chapter libraries (optional add-on).** `isCountSane` compares local *whole
  volumes* to provider volume count (`VolumeMatcher.kt:80-85`); a chapter-filed series (1050 local
  "volumes" vs ~11 provider volumes) will always read as insane. Cheap refinement: when the series'
  dominant `numberKind` is `Chapter`, compare against the summed provider chapter count instead.
  Informational only (never changes what's written) — bundle it here or defer.
- **`RemapVolume` chapter count.** Manual remap sets `chapterCount = null` today
  (`MetadataMatchViewModel.kt:90`); we could backfill it from the picked volume. Unchanged this pass.

## Verification

- `.\gradlew.bat ktlintCheck assembleDebug test` clean after each layer.
- On device (real library), a **chapter-filed** manga (e.g. files like `… 1050`, `… Chapter 1050`):
  - fetch → review now shows those comics matched to their containing volume instead of all unmatched;
  - confirm write-back → reopen `ComicInfo.xml`: `Volume` is the containing volume, `Number` is
    still the **chapter** number, `Count` is the volume's chapter count.
- A **volume-filed** series (e.g. `Naruto v01`) is byte-for-byte unchanged from today (`Volume` ==
  `Number` == the volume; regression guard).
- The Claymore/licensed-stripped case still matches only what the provider actually has (the
  `VolumeMatcherTest` invariant is untouched).
