---
type: plan
feature: spen-annotation
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/spen-annotation
---

> **Superseded by [[phase5-remainder-plan]]** — see its §1 for the drift audit against this doc.

# S Pen Annotation (optional): Plan

Stylus annotation, hover preview, and region-select zoom for the Tab S11 S Pen. This was the
**optional sub-milestone 5e** of Phase 5 in `docs/comic-reader-android-plan.md`; it is split out here
as an independent, **explicitly optional** feature. It can be skipped entirely without affecting the
v1 milestone and added as a 1.x update after ship — which also keeps its Room migration out of the
shipping schema until it's built.

Sibling Phase-5 features: [[archive-formats-plan]], [[page-filters-plan]], [[library-power-plan]],
[[reader-power-plan]].

> **Migration ordering.** This feature owns the **last** Phase-5 Room migration. [[metadata-fetch-plan]]
> shipped standalone and took `v1 → v2`; if [[library-power-plan]] (`v2 → v3`) and
> [[reader-power-plan]] (`v3 → v4`) have also shipped by the time this lands, it is `v4 → v5`. Assign
> the version in **ship order** — it is the next version above whatever has shipped. Keeping it
> isolated is the whole point: do not fold it into an earlier migration.

---

## Context

### What's already in place (leverage points)

- The reader page renders through telephoto's `ZoomableState`; an annotation overlay sits **above** it
  as a transparent `Canvas`, leaving zoom/pan intact.
- `CoverCard` (library grid) and `PageThumbnailItem` (`PageSelector`) are the hover-preview targets.
- The included Tab S11 S Pen has **no Bluetooth button** (per the product plan §1a) — no BLE button
  handling is in scope.

---

## Scope

**Included:**
- **Annotation overlay** (`AnnotationCanvas`): a transparent `Canvas` overlaid on each `ReaderPage`,
  visible in an "annotate" mode toggled from the reader chrome. `Modifier.pointerInput` filters to
  `PointerType.Stylus` (ink with pressure); non-stylus touches still pan/zoom (Compose pointer-type
  filtering handles the split). Strokes are normalized `Offset` points per stroke (resolution-independent).
- **`AnnotationEntity`**(id, comicHash, pageIndex, strokesJson TEXT, createdAt, updatedAt): Room entity
  added in this feature's **own** migration (see ordering note). `strokesJson` is a kotlinx.serialization
  JSON array of `{offsets:[{x,y,pressure}…], color, widthPx}` per stroke. `AnnotationRepository` for CRUD.
  A pencil badge on annotated pages in `PageSelector` thumbnails.
- **Hover preview**: `Modifier.pointerInput` detects `PointerType.Stylus` + `isHovered`. Over a
  `CoverCard`, a `Popup` shows the full-resolution cover + title; over a `PageSelector` thumbnail, the
  page. The popup follows the stylus with a small offset.
- **Region-select zoom**: long-press + stylus drag draws a selection rectangle; on release,
  `ZoomableState.animateTo(scale, offset)` centers + fills the region. Distinguished from an ink stroke
  by long-press duration; cancellable with a two-finger touch.

**Excluded:**
- **OCR / text recognition** on selected regions.
- **Annotation export to PDF**.
- **Bluetooth S Pen button** handling (the included pen has none).

---

## Architecture

Annotations sit above telephoto as a transparent `Canvas` with `fillMaxSize()` matching the page
bounds. In annotate mode `Modifier.pointerInput` filters to `PointerType.Stylus`; other pointer types
pass through to telephoto's zoomable modifier — simultaneous stylus inking and touch pan/zoom with no
mode conflict.

The stroke model is `List<AnnotationStroke>`, each stroke a `List<StrokePoint(x, y, pressure)>` in
page-normalized coordinates (0…1) so strokes are correct at any zoom or page size. Serialized to JSON
via kotlinx.serialization, stored in `AnnotationEntity.strokesJson`, loaded into an `AnnotationViewModel`
on comic open.

**Room migration**: `Migration(N, N+1)` adding `annotations(id, comic_hash, page_index, strokes_json,
created_at, updated_at)`, isolated so the feature stays skippable. `MigrationTestHelper` coverage;
never `fallbackToDestructiveMigration`.

---

## Tasks

Follows the [[process]] incremental-layer pattern.

**1 — Migration + model**
1. `AnnotationEntity`, `AnnotationDao`, `AnnotationRepository`; the isolated annotations migration;
   `@Serializable StrokePoint`, `AnnotationStroke`, `AnnotationPage`. `assembleDebug`.

**2 — Canvas + ViewModel**
2. `AnnotationViewModel` (`@HiltViewModel`): loads annotations into `Map<Int, List<AnnotationStroke>>`;
   exposes `currentPageStrokes`; handles `StartStroke` / `AddPoint` / `EndStroke` / `Undo` / `ClearPage`
   / `Save`; persists via `AnnotationRepository`. `assembleDebug`.
3. `AnnotationCanvas`: transparent overlay with `Modifier.pointerInput(STYLUS)`; draws committed strokes
   via `Canvas.drawPath` and the in-progress stroke in real time; "annotate mode" toggle (pencil icon)
   in the reader chrome. `assembleDebug`.

**3 — Hover preview + region-select zoom**
4. Hover preview in `CoverCard` + `PageThumbnailItem`: detect `PointerType.Stylus` + `isHovered`; show a
   `Popup` at `offset + (16.dp, -100.dp)` with the cover / page at 256 dp.
5. Region-select zoom: detect long-press + stylus drag (duration > 400 ms, no ink stroke started); draw
   a `drawRect` overlay; on `onDragEnd`, `zoomableState.animateTo(targetScale, targetOffset)`; cancel on
   second-finger touch. `assembleDebug`.
6. `ktlintCheck` + `test` clean. `AnnotationViewModel` unit tests (stroke CRUD, undo).

---

## Dependencies

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| kotlinx-serialization-json | `org.jetbrains.kotlinx:kotlinx-serialization-json` | **1.11.0** | Stroke JSON; shared with [[reader-power-plan]] — if that shipped first, it's already in the catalog |

The Kotlin serialization plugin (2.2.10) is also required; same note — shared with [[reader-power-plan]].

---

## Open questions

1. **v1 scope**: the product plan marks S Pen optional and deferred. Confirm whether this targets v1 or
   ships as a 1.x post-ship update. This determines whether the annotations migration is included before
   shipping (keeping it out keeps the shipping schema simpler).

---

## Verification

`ktlintCheck` + `test` clean at the feature boundary.

- **Unit**: `AnnotationViewModel` stroke CRUD + undo (Turbine/MockK); `StrokePoint` JSON round-trip; the
  annotations migration via `MigrationTestHelper`.
- **Manual (Tab S11 + S Pen)**: draw on a page → stroke appears; reopen → persists; undo → removed;
  hover over a cover → preview popup at the stylus; region-select drag → telephoto zooms into the
  rectangle; second-finger touch cancels the selection.
- **Regression**: touch pan/zoom and all reader surfaces unchanged when annotate mode is off.
