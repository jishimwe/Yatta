---
type: overview
tags:
  - type/overview
---

# Comic Reader for Android — Complete Build Plan

*Working title: **Yatta** . Local-first comic reader, built around the art. **Target device: personal Samsung Galaxy Tab S11** (see §1a) — tablet-only for now.*

---

## 1. The one-sentence vision

A comic reader that treats the page as the product — pixel-perfect rendering, buttery zoom and paging, and a library UI that looks like a coffee-table shelf instead of a file manager — built for the tablet, because that is where comics actually want to be read.

The thesis from the market scan below: the category is split between **manga power-tools that look dated** (Perfect Viewer, CDisplayEx, the Tachiyomi/Mihon family) and **a few genuinely beautiful readers that live on iOS** (Panels) or **on a server** (Kavita, Komga). On Android, *local, offline, beautiful, tablet-optimized* is an open lane.

---

## 1a. Target device — Galaxy Tab S11 (base, 11")

This is a personal build for one device, which removes a lot of work — but **only the work that's genuinely device-specific**. The architecture, formats, engine, and rendering discipline are unchanged; we just stop paying for a device population we don't have.

Device facts that matter: Android 16 / One UI 8, MediaTek Dimensity 9400+, 12 GB RAM, an 11″ Dynamic AMOLED 2X at 2560×1600, 1–120 Hz, and an included (non-Bluetooth) S Pen. What this legitimately changes:

- **Single-developer distribution, no Play Store.** Sideload a signed APK via Android Studio/adb. The release phase collapses accordingly (see Phase 6).
- **High min SDK.** No back-compat population to support, so target the device's own API level — which also means **native AVIF decoding** and no bundled image codecs (see §3).
- **Phone work is optional.** No phone to support, so the phone/foldable phase is deferred indefinitely (see Phase 4). **But adaptivity is not optional:** the device rotates, runs split-screen multi-window, and drives DeX on an external monitor, so layouts stay responsive (dp + `WindowSizeClass`). We *tune* defaults (grid columns, spread behavior) to look their best at 2560×1600 — we do **not** hardcode pixel sizes to that resolution, which would break in any window that isn't full-screen.
- **The panel rewards the fidelity work.** True-black OLED reader background, 120 Hz-smooth paging/scrolling (frame pacing + Baseline Profiles are *felt* here), and high-DPI crispness all land on this display.
- **S Pen is a genuine opportunity** (annotation, hover preview, region-select) — optional, scoped into Phase 5, with one design constraint: this S Pen has no Bluetooth button, so don't build paging around a stylus button.

What does **not** change: memory discipline stays exactly as designed. A 12 GB device does **not** give an app a 12 GB heap — each process gets a bounded heap, and a single 4K double-page bitmap can still OOM it. Subsampling, the bounded page cache, and memory caps remain in force; the only memory-related concession is dropping a low-RAM *test* device we don't own.

---

## 2. Market analysis (Play Store, mid-2026)

### How the field breaks down

**A. Local file readers (our direct competitors).**
Perfect Viewer, CDisplayEx, Astonishing Comic Reader, ComicScreen, Comicat, "Comic Books – CBZ, CBR Reader." These read local CBZ/CBR/PDF, organize a bookshelf, support reading modes and gestures.

**B. Manga-source clients.**
The Tachiyomi lineage: Tachiyomi shut down in 2024 under legal pressure (Kakao), and the community migrated to **Mihon** (the official successor) plus forks (TachiyomiSY, Aniyomi, Kotatsu). Excellent reader engines and extensibility; distributed as APKs *off* the Play Store; focused on online sources rather than your local files.

**C. Self-hosted ecosystem.**
Kavita and Komga are server libraries with slick web UIs and OPDS. The best *clients* for them (e.g. Panels) are iOS-first. Android local-reading clients for these servers are comparatively weak.

**D. Storefronts / subscriptions.**
Marvel Unlimited, DC Universe Infinite, MANGA Plus, VIZ, Google Play Books, Libby. Closed catalogs, not relevant to local reading.

### What's good (the bar we must clear)

- **Mihon's reader engine**: multiple reading directions, color filters, smooth paging, per-series settings, tracking, backup/restore. This is the gold standard for *reading feel* on Android.
- **Panels (iOS)**: the gold standard for *design and library feel* — clean library, custom collection colors/logos, reading presets, guided panel-by-panel view, page filters (denoise, sharpen, de-moiré, auto-crop borders), OPDS, lock/incognito. It proves how good a comic reader can look. There is no equal on Android.
- **Perfect Viewer's format breadth**: CBZ/ZIP, CBR/RAR, CB7/7z, CBT/TAR, LZH, PDF, EPUB, plus image folders. Functionality over polish.

### What's consistently weak (our openings)

1. **Dated, file-manager UI.** Reviewers repeatedly call the popular local readers "less than stellar," "traditional," "less intuitive." For a visual medium this is the cardinal sin.
2. **Mediocre rendering quality.** Recurring complaints about aliasing, blurry text, and crude scaling. Many apps render "worthy" comics fine but mangle high-res or oddly-sized pages.
3. **Slow, clunky library handling** on large collections — slow scans, sluggish cover grids, weak sorting/series grouping.
4. **Phone-shaped layouts stretched onto tablets** instead of true large-screen layouts.
5. **Format friction**, especially **CBR/RAR5** (the modern RAR format) which trips up many readers.
6. **Thin metadata support.** Few read/write the `ComicInfo.xml` standard well, so series, reading direction, and credits are guesswork.
7. **Abandonment risk.** ComicRack (the old "iTunes for comics") is dead; users distrust unmaintained tools. A modern, maintained, polished local reader is genuinely missing.

### Our positioning

> The most beautiful, fastest, highest-fidelity **local** comic reader on Android — designed for tablets first — that respects your files and your metadata.

Differentiators, in priority order:
1. **Rendering fidelity** — subsampled high-res zoom, high-quality downscaling, correct color and orientation. (Page *filters* — denoise/sharpen/auto-crop — are a related but separate power feature; see Phase 5.)
2. **Design** — cover-art-driven theming, true large-screen layouts, a library that reads as a gallery.
3. **Library feel** — fast scans, gorgeous cover grid, a real series/metadata model.
4. **Responsiveness** — motion and animation throughout, nothing janky, generous gestures. This is *how* 1–3 feel in the hand, not a separate surface.

---

## 3. Format support — the decision

Comics are almost always **a container archive full of ordered image files**, sometimes a PDF, sometimes a folder. The container is trivial; the *image decoding and metadata* is where quality lives.

### Tiering

**Tier 1 — first-class, day one**
- **CBZ** (ZIP of images). The de-facto open standard. Read with `java.util.zip` / Apache Commons Compress. **This is the format we optimize everything around.**
- **Folder of images** (a directory = an unpacked CBZ). Free once CBZ works.
- **PDF.** Common for European/BD comics and scanned books. Render with **PDFium** (via `mupdf`/`AndroidPdfViewer`) rather than the stock `android.graphics.pdf.PdfRenderer` — PDFium gives sharper output and better large-page handling. *(As built in Phase 1: shipped on the stock `PdfRenderer` at min SDK 34 — solid for the capped-bitmap path and free of AGP-9 JitPack risk — behind a `PdfDocumentRenderer` seam so PDFium can be swapped in if profiling shows softness. PDFium remains the upgrade path. See [[reader-engine-design]].)*
- **Embedded images**: JPEG, PNG, **WebP**, GIF, and **AVIF** all decode natively on the target device (Android 16; platform AVIF support has existed since API 31), so no bundled image codecs are needed. **JPEG XL (JXL)** still has no native Android decoder — it's rare in comics, so we drop it rather than bundle a decoder. (If this ever ships to older devices, AVIF below API 31 would need a bundled Coil decoder; not a concern for a Tab S11 build.)

**Tier 2 — supported, with care**
- **CBR** (RAR of images). Users have huge CBR libraries, so we must read them — but RAR is proprietary. Use **junrar** for RAR4; **RAR5 is the known pain point** (junrar's RAR5 support is incomplete). Mitigations: bundle a native unrar reader, *and* offer **"convert CBR → CBZ on import"** so the library normalizes to ZIP and the problem disappears going forward.
- **CB7** (7-Zip) and **CBT** (TAR) via Commons Compress. Cheap to add once the archive abstraction exists.

**Tier 3 — later / optional**
- **Comic EPUB** (fixed-layout image EPUB, *not* reflowable text ebooks). More parsing work; defer.
- **MOBI/AZW3** — out of scope (that's an ebook app).

### Metadata: support `ComicInfo.xml` properly (a real differentiator)

`ComicInfo.xml` originated with ComicRack and is now stewarded by the **Anansi Project**, which publishes a versioned schema (target the stable **v2.0**; a **v2.1** draft is in progress). It lives inside many CBZ/CBR files and carries Series, Number, Volume, Title, Summary, Writer/Penciller/etc., PageCount, and reading direction via the `Manga` field — where `YesAndRightToLeft` means right-to-left. **Read it on import and write it back when the user edits metadata.** This puts us ahead of most local readers; fall back to filename parsing (series, issue number, year) when absent.

One caveat that bites our webtoon mode: the stable `Manga` field only distinguishes LTR from RTL — it **cannot express vertical/continuous (top-to-bottom)** reading. The proposed v2.1 `ReadingDirection` element (LeftToRight/RightToLeft/TopToBottom/BottomToTop + a Continuous flag) is the fix, but until it's standard we detect webtoons heuristically (tall page aspect ratios, source hints) rather than trusting the metadata.

### Net recommendation
Ship **CBZ + folders + PDF + all common image codecs** as the polished core; **CBR (with convert-on-import)** and **CB7/CBT** as breadth; **ComicInfo.xml read/write** as the metadata backbone. Normalize everything internally to "an ordered list of decodable page sources + a metadata record."

---

## 4. Design direction — the "look better" answer

The competitors look like utilities. We look like a gallery. Three principles:

### Principle 1 — The art is the interface
- **Cover-driven theming.** Extract a palette from each cover (Material `Palette` / content-based color) and let it tint that series' detail screen, headers, and progress accents. The library literally colors itself from the comics in it.
- **Hero cover grid.** Large, crisp, edge-to-edge cover thumbnails with subtle depth (soft shadow, slight parallax on scroll). Covers are the navigation.
- **A cinematic now-reading hero, not a labelled card.** The "continue reading" spotlight and the series-detail header are a single zoomed, full-bleed cover that *breathes* — a slow ambient parallax (Ken Burns drift + scroll-linked offset) instead of a static thumbnail sitting beside a title block. The title and metadata come *off* the art (the cover already says what it is); only a quiet progress sliver and a resume affordance remain. The cover bleeds **up under a transparent status bar** so there's no hard chrome line — the art melts into the system bar behind a top scrim that keeps status icons legible. (This replaces the current `HeroSpotlight` row-with-text and the `SeriesHeader` fit-to-box cover.)
- **Minimal chrome in the reader.** Full-bleed page, *truly* edge-to-edge (`enableEdgeToEdge`, system bars hidden/immersive, drawn behind the display cutout and nav bar), controls fade in on tap and fade away. Nothing competes with the page.

### Principle 2 — Motion makes it feel alive
- **Shared-element transition** from a cover in the grid → the reader page (Compose shared-element transitions are stable now).
- **Material 3 Expressive** motion (spring-based) for sheets, the controls overlay, page-mode switches.
- Page changes: real curl/slide/cross-fade options, prefetched so they never stutter.
- **Ambient parallax as a signature.** The hero cover drifts on its own (passive, looping, reduced-motion-aware) and shifts against scroll; grid covers carry a gentler scroll parallax. This motion is the difference between "a wall of thumbnails" and a library that feels alive.
- **Boundary over-pull between volumes.** On the first or last page of a comic, a deliberate *long* swipe past the edge peeks the adjacent volume's cover with resistance; release opens the previous/next tome in the series. It's the gesture layer over the §7 auto-advance — paging never dead-ends at a volume boundary.

### Principle 3 — Tablet layouts that earn the screen
- **Canonical large-screen patterns** via `WindowSizeClass` + `ListDetailPaneScaffold`: persistent library rail/sidebar + content pane; series list + issue detail side-by-side; a reader that defaults to **two-page spreads** in landscape.
- Phone collapses the same panes into a single-pane navigation flow (Phase 4).

### Concrete visual system
- **Type**: one characterful display face for titles + a clean neutral for UI (e.g. a humanist sans). Generous spacing; let covers breathe.
- **Color**: dynamic (Material You) *plus* a strong default brand identity so we never look like a stock template; deep true-black reader background for OLED.
- **Components**: custom cover card, reading-progress ring on covers, frosted control bar, polished empty states and scan progress, a "now reading" shelf on the home screen.
- **Accessibility**: large tap targets, scalable type, high-contrast option, full TalkBack labels, reduced-motion setting.

### Past "utility": the ambition pass

Phase 3 shipped the system, but in real use the browsing surfaces still read as *tasteful utility* rather than *designed object*. The fix is a focused **design-language pass** (specced in detail in `docs/features/design-language/design-language-plan.md` — see [[design-language-plan]]) that pushes three levers the current build under-uses:

- **Atmosphere, not flat fills.** Cover-seeded ambient gradients/mesh behind the hero and section backdrops, a whisper of film grain over large color fields to kill OLED banding, and a soft vignette that frames the art. The canvas should feel *lit by the covers*, not painted one flat grey.
- **Editorial layout, not a uniform grid.** Asymmetry and scale contrast — an oversized featured cover playing against smaller ones, generous section rhythm, big grotesk numerals and tracked eyebrows used as graphic elements. Borrow the magazine / Letterboxd-poster-wall feel, not the file-manager grid.
- **Depth and craft on the covers themselves.** The "lifted print" treatment (one soft ambient shadow, never a Material card), a subtle press/tilt response, and the shared-element cover→reader hand-off polished so a cover feels like a physical object you pick up.

The throughline: **every screen has one focal point and a sense of place.** If a screen could be mistaken for a settings list, it has failed.

> **As built (Phase 3.5, 2026-06-28):** this ambition pass shipped. The browsing surfaces landed the editorial layout, overlay-title covers, cover-seeded blurred hero atmosphere, and the "lifted print" cover treatment in the library redesign ([[library-redesign-design]], [[hero-fullbleed-design]]); the reader surfaces landed the edge-to-edge melt, boundary over-pull, and expandable page selector in reader immersion ([[reader-immersion-design]]). The tactility work (drag-to-dismiss, drag-up grid, long-press page actions) followed as the reader-gestures pass ([[reader-gestures-design]]) — now also shipped.

---

## 5. Technical architecture

### Stack (modern Android, 2026)
- **Language**: Kotlin.
- **UI**: **Jetpack Compose** + **Material 3 (Expressive)** + **Compose Adaptive** (`material3-adaptive`, `WindowSizeClass`). Even on one tablet this earns its keep: portrait/landscape rotation, split-screen multi-window, and DeX all produce different window sizes, so layouts stay responsive (in dp, never hardcoded pixels) and merely *tuned* for 2560×1600.
- **Async**: Coroutines + Flow.
- **DI**: Hilt.
- **Persistence**: **Room** (library DB) + **DataStore** (preferences).
- **Background work**: **WorkManager** (library scan, import, thumbnail generation; the CBR→CBZ conversion worker is added with CBR support in Phase 5).
- **Min SDK**: high (e.g. 34/35) — it's a personal build for one Android 16 device, so there's no older population to support, and a high floor unlocks modern APIs and native AVIF with zero compat shims. **Target SDK**: the device's level (36 / Android 16).

### Key libraries
- **Image loading**: **Coil 3** (Compose-native, custom decoders, multiplatform-ready).
- **Zoom + huge-image rendering**: **telephoto** (`SubSamplingImage`) — subsamples gigantic comic pages so they zoom sharply without OOM. This is the core of "rendering fidelity." (Fallback reference: the classic `SubsamplingScaleImageView`.)
- **Archives**: Apache **Commons Compress** (ZIP/7z/TAR), **junrar** (RAR4) + native unrar (RAR5).
- **PDF**: **PDFium** (`mupdf` or `AndroidPdfViewer`). *(As built: Phase 1 ships on Android's built-in `PdfRenderer` at min SDK 34; PDFium is the noted upgrade path — see [[reader-engine-design]].)*
- **Palette/color**: AndroidX Palette.
- **Testing**: JUnit, Turbine (Flow), Compose UI tests, **Roborazzi/Paparazzi** (screenshot tests for the visual system).

### Module structure (multi-module from the start)

> **As built:** the app currently ships **single-module, package-by-feature**, with the package layout mirroring the target below so features can be extracted into Gradle modules later without reshuffling code (see CLAUDE.md → Project Structure). The split is a deliberate, deferred decision.

```
:app                       // wiring, navigation, themes
:core:designsystem         // Compose components, tokens, motion
:core:domain               // models, use-cases (platform-agnostic)
:core:data                 // repositories, Room, DataStore, scanning
:core:reader-engine        // archive/PDF readers, page source abstraction, decode pipeline
:feature:library           // grid, series, collections, search
:feature:reader            // the reading surface
:feature:metadata          // ComicInfo.xml read/write, editor
:feature:settings
```

Module dependencies flow downward — features depend on core, never the reverse, and
`:core:domain` is the platform-agnostic floor everything can see:

```mermaid
graph TD
    app[":app"]
    libF[":feature:library"]
    readerF[":feature:reader"]
    metaF[":feature:metadata"]
    settingsF[":feature:settings"]
    ds[":core:designsystem"]
    data[":core:data"]
    engine[":core:reader-engine"]
    domain[":core:domain"]

    app --> libF
    app --> readerF
    app --> metaF
    app --> settingsF
    app --> ds

    libF --> data
    libF --> ds
    readerF --> engine
    readerF --> ds
    metaF --> engine
    metaF --> ds
    settingsF --> ds

    data --> domain
    engine --> domain
    libF --> domain
```

### The reader engine (the heart)
Define one interface the whole app reads through:
```kotlin
interface ComicSource {
    val pageCount: Int
    suspend fun openPage(index: Int): PageImage   // decoded/streamable bitmap source
    suspend fun metadata(): ComicMetadata?         // from ComicInfo.xml / PDF info / filename
}
```
Implementations: `ZipComicSource`, `FolderComicSource`, and `PdfComicSource` ship in Phase 1; `RarComicSource` and `SevenZipComicSource` slot in behind the same interface in Phase 5. The reader UI never knows which it's using — which is exactly why the deferred formats cost almost nothing to add later.

```mermaid
classDiagram
    class ComicSource {
        <<interface>>
        +pageCount: Int
        +openPage(index) PageImage
        +metadata() ComicMetadata?
    }
    ComicSource <|.. ZipComicSource : Phase 1
    ComicSource <|.. FolderComicSource : Phase 1
    ComicSource <|.. PdfComicSource : Phase 1
    ComicSource <|.. RarComicSource : Phase 5
    ComicSource <|.. SevenZipComicSource : Phase 5
```

**Decode pipeline (where fidelity is won):**
1. Decode **off the main thread**; never block paging.
2. **Subsample** for the screen, then allow tile-based zoom (telephoto) for sharp pinch-zoom.
3. **High-quality downscaling** (proper filtering — no nearest-neighbor aliasing).
4. **Prefetch** ±2 pages; LRU-cache decoded pages; cap memory by `WindowMetrics`.
5. Respect color profiles where possible; correct EXIF orientation.
6. **Two rendering paths behind one engine:** paged modes use telephoto's single-image subsampling; continuous-vertical (webtoon) uses a lazy list of subsampled images so a long strip never loads every page at once. Both pull from the same `ComicSource`.

```mermaid
flowchart TD
    src["ComicSource.openPage(index)"] --> decode["Decode off main thread"]
    decode --> subsample["Subsample to screen<br>high-quality downscale"]
    subsample --> exif["Correct EXIF orientation<br>honor color profile"]
    exif --> mode{"Reading mode?"}
    mode -->|Paged / spread| tele["telephoto single-image<br>tile zoom"]
    mode -->|Continuous webtoon| lazy["Lazy list of<br>subsampled images"]
    tele --> cache[("LRU page cache<br>memory cap via WindowMetrics")]
    lazy --> cache
    cache --> prefetch["Prefetch +/-2 pages"]
```

### Storage on modern Android (call out the gotcha)
Scoped storage means you **cannot freely walk the filesystem**. Use the **Storage Access Framework**: user picks a comics folder with `ACTION_OPEN_DOCUMENT_TREE`, we **persist the tree URI permission**, and we enumerate children via `ContentResolver` queries on the tree (not `DocumentFile`, which is too slow for big libraries). Cache file metadata in Room so we don't re-walk on every launch; do incremental updates.

### Data model (Room, simplified)
`Library(rootUri)` → `Series(id, name, customCover, color, readingDirection, …)` → `Comic(id, seriesId, fileUri, format, pageCount, coverThumb, addedAt, …)` → `ReadProgress(comicId, page, completed, lastReadAt)`; plus `Collection`, `Tag`, `Bookmark`, `Credit`.

Reading direction is read **per-file** from `ComicInfo.xml`, then defaulted at the `Series` level (issues in a series almost always share it) with a per-comic override for the odd exception.

```mermaid
erDiagram
    Library ||--o{ Series : "groups"
    Series ||--o{ Comic : "contains"
    Comic ||--o| ReadProgress : "tracks"
    Comic }o--o{ Collection : "organized into"
    Comic }o--o{ Tag : "labeled"
    Comic ||--o{ Bookmark : "has"
    Comic ||--o{ Credit : "credits"

    Library {
        string rootUri
    }
    Series {
        long id
        string name
        string customCover
        int color
        string readingDirection
    }
    Comic {
        long id
        long seriesId
        string fileUri
        string format
        int pageCount
        string coverThumb
        long addedAt
    }
    ReadProgress {
        long comicId
        int page
        bool completed
        long lastReadAt
    }
```

---

## 6. The build plan — phased steps

Two different axes are at play here, and they're easy to confuse. **Differentiator priority** (Section 2) is what wins users: fidelity, then design, then library. **Build order** below is dependency-driven: you can't design the library screen before the library exists, so library *plumbing* necessarily precedes the library's *design polish*. To keep this from quarantining design into one late phase — which would contradict the priority ranking — the **design system is built continuously from Phase 0**: every phase ships its surfaces using real design-system components, and Phase 3 is a *consolidation and motion* pass, not the first time the app looks good. Tablet-first throughout (see the note after Phase 4 for where that wall ends).

> **Implementation status (2026-08-04):** Phases 0–3.5 are complete, each documented in `docs/features/` — reader engine ([[reader-engine-design]]), library + metadata ([[library-design]]), design + motion ([[design-motion-design]]), the library redesign / browsing half of 3.5 ([[library-redesign-design]]), the reader immersion / reader half of 3.5 ([[reader-immersion-design]]), the downscaled page-thumbnail pipeline that backs the page selector ([[page-thumbnails-design]]), and the reader-gestures direct-manipulation follow-on ([[reader-gestures-design]]). **Phase 5a** (archive format breadth) and **Phase 6** (ship to the device) both landed early and are **complete** — v1.0.4 went end-to-end through the release pipeline on 2026-07-18, closing the secret-bearing/device-bound runbook steps ([[archive-formats-design]], [[ship-to-device-design]], [[ci-release-design]]). **Phase 4 is implementation-complete and device-verified 2026-08-01**, with only Task 10 (design doc + verification matrix + flipping these markers) open. Shipped since: the **reader-tracker** pass (2026-06-30, [[reader-tracker-plan]]); the **§12 polish backlog**, now closed out across waves through 2026-08-03 (✅-flagged per item in §12); **metadata-fetch** standalone ([[metadata-fetch-design]]); the **modal/motion waves** — motion grounding, unified modals, anchored modals, and the two-family modal grammar ([[motion-grounding-design]], [[unified-modals-design]], [[modal-grammar-design]]); and the **test layer** — 605 unit / 129 instrumented / 67 Roborazzi goldens, with `verifyRoborazzi` now a blocking CI gate ([[test-layer-design]]). Per-phase status and any deltas from this plan are flagged inline below (✅ complete · 🔜 in progress / next · ⬜ planned).

### Phase 0 — Foundations *(setup)* ✅ Complete
- Repo, multi-module skeleton **(shipped single-module, package-by-feature — the §5 split is deliberately deferred; the package layout already mirrors it)**, Gradle version catalogs, CI (build + lint + tests).
- Hilt, Room, DataStore, Coil, theming tokens, base navigation.
- Design-system package stub + screenshot-test harness.
- **Milestone:** app launches on a tablet emulator with a themed empty home and a working dark/light + dynamic color. ✅ **Met.**

### Phase 1 — Reader engine & reading surface *(the core)* ✅ Complete
- `ComicSource` abstraction; implement `Zip` + `Folder` + `Pdf` first.
- Decode pipeline: off-thread decode, subsampling, telephoto zoom, prefetch, memory caps.
- Reader UI (tablet): immersive full-bleed page, tap zones, pinch/double-tap zoom, page slider, fit modes (width/height/screen/smart), reading modes (single / **two-page spread** / continuous-vertical webtoon / continuous-horizontal), LTR & RTL.
- Resume position; per-comic settings.
- **Milestone:** open a CBZ/PDF/folder on a tablet and read it with sharp zoom, spreads, and zero jank. *This is the make-or-break milestone — do not move on until fidelity beats Mihon.* ✅ **Met** — shipped across sub-milestones 1a–1c (engine + paged reader, PDF + all four reading modes + LTR/RTL, then fit/zoom polish + prefetch + resume). See [[reader-engine-design]]. *Delta: PDF renders via Android's built-in `PdfRenderer` rather than PDFium (see §3); EXIF-orientation display transform is carried but deferred (telephoto's tiling path doesn't auto-orient).*

### Phase 2 — Library & metadata ✅ Complete
- SAF folder picker + persisted permissions; WorkManager scan with progress UI; incremental updates.
- Cover extraction + thumbnail cache; `ComicInfo.xml` read; filename-parsing fallback; PDF info.
- Room-backed library; series grouping; sort/filter; search; reading-status (unread/in-progress/read).
- Series detail (tablet two-pane): cover, blurb, issue list, "continue reading."
- **Milestone:** point at a folder of 500+ comics → fast scan → browse a real series-grouped library → tap to read. ✅ **Met** — SAF tree scan via a `@HiltWorker` (recursive `ContentResolver` walk, metadata pass, series grouping, semaphore-bounded cover extraction), Room-backed library, `ComicInfo.xml` read + filename-parsing fallback, cover-grid + series-detail UI. See [[library-design]]. *Deltas: one watched root for now (multi-root → Phase 5); series detail pushes a nav route rather than a `ListDetailPaneScaffold` two-pane (→ Phase 4 adaptivity).*

### Phase 3 — Design consolidation & motion pass ✅ Complete
- Elevate the surfaces already built in Phases 1–2 to the full visual system: hero cover grid, cover-driven theming, progress rings, frosted controls, refined empty states. (The components exist from Phase 0 onward; this is where they reach final fidelity, not where they first appear.)
- Shared-element cover→reader transition; M3 Expressive motion throughout; page-turn animations.
- Home screen ("now reading" shelf, recently added, collections).
- Polish micro-interactions; reduced-motion + accessibility pass.
- **Milestone:** side-by-side with Panels (iOS) and Mihon, ours is the best-looking *and* smoothest on a tablet. ✅ **Built** — Bricolage Grotesque display face, brand palette (light/dark/high-contrast), design-system tokens, cover-driven palette theming, `CoverCard`/`CoverRail` home rails, `SharedTransitionLayout` cover→reader transition, Haze glass reader chrome, reduced-motion + high-contrast accessibility. See [[design-motion-design]]. *Delta: M3 `MotionScheme.expressive()` is `internal` in material3 1.4.0, so motion uses the project's own spring specs (`designsystem/Motion.kt`).*

### Phase 3.5 — Design language & immersion *(raising it past "utility")* ✅ Complete
Phase 3 consolidated the system; this pass makes it feel *designed*. Specced in [[design-language-plan]]; this is where the §4 "ambition pass" and the cinematic hero land.

> **Status (2026-06-27): complete.** The **browsing half** shipped in the library redesign ([[library-redesign-design]]) — the cinematic now-reading hero (`HeroCarousel`), the series-detail `HeroBackdrop` header, editorial layout, overlay-title covers, and the pinned cluster. The **reader half** shipped in reader immersion ([[reader-immersion-design]]) — the edge-to-edge melt (`ImmersiveReaderEffect`), long-swipe between volumes (`BoundaryOverpull` + the pure `selectAdjacentComics`), and the expandable page selector (`PageSelector`), with a follow-on downscaled page-thumbnail pipeline ([[page-thumbnails-design]]) giving the selector grid its own small-JPEG cache. As-built notes are inline per bullet below.
- **Cinematic now-reading hero & series header.** Replace the labelled `HeroSpotlight` row and the fit-to-box `SeriesHeader` with one zoomed, full-bleed cover that drifts (ambient Ken Burns parallax + scroll-linked offset, reduced-motion-aware). Title/metadata come off the art; only a progress sliver + resume remain. *(✅ As built: `HeroCarousel` with crossfading blurred backdrop + auto-advance, and the series-detail `HeroBackdrop` header; pure `selectHeroContent` / `selectFeaturedComic` selectors. See [[library-redesign-design]], [[hero-fullbleed-design]].)*
- **Edge-to-edge "melt."** Hero art bleeds up under a transparent status bar behind a top scrim; the reader goes truly fullscreen/immersive (`enableEdgeToEdge`, bars auto-hidden, drawn behind cutout/nav). *(✅ As built: `ImmersiveReaderEffect` drives `WindowInsetsControllerCompat` from chrome visibility — `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` + transient-bars-by-swipe, restored on dispose. See [[reader-immersion-design]] Pillar A.)*
- **Long-swipe between volumes.** Over-pull past the first/last page peeks and opens the previous/next tome in the series — the reader gains series-order context to resolve the neighbour (pairs with the §7 auto-advance). *(✅ As built: `BoundaryOverpull` `NestedScrollConnection` with 0.4× resistance + peek panel, applied to all four reading modes; neighbours resolved by the pure `selectAdjacentComics` over the series order. See [[reader-immersion-design]] Pillar B.)*
- **Atmosphere + editorial layout.** Cover-seeded ambient backdrops, subtle grain/vignette over large color fields, asymmetric / scale-contrasted layout, oversized grotesk type as a graphic element — the §4 ambition-pass moves. *(✅ As built in the library redesign: editorial layout, overlay-title covers, Hanken Grotesk dual-typeface, cover-seeded blurred hero backdrop. See [[library-redesign-design]].)*
- **Expandable page selector.** The bottom-bar `Slider` scrubber expands into a scrollable grid of lazily-decoded page thumbnails for direct jumps, then collapses back. Thumbnails reuse the decode pipeline's subsample path with their own small LRU cache — never decode every page up front. *(✅ As built: `PageSelector` expands the slider into a `LazyVerticalGrid` of lazily-decoded cells, now present in all four modes (webtoon gained a bottom bar for the first time); the spread slider's slot↔page miscalibration was fixed via `leadPageForSlot`. Thumbnails are backed by a dedicated `PageThumbnailStore` — 256-px JPEGs on disk, 32 MB LRU budget, concurrency-capped, sharing `BitmapDownscaler` with cover extraction. A v2 fix decodes thumbnails straight from source via a `ComicSource.pageThumbnail` contract — bypassing the full-res reading-cache step that OOMed on large PDFs — ✅ shipped per [[page-thumbnails-fix-plan]]. See [[reader-immersion-design]] Pillar C, [[page-thumbnails-design]].)*
- **Milestone:** the home, series, and reader surfaces read as a designed gallery rather than a settings list, and the now-reading hero is the screensaver-worthy focal point of the app. ✅ **Met.**

> **Follow-on (shipped 2026-06-27/28, not blocking Phase 4):** a focused **reader-gestures** pass — drag-down-to-dismiss, drag-up page grid, long-press page-actions sheet — layered direct-manipulation gestures over the touch surface this phase built. See [[reader-gestures-design]]. (One sub-item, the drag-to-dismiss backdrop reveal, remains deferred — see §12 Polish backlog.)
>
> **Next follow-on (✅ shipped 2026-06-30):** a **reader-tracker** pass replaced the bare bottom `Slider` with a cover-seeded `PageTracker` scrub bar (numerals row, hairline rail, scrub card, RTL/webtoon-aware), alongside a cover-seeded reader UI theme (`CoverSeedColor`). Specced in [[reader-tracker-plan]].

### Phase 4 — Window adaptivity for the Tab S11 *(phone/foldable: deferred)* 🔜 In progress

> Full implementation spec: [[window-adaptivity-plan]]. **Shipped + device-verified (2026-07-18):** collapse spreads on *window width*, not device orientation (Pillar A), plus resize survival via `configChanges` (Task 0). **Rejected on device (2026-07-25):** the canonical `ListDetailPaneScaffold` two-pane for the library (Pillar B) — it crammed the editorial library into a ~360dp column; series detail stays a pushed route, closing the Phase 2 series-detail deferral at line 334 with that decision instead of a two-pane. **Also shipped:** keyboard navigation for the Book Cover Keyboard / DeX (Pillar C, `6430fe5`), and re-asserted immersion + the `1800.dp` max-content-width cap on very wide/DeX windows (Pillar D, `8a72d56`/`bfee0ef`). **Device-verified 2026-08-01** on a real Tab S11 Ultra, which found and fixed a grid focus-drop bug (`5879576`). **Remaining: Task 10 only** — write `window-adaptivity-design.md`, run the Tab S11 verification matrix, and flip these markers. Known unfixed gap: arrow-key traversal in the page grid lands focus on the wrapping `Column`, not a cell.

- **Required even on one device:** handle the Tab S11's own configurations — portrait vs landscape, split-screen multi-window, and DeX on an external monitor — via responsive dp layouts and `WindowSizeClass`. The reader must survive being resized (don't assume full-screen); spreads collapse to a single page in narrow windows.
- DeX / Book Cover Keyboard: wire up keyboard shortcuts for paging and navigation.
- **Deferred:** compact-phone single-pane layouts and foldable hinge handling — not built unless the app ever targets those devices. The adaptive structure above means adding them later is cheap.
- **Milestone:** flawless across rotation, split-screen, and DeX on the Tab S11.

### Phase 5 — Breadth & power features 🔜 In progress (5a + metadata-fetch complete)

> **Read [[phase5-remainder-plan]] first (2026-08-04).** It re-baselines 5b–5e against the current codebase and **supersedes** [[page-filters-plan]], [[library-power-plan]], [[reader-power-plan]] and [[spen-annotation-plan]] wherever they disagree; its §1 is a 20-row audit of where those four went stale (Room is at v6 not v2, Room has no `@Fts5`, `CoverRail`/`DockedSearchBar`/Material modals are all retired, the reader is an overlay not a nav destination). The four remain as history.
>
> Original sub-milestone specs (one independently-shippable plan each): [[archive-formats-plan]] (5a, ✅ implemented — see [[archive-formats-design]]), [[page-filters-plan]] (5b), [[library-power-plan]] (5c), [[reader-power-plan]] (5d), and the optional [[spen-annotation-plan]] (5e). The metadata editor / MangaDex auto-fetch scope originally folded into 5d shipped standalone ahead of the rest of Phase 5 as [[metadata-fetch-plan]] (✅ implemented — see [[metadata-fetch-design]]) and took Room migration `v1 → v2` on its own. The sub-milestones below mirror those docs and each builds and verifies independently. This phase also closes the Phase 4 deferrals (volume-key paging, per-series settings, multiple library roots).

#### 5a — Format breadth: CBR/CB7/CBT ✅ Complete
- **`RarComicSource`** (junrar for RAR4). `ArchiveFormat` extended to distinguish RAR4 from RAR5
  at the byte level (bytes 4–6 discriminate; 8 magic bytes already read). RAR5 → clear error + offer convert.
- **`SevenZipComicSource`** (Commons Compress `SevenZFile`; already on the classpath).
- **`TarComicSource`** (Commons Compress `TarFile`; extension-detected `.cbt` / `.tar`).
- **Convert-on-import worker** (`ConvertComicWorker`, WorkManager): extracts CBR/CB7/CBT to a CBZ in app
  cache via raw-byte copy (no re-encode), writes back via SAF, triggers a partial re-scan. Offered from
  the reader error screen and library context menu. The factory's `UnsupportedComicFormatException`
  stubs for RAR/7z (left in Phase 1) are replaced by real sources behind the same `ComicSource` interface.
- ✅ **Built (2026-06-28):** all four bullets shipped as specced — `RarComicSource`, `SevenZipComicSource`,
  `TarComicSource`, and `ConvertComicWorker` behind `ComicSource`, with RAR4/RAR5 byte-level discrimination
  and a RAR4 test fixture reverse-engineered from junrar internals. See [[archive-formats-design]].

#### 5b — Page filter pipeline ✅ Complete

> ✅ **Shipped** (page filters + auto-crop) — see [[page-filters-design]] and the reader display /
> filter panel passes ([[reader-display-panel-design]]). The bullets below are the original spec;
> [[phase5-remainder-plan]] §1 audits where they drifted.
- **`PageFilterSpec`** model (grayscale, sepia, brightness, contrast, saturation, denoise, sharpen, autoCrop).
- **Color-matrix filters** (grayscale/sepia/brightness/contrast/saturation) composed into a single
  `ColorMatrix` → `Modifier.graphicsLayer { colorFilter = ... }` on `PageImageSurface`. GPU-composited;
  no cache bloat, no image re-encoding.
- **Spatial filters**: denoise via `BlurEffect` (API 31+); sharpen via a compile-once AGSL
  `RuntimeShader` (API 33+, safe at min SDK 34). Both applied via `graphicsLayer { renderEffect = ... }`.
- **Auto-crop**: fast 128-px-wide bitmap scan for content bounding box on first load; result cached in
  memory per `(comicId, pageIndex)`; applied via telephoto alignment/scale adjustment.
- **`FilterSettingsStore`** (Preferences DataStore): global defaults + per-comic overrides, same pattern
  as `ComicSettingsStore`. Filter panel opened from the reader chrome. (Not a Material
  `ModalBottomSheet` — the in-window `GlassSheet` family replaced those in [[unified-modals-design]].)

#### 5c — Library power features
- **Multiple watched roots**: `LibraryViewModel` already observes all `getLibraries()` rows; the
  `firstOrNull()` simplification from Phase 2 is removed. "Remove root" action added.
- **Collections** (user-defined groups of series): `CollectionEntity` + `CollectionComicCrossRef`;
  collections rail on library home, context-menu picker, collection detail screen. (The rail can no
  longer "reuse `CoverRail`" — that composable was deleted in polish-10; see
  [[phase5-remainder-plan]] §5.9.)
- **Tags**: `TagEntity` + `ComicTagCrossRef`; populated from `ComicInfo.xml` `<Genre>/<Tags>` on scan
  and user-created; filter chips in the library search/filter sheet.
- **Series metadata overrides**: new columns on `SeriesEntity` — `sort_name`, `custom_color`,
  `custom_cover_uri`, `reading_mode_override`, `fit_mode_override` — editable via a "Series settings"
  sheet on the series detail screen.
- **Per-series settings** (Phase 4 D2 deferral): `SeriesSettingsStore` (DataStore). Load cascade in
  the reader: per-comic → per-series → window-derived default. "Apply to all issues?" prompt on manual
  mode change.
- **Full-text search**: ⚠️ *Superseded — see [[phase5-remainder-plan]] §5.3 for the live spec.* This
  bullet originally specified an `@Fts5` virtual table wired to a `DockedSearchBar`. **Room has no
  `@Fts5`** (only `Fts3`/`Fts4`), and `DockedSearchBar` was retired in polish-14. As built, 5c-A uses a
  standalone `comics_fts` **FTS4** table plus persisted `comics.writer`/`penciller`/`genre` columns,
  behind `MIGRATION_6_7`, replacing the `LIKE` query already backing `FloatingGlassSearchField`.
- **Duplicate detection**: `SeriesDao` query for `(series_name, issue_number)` pairs with count > 1;
  "Duplicates" filter chip; "Remove from library" action (no file deletion).
- **Backup/restore**: WAL checkpoint + ZIP of the Room db file + DataStore prefs files, written to a
  SAF URI. Restore copies the files back and restarts the process. Settings screen.
- **Room migration**: ⚠️ *Superseded — the schema has moved on.* This bullet assumed a single
  `v2 → v3` migration off [[metadata-fetch-plan]]'s state. Room is now at **v6**, and 5c is split
  across several migrations starting at `MIGRATION_6_7` (5c-A Search). See [[phase5-remainder-plan]]
  §5.1 for the current migration ladder.

#### 5d — Reader power features
- **Bookmarks**: `BookmarkEntity` (comicHash, pageIndex, label, createdAt); bookmark icon in reader
  chrome; `BookmarkSheet` listing bookmarks with tap-to-seek + swipe-to-delete. (Migration number
  stale — Room is at v6; see [[phase5-remainder-plan]] §5.1.)
- **Volume-key paging** (Phase 4 D8 deferral): opt-in setting; `MainActivity.dispatchKeyEvent`
  intercept (outside Compose's key pipeline); `VOLUME_DOWN` = next, `VOLUME_UP` = prev; fires only
  when the reader is the foreground destination.
- **Incognito reading**: toggle in reader chrome; suppresses `ReadProgress` writes and "Continue
  reading" rail visibility while active.
- **App lock**: `BiometricPrompt`-gated lock screen wrapping `YattaNavHost`; locks on `ON_STOP`;
  "App lock" toggle in Settings.
- **Metadata editor + MangaDex auto-fetch**: ✅ shipped standalone as [[metadata-fetch-plan]] ahead of
  the rest of Phase 5 — no longer part of this sub-milestone's task list. MangaDex network client
  (Retrofit + kotlinx.serialization), search + match review UI, `ComicInfo.xml` write-back
  (`CbzMetadataWriter`, temp-then-replace, SAF write permission upgrade), `MetadataWriteWorker`, and the
  manual editor correction layer, all behind Room migration `v1 → v2` (its own `mangadex_id` /
  `metadata_source` / `summary` / `status` `SeriesEntity` columns).

#### 5e — S Pen annotation (optional, Tab S11)
- **Annotation overlay** (`AnnotationCanvas`): transparent Compose Canvas above each page; captures
  `PointerType.Stylus` ink events while touch events pass through to telephoto zoom. Strokes stored as
  normalized-coordinate point lists in `AnnotationEntity` (Room — isolated and skippable; migration
  number stale, see [[phase5-remainder-plan]] §5.1).
- **Hover preview**: stylus hover over a cover card or page thumbnail triggers a popup preview at the
  stylus position.
- **Region-select zoom**: stylus long-press + drag draws a selection rectangle; on release, telephoto
  animates to fill the selected region. No Bluetooth S Pen button (excluded per §1a constraint).

**Milestone:** feature-complete **local** reader — the v1 we recommend shipping.

### Phase 6 — Ship to the device (personal) ✅ Complete
- Build a **signed release APK** with a real release keystore (not debug) so R8/minification and Baseline Profiles are active — then sideload via Android Studio or `adb install`.
- No Play Store, store listing, data-safety form, or review needed; iterate and re-install freely.
- Keep crash/ANR visibility for yourself (e.g. local logcat or a lightweight self-hosted crash log).
- **Milestone:** the reader runs as a proper release build on your Tab S11. *(If you later decide to publish, the Play Store track — AAB, Play App Signing, data-safety declaration, staged rollout — slots in here as added scope.)*
- *(🔜 Pulled forward, implemented 2026-07-01 ahead of Phase 4/5b–e — see [[ship-to-device-design]]. Release signing (release-scoped fail-loud gate, not a config-time error), R8 + resource shrinking, the `:baselineprofile` Macrobenchmark module, and the `release.yml` tag-triggered GitHub Actions workflow are all wired and build-verified. **Deltas:** `androidx.benchmark`/`androidx.baselineprofile` needed the pre-release `1.5.0-alpha06` — AGP 9.0.1 removed the `TestExtension` API the latest *stable* release (1.4.1) depends on; revisit pinning to stable once one ships. **Follow-on (2026-07-01):** a release-automation script + explicit versioning landed, and the build now carries a real version (v1.0.1, versionCode 2) bumped per release.)*

### Phase 7 — Connectivity *(post-1.0, optional)* ⬜ Planned
- **OPDS** + Kavita/Komga browsing and download; SMB/WebDAV.
- Optional cross-device progress sync (own backend or file-based).
- Ships as a 1.x update on its own release train — it does not gate the initial launch.
- **Milestone:** cross-device / server-backed reading.

---

## 7. Reading-experience spec (detail)

- **Reading modes:** single page; two-page spread (with "first page alone/cover" toggle and gap handling); continuous vertical (webtoon); continuous horizontal; **guided panel-by-panel** (a later nice-to-have — auto or manual panel hops).
- **Direction:** LTR (western) / RTL (manga) auto-detected from the `ComicInfo.xml` `Manga` field; vertical/continuous (webtoon) detected heuristically since the stable schema can't encode it. Remembered per series.
- **Fit:** fit-width, fit-height, fit-screen, smart-fit (fills without cropping art), free zoom.
- **Navigation:** edge tap zones, swipe, volume-key paging, keyboard shortcuts (DeX / Book Cover Keyboard), pinch zoom, double-tap to fit/zoom, long-press (or S Pen) for panel actions. **Long-swipe at a volume boundary** — an over-pull past the first/last page — peeks and then opens the previous/next tome in the series (the gesture form of the auto-advance below; the reader carries series-order context to resolve the neighbour). *(✅ Shipped Phase 3.5 via `BoundaryOverpull` + `selectAdjacentComics`, on all four reading modes. Volume-key paging and keyboard shortcuts remain Phase 4/5 deferrals; long-press page actions shipped via the reader-gestures pass — [[reader-gestures-design]]. The follow-on reader-tracker pass — the cover-seeded `PageTracker` scrub bar — ✅ shipped 2026-06-30 per [[reader-tracker-plan]].)*
- **Expandable page selector.** The bottom scrubber is a slider by default; expanding it (tap / drag up) reveals a scrollable **grid of page thumbnails** for direct jumps, then collapses back to the slider. Thumbnails are decoded lazily as the grid scrolls (reusing the subsample path + a small LRU cache) — never all pages at once. *(✅ Shipped Phase 3.5 as `PageSelector`, backed by a dedicated downscaled `PageThumbnailStore` (256-px JPEGs, 32 MB LRU, concurrency-capped, sharing `BitmapDownscaler` with cover extraction). See [[reader-immersion-design]], [[page-thumbnails-design]]; the source-decode v2 fix — `ComicSource.pageThumbnail`, direct small-bitmap PDF render — ✅ shipped per [[page-thumbnails-fix-plan]]. The same grid is now reused outside the reader as `PageThumbnailGrid`, backing the standalone `SeriesPageGridScreen` — see §12.)*
- **Comfort:** brightness slider, true-black/night, sepia, grayscale, keep-screen-on, **true fullscreen immersive (edge-to-edge, system bars auto-hidden, drawn behind cutout/nav)**, page-number/% indicator, chapter/issue auto-advance within a series. *(✅ True fullscreen immersive shipped Phase 3.5 via `ImmersiveReaderEffect`. Sepia/grayscale page filters are the Phase 5b page-filter pipeline.)*
- **Quality:** subsampled sharp zoom, high-quality downscale, EXIF orientation fix, no upscaling artifacts.

## 8. Library spec (detail)

- Multiple watched folders; fast initial + incremental scans; clear progress.
- Beautiful cover grid; adjustable density; cover/title/list views.
- Series auto-grouping; custom covers, colors, sort names.
- Smart sort (added, title, series, last read, page count) and filters (status, format, tag, unread count).
- Full-text search across titles/series/credits.
- Collections & tags; reading status; "continue" rail; duplicate detection.
- Metadata editor (write `ComicInfo.xml`); batch edit.
- Backup/restore; per-library settings.

---

## 9. Risks & gotchas (plan around these now)

| Risk | Mitigation |
|---|---|
| **RAR5 / CBR** decoding gaps | junrar (RAR4) + native unrar; **convert-on-import to CBZ**; clear messaging on unsupported files |
| **SAF performance** on big libraries | Query tree URIs via ContentResolver (not DocumentFile); cache in Room; incremental scans |
| **OOM on huge pages** (double-page 4K scans) | Subsampling + tiling (telephoto), memory caps from WindowMetrics, aggressive recycling |
| **Scaling/quality complaints** (the #1 competitor weakness) | High-quality filters, subsample-then-tile, never nearest-neighbor; QA on awkward page sizes |
| **Tablet layouts feeling like stretched phone UIs** | WindowSizeClass + canonical list-detail from day one, not retrofitted |
| **Format zoo** | Single `ComicSource` abstraction; add formats behind it without touching UI |
| **Color management** | Honor embedded profiles where feasible; sane sRGB default |
| **Play policy / data-safety** | Local-first = minimal data collection; declare honestly; lean into privacy as marketing |
| **Maintenance distrust** (ComicRack's fate) | Public roadmap, regular releases, consider open-sourcing the engine for trust |

## 10. Testing & QA

- Unit tests for each `ComicSource` against a corpus of weird real files (mixed image types, nested folders, broken archives, RAR5, giant pages, missing/odd `ComicInfo.xml`, RTL manga).
- Flow tests (Turbine) for library/scan logic.
- Compose UI tests for reader gestures and library navigation.
- **Screenshot tests** (Roborazzi/Paparazzi) across size classes — the visual system is a feature, so regression-test it.
- Performance: scan time on 1k+ comics, page-decode latency, scroll jank (Macrobenchmark + Baseline Profiles), memory under sustained zoom.
- Device matrix: the **Galaxy Tab S11** in its real configurations — portrait, landscape, split-screen multi-window, and DeX. (No foldable/phone/low-RAM devices to test, but memory-under-zoom testing stays — per-app heap limits bite regardless of the device's 12 GB.)

## 11. Sequencing summary

**Phase 0** Foundations → **Phase 1** Reader engine + fidelity (prove it beats the field) → **Phase 2** Library + metadata → **Phase 3** Design consolidation + motion → **Phase 3.5** Design language & immersion (cinematic hero, edge-to-edge melt, boundary over-pull) → **Phase 4** Window adaptivity (rotation/multi-window/DeX) → **Phase 5** Format breadth + power features → **Phase 6** Ship to the device → **Phase 7** Connectivity (post-1.0, optional).

```mermaid
flowchart TD
    P0["Phase 0<br>Foundations"] --> P1["Phase 1<br>Reader engine<br>+ fidelity"]
    P1 --> P2["Phase 2<br>Library<br>+ metadata"]
    P2 --> P3["Phase 3<br>Design<br>+ motion"]
    P3 --> P35["Phase 3.5<br>Design language<br>+ immersion"]
    P35 --> P4["Phase 4<br>Window<br>adaptivity"]
    P4 --> P5["Phase 5<br>Breadth<br>+ power"]
    P5 --> P6["Phase 6<br>Ship to device<br>(usable v1)"]
    P6 -.->|post-1.0, optional| P7["Phase 7<br>Connectivity"]

    DS["Design system: built continuously from Phase 0"] -.-> P0
    DS -.-> P1
    DS -.-> P2
    DS -.-> P3
    DS -.-> P35
```

Build the thing that's hardest to fake (rendering quality and feel) first; everything else is assembly around a great reading core. The usable v1 lands at **Phase 6**; Phase 7 is a later, optional add.

---

## 12. Polish backlog (deferred refinements)

A running list of refinements deliberately deferred to a dedicated **polishing pass** (most naturally folded into the Phase 4/5 work on the library and reader surfaces). Captured here so they aren't lost; none block the current phase. *(Started 2026-06-28 during the reader-gestures work.)*

> **Now specced (2026-06-30):** each item below has an independently-shippable plan in `docs/features/polish-XX-<name>/`, linked inline. The cover-resolution item keeps its existing [[cover-resolution-plan]]; the rest are numbered `polish-01`…`polish-09`. Several library items deliberately share a plan (the three corner-badge items map to [[polish-03-card-badges-plan]]; the two recently-added items to [[polish-06-recently-added-plan]]).
>
> **Added (2026-07-01), not yet specced:** five more items folded in below — cover layout, cover long-press, button uniformization, a colour/legibility clarity pass, and a first cut at a settings screen. These are captured as backlog entries only; they'll get `polish-10`+ plans when scoped.
>
> **First wave shipped (2026-07-01 → 07-02):** six of the specced plans have been implemented and are ✅-flagged inline below — [[cover-resolution-plan]] (see [[cover-resolution-design]]), [[polish-03-card-badges-plan]], [[polish-04-series-read-affordances-plan]], [[polish-05-series-page-grid-plan]], [[polish-06-recently-added-plan]], and [[polish-08-title-standardisation-plan]]. [[polish-01-drag-to-dismiss-reveal-plan]] and [[polish-02-series-card-cover-plan]] shipped later as byproducts of the motion-grounding and multiple-library-roots passes respectively; [[polish-09-string-externalisation-plan]] closed as a clean audit (no changes needed); [[polish-07-hero-height-plan]] closed 2026-07-18 with the existing proportion confirmed on device. Of the five 2026-07-01 unspecced items, cover layout and cover long-press got their own `polish-10`/`polish-11` plans and shipped (2026-07-04/05); button uniformization and the clarity pass shipped 2026-07-16/17 as byproducts of the unified-controls pass, without ever getting a dedicated plan. Still open: the settings screen.

**Reader**
- **Drag-to-dismiss reveal.** The drag-down-to-dismiss gesture (shipped in [[reader-gestures-design]]) currently exposes a black void behind the receding page — the library isn't composed behind a `NavHost` destination, so there is nothing real to reveal. A surface-toned backdrop + lifted-card stand-in was tried (2026-06-28) and does **not** read well on device. The real fix needs the library actually visible beneath: either make the reader an **overlay within the library composition** (the standard photo-viewer pattern) or move to Navigation 3 / `NavDisplay` predictive-back rendering (which would also only cover the system edge-swipe, not the in-content drag). Deferred until the navigation/adaptivity rework in Phase 4. *Specced in [[polish-01-drag-to-dismiss-reveal-plan]].* *✅ Shipped as a byproduct of the motion-grounding pass — the reader is now an `AnimatedContent` overlay above the still-composed library/series screen, with a black backdrop that fades via `1f - exitProgress` as the page is dragged, replacing the stand-in.*

**Library & series**
- **Cover resolution upgrade.** Library/hero covers are all served from the same 256px artifact sized for the in-reader page-grid (`THUMB_TARGET_PX`), so the sharp foreground `HeroCarousel` cover and large grid cards visibly upscale-blur on tablet. Specced in [[cover-resolution-plan]]: a dedicated `COVER_THUMB_TARGET_PX = 960` constant, wired into `CoverThumbnailExtractor`, with a thumbnails-directory rename to force regeneration on next rescan (no Room migration). *✅ Shipped 2026-07-01 as specced, plus a cache-migration hook in `DatabaseModule` — see [[cover-resolution-design]].*
- **Series card — explicit read affordance.** On a series card, add a start/continue-reading button while the card body still navigates to series detail (two distinct targets on one card). *Specced in [[polish-04-series-read-affordances-plan]].* *✅ Shipped 2026-07-01: `CoverCard` gained an optional `onReadClick` affordance, with the target resolved by the pure, unit-tested `selectReadTarget` selector (in-progress volume, else first unread).*
- **Series detail — card vs. page-grid split.** On series detail, tapping the card starts/continues reading; a separate button opens a **page-grid screen** scrolled so the current (or first) page is in view. *Shares its bones with the in-reader `PageSelector`:* the grid body (`ExpandedGrid` + `PageThumbnailCell`) is already written against a source-agnostic seam (`thumbnailFile`/`pageCount`/`currentPage`/`onSeekTo`) — extract it as a shared component rather than rebuilding. The standalone screen only adds the plumbing the reader gets for free: a thumbnail provider for a *not-currently-open* comic (reuses `ComicSource.pageThumbnail` + `PageThumbnailStore`), `currentPage` from `ReadProgress`, and a new "open reader at page N" nav capability (the reader route has no start-page arg today). *Specced in [[polish-05-series-page-grid-plan]].* *✅ Shipped 2026-07-01: the grid body was extracted from `PageSelector` into the shared `PageThumbnailGrid`, the standalone `SeriesPageGridScreen` + `SeriesPageGridViewModel` landed, and the reader route/`ReaderEvent.Open` gained the `startPage` argument.*
- **"Recently added" rail.** Give the recently-added section a **"See all"** affordance and house it in a proper panel/container rather than a bare rail. *Specced in [[polish-06-recently-added-plan]].* *✅ Shipped 2026-07-02 — see the group-by-series item below for the full as-built.*
- **Series volume-count indicator.** On a series card, show the number of volumes it contains (e.g. a top-right badge). *Specced in [[polish-03-card-badges-plan]].* *✅ Shipped 2026-07-01 as the design-system `CoverBadge` (`CoverBadges.kt`).*
- **Volume page-count indicator.** On a volume/comic card, show its page count (e.g. a top-right badge). *Specced in [[polish-03-card-badges-plan]].* *✅ Shipped 2026-07-01 via the same `CoverBadge`.*
- **"Recently added" — group by series + read-next.** Group the recently-added covers **by series** instead of listing individual volumes; tapping a cover opens the **series detail**, and the series surface gains a button to **read the first unread volume**. (Refines the "Recently added" rail and "Series card — explicit read affordance" items above.) *(2026-06-30)* *Specced in [[polish-06-recently-added-plan]].* *✅ Shipped 2026-07-02: the pure `selectRecentlyAddedSeries` selector dedupes recents to series (unit-tested alongside `selectReadTarget`), the home section shows series covers opening series detail, and "See all" opens the new full-screen `RecentlyAddedScreen` (own `RecentlyAddedViewModel`, 200-item window).*
- **Series cover = first or in-progress tome.** On the home/main screen, a series' displayed cover should be either its **first tome's** cover or, when the series is in progress, the **currently-reading volume's** cover (driven by `ReadProgress`). *(2026-06-30)* *Specced in [[polish-02-series-card-cover-plan]].* *✅ Shipped as a byproduct of the multiple-library-roots pass — `SeriesDao`'s stats queries `COALESCE` a correlated in-progress-volume subquery ahead of the `cover_comic_id` cover.*
- **Read-volume checkmark badge.** In series detail, mark already-read volumes with a **checkmark-style badge** on their cover. *(2026-06-30)* *Specced in [[polish-03-card-badges-plan]].* *✅ Shipped 2026-07-01 as `CoverCheckBadge` (read-state driven).*
- **Taller top panel?** Consider making the home top panel / hero taller — to evaluate on device. *(2026-06-30)* *Specced in [[polish-07-hero-height-plan]].* *✅ Evaluated on device 2026-07-18 — the existing `rememberHeroHeight()` proportion (`0.40f`, `coerceIn(220.dp, 600.dp)`) already reads well; no change made.*
- **Cover layout revisit.** Re-evaluate cover/card layout on the library and series-detail grids (proportions, spacing, overlay-title placement) once the cover-resolution and card-badge work has landed — open to a fresh pass rather than incremental tweaks. *(2026-07-01)* *Specced in [[polish-10-cover-layout-revisit-plan]] (audit + overlay-slot contract + geometry unification + `CoverCard` API tidy). ✅ Shipped 2026-07-04 — see [[polish-10-cover-layout-revisit-design]].*
- **Cover long press for options.** Give library/series covers a long-press action sheet, mirroring the reader's existing `PageActionsSheet` pattern (Share / Info / Set as cover / Bookmark) — likely surfacing per-comic or per-series actions (e.g. mark as read, remove from library). *(2026-07-01)* *Specced in [[polish-11-cover-long-press-actions-plan]] (pure action model + `CoverActionsSheet`; durable "remove from library" deferred to [[library-power-plan]]).*
- **Multiple library roots.** Yatta is single-root only today — `LibraryRepository.addLibraryRoot()` deletes the existing library before inserting a new one, and `LibraryViewModel` collapses to `getLibraries().firstOrNull()`, so picking a second folder replaces the first instead of adding to it. Already scoped as Phase 5c in [[library-power-plan]] ("Multiple watched roots": drop the `firstOrNull()`, union series across roots, add a "Remove root" action) — flagged here too since it hasn't shipped. *(2026-07-01)* *Carved out to ship standalone (no schema change) in [[polish-12-multiple-library-roots-plan]]; [[library-power-plan]] keeps the rest of its `v2 → v3` scope.* *✅ Shipped 2026-07-05 — see [[polish-12-multiple-library-roots-design]].*
- **Metadata editor as a modal sheet.** `MetadataEditScreen` is still a full-page nav destination that pops the user off `SeriesDetailScreen`, unlike every sibling action (`CoverActionsSheet`, `PageActionsSheet`, `ManageLibrariesSheet`), which stay inline as bottom sheets. A three-option design review (Grouped Sheet / Tabbed Editor / Property List + Micro-edit) picked the Grouped Sheet. *(2026-07-06)* *Specced in [[polish-13-metadata-edit-sheet-plan]] (fields regrouped into Identity/Credits & details/Reading sections; assisted-injected `MetadataEditViewModel` + a reusable scoped-`ViewModelStoreOwner` helper replace the nav-arg `SavedStateHandle`). ✅ Shipped 2026-07-07 — see [[polish-13-metadata-edit-sheet-design]].*
- **Library search redesign.** Search is the last library surface on stock Material chrome: an ad-hoc translucent circle trigger that flips to a Material 3 `DockedSearchBar`, off the `FloatingGlass` language the rest of the app speaks, with no clear button and no match count. A three-direction design review (Glass Morph / Command Sheet / Standing Bar) picked Glass Morph. *(2026-07-15)* *Specced in [[polish-14-library-search-plan]] (search becomes a `FloatingGlass` pill that morphs into a full-width field; clear (×) + live match count; the pinned cluster migrates onto `FloatingGlass` as a by-product; built as a container so the Command Sheet's result rows are additive later). Command Sheet / Standing Bar kept as documented future directions.* *✅ Shipped 2026-07-18, device-verified — `FloatingGlassSearchField` + `LibraryTopBar`, shipped as an `AnimatedContent` cross-fade (the `sharedBounds` morph stretch stayed a documented future enhancement) — see [[polish-14-library-search-design]].*

**Design system & visual consistency**
- **Button uniformization and redesign.** Audit buttons across library, series detail, and reader chrome for inconsistent shape/size/emphasis and consolidate onto a shared design-system component set. *(2026-07-01)* *✅ Shipped 2026-07-16/17 as a byproduct of the unified-controls pass — `YattaButton`/`YattaField`/action-sheet component set replacing ad-hoc buttons app-wide. Never formally specced as its own polish-XX plan.*
- **Clarity pass.** Address colour clashing and low-contrast/unreadable text spotted across cover-driven theming (hero backdrops, overlay titles, badges) — likely a contrast/legibility audit against the dynamic per-cover palette. *(2026-07-01)* *✅ Shipped 2026-07-16/17 as a byproduct of the unified-controls pass — seed-contrast guardrail v5 plus the theme-level root `Surface` fix for the `LocalContentColor = Color.Black` trap that made text unreadable over cover-derived palettes. Never formally specced as its own polish-XX plan.*

**Settings**
- **Settings screen.** The `ui/settings/` package is currently unimplemented — stand up a real settings screen. Candidate items to decide scope on: library grid size (density), default reading direction (LTR/RTL), and whether dynamic (cover-derived) colour theming can be toggled off. *(2026-07-01)* *Specced in [[polish-19-settings-plan]]. ✅ Shipped 2026-07-24 — `AppSettingsStore` (DataStore) behind an `AppSettings` model, a gear entry point in the library top bar opening a `GlassSheet` with Storage (cache size + Clear) / Reading (default LTR/RTL) / Appearance (reduce motion) groups — see [[polish-19-settings-design]]. **Never device-verified.** Grid-density and theming-toggle scope not built; license/attribution (§13.3 item 4) still needs its own row in this sheet.*

**Content & copy**
- **Title standardisation.** Normalise displayed names to drop redundant trailing info — render a clean `Series name — Vol. NN` (or `Tome NN` / `Chapter NNNN`) form rather than the raw filename-derived string. *Specced in [[polish-08-title-standardisation-plan]].* *✅ Shipped 2026-07-02 as `model/ComicDisplayName.kt`, wired into the hero carousel and series detail.*
- **String externalisation audit.** Review hardcoded user-facing strings still living in Kotlin and move them into `strings.xml` (per CLAUDE.md → "No hardcoded strings"). *Specced in [[polish-09-string-externalisation-plan]].* *✅ Closed 2026-07-18 — re-audit confirms the codebase is clean; the only non-preview hardcoded string (`ComicDisplayName`'s `"Vol. NN"`) is explicitly deferred to [[polish-08-title-standardisation-plan]], already shipped. No `strings.xml` changes needed.*

---

## 13. Google Play publication & release readiness

*(Analysis 2026-07-24. This is the **public Play Store track** Phase 6 deliberately deferred — "if you later decide to publish … the Play Store track slots in here as added scope." Phase 6 shipped the *personal* signed-release pipeline ([[ship-to-device-design]], [[ci-release-design]]); this section is the gap between that and a confident public 1.0. Nothing here is a code phase yet — it's the launch-readiness checklist.)*

**Verdict: feasible, no architectural blockers — but not yet release-*complete*.** The riskiest-looking trait (a local comic reader that touches MangaDex) is actually low-risk because of *how* it's built. The remaining work is (A) packaging + Play Console paperwork and (B) a short list of "official app" quality blockers. Realistic gap to a confident public launch: ~1–2 focused sessions of engineering plus the platform's own testing runway.

### 13.1 Why the policy risk is low (de-riskers already in place)

- **SAF-only storage** — `ACTION_OPEN_DOCUMENT_TREE` + persisted URI grants (`SafPermissions.kt`), **no** `MANAGE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`. The single biggest de-risker: All-Files-Access is the most common comic/file-app rejection and a manual-review trigger. Yatta sidesteps it entirely.
- **One permission: `INTERNET`** (normal, non-dangerous). No sensitive-permission disclosure forms.
- **MangaDex is metadata + cover thumbnails only** — search + aggregate, no chapter/page download. This is the sharp line between Yatta and the aggregator apps Google *has* removed (Tachiyomi-style piracy-source downloaders): Yatta reads the user's own files.
- **No accounts, analytics, or ad SDK** — the data-safety declaration is near-trivial.
- **No GPL contamination** — RAR4 is pure-Java junrar (no native libunrar); the rest is Apache-2.0/permissive.
- **`targetSdk 36`** clears Play's target-API bar with headroom.

### 13.2 Packaging & Play Console requirements ⬜

| Item | State | Note |
|---|---|---|
| **AAB build** (`bundleRelease`) | ⬜ CI builds a signed APK only | Play requires an App Bundle for new apps; the signing gate already handles `:app:bundleRelease` |
| **Play App Signing** | ⬜ | Google holds the app signing key; the current release keystore becomes the **upload key** |
| **Privacy policy URL** | ⬜ none exists | Required (INTERNET + title queries leave the device). Light content: sends chosen titles to MangaDex, fetches covers, no personal data |
| **Data safety form** | ⬜ | Declare the MangaDex round-trip; no personal/identifier collection |
| **Content rating (IARC)** | ⬜ | Answer honestly: renders *user-provided local files*, ships no content itself (like a gallery/ebook reader) |
| **Store listing assets** | 🔶 icon exists | Still need feature graphic, **phone + 7"/10" tablet screenshots**, short/full descriptions |
| **Developer account** | ⬜ $25 one-time | **If a personal account created post-Nov-2023: 20 opted-in testers running a closed test for 14 continuous days before production access** — the dominant *timeline* gate |
| **64-bit / native libs** | ✅ effectively | No bundled `.so` from the app (junrar pure-Java; PDF via platform `PdfRenderer`) — confirm the PDF path ships no native decoder |

### 13.3 Pre-launch quality blockers ⬜ (ranked by consequence)

The difference between "works on my Tab S11" and "safe in front of strangers on hardware you've never seen." Most-consequential first:

1. **Crash visibility.** ⬜ No `UncaughtExceptionHandler`, no crash log/reporter. Play exposes untested device diversity; today you'd be blind to every field crash. Fix first — a crash ring-buffer + a viewer row also closes Phase 6's last open bullet (§Phase 6, "crash/ANR visibility"). *Full plan written (not yet built): [[crash-visibility-plan]].*
2. **Backup/restore, and lossy reinstall.** ⬜ SAF grants + Room DB don't survive a reinstall (or a lost keystore) — "updated the app and my library vanished" is a 1-star generator. At minimum handle it gracefully; ideally ship the [[library-power-plan]] backup slice.
3. **Settings screen.** ✅ Shipped 2026-07-24 as [[polish-19-settings-design]] — Storage/Reading/Appearance groups off a gear icon in the library top bar (§12 backlog item). **Never device-verified.** Still needed: the license/attribution screen below, as a new row in that sheet.
4. **Open-source license/attribution screen.** ⬜ Bundles junrar, Commons Compress, Coil, telephoto, Haze, Retrofit/OkHttp, and vendored Phosphor icons — attribution is expected/advisable. The settings sheet now exists ([[polish-19-settings-design]]) — this just needs a row added to it.
5. **Signed + shrunk device pass.** ⬜ The R8 keep rules for the LZMA2-CB7 and in-app-convert paths are only *compile-time* verified — a shrunk-build crash on a real CB7 is exactly what slips through. Also: **no baseline profile appears committed** (no `baselineProfiles/` in the tree), so a "fidelity/speed" product currently ships slower first-run/scroll than it should. Run the full format matrix (CBZ/CBR/CB7/CBT/folder/PDF) on a signed build and commit the profile — see [[ship-to-device-design]]'s "Remaining manual steps."
6. **The fresh unverified-UI wave.** ⬜ The 2026-07-18 device day cleared the big debt, but everything since (comic-sheet actions, sheet-action-language rollout, modal grammar, modal metadata slice, live-glass-motion, settings surface, chapter-aware matching) is flagged *not device-verified*. The **tablet close-affordance bug** this wave surfaced is already fixed in code (modal grammar's shared `ObjectSheetHeader`/`TaskPanelHeader`) but that fix itself hasn't been confirmed on device. One device pass burns the whole wave down; don't let it re-accumulate.

Non-blocking but bar-lowering: no visual-regression tests (Roborazzi) for a ~4k-line design system whose value *is* visual (§10 already calls for these); single locale (English); instrumented/migration tests are ~4 schema-hops stale with no GMD in CI.

### 13.4 Market positioning at launch

The strongest part of the story, unchanged from the §2 thesis: **local + beautiful + tablet-first on Android is an open lane** — nobody combines all three.

- **Yatta already owns a column nobody else has:** subsampled fidelity + modern tablet design + *lossless `ComicInfo.xml` write-back with per-field locks* (alone in the field).
- **But the power-user rows are empty** — and that's where the Android competition is strong: page filters (5b, the headline differentiator bet, still untouched), per-series reader settings (5c/5d), backup/restore, app lock/incognito, volume-key paging, bookmarks. On a feature-checklist basis a power user finds Yatta *beautiful but thin* today.
- **Positioning:** launch as *"the most beautiful local comic reader for your tablet"* — lean into fidelity, design, and metadata integrity. Do **not** market it as the most *powerful* reader; the first reviews will ask for filters/backup/per-series settings, and that's the honest 1.1–1.3 roadmap.
- **Monetization is undecided** — no ads, IAP, or paid tier anywhere. Fine for a reputation/portfolio v1; a decision to make before any commercial framing.
- **Trust-as-a-feature** (§2's ComicRack lesson): the CI/release/docs discipline is a genuine differentiator in a graveyard category — keep the cadence visible.

### 13.5 Recommended launch sequencing

Don't hold for feature-completeness (a moving target); hold for the 13.3 blockers, and use the platform's own testing gate as the runway:

1. **Now → closed test.** Ship to the 20-tester/14-day closed track as-is — it's good enough to put in front of testers, and it starts the production-access clock.
2. **During that window, burn down 13.3:** crash handler + log viewer ([[crash-visibility-plan]], not yet built) → add a **licenses** row to the now-shipped settings sheet ([[polish-19-settings-design]]) → backup-or-graceful-reinstall → one device day (signed+shrunk format matrix, commit the baseline profile, and clear the whole unverified-UI wave — settings, modal grammar, comic-sheet actions, chapter-aware matching, live-glass-motion — in one pass). Run the 13.2 packaging/paperwork in parallel.
3. **Then promote to production** as the "beautiful local reader" 1.0, with 5b page-filters signposted as the flagship 1.1.

**Bottom line:** release-*quality* in its niche now; release-*complete* as an official public app once crash visibility, a settings/licenses surface, backup resilience, and a signed-build device pass are done — ~1–2 focused sessions, not a phase.

---

### Open choices for you to lock in
- ~~**Now-reading hero treatment** (Phase 3.5): cinematic zoomed-cover with passive parallax and *no* title (recommended — see [[design-language-plan]]) vs. keeping a titled card. Locking this also decides whether the series-detail header adopts the same cinematic, title-off-the-art pattern.~~ ✅ **Resolved (Phase 3.5):** shipped the cinematic, title-off-the-art treatment — `HeroCarousel` on home and the matching `HeroBackdrop` on series detail. See [[library-redesign-design]].
- **Scope of v1**: pure-local reader at Phase 6 (recommended) vs. pulling Phase 7 connectivity (OPDS/Kavita/Komga) into the first usable build.
- **S Pen**: include the optional annotation/region-select feature in Phase 5, or skip it for a leaner v1.
- **Brand & name**: "Folio" is a placeholder; identity work can run in parallel with Phase 0 (only matters if you ever publish — irrelevant for a personal install).

*(Engineering recommendations above are defaults; these can shift without changing the backbone. Business model / Play Store strategy are worked through in §13 — the public-Play track that re-enters once you decide to publish beyond your own device.)*
