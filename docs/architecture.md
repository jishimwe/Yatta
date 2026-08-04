---
type: guide
tags:
  - type/guide
---

# Architecture

Yatta follows the MVVM pattern with a single Activity and Jetpack Compose for UI. The defining
piece is the **reader engine**: a single `ComicSource` abstraction that every format implements,
fronting a decode pipeline tuned for rendering fidelity.

## High-Level Overview

```mermaid
flowchart TD
    UI["**UI Layer** (Compose)\nScreens · Composables · ViewModels"]
    Domain["**Domain Layer**\nUse-cases · Models"]
    Reader["**Reader Engine**\nComicSource · decode pipeline"]
    Data["**Data Layer**\nRepositories · Room · DataStore · SAF scan"]

    UI -->|"StateFlow / Events"| Domain
    Domain --> Data
    Domain --> Reader
    Reader -->|"PageImage"| UI
    Data --> Room["Room · DataStore"]
```

## Package Structure

Single-module today, organized package-by-feature so the eventual multi-module split
(`docs/comic-reader-android-plan.md` §5) is a move, not a rewrite. The arrows show the target module.

```
app/src/main/java/com/jpishimwe/yatta/
├── ui/
│   ├── theme/          # Color, Theme, Type (pure theme definitions)
│   ├── designsystem/   # Reusable components, tokens, motion        → :core:designsystem
│   ├── library/        # Cover grid, series, collections, search    → :feature:library
│   ├── comic/          # ComicSheet — the comic object sheet (view · act · edit)
│   ├── series/         # SeriesSheet — the series object sheet
│   ├── reader/         # The reading surface (gestures, modes)       → :feature:reader
│   ├── metadata/       # MangaDex match flow + ComicInfo.xml write-back → :feature:metadata
│   ├── settings/       # Settings sheet + AppSettings
│   ├── navigation/     # NavGraph, routes, adaptive scaffolding
│   └── YattaApp.kt     # Theme root: settings → YattaTheme → nav host
├── reader/                                                            → :core:reader-engine
│   ├── ComicSource.kt  # The one interface the whole app reads through
│   ├── source/         # ZipComicSource, FolderComicSource, PdfComicSource, ...
│   └── decode/         # Off-thread decode, subsample, prefetch, LRU cache, memory caps
├── data/                                                              → :core:data
│   ├── local/          # Room database, DAOs, entities
│   └── scan/           # SAF tree enumeration, WorkManager scan worker, thumbnails
├── domain/             # Models + use-cases, platform-agnostic        → :core:domain
├── model/              # Comic, Series, Page, ReadProgress, Collection, ...
├── di/                 # Hilt modules
├── MainActivity.kt     # Single activity
└── YattaApplication.kt # @HiltAndroidApp
```

## The Reader Engine (the heart)

Every format is read through one interface. The reader UI never knows which implementation it
has — which is exactly why deferred formats (CBR/CB7/CBT) cost almost nothing to add later.

```kotlin
interface ComicSource {
    val pageCount: Int
    suspend fun openPage(index: Int): PageImage   // telephoto-ready subsampling source
    suspend fun metadata(): ComicMetadata?         // from ComicInfo.xml / PDF info / filename
    suspend fun close()                            // release fds / pdfium handles
}
```

- **Phase 1**: `ZipComicSource`, `FolderComicSource`, `PdfComicSource`
- **Phase 5**: `RarComicSource`, `SevenZipComicSource` — slot in behind the same interface

### Decode pipeline (where fidelity is won)
1. Decode **off the main thread**; never block paging.
2. **Subsample** for the screen, then allow tile-based zoom (telephoto) for sharp pinch-zoom.
3. **High-quality downscaling** — proper filtering, never nearest-neighbor.
4. **Prefetch** ±2 pages; LRU-cache decoded pages; cap memory by `WindowMetrics`.
5. Correct EXIF orientation; respect color profiles where feasible (sane sRGB default).
6. **Two rendering paths, one engine**: paged modes use telephoto single-image subsampling;
   continuous-vertical (webtoon) uses a lazy list of subsampled images. Both pull from `ComicSource`.

## Layer Responsibilities

### UI Layer (`ui/`)
- Display state, handle interactions, observe ViewModels, navigate.
- **Screens** obtain ViewModels via Hilt; **ScreenContent** composables are stateless and testable.
- Adaptive layouts via `WindowSizeClass` + `ListDetailPaneScaffold` (tablet two-pane → phone single-pane).

### Domain Layer (`domain/`)
- Platform-agnostic models and use-cases. Keep complex logic here as the app grows, rather than
  letting it accumulate in ViewModels.

### Data Layer (`data/`)
- Single source of truth. The UI must **never** touch DAOs, SAF, or DataStore directly.
- `Flow` for reactive reads, `suspend` for one-shot writes. Repositories map entities ↔ models.

| Repository | Purpose |
|------------|---------|
| `LibraryRepository` | Series/Comic CRUD, grouping, sort/filter, search |
| `ScanRepository` | SAF folder enumeration, incremental scan, cover/thumbnail cache |
| `MetadataRepository` | `ComicInfo.xml` read/write, filename-parsing fallback |
| `ReadProgressRepository` | Resume position, read status, bookmarks |
| `PreferencesRepository` | DataStore-backed app + per-series/per-comic settings |

### Model Layer (`model/`)
Pure data, no logic. Simplified Room shape:

`Library(rootUri)` → `Series(id, name, customCover, color, readingDirection, …)` →
`Comic(id, seriesId, fileUri, format, pageCount, coverThumb, addedAt, …)` →
`ReadProgress(comicId, page, completed, lastReadAt)`; plus `Collection`, `Tag`, `Bookmark`, `Credit`.

Reading direction is read **per-file** from `ComicInfo.xml`, defaulted at the `Series` level, with a
per-comic override for the odd exception.

## Storage: scoped storage gotcha

Modern Android forbids walking the filesystem freely. Use the **Storage Access Framework**: the user
picks a comics folder with `ACTION_OPEN_DOCUMENT_TREE`; we **persist the tree URI permission** and
enumerate children via `ContentResolver` queries on the tree (**not** `DocumentFile`, which is too
slow for big libraries). Cache file metadata in Room so we don't re-walk on every launch; do
incremental updates.

## State Management

```kotlin
sealed interface ReaderUiState {
    data object Loading : ReaderUiState
    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode,
        val direction: ReadingDirection,
    ) : ReaderUiState
    data class Error(val message: String) : ReaderUiState
}
```

State flows down via `StateFlow<UiState>`; events flow up via a single `onEvent(event)` with a
sealed `FeatureEvent` interface. Use `collectAsStateWithLifecycle()` in composables and
`stateIn(viewModelScope, WhileSubscribed(5_000), initial)` for derived state.

## Dependency Injection (Hilt)

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): YattaDatabase =
        Room.databaseBuilder(context, YattaDatabase::class.java, "yatta.db")
            // .addMigrations(...) — explicit migrations only; never fallbackToDestructiveMigration
            .build()
}
```

`ComicSource` implementations are typically created by a factory (chosen by file format), not
injected directly. WorkManager workers use `@HiltWorker` + `HiltWorkerFactory` (wired in Phase 2).

## Testable Composables Pattern

```kotlin
// 1. Screen — obtains ViewModel, collects state
@Composable
fun ReaderScreen(viewModel: ReaderViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReaderScreenContent(state = state, onEvent = viewModel::onEvent)
}

// 2. Content — pure, testable, previewable (no ViewModel references)
@Composable
fun ReaderScreenContent(state: ReaderUiState, onEvent: (ReaderEvent) -> Unit) { /* ... */ }

// 3. Preview
@Preview
@Composable
private fun ReaderScreenPreview() {
    YattaTheme { ReaderScreenContent(state = /* sample */, onEvent = {}) }
}
```

## Future Architectural Considerations

- **Multi-module**: extract `:core:*` and `:feature:*` per the package map above once the app
  stabilizes. The package-by-feature layout is designed to make this mechanical.
- **Connectivity (Phase 7, optional)**: OPDS + Kavita/Komga clients and SMB/WebDAV ship on their
  own release train behind the same `ComicSource` / repository seams.
