---
type: guide
tags:
  - type/guide
---

# Coding Guidelines

Guidelines extracted from official Android, Jetpack Compose, and Kotlin sources, filtered for what's
actionable in this project. Complements [[style-guide]] (project conventions) and [[architecture]]
(structural decisions).

**Sources:**
- [Kotlin Coding Conventions](https://kotlinlang.org/docs/coding-conventions.html)
- [Android Kotlin Style Guide](https://developer.android.com/kotlin/style-guide)
- [Compose API Guidelines](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-api-guidelines.md)
- [Compose Performance Best Practices](https://developer.android.com/develop/ui/compose/performance/bestpractices)
- [Android Architecture Recommendations](https://developer.android.com/topic/architecture/recommendations)
- [Compose Side-Effects](https://developer.android.com/develop/ui/compose/side-effects)

---

## 1. Kotlin Language

### Formatting

| Rule | Value |
|------|-------|
| Indentation | 4 spaces, no tabs (enforced by ktlint) |
| Column limit | ~100 chars (exceptions for URLs, imports) |
| Braces | K&R (opening brace on same line) |
| Semicolons | Never |
| Wildcard imports | Never; sort imports alphabetically |
| Trailing commas | Always in multi-line declarations |

### Immutability
Prefer `val` and immutable collection interfaces in signatures:

```kotlin
val pages: List<Page> = emptyList()
fun renderSpread(pages: List<Page>) { ... }   // not MutableList
```

### Default Parameters Over Overloads

```kotlin
fun openComic(uri: String, startPage: Int = 0) { ... }
```

### Named Arguments
Use for multiple same-type params or boolean flags:

```kotlin
readProgressDao.update(comicId = 42L, page = 17, completed = false)
```

### Expression Bodies

```kotlin
fun pagesForSeries(seriesId: Long): Flow<List<Comic>> = comicDao.observeBySeries(seriesId)
```

### Scope Functions

| Function | Use when |
|----------|----------|
| `let` | Transform nullable or chain result |
| `apply` | Configure an object at creation |
| `also` | Side-effect without changing object (logging) |
| `run` / `with` | Group operations on an object |

Avoid nesting scope functions — flatten with a local `val`.

### Acronym Casing
Treat acronyms as words: `CbzArchive` not `CBZArchive`, `pdfUri` not `PDFUri`, `ComicInfoXml` not `ComicInfoXML` (two-letter acronyms like `IO` stay uppercase).

---

## 2. Compose API

### Composable Naming

| Kind | Convention | Example |
|------|-----------|---------|
| Emits UI (returns `Unit`) | `PascalCase` noun | `CoverGridItem`, `ReaderControls` |
| Returns a value | `camelCase` verb | `rememberZoomableState()` |
| Returns remembered object | `remember` prefix | `rememberReaderPagerState()` |

### Parameter Ordering

```kotlin
@Composable
fun CoverGridItem(
    // 1. Required (no defaults)
    comic: Comic,
    onClick: () -> Unit,
    // 2. modifier — first optional parameter
    modifier: Modifier = Modifier,
    // 3. Other optional parameters
    progress: Float = 0f,
    // 4. Trailing @Composable lambda (last)
    overlay: @Composable () -> Unit = {},
)
```

### Modifier Rules
Exactly one `modifier` parameter, defaulting to `Modifier`, applied to the root element; append
internal modifiers after the caller's — never prepend.

### Emit XOR Return
A composable either emits UI **or** returns a value, never both.

### Slot APIs
Prefer `@Composable` lambda "slots" over locking callers into typed params when flexibility helps;
use scope types (`ColumnScope.() -> Unit`) to communicate layout expectations.

### Stability
Model classes (`Comic`, `Series`, `Page`) are `data class` with `val` properties, so the compiler
treats them as stable. Annotate `@Immutable` / `@Stable` only where you need to assert it for types
Compose can't infer.

---

## 3. Compose Performance

### Cache Expensive Calculations
Sorting/filtering in a composable body runs every recomposition. Hoist it into the ViewModel, or
`remember(key)` it:

```kotlin
val sorted = remember(comics) { comics.sortedBy { it.number } }
```

### Always Provide Lazy Keys
Critical for the cover grid and the webtoon page list:

```kotlin
LazyVerticalGrid(...) {
    items(comics, key = { it.id }) { CoverGridItem(it, ...) }
}
```

### Use `derivedStateOf` for Threshold UI
For state that changes more often than the UI needs to react (e.g. show/hide reader chrome based on
scroll position):

```kotlin
val showChrome by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
```

Do **not** use it for simple combinations that change at the same rate.

### Defer State Reads
Read state as late as possible. For per-frame values (zoom offset, page-turn progress), use
lambda-based modifiers to skip composition:

```kotlin
Modifier.offset { IntOffset(0, scrollOffset()) }   // re-draws only, no recompose/relayout
Modifier.graphicsLayer { scaleX = zoom(); scaleY = zoom() }
```

### Never Write State During Composition
Write state only in event handlers / effects — never in the composable body (causes infinite loops).

---

## 4. Side Effects

| Effect | Use case | Cleanup |
|--------|----------|---------|
| `LaunchedEffect(key)` | Suspend work tied to composition (prefetch pages for current index) | Auto-cancel |
| `rememberCoroutineScope()` | Launch from event handlers (expand a sheet) | Auto-cancel |
| `DisposableEffect(key)` | Register/unregister listeners | `onDispose { }` required |
| `produceState` | External source → Compose `State` | Auto-cancel |
| `snapshotFlow { }` | Compose `State` → `Flow` (observe current page) | None |
| `rememberUpdatedState` | Capture a changing callback without restarting an effect | None |

Pass **all** values an effect depends on as keys. `DisposableEffect` must always end with `onDispose`.

---

## 5. Architecture (Official ViewModel/Data rules)

- Keep ViewModels free of Android lifecycle types; never pass `Activity`/`Context`/`Resources` in.
- Use `viewModelScope`; expose state as `StateFlow`; collect via `collectAsStateWithLifecycle()`.
- Use `WhileSubscribed(5_000)` with `stateIn`.
- Don't use `AndroidViewModel`. Use ViewModels at screen level only, not in reusable components.
- **Every data source gets a repository**, even with a single source. The UI never touches DAOs, SAF,
  or DataStore directly. `Flow` for reactive reads, `suspend` for one-shot writes; map entities to
  models at the boundary.
- **Prefer fakes over mocks** in tests (`FakeLibraryRepository`, `FakeComicSource`).

### Naming (official)

| Element | Convention | Example |
|---------|-----------|---------|
| Stream-returning methods | `observe…()` / return `Flow<T>` | `observeSeries(): Flow<List<Series>>` |
| Interface impls | `…Impl` or `Default…`/`OfflineFirst…` | `LibraryRepositoryImpl` |
| Fakes | `Fake` prefix | `FakeLibraryRepository` |
| UiState / Event | `{Screen}UiState` / `{Feature}Event` | `ReaderUiState`, `ReaderEvent` |

---

## 6. Compose Component Patterns

- **Hoist state** as plain values + lambdas; avoid `MutableState<T>` parameters.
- **Namespace defaults** in a companion/`object`:

```kotlin
object ReaderDefaults {
    val PrefetchRadius = 2
    val ControlsFadeMs = 200
}
```

- **Previews**: every screen has a `@Preview` using the `ScreenContent` variant with sample data,
  wrapped in `YattaTheme`. Use `LocalInspectionMode.current` sparingly for preview-only branches.

---

## 7. Project-Specific Emphasis

The reader/decode path is where official "performance" guidance is non-negotiable rather than nice-to-have:

1. **Lazy keys** on every grid/list (cover grid, webtoon strip).
2. **Lambda-based modifiers** for zoom/pan/page-turn — never recompose per frame.
3. **Off-thread decode** with prefetch and memory caps; correct EXIF orientation; high-quality downscale.
4. **Side-effect key hygiene** — prefetch effects keyed on the current page index.
