---
type: design
feature: reader-immersion
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-immersion
---

# Reader Immersion — Design

Post-implementation record for the reader-immersion feature (Phase 3.5r). Covers what was built,
how each pillar was realised, deviations from the [[reader-immersion-plan]], and known gaps.

## What shipped

Four pillars — A (immersive melt), B (series continuity + boundary over-pull), C (expandable page
selector), D (continuous-mode page reporting) — implemented as five new files plus extensions to
`ReaderViewModel`, `SpreadLayout`, `ReaderControlSurface`, and all four reading-mode composables.

No new dependencies were added.

## Pillar A — True immersive "melt"

**File:** `ui/reader/ImmersiveReaderEffect.kt`

`ImmersiveReaderEffect(chromeVisible: Boolean)` is a side-effect-only composable that wires
`WindowInsetsControllerCompat` to `chromeVisible`:

- A `DisposableEffect(Unit)` runs once on entry: saves the prior cutout mode, sets
  `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` and `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, and restores
  both on dispose (so system bars are always restored when leaving the reader).
- A `LaunchedEffect(chromeVisible)` calls `hide(systemBars())` or `show(systemBars())` whenever the
  tap-to-reveal toggle changes.

Window access is via `LocalView.current` + `LocalContext.current` cast to `Activity` — no window
handle in the ViewModel. The effect is a no-op when `context` is not an Activity (previews, tests).

The chrome keeps its existing `statusBarsPadding()` / `navigationBarsPadding()` so revealed bars
never cover the glass controls.

## Pillar B — Series continuity + boundary over-pull

### Models and pure function — `ui/reader/AdjacentComics.kt`

Three new types:

- `NeighbourComic(title, coverThumbPath)` — lightweight UI descriptor; never contains a `ComicInput`
  or any Android type.
- `AdjacentDirection` (`Previous`, `Next`).
- `AdjacentComics(previous?, next?)` — the return type of the pure selector.

`selectAdjacentComics(ordered, currentHash)` is a pure function: looks up `currentHash` in
`ordered`, returns the list items one before and one after (or null at boundaries / not-found). Zero
platform APIs; 8 unit tests in `AdjacentComicsTest`.

`toReaderInput()` (internal extension on `ComicWithProgress`) converts a library record to a
`ComicInput` via `Uri.parse(comic.fileUri)`. Used only inside `ReaderViewModel.resolveNeighbours`.

### ReaderViewModel

`LibraryRepository` is injected. Key changes:

- `resolveNeighbours(input)` launches off-thread on `ioDispatcher`. Critical ordering: the
  `_uiState.update` for UI descriptors happens **before** `toReaderInput()` calls. Reason: in the
  JVM unit-test environment `Uri.parse` returns null (stub jar), and `toReaderInput()` then throws.
  With `SupervisorJob`, the exception is silently swallowed, which would have killed the state update
  if it came after. Wrapping `toReaderInput()` calls in `runCatching` is the production defence;
  the ordering is the test-environment defence.
- `withContext(Dispatchers.Main.immediate)` was intentionally **not** used around
  `_uiState.update` — `MutableStateFlow.update` is thread-safe; the context switch caused turbine
  timeouts in unit tests by blocking state delivery.
- `ReaderUiState.Loaded` gains `previous: NeighbourComic?` and `next: NeighbourComic?` (default
  null, so old callers are unaffected).
- `ReaderEvent.OpenAdjacent(direction)` triggers `openAdjacent()`, which reads the VM-private
  `prevInput`/`nextInput` and calls `open(input, isReopening = true)`. A miss (null input) is a
  silent no-op.
- `ReaderUiState.Loading(isReopening)` — the `isReopening` flag suppresses the library-cover entry
  overlay in `ReaderScreenContent` for in-place adjacent opens, preventing a stale shared-element
  key flash.
- `closeSource()` resets `prevInput`/`nextInput` to null on each open, so stale neighbours from
  the previous comic are never acted on.

### Amendment (2026-08-13, #24) — volume-switch resume prompt

[[reader-immersion-plan]]'s Pillar B originally specified: "a `Next` open lands on its resume/first
page … resume already does the right thing." A 2026-08-10 device audit
([[project-state-2026-08-10]] P1 §7) found this silently wrong for the common case: over-pulling
past Vol. 09's last page landed on Vol. 10 at its *saved* progress rather than page 1, because the
next volume's saved page may be genuine resume state, but it may equally be a volume the reader
never actually started. Finishing one volume and continuing usually means "start the next one," so
the gesture alone is ambiguous — the 2026-08-12 decision on #24 was to ask rather than assume, only
for that ambiguous case:

- A `Next` over-pull into a volume whose saved page is **> 0** now surfaces
  `Loaded.pendingVolumeSwitch` (`PendingVolumeSwitch(title, savedPage)`, in `AdjacentComics.kt`)
  instead of opening immediately. `resolveNeighbours` captures `nextSavedPage` — the next volume's
  `ComicWithProgress.progress?.page` — alongside `nextInput`; unlike `nextInput` it needs no
  `Uri.parse`, so it's set unconditionally, not wrapped in the `runCatching` that guards
  `toReaderInput()`.
- The reader renders a `YattaDialog` for the prompt: confirm = "Start over," dismiss = "Resume · p.
  N" (reusing `hero_cta_resume_page`, the same string the library hero uses). Dismiss also covers
  the scrim tap and predictive-back paths (`GlassDialog`'s single `onDismiss`), so an unanswered
  prompt defaults to the pre-#24 behaviour rather than to a silent page-1 reset.
- `ReaderEvent.ResolveVolumeSwitch(startFromBeginning)` resolves the choice through the *existing*
  `open(input, startPage)` override that `ReaderEvent.Open` already exposed — `startPage = 0` for
  "start over," `null` to fall through to `saved?.page ?: 0` for "resume." No new open path.
- **Unchanged:** a `Previous` over-pull never prompts — stepping back into a volume you're
  revisiting has no such ambiguity — and a `Next` over-pull into a volume with no progress (or
  `page == 0`) still opens straight to page 1, exactly as before.
- **Not addressed here:** the stale-row audit named in the same issue — some mid-book progress on
  unread-looking volumes may be rows written by the pre-2026-08-07 volume-switch bug, not genuine
  reading — needs a debug build with `run-as` DB access and stays `needs-device` (#24 tracks it
  separately from this UI change).

### BoundaryOverpull — `ui/reader/BoundaryOverpull.kt`

A `NestedScrollConnection` wrapper composable that captures leftover scroll at the boundary and
drives a `peekOffset` `Animatable` with 0.4× resistance. On release, `onPostFling` either fires
`onOpen(direction)` (past 45% of the peek panel size) or springs back with a `spring(0.8f, 300f)`.

Parameters: `isAtStart`, `isAtEnd` (from the child's `pagerState.settledPage` / list state),
`isRtl`, `isVertical` (for webtoon). Neighbour refs (`prevRef`, `nextRef`, `atStartRef`,
`atEndRef`) are updated via `SideEffect` so the stateless `NestedScrollConnection` lambda never
captures stale values.

**Capture strategy:** `onPreScroll` is used rather than `onPostScroll`. At the boundary the pager
or lazy list has no more scrollable content, so `available` in `onPreScroll` is the full drag delta
— the connection can consume it before the child's internal stretch-overscroll effect does.
Drag-reversal (dragging back toward centre) is also handled in `onPreScroll` by reducing `peekRaw`.

**Reduced motion:** `LocalReducedMotion.current` suppresses the rubber-band tracking entirely;
`peekRaw` is not accumulated, so the panel never slides in. The `onOpen` still fires on fling-past-
threshold for accessibility.

**Peek panel:** A `Surface(Color.Black.copy(0.85))` panel, `200.dp` wide (horizontal) or full-width
(vertical), positioned by `graphicsLayer { translationX/Y }`. Contains an uppercase eyebrow label
(`R.string.reader_overpull_next` / `reader_overpull_previous`), the cover thumbnail via Coil
`AsyncImage` (null-safe), and the volume title (2-line ellipsis).

Applied to all four reading-mode composables (`SinglePager`, `SpreadPager`, `WebtoonReader`,
`ContinuousHorizontalReader`) with correct `isAtStart`/`isAtEnd`/`isRtl`/`isVertical` wiring.

## Pillar C — Expandable page-thumbnail selector

**File:** `ui/reader/PageSelector.kt`

`PageSelector(pageCount, currentPage, onSeekTo, thumbnailFile, chromeVisible, hazeState)` replaces
the bare `Slider` in `ReaderControlSurface` across all four modes.

**Collapsed state:** `CollapsedSlider` — a page indicator label (`reader_page_indicator`), a
`Slider` in content-page space, and a `GridView` icon button that expands to the grid.

**Expanded state:** `ExpandedGrid` — a `LazyVerticalGrid(GridCells.Adaptive(80.dp))` of
`PageThumbnailCell`s. Each cell uses `produceState` to call `thumbnailFile(index)` lazily; only
visible cells fire (lazy grid guarantees this). Cells display the Coil `AsyncImage` at `80×120.dp`
(`ContentScale.Crop`) or a page-number label while loading. The current page gets a 2dp primary-
colour border.

`expanded` is `rememberSaveable` local UI state — not in the ViewModel.

A `LaunchedEffect(expanded, currentPage)` scrolls the grid to `currentPage` when it expands,
showing the current page in context.

Animated visibility wraps the whole selector, matching chrome show/hide with a fade + slide from
the bottom (`spring(stiffness=400f)`).

**Spread calibration fix:** `SpreadPager` passes
`currentPage = layout.leadPageForSlot(pagerState.currentPage)` and
`onSeekTo = { page -> pagerState.scrollToPage(layout.slotIndexForPage(page)) }`. This fixes the
pre-existing miscalibration where the slider `value` (slot index) was compared against `valueRange`
`0..pageCount-1` (content pages) and `onSeekTo` passed that back as a slot index.

`leadPageForSlot` is a one-liner added to `SpreadLayout.kt`:
```kotlin
fun List<SpreadSlot>.leadPageForSlot(slotIdx: Int): Int = getOrNull(slotIdx)?.leadPage ?: 0
```

**Webtoon:** `PageSelector` is added to `WebtoonReader` for the first time (there was no bottom bar
before). `onSeekTo` maps to `lazyListState.scrollToItem(index)`; `currentPage` reads
`lazyListState.firstVisibleItemIndex`.

## Pillar D — Page reporting for continuous modes

`WebtoonReader` and `ContinuousHorizontalReader` now emit `ReaderEvent.PageChanged(index)` via:

```kotlin
LaunchedEffect(lazyListState) {
    snapshotFlow { lazyListState.firstVisibleItemIndex }
        .collect { onEvent(ReaderEvent.PageChanged(it)) }
}
```

This gives `PageSelector` a live current-page signal and gives `BoundaryOverpull`'s `isAtEnd` an
accurate signal derived from `firstVisibleItemIndex + visible >= pageCount - 1`. Full scroll-offset
persistence (resume to the exact pixel) is still the documented known gap; only the item index is
reported here.

## Unit tests

| Test class | New tests | What they cover |
|---|---|---|
| `AdjacentComicsTest` | 8 | `selectAdjacentComics` — empty, not-found, single, first, last, middle, cover path, title fallback |
| `ReaderViewModelTest` | 5 | Neighbours populated after open; null when not in DB; `OpenAdjacent` re-opens in-place (turbine); no-op with no neighbour; `thumbnailFile` null with no source |
| `SpreadLayoutTest` | 2 | `leadPageForSlot` — in-range and out-of-range |
| `ReaderViewModelTest` (#24 amendment) | 4 | `Next` over-pull into saved progress surfaces the prompt without opening; `ResolveVolumeSwitch(true)` opens at page 0; `ResolveVolumeSwitch(false)` opens at the saved page; `Next` over-pull with no progress still opens immediately |

**Key test decisions:**

- The `OpenAdjacent next` test uses turbine (`uiState.test {}`) rather than direct `.value` reads.
  With `UnconfinedTestDispatcher`, the `open()` coroutine runs to completion synchronously, so the
  transient `Loading(isReopening=true)` state is immediately overwritten by `Loaded` before a direct
  `.value` read can see it. Turbine buffers every `StateFlow` emission via its unlimited channel, so
  both intermediate states are captured.
- `nextInput` is injected via Java reflection (`getDeclaredField("nextInput")`) in the
  `OpenAdjacent` test. `toReaderInput()` calls `Uri.parse(fileUri)` which returns null in JVM unit
  tests (Android stub jar with `returnDefaultValues = true`), so `resolveNeighbours` never populates
  `nextInput`. Reflection bypasses this, targeting only the dispatch path, not the URI parsing.
- `getComicsForSeries` is a non-suspend `fun` returning `Flow<>` and must be stubbed with `every`,
  not `coEvery`. The distinction matters: `coEvery` on a non-suspend function registers no stub.
- `resolveNeighbours` launches on `ioDispatcher`; the test drains it with
  `dispatcher.scheduler.advanceUntilIdle()` before reading state.

## Deviations from the plan

| Area | Plan | Actual |
|---|---|---|
| `resolveNeighbours` order | UI + navigation inputs together | UI descriptor update first; `toReaderInput()` wrapped in `runCatching` separately |
| `withContext(Main.immediate)` | Not mentioned | Deliberately NOT used: MutableStateFlow.update is thread-safe; adding context switch caused turbine timeouts |
| `OpenAdjacent` test | Direct `.value` read after event | Turbine `awaitItem()` (direct read misses the transient Loading state with UnconfinedTestDispatcher) |
| Reduced-motion over-pull | "threshold affordance + fade" | Panel not shown in reduced motion; fling-past-threshold still fires `onOpen` |

## Known gaps

- **Webtoon/continuous scroll-offset resume → #68.** Still the documented known gap from
  [[reader-engine-design]] §1c — this feature adds page-index reporting but not pixel-offset
  persistence, so a long strip resumes at the top of the page you stopped on.
- **Over-pull during zoom** — *no issue: verified on device instead.* `telephoto`'s pan drag only
  fires when the image is zoomed in (it posts `onPreScroll` while tracking); the
  `NestedScrollConnection` capture works because telephoto's own connection stops posting consumed
  events once the image is at its zoom boundary. Unit-testing that would mean simulating telephoto's
  internals; the 2026-08-10 device pass exercised the real thing — RTL boundary over-pull into the
  next volume, on hardware, correct.
- **PDF thumbnails reuse the page-extraction cache** (rendered PNG) rather than a dedicated low-DPI
  render pass — *no issue: deferred pending a symptom.* Nobody has reported or measured slow
  thumbnails for large PDFs; a second render path costs more than the guess is worth.
- **Spread slider was miscalibrated.** Fixed as part of this feature via `leadPageForSlot`. The
  webtoon/continuous scrubber was absent before; now present.
