---
type: guide
tags:
  - type/guide
---

# Style Guide

Coding conventions and standards for Yatta. Complements [[coding-guidelines]] (official Android/
Compose/Kotlin rules) and [[architecture]] (structural decisions).

## General Principles

1. **Compose-first UI** — No XML layouts, no Fragments
2. **State hoisting** — ViewModels own state, composables receive it
3. **Unidirectional data flow** — State flows down, events flow up
4. **Package by feature** — Group related files under `ui/<feature>/`
5. **Prefer `StateFlow`** over `LiveData`
6. **Coroutines + Flow** for async — no callbacks, no RxJava
7. **One interface to read through** — every format implements `ComicSource`
8. **Fidelity over cleverness** — in the reader/decode path, correctness of scale/zoom/orientation wins

## Naming Conventions

| Element               | Format                           | Example                                                                    |
|-----------------------|----------------------------------|----------------------------------------------------------------------------|
| Screens               | `<Feature>Screen`                | `LibraryScreen`, `ReaderScreen`                                            |
| Content variants      | `<Feature>ScreenContent`         | `ReaderScreenContent(state, onEvent)`                                      |
| Reusable components   | descriptive noun phrase          | `ComicCard`, `CoverGridItem`, `ReaderControls`                             |
| ViewModels            | `<Feature>ViewModel`             | `ReaderViewModel`, `LibraryViewModel`                                      |
| Repositories          | `<Feature>Repository` (+ `Impl`) | `LibraryRepository` / `LibraryRepositoryImpl`                              |
| UI State              | `<Feature>UiState`               | `ReaderUiState`, `LibraryUiState`                                          |
| Events                | `<Feature>Event`                 | `ReaderEvent`, `LibraryEvent`                                              |
| Comic sources         | `<Format>ComicSource`            | `ZipComicSource`, `PdfComicSource`                                         |
| Data classes          | `PascalCase` nouns               | `Comic`, `Series`, `Page`, `ReadProgress`                                  |
| DB entities           | `<Model>Entity`                  | `ComicEntity`, `SeriesEntity`                                              |
| DAOs                  | `<Model>Dao`                     | `ComicDao`, `SeriesDao`                                                    |
| Test files            | `<ClassName>Test`                | `ReaderViewModelTest`, `ZipComicSourceTest`                                |
| Constants             | `UPPER_SNAKE_CASE`               | `const val PREFETCH_RADIUS = 2`                                            |
| Enums (type + values) | `PascalCase`                     | `enum class ReadingMode { SinglePage, TwoPageSpread, ContinuousVertical }` |

## File Organization

- **One top-level composable per file.** Small private helpers used only by it may share the file.
- **ViewModel in the same package as its screen** (`ui/reader/ReaderViewModel.kt`), not a separate `viewmodel/` package.
- **Aim for ≤ 300 lines per file.** Split along real seams when a file grows past it (e.g.
  `ReaderScreenContent.kt` → `LoadedReader.kt` + `ReaderEffects.kt` + `ReaderModalLayer.kt`). This is
  a guideline, not a gate: a main-source file over 300 is either on the exemption list below or is
  debt tracked in #69 — never silently tolerated, and never grown further without splitting first.
  - **Exempt** — cohesive gesture, physics or layout code that reads worse split:
    `AnchoredGlassSheet` (has its own split plan, [[anchored-modals-plan]]), `SinglePager`,
    `BoundaryOverpull`, `PageTracker`, `PageTrackerTrack`, `ReaderPage`, `GlassSheet`,
    `FloatingGlass`, `CoverCard`.
  - A ViewModel is never exempt: past the cap, extract plain collaborators (see `VolumeNavigator` /
    `ReaderSettingsPersister`), keeping the VM the only writer of its UI state.
- **Package by feature** under `ui/`; the reader engine lives in `reader/`, data in `data/`.

## Code Style

Follow the [Kotlin Coding Conventions](https://kotlinlang.org/docs/coding-conventions.html):
4-space indentation, ~100–120 char lines, trailing commas in multi-line declarations, expression
bodies for single-expression functions, no semicolons, no wildcard imports.

```kotlin
fun pageLabel(page: Int, total: Int): String = "$page / $total"

data class Comic(
    val id: Long,
    val seriesId: Long,
    val fileUri: String,
    val format: ComicFormat,
    val pageCount: Int,   // ← trailing comma
)
```

Use sealed **interfaces** (not classes) for state and event variants:

```kotlin
sealed interface ReaderUiState {
    data object Loading : ReaderUiState
    data class Loaded(val pageCount: Int, val currentPage: Int) : ReaderUiState
    data class Error(val message: String) : ReaderUiState
}
```

Use extension functions for entity ↔ model mapping when natural:

```kotlin
fun ComicEntity.toModel(): Comic = Comic(id = id, seriesId = seriesId, /* ... */)
fun Comic.toEntity(): ComicEntity = ComicEntity(id = id, seriesId = seriesId, /* ... */)
```

## Comments

Comment **why**, not **what**. Do comment non-obvious logic, workarounds, and platform quirks; don't
narrate self-explanatory code.

```kotlin
// AVIF decodes natively only on API 31+; route older devices through the bundled decoder.
private fun decoderFor(format: ImageFormat): Decoder { /* ... */ }
```

Use `// TODO: ...` for deferred work.

## Compose Patterns

### Testable Composables
Every screen has a `Screen` (ViewModel) + `ScreenContent` (pure, previewable) pair:

```kotlin
@Composable
fun ReaderScreen(viewModel: ReaderViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReaderScreenContent(state = state, onEvent = viewModel::onEvent)
}

@Composable
fun ReaderScreenContent(state: ReaderUiState, onEvent: (ReaderEvent) -> Unit) { /* no VM refs */ }
```

### State Hoisting
Composables are stateless and receive state via parameters — don't manage screen state inside them.

```kotlin
@Composable
fun CoverGridItem(comic: Comic, progress: Float, onClick: () -> Unit, modifier: Modifier = Modifier)
```

### Modifier Parameter
Always include `modifier: Modifier = Modifier` as the first optional parameter; apply it to the root
element; never prepend to the caller's modifier — only append.

### Callback Signatures
Use `() -> Unit` when the child just signals an event (parent has the context); use `(T) -> Unit`
when the child produces new data:

```kotlin
fun SeriesListItem(series: Series, onOpen: () -> Unit, onEdit: () -> Unit)
fun RenameSeriesDialog(series: Series, onRename: (newName: String) -> Unit, onDismiss: () -> Unit)
```

### Dialogs & Sheets
- **Never use Material's `ModalBottomSheet`/`AlertDialog`.** Every modal goes through the in-window
  `GlassModalHost` → `GlassSheet`/`GlassDialog` stack (unified-modals), and picks one of the two
  families in `design-language-plan` §6: an **object sheet** (`ObjectSheetHeader` — a thing you act
  on, e.g. `ComicSheet`/`SeriesSheet`) or a **task panel** (`YattaActionSheet`/`TaskPanelHeader` — a
  job you complete, e.g. `SettingsSheet`/`ManageLibrariesSheet`). See [[modal-grammar-design]].
- Place dialogs **outside** `Scaffold` content so a `when`/early-return can't skip them.
- In a sheet with a scrolling list + a button, give the `LazyColumn` `weight(1f)` so the button
  stays pinned.

### Remember Keys & Lazy Keys
- `remember(key)` when the value depends on dynamic inputs.
- **Always** provide `key = { it.id }` to `items(...)` in `LazyColumn`/`LazyVerticalGrid` — critical
  for the cover grid and the webtoon page list.

## ViewModel Patterns

```kotlin
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : ViewModel() {
    val uiState: StateFlow<LibraryUiState> =
        libraryRepository.observeSeries()
            .map(LibraryUiState::Loaded)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    fun onEvent(event: LibraryEvent) {
        when (event) {
            is LibraryEvent.SeriesClicked -> openSeries(event.id)
            LibraryEvent.RefreshRequested -> refresh()
        }
    }
}
```

- **StateFlow** for UI state; expose immutable, collect with `collectAsStateWithLifecycle()`.
- **Single `onEvent`** over many callbacks.
- **Context-free ViewModels** — keep SAF launchers / `ActivityResultLauncher` in composables and pass
  results in as events.

## Repository Patterns

```kotlin
interface LibraryRepository {
    fun observeSeries(): Flow<List<Series>>          // reactive reads
    suspend fun setCustomCover(seriesId: Long, uri: String)  // one-shot writes
}
```

Map entities to models at the repository boundary. Repositories are the single source of truth — the
UI never touches DAOs, SAF, or DataStore directly.

## Resources

- Never hardcode user-facing strings — use `stringResource(R.string.…)`.
- Use `MaterialTheme.typography` / `MaterialTheme.colorScheme`, not raw `sp`/`Color` literals — except
  the deliberate true-black reader background and palette-derived accent colors.

## Testing

```kotlin
class ReaderViewModelTest {
    @Test
    fun `loads first page on open`() = runTest {
        val vm = ReaderViewModel(FakeComicSourceFactory(pages = 10))
        vm.uiState.test {
            assertEquals(ReaderUiState.Loading, awaitItem())
            assertEquals(0, (awaitItem() as ReaderUiState.Loaded).currentPage)
        }
    }
}
```

- JUnit 5 (`org.junit.jupiter.api.Test`), Turbine for Flows, MockK for mocks, **prefer fakes** over mocks.
- Test every `ComicSource` against a corpus of awkward real files (mixed image types, nested folders,
  broken archives, giant pages, RTL manga, missing/odd `ComicInfo.xml`).
- Test `FooScreenContent()`, not `FooScreen()`.
- The 300-line file cap does **not** apply to test classes (`DaoTest` is 472 and that's fine).

### The three test layers

| Layer             | Source set               | Command                                                                 | Device?           |
|-------------------|--------------------------|-------------------------------------------------------------------------|-------------------|
| Unit / pure logic | `src/test`               | `test`                                                                  | no                |
| Visual regression | `src/test` (Robolectric) | `verifyRoborazzi`                                                       | no                |
| Instrumented      | `src/androidTest`        | `pixelTabletApi34DebugAndroidTest` (GMD) or `connectedDebugAndroidTest` | emulator / tablet |

Put a test in the lowest layer that can actually prove the thing. Pure functions stay on the JVM —
`computeMemoryBudget` has no Android types and needs no instrumented copy. But anything that decodes
a pixel belongs on a device: the JVM `reader/Fixtures.kt` writes image *headers* with no decodable
data and mocks decode, so `BitmapFactory`/`PdfRenderer` correctness can only be shown in
`src/androidTest` (see `DecodeCorpus`, which generates fixtures through the real platform encoders
instead of committing binaries).

### Instrumented tests

- Wrap UI under test in `setYattaContent` (`androidTest/.../ui/YattaTestHarness.kt`). It mirrors the
  real root — `YattaTheme` then `GlassModalHost` — and the host is not optional: several `*Content`
  composables call `requireGlassModalController()` during composition and throw without it.
- Prefer **semantics** (text, `contentDescription`, role) over `testTag`. A node a test can't find
  is a node TalkBack can't announce, so semantics-first assertions double as an accessibility check.
- ⚠️ **`cover_card` and `reader_page` are load-bearing strings.** `BaselineProfileGenerator` finds
  them via `By.res(packageName, "cover_card")`; renaming either silently breaks profile generation.
- Workers: use `TestListenableWorkerBuilder` with an injected `HiltWorkerFactory`. Never
  `WorkManager.getInstance()` — `HiltTestApplication` provides neither `Configuration.Provider` nor
  the manifest's initializer removal, so the singleton throws.
- **Known gap:** `LibraryScanWorker`'s SAF tree walk is not covered. See [[test-layer-plan]] §4c —
  a test-only `DocumentsProvider` is blocked by `MANAGE_DOCUMENTS` and cross-UID hosting. Don't
  claim the scanner is tested.

### Screenshot goldens (Roborazzi)

- **Goldens are recorded in CI and only in CI**, by dispatching `record-goldens.yml`. Robolectric
  renders through per-OS native binaries, so a golden recorded on Windows will fail verification on
  `ubuntu-latest`. Locally, `compareRoborazzi` is for eyeballing — never commit its output.
- ⚠️ **`./gradlew test` stays green even when a composable fails to render.** Roborazzi's capture
  path is non-fatal outside record/verify mode, so only `verifyRoborazzi` actually gates. Never read
  a green `test` as evidence that previews render.
- Every `@Preview` in the app is `private`, hence `includePrivatePreviews = true`; the generated
  tests need `robolectricConfig.put("sdk", "[34]")` in the **bracket-string** form.
- The preview sweep covers design-system atoms well and screens uselessly — previews wrap to
  ~320×470, which for a tablet-first app pins almost nothing. Screen-level goldens are hand-written
  at real device qualifiers in `src/test/.../roborazzi/`.
- Haze's `RenderEffect` blur **does not render** under Robolectric (flat tint, no backdrop). Goldens
  still catch layout, type, spacing and colour. Accepted, not worked around.

## Anti-Patterns to Avoid

- ❌ XML layouts / Fragments — Compose + Navigation Compose only
- ❌ `LiveData` — use `StateFlow`
- ❌ Hardcoded strings or dependency versions
- ❌ God classes, and growing an over-cap file that isn't on the exemption list
- ❌ Drive-by refactors ("while I'm here")
- ❌ Deprecated APIs: `AsyncTask`, `Handler` (use coroutines), `TabRow` (use `PrimaryTabRow`)
- ❌ `Context` in ViewModels
- ❌ Decoding on the main thread; loading an entire archive into memory; nearest-neighbor scaling
- ❌ Format-specific branches in the reader UI — put them behind `ComicSource`
