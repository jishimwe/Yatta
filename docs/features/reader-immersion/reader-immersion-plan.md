---
type: plan
feature: reader-immersion
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/reader-immersion
---

# Reader Immersion — Plan

The reader-side completion of **Phase 3.5 (Design language & immersion)**. The library-redesign work
([[library-redesign-design]]) already landed the *browsing* half of Phase 3.5 — the cinematic
now-reading hero, the series-detail `HeroBackdrop`, editorial layout, overlay covers, and the pinned
cluster. What remains are the three Phase-3.5 bullets that live **inside the reader**:

- **Edge-to-edge "melt"** — the reader goes *truly* fullscreen/immersive, not merely edge-to-edge.
- **Long-swipe between volumes** — boundary over-pull that peeks and opens the adjacent tome (the
  gesture form of §7 "chapter/issue auto-advance within a series").
- **Expandable page selector** — the bottom scrubber expands into a grid of lazily-decoded page
  thumbnails for direct jumps.

Completing these three closes Phase 3.5: the home, series, **and reader** surfaces all read as a
designed object rather than a utility, and paging never dead-ends at a volume boundary.

See `docs/comic-reader-android-plan.md` §3.5, §4 (the "ambition pass"), and §7 (reading-experience
spec) for the product framing, and [[reader-engine-design]] for the engine these UI changes sit on.

## Context

The reader was built across sub-milestones 1a–1c ([[reader-engine-design]]) and given its Phase-3
glass chrome (Haze `ReaderControlSurface`). Three deliberate Phase-3.5 items were left for this pass,
and the current code has concrete gaps that block them:

1. **Not truly immersive.** `MainActivity.onCreate` calls `enableEdgeToEdge()`, so content draws
   *behind* the system bars — but the bars are never **hidden**. The chrome compensates with
   `statusBarsPadding()` / `navigationBarsPadding()` (`ReaderControlSurface.kt`,
   `ReaderTopBar`/`ReaderBottomBar`). The §4 promise is a page that bleeds under hidden system bars,
   drawn behind the display cutout, with bars revealed only when chrome is up. That requires a
   `WindowInsetsControllerCompat` hide/show tied to `chromeVisible`, plus
   `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.

2. **No series-order context in the reader.** `ReaderScreen` receives only a `ComicInput` (+ optional
   cover/hash) via the `reader?uri=…&isFolder=…&coverPath=…&comicHash=…` route
   (`YattaNavHost.kt`). `ReaderViewModel` knows nothing about the series the comic belongs to, so it
   cannot resolve the previous/next tome. Both auto-advance and the boundary over-pull need that
   neighbour lookup. The data is already there: `LibraryRepository.getComicByUri` /
   `ComicDao.getByHash` → `seriesId` → `ComicDao.getComicsForSeries(seriesId)` (already ordered
   `issue_number ASC, title ASC`).

3. **Scrubber is a bare, partly-miscalibrated slider.** `ReaderControlSurface.ReaderBottomBar` is a
   single `Slider`, wired only inside `SinglePager` and `SpreadPager` (`SinglePager.kt`). Webtoon and
   continuous-horizontal have **no** bottom bar at all, and in spread mode the slider's `value`
   (`pagerState.currentPage` = *slot* index) is mismatched against its `valueRange`
   (`0..pageCount-1` = *content* pages). The expandable thumbnail selector replaces this surface and
   fixes the calibration in passing.

This is exactly the kind of change the process doc says to land incrementally and to flag where a
decision affects future features — the reader→series coupling (item 2) is new plumbing, so it gets a
clean, testable seam.

## Scope

**Included:**

- **True immersive reader** — hide/show system bars in lockstep with `chromeVisible`; draw behind the
  display cutout and nav bar; restore bars on exit. Reduced-motion-safe, configuration-change-safe.
- **Series continuity in the reader** — `ReaderViewModel` resolves the current comic's series-ordered
  neighbours at open time (via `LibraryRepository`), exposes a lightweight `previous`/`next`
  descriptor in `Loaded` state, and can **re-open the neighbour in place** without a nav round-trip.
- **Boundary over-pull** — at the first/last page (paged) or list end (continuous), an over-pull past
  the edge peeks the adjacent tome's cover with drag resistance; release past a threshold opens it,
  else springs back. Reduced-motion degrades the rubber-band to a threshold + fade.
- **Expandable page-thumbnail selector** — a `PageSelector` replacing the bare slider: collapsed = the
  scrubber; expanded = a scrollable grid of lazily-decoded page thumbnails; tapping a thumbnail seeks.
  Present in **all four** reading modes. Thumbnails reuse the page-extraction cache + Coil's memory
  cache; never decode all pages up front.
- **Page-reporting + slider calibration fix** — webtoon/continuous emit a current-page signal (so the
  selector/indicator work and the over-pull has an "at the end" signal); spread-mode slider operates
  in content-page space.
- **Tests** — pure neighbour-resolution + seek-mapping unit tests; `ReaderViewModel` state tests for
  neighbour population and in-place re-open; reduced-motion behaviour where unit-testable.

**Excluded (deferred, with rationale):**

- **Grain / vignette atmosphere over color fields** (the remaining §4 "atmosphere" sliver). This is a
  *browsing-surface* concern (hero/section backdrops) and must **never** touch the reader page — the
  reader stays pure true-black, and tinting/graining the art violates the fidelity rule. Deferred to a
  small, separate browsing-surface polish; not part of a reader-focused feature.
- **Timed/automatic auto-advance** (silently jumping to the next comic on a countdown). We implement
  auto-advance as the **gesture** (over-pull / swipe-past-end), per §4 — a silent timed jump risks
  skipping the last page mid-read. Can be added later as an opt-in setting.
- **Webtoon/continuous resume restore** (restoring scroll offset on reopen). We *add* page reporting
  for those modes (needed for the selector + boundary signal), but full scroll-offset persistence
  stays the existing known gap ([[reader-engine-design]] §1c known gaps) — it's orthogonal and larger.
- **Cross-series / cross-library advance.** Over-pull resolves neighbours **within the one series**
  only. At a series boundary the reader simply springs back (no neighbour).
- **PDF-thumbnail fast path.** PDF page thumbnails reuse the already-rendered cache PNG (extract-on-
  demand). A dedicated low-DPI PDF thumbnail render is a later optimisation if profiling shows cost.
- **S Pen interactions, page filters, keyboard paging** — Phase 5 / Phase 4 respectively, untouched.

## Approach

Four pillars (A–D). D is small supporting work for the page selector (Pillar C); the boundary
over-pull (Pillar B) derives its "at the end" condition from the nested-scroll boundary itself, not
from page reporting, so it does **not** depend on D. Each pillar is built and verified incrementally
per [[process]] (deps → model → VM → UI → tests); none requires a new dependency (see Dependencies).

### Pillar A — True immersive "melt"

- A reusable `ImmersiveReaderEffect(visible: Boolean)` composable in `ui/reader/` wraps a
  `DisposableEffect` over the current window's `WindowInsetsControllerCompat`
  (`WindowCompat.getInsetsController(window, view)`):
  - On enter: `systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`.
  - Driven by `chromeVisible`: `controller.hide(systemBars())` when chrome is hidden,
    `controller.show(systemBars())` when chrome is shown — so the bars and the glass chrome move
    together (tap-to-reveal already toggles `chromeVisible`).
  - On dispose (leaving the reader): `controller.show(systemBars())` to restore the browsing chrome.
- Draw behind the cutout: set `window.attributes.layoutInDisplayCutoutMode =
  LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` for the reader, reverting on dispose. The `Activity` already
  ran `enableEdgeToEdge()`, so content already extends behind the bars; this pillar only adds *hiding*
  and the cutout mode.
- The chrome keeps `statusBarsPadding()` / `navigationBarsPadding()` so that **when revealed** it
  doesn't sit under the (transient) bars. The page surface stays full-bleed `Color.Black`.
- Window access from Compose without leaking it into the ViewModel: resolve via
  `LocalView.current.context` → nearest `Activity.window` in the composable only (keeps the Context
  rule — no window handles in the VM).

### Pillar B — Series continuity (auto-advance + boundary over-pull)

**Neighbour resolution (data/VM).**

- Inject `LibraryRepository` into `ReaderViewModel`.
- On `open(input)`, after the source opens, resolve the series context off-thread:
  `repo.getComicByUri(input.uri.toString())` → `comic.seriesId` →
  `repo.getComicsForSeries(seriesId)` (first emission) → ordered `List<ComicWithProgress>`. The lookup
  keys on `input.uri.toString()` matching the stored `file_uri`; both originate from the same SAF tree
  URI and the nav `Uri.encode` → `Uri.parse` round-trip preserves the string, so the match holds — and
  a miss yields null neighbours (the defensive path below), never a crash.
- A **pure** function `selectAdjacentComics(ordered, currentHash): AdjacentComics` (new, in `domain/`
  or alongside the existing library selectors) returns `(previous?, next?)`. Pure ⇒ unit-tested for
  ends, middle, single-item series, and current-not-found (→ both null).
- The VM keeps the neighbour `ComicInput`s privately and publishes a UI-facing descriptor
  `NeighbourComic(title, coverThumbPath)?` for each side into `Loaded.previous` / `Loaded.next`, so
  the over-pull peek can show the real cover + title and the UI knows whether a neighbour exists.
- If the comic isn't in the library DB (defensive — both entry points currently go through DB comics),
  neighbours are null and the boundary simply springs back. No crash, no special-casing in the UI.

**In-place re-open.**

- New event `ReaderEvent.OpenAdjacent(AdjacentDirection.Previous | Next)`. The VM closes the current
  source and `open()`s the stored neighbour input — same code path as the initial open, so resume,
  spread-layout scan, webtoon inference, prefetch, and neighbour re-resolution all re-run for the new
  comic. The route's `input` is unchanged; the VM owns the source, so the composable is **not**
  re-navigated (no back-stack growth, no transition flicker). Back still returns to the library/series
  the user came from.
- **Entry cover overlay is initial-open-only.** `ReaderScreenContent` paints `CoverOverlay`
  (`coverThumbPath` + shared-element key from the nav args) during `Loading` as the library→reader
  landing surface. Those args describe the *original* comic, so an in-place re-open must **not** show
  it — otherwise the neighbour's `Loading` frame flashes the wrong cover under a stale shared-element
  key. The VM flags an in-place open (a transient `reopening` signal) so the composable suppresses the
  entry overlay for adjacent opens; the neighbour's own cover is already on screen via the over-pull
  peek through release.
- A `Previous` open lands on the previous tome's **last** read position (existing resume), or page 0
  if unread; a `Next` open lands on its resume/first page. (No special "open previous at last page"
  logic — resume already does the right thing.)

**The over-pull gesture.**

- A `BoundaryOverpull` wrapper (new, `ui/reader/`) sits around each mode's scroller and uses a
  `NestedScrollConnection` to capture the **leftover** scroll once the pager/list can't move further
  (`onPostScroll` / `onPostFling` at the boundary). The captured delta drives a `peekOffset`
  (`Animatable`) with resistance (`delta * RESISTANCE` ≈ 0.4f). Past `OPEN_THRESHOLD` the adjacent
  cover slides fully in and release fires `OpenAdjacent`; below threshold it springs back via
  `Motion.spatial`.
  - Paged (`HorizontalPager`): left edge = previous, right edge = next; RTL swaps them so the
    *reading-forward* edge is always "next".
  - Webtoon (`LazyColumn`): top = previous, bottom = next.
  - Continuous-horizontal (`LazyRow`): same edge mapping as paged, RTL-aware.
  - **Risk — leftover-scroll capture vs. child overscroll.** At its boundary the pager/list may have
    the unconsumed delta swallowed by its default overscroll (stretch) effect before it reaches the
    parent connection's `onPostScroll` / `onPostFling`. If so, capture in `onPreScroll` while already
    pinned at the edge, and/or set the child's `overscrollEffect` to `null` and own the edge visuals.
    This is the single most likely thing not to work first try — validate the capture path on device
    before tuning resistance/threshold.
- The peek panel shows the neighbour's cover (Coil `AsyncImage`), an uppercase eyebrow
  ("NEXT" / "PREVIOUS"), and the tome title — reusing the design-system type tokens. No neighbour ⇒
  the connection consumes nothing and the scroller's default edge behaviour stands.
- **Reduced motion** (`LocalReducedMotion`): skip the rubber-band tracking; show a brief threshold
  affordance and a fade to the neighbour on release.
- This is the gesture layer over §7; there is intentionally no timed auto-jump (see Excluded).

### Pillar C — Expandable page-thumbnail selector

- New `PageSelector` composable (`ui/reader/PageSelector.kt`) replacing the bare `Slider` inside the
  glass `ReaderControlSurface`:
  - **Collapsed:** the current scrubber (a `Slider`) + a small "grid" affordance; a page indicator.
  - **Expanded** (tap the affordance / drag up): a `LazyVerticalGrid` (or `LazyRow` of tall cells) of
    page thumbnails with the current page marked; tap a cell → seek + collapse. Expansion animates
    with `Motion.spatial`; collapses back to the slider.
  - Expansion is **local UI state** (`rememberSaveable`), not VM state — it's pure presentation.
- **Thumbnail decode (lazy, bounded).** The VM exposes
  `suspend fun thumbnailFile(index): File?` that ensures the page is in the disk cache
  (calls the existing `loadPage(index)` to populate it, reusing the subsample/extract path), then
  returns `cache.fileFor(comicId, index)`. The grid loads each `File` via Coil with an explicit small
  `.size(...)`; **Coil's memory cache is the small LRU** the spec calls for, and it downsamples to the
  requested size. Only visible cells decode (lazy grid) — never all pages up front.
  - For PDF the cache file is already a rendered PNG, so the same path works; a dedicated low-DPI PDF
    thumbnail render is deferred (see Excluded). Known cost: scrolling the entire grid of a very large
    comic warms the page cache — acceptable because it's gated behind an explicit user gesture and
    bounded by the cache's existing LRU eviction.
- **Seek plumbing & calibration.** `PageSelector` works purely in **content-page** space
  (`currentPage`, `pageCount`, `onSeekTo(contentPage)`), and stays *inside each pager* so `onSeekTo`
  maps to that scroller:
  - Single / continuous-horizontal: `scrollToPage` / `scrollToItem(contentPage)`.
  - Spread: `onSeekTo = { content -> scrollToPage(layout.slotIndexForPage(content)) }` and
    `currentPage = layout.leadPageForSlot(pagerState.currentPage)` — this **fixes** the existing
    slot-vs-content miscalibration, where the slider's `value` (`pagerState.currentPage` = *slot*
    index) is fed a `valueRange` of `0..pageCount-1` (*content* pages) and `onSeekTo` passes that back
    as a slot index (both readout and seek wrong). `slotIndexForPage` already exists (`SpreadLayout.kt`,
    covered by `SpreadLayoutTest`); `leadPageForSlot` is a **new** trivial helper wrapping
    `getOrNull(slot)?.leadPage ?: 0` — the inline expression `SpreadPager` already uses for its
    `PageChanged` emission.
  - Webtoon: a `PageSelector` is **added** (there is none today), mapping seek to
    `lazyListState.scrollToItem(index)` and reading the current index from `firstVisibleItemIndex`.

### Pillar D — Page reporting for continuous modes (supporting B + C)

- `WebtoonReader` and `ContinuousHorizontalReader` currently emit no `PageChanged`. Add a
  `snapshotFlow { firstVisibleItemIndex }` (debounced/settled) → `ReaderEvent.PageChanged(index)` so:
  - the new `PageSelector` shows a live page and seeks correctly, and
  - the over-pull "at the last page" condition is derivable in every mode (last item fully visible).
- This intentionally does **not** persist scroll *offset* for those modes (still the documented known
  gap) — it only reports the current item index, which is what the selector and boundary need.

### Data flow summary

```
open(input) ──▶ source opens ──▶ resolve series neighbours (LibraryRepository, off-thread)
                                   └─ selectAdjacentComics(ordered, hash) ─▶ prev?/next? (pure)
Loaded(… , previous: NeighbourComic?, next: NeighbourComic?)
   ├─ ImmersiveReaderEffect(visible = chromeVisible)         (Pillar A)
   ├─ BoundaryOverpull(prev, next, onOpen = OpenAdjacent)     (Pillar B)
   └─ ReaderControlSurface { PageSelector(currentPage, pageCount, onSeekTo, thumbnailFile) }  (C)
OpenAdjacent(dir) ──▶ VM closes source, open(neighbourInput)  (in place; no nav)
```

## Decisions

The decisions made up front so the build doesn't stall; each row records the alternative considered so
you can revisit. (Locked unless flagged in Open questions.)

| # | Decision | Chosen | Alternative(s) rejected | Why |
|---|---|---|---|---|
| D1 | What "the next part" is | **Finish Phase 3.5 reader immersion** (this feature) | Jump to Phase 4 window adaptivity; build metadata-fetch | 3.5 is the in-progress phase; the browsing half shipped, so finish the reader half before advancing. Metadata-fetch already has its own plan. |
| D2 | Immersion mechanism | `WindowInsetsControllerCompat.hide/show` tied to `chromeVisible` + transient-bars-by-swipe | Leave `enableEdgeToEdge` only (bars stay visible); full `SYSTEM_UI_FLAG_*` (deprecated) | Delivers the §4 "melt"; transient-swipe keeps bars reachable; the deprecated flags are gone on modern SDKs. |
| D3 | Cutout handling | `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` for the reader only, reverted on exit | App-wide cutout-always; never draw behind cutout | Reader is the only true-fullscreen surface; scoping avoids affecting browsing layout. |
| D4 | Auto-advance form | **Gesture-driven** (over-pull / swipe-past-end) | Timed automatic jump on last page | A silent countdown risks skipping the last page mid-read; §4 frames it as a gesture. Timed mode can be an opt-in setting later. |
| D5 | How the reader learns series order | Inject `LibraryRepository`; resolve neighbours by URI/hash at open | Thread `seriesId` + ordered list through the nav route | Route args stay small/stable; resolution is one cheap query; the reader may be opened without a series in future and degrades cleanly to "no neighbours". |
| D6 | Opening a neighbour | **Re-open in place** in the VM (`OpenAdjacent`) | Re-navigate the `reader` route (pop + push) | Avoids back-stack growth and transition flicker; reuses the whole open path (resume/scan/prefetch); keeps immersive state. |
| D7 | Neighbour data in UI state | Lightweight `NeighbourComic(title, coverThumbPath)`; `ComicInput` stays VM-private | Put `ComicInput`s in `Loaded` | UI only needs to *show* the peek and know existence; keeps platform types out of presentation state. |
| D8 | Over-pull capture | `NestedScrollConnection` capturing leftover scroll at boundaries | Custom `OverscrollEffect`; raw `pointerInput` drag | NestedScroll composes with pager/lazy fling, doesn't fight telephoto's zoom drag (which only fires when zoomed), and handles all four modes uniformly. |
| D9 | Thumbnail source | Reuse page-extraction cache file + **Coil memory cache** as the LRU, decoded `.size(small)` | Hand-rolled `BitmapFactory` + `LruCache`; pre-generate all thumbs | Reuses the existing subsample/extract path and Coil's downsampling/eviction; "lazy + small LRU" per §7 with no new infra. |
| D10 | PDF thumbnails | Reuse already-rendered cache PNG (extract-on-demand) | Dedicated low-DPI PDF render path | Simplest; correct; optimise only if profiling shows cost. |
| D11 | Selector placement | Inside each mode's scroller (where the `pagerState`/`lazyState` lives), in content-page space | A single shared bottom bar in `LoadedReader` driven by VM seek events | The scroller owns the authoritative position; keeping the selector there fixes the spread miscalibration and avoids a VM seek-event round-trip. |
| D12 | Webtoon/continuous reporting | Emit current **item index** only (Pillar D) | Persist full scroll offset for resume | Index is all the selector + boundary need; offset persistence is a larger, orthogonal change kept as the existing known gap. |
| D13 | Grain/vignette atmosphere | **Exclude** from this feature | Include it here | It's a browsing-surface concern and must never touch the reader page (fidelity rule); belongs in a separate small polish. |
| D14 | New dependencies | **None** | Add a gesture/insets helper lib | Insets controller (`androidx.core`), Coil 3, and Compose foundation already cover everything. |

## Tasks

Built in compilable layers; `assembleDebug` after each, `ktlintCheck` + `test` clean at each phase
boundary, per [[process]]. Pillar A is independent and lands first (smallest, highest visible payoff);
Pillar D (page reporting) lands with Pillar C, which needs it — Pillar B does not.

**Phase 3.5r-A — True immersive reader**
1. `ImmersiveReaderEffect(visible)` (`ui/reader/`): `DisposableEffect` over
   `WindowInsetsControllerCompat`; hide/show `systemBars()` on `chromeVisible`; transient-bars
   behaviour; cutout mode on/off; restore on dispose. Wire into `LoadedReader`. Verify on device:
   bars hide on tap, reveal with chrome, restore on back. `assembleDebug`.

**Phase 3.5r-B — Series continuity**
2. `selectAdjacentComics(ordered, currentHash)` pure function + `AdjacentComics` /
   `AdjacentDirection` / `NeighbourComic` models. Unit-test (ends, middle, single, not-found).
3. `ReaderViewModel`: inject `LibraryRepository`; resolve neighbours off-thread on open; add
   `previous`/`next` to `ReaderUiState.Loaded`; add `ReaderEvent.OpenAdjacent` + in-place re-open;
   re-resolve neighbours after an adjacent open. VM state tests (Turbine/MockK).
4. `BoundaryOverpull` wrapper (`NestedScrollConnection` + `Animatable` peek, resistance, threshold,
   spring-back, reduced-motion path) + the peek panel (cover + eyebrow + title). Apply to all four
   mode scrollers with correct edge/RTL mapping. `assembleDebug`; manual gesture verification.

**Phase 3.5r-C — Expandable page selector (+ Pillar D)**
5. `ReaderViewModel.thumbnailFile(index)` (ensure-extract → cache file) returning `null` when no
   source; state test.
6. Pillar D: `PageChanged` emission from `WebtoonReader` / `ContinuousHorizontalReader` via
   `snapshotFlow { firstVisibleItemIndex }`.
7. `PageSelector` composable (collapsed slider ↔ expanded lazy thumbnail grid, Coil `.size` thumbs,
   tap-to-seek + collapse, page indicator). Replace `ReaderBottomBar`'s slider with it across all four
   modes, in content-page space; fix spread calibration (new `leadPageForSlot` + existing
   `slotIndexForPage`). Extend `SpreadLayoutTest` for the seek mapping. `assembleDebug`.

**Phase 3.5r-D — Quality**
8. `ktlintFormat` / `ktlintCheck` clean; `test` green; full manual pass on the Tab S11 (see
   Verification). Update [[reader-engine-design]] known-gaps (spread slider, webtoon page reporting)
   and write the design doc.

## Dependencies

**None.** All capabilities are already on the classpath:

- Immersive bars / cutout: `androidx.core` `WindowInsetsControllerCompat` + `WindowCompat` (present
  via core-ktx / activity-compose).
- Thumbnails: **Coil 3** (`coil-compose`, already in the catalog) loading local cache `File`s.
- Over-pull: Compose foundation `NestedScrollConnection` + `Animatable` (already used elsewhere).
- Neighbour lookup: existing `LibraryRepository` / `ComicDao` queries.

No `libs.versions.toml` change, no manifest permission change.

## Open questions

These are non-blocking (defaults chosen above) but worth your confirmation when you review:

1. **Over-pull threshold & feel** — `RESISTANCE ≈ 0.4`, `OPEN_THRESHOLD ≈ 45% of the peek panel
   width/height`. Tunable after first device feel; defaults are a starting point, not a commitment.
2. **Selector layout** — `LazyVerticalGrid` of thumbnails (Panels-style page grid) vs. a single tall
   `LazyRow` filmstrip. Defaulting to the grid (matches §7 "grid of page thumbnails"); the filmstrip is
   a lighter alternative if the grid feels heavy on a 100+ page comic.
3. **Neighbour ordering source** — uses the DB's existing `issue_number ASC, title ASC`. If you want
   "added order" or a custom series sort to drive *reading* order too, that's a small query swap.

## Verification

- `.\gradlew.bat assembleDebug` after each task; `.\gradlew.bat ktlintCheck` and `.\gradlew.bat test`
  clean at each phase boundary.
- **Unit:** `selectAdjacentComics` (ends / middle / single-item / not-found); spread seek mapping
  (`SpreadLayoutTest` extension); `ReaderViewModel` — neighbours populated on open, `OpenAdjacent`
  opens the right input and re-resolves, `OpenAdjacent` no-ops with no neighbour, `thumbnailFile`
  null with no source.
- **Manual (Tab S11, against a real multi-issue series):**
  1. Open an issue → chrome shows briefly then auto-hides (~3s), bars hide with it and the page is
     full-bleed under the (hidden) status bar and behind the cutout; tap → bars + glass chrome reveal
     together; tap → hide; back → browsing bars restored.
  2. Read to the last page → over-pull past the right edge (LTR) → next tome's cover peeks with
     resistance → release → next issue opens **in place** at its resume/first page; back returns to
     the series, not the previous issue.
  3. At the first page → over-pull past the left edge → previous tome peeks and opens; at a series
     boundary → springs back (no neighbour).
  4. Repeat 2–3 in RTL (manga) — the *reading-forward* edge maps to "next"; and in webtoon (top/bottom)
     and continuous-horizontal.
  5. Open the page selector → it expands to a thumbnail grid; scroll it (thumbnails decode lazily, no
     jank, memory stable); tap a far page → seeks there and collapses. Confirm the indicator/seek are
     correct in **spread** mode (no off-by-slot) and present in **webtoon**.
  6. Toggle **reduced motion** (system or in-app) → over-pull degrades to threshold + fade; chrome
     transitions are short fades.
  7. Rotate / enter split-screen / DeX mid-read → immersion and the selector survive the configuration
     change (no leaked visible bars, no crash). (Full window-adaptivity tuning is Phase 4; this only
     confirms no regression.)