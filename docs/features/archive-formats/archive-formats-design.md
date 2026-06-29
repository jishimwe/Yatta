---
type: design
feature: archive-formats
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/archive-formats
---

# Archive Formats — CBR / CB7 / CBT: Design

Phase 5a — implemented 2026-06-28. Adds `RarComicSource`, `SevenZipComicSource`, and `TarComicSource`
behind the `ComicSource` interface, plus `ConvertComicWorker` for repacking to CBZ. See
[[archive-formats-plan]] for the rationale.

---

## What changed

### `reader/ArchiveFormat.kt`

Added two new enum variants and extended `archiveFormatFromMagic`:

```
Rar5  — RAR 5 archive; unreadable in-app, isRar5 flag surfaces a distinct UI message
Tar   — TAR / CBT; no reliable magic bytes so never returned by archiveFormatFromMagic
```

RAR4 vs RAR5 discrimination reads byte index 6 of the 8-byte magic sniff (both start with
`Rar!` / `52 61 72 21`):

```
52 61 72 21 1A 07 00      → ArchiveFormat.Rar   (RAR 1.5–4.x, junrar-readable)
52 61 72 21 1A 07 01 00   → ArchiveFormat.Rar5  (unreadable — convert externally)
```

A header shorter than 7 bytes defaults to `Rar` (junrar will surface a real error). The
implementation used a nested `when` to avoid the `if-else-wrapping` / `multiline-if-else` ktlint
rules that `if (size >= 7 && ...) { ... } else { ... }` triggers inside a `when` expression.

`archiveFormatFromMagic` never returns `Tar`. TAR detection falls through to extension in
`ComicSourceFactory.detectArchiveFormat` (`.cbt` / `.tar` after magic fails, before the ZIP
fallback).

---

### `reader/source/`

#### `SeekableChannelOpener` (new — pre-existing, but noted here as the seam)

```kotlin
fun interface SeekableChannelOpener {
    fun open(): SeekableByteChannel
}
```

The same functional interface `ZipComicSource` used is reused unchanged by `SevenZipComicSource`
and `TarComicSource`. Production wraps a SAF PFD; tests open a real file via `Files.newByteChannel`.

#### `RarComicSource`

- Constructed with a `SeekableChannelOpener` (the same seam as `ZipComicSource` / `SevenZipComicSource`
  / `TarComicSource`), **not** the older stream opener. junrar reads the archive by seeking the
  underlying file.
- junrar's `Archive(InputStream)` path buffers the **entire archive into memory** on construction
  (its `RandomAccessInputStream` grows a buffer to EOF) and OOMs on large CBRs. Instead the archive
  is built with `Archive(ChannelVolumeManager(opener), null, null)`: `ChannelVolumeManager` returns a
  single `Volume` whose channel is a `SeekableChannelReadOnlyAdapter` over the SAF PFD's
  `SeekableByteChannel` (both in `JunrarChannelVolume.kt`). junrar then `setPosition`s and reads only
  the header/entry bytes it needs — no full-archive buffering.
- Multi-part RAR sets (`.partN.rar`) are not supported: `ChannelVolumeManager` provides only the
  first volume and returns `null` for any further request.
- `pfdChannelOpener` in the factory opens a fresh PFD each invocation; the channel stays open for the
  source's lifetime and is released by `close()` (which closes the `Archive`, which closes the volume's
  channel).
- All archive operations (entry listing + every `getInputStream`) are serialized behind a `Mutex`
  because junrar's internal position pointer (the shared channel) is mutable state.
- `pageThumbnail` calls `getInputStream(header)` twice inside one `Mutex` hold (two passes:
  dimension read, then decode). This is valid because junrar repositions to the entry's data start
  on each `getInputStream` call.
- RAR5 is handled at the factory level (`UnsupportedComicFormatException(isRar5 = true)`) before
  `RarComicSource` is ever constructed — the source never sees RAR5.

#### `SevenZipComicSource`

- Uses Commons Compress `SevenZFile.builder().setSeekableByteChannel(channel).get()`.
- The `SevenZFile` instance stays open for the source lifetime; closed by `close()`.
- All access serialized behind `Mutex` — `SevenZFile` is single-cursor and not thread-safe.
- Solid-7z: `getInputStream(entry)` decompresses from the solid-block start every call, so
  random page access is O(block-entries), not O(1). Accepted for reading.
- XZ Java 1.9 (`org.tukaani:xz`) added as an explicit `implementation` dependency. It is declared
  `optional` in the Commons Compress POM so Gradle doesn't pull it transitively, but `SevenZFile`
  references XZ classes in its static initializer — it fails at class-load without it.

#### `TarComicSource`

- Uses Commons Compress `TarFile(SeekableByteChannel)` for random access (not the streaming
  `TarArchiveInputStream`, which is sequential).
- `TarFile.entries` returns the full entry list eagerly; filtered and natural-sorted in `init`.
- All access serialized behind `Mutex` — `TarFile` is single-cursor.
- TAR has no reliable leading magic: the `ustar` marker sits at byte offset 257, well past the
  8-byte sniff window. Detection falls through to extension (`.cbt` / `.tar`) in the factory.

---

### `reader/ComicSourceFactory.kt`

`openArchive` gained three new `when` arms:

```
ArchiveFormat.Rar      → RarComicSource  (channel opener via pfdChannelOpener)
ArchiveFormat.Rar5     → throw UnsupportedComicFormatException(isRar5 = true)
ArchiveFormat.SevenZip → SevenZipComicSource  (channel opener via pfdChannelOpener)
ArchiveFormat.Tar      → TarComicSource        (channel opener via pfdChannelOpener)
```

`detectArchiveFormat` gained the TAR extension fallback:

```kotlin
ext == "cbt" || ext == "tar" -> ArchiveFormat.Tar
```

This runs after magic detection fails and before the ZIP default.

`UnsupportedComicFormatException` gained an `isRar5: Boolean = false` field. The reader error
screen reads this flag to show a distinct "convert externally (e.g. 7-Zip / WinRAR)" message for
RAR5, with no in-app convert action offered.

---

### `data/scan/ConvertComicWorker.kt`

`@HiltWorker` / `CoroutineWorker`. Accepts `comicUri` as WorkData input.

**What it does NOT do:** route through `ComicSource` or `PageExtractionCache`. That path would
silently drop `ComicInfo.xml`, strip original entry names (cache keys are extension-free), and
produce a CBZ with zero readable pages after re-scan. The worker opens the raw archive library
directly.

**Conversion flow:**
1. Read 8 magic bytes via `ContentResolver.openInputStream` to detect the real format (not the
   stored `format` string — in-place conversion doesn't change the filename or the SAF URI, so the
   stored `format` may already be stale after a prior convert).
2. If already ZIP → return success immediately (idempotent).
3. If RAR5 → return failure with a "convert externally" message (cannot read RAR5 in-app).
4. Open the raw library (`Archive` / `SevenZFile` / `TarFile`) directly.
5. Copy **every entry** byte-for-byte — images and `ComicInfo.xml` and any other sidecars — into a
   `ZipArchiveOutputStream` written to a temp file in `applicationContext.cacheDir`.
6. On success, overwrite the original document in-place via
   `contentResolver.openOutputStream(uri, "wt")`. The URI (and thus `comicHash`) is preserved, so
   user progress and bookmarks survive the conversion.
7. Delete the temp file.
8. Enqueue a `LibraryScanWorker` for the first library to refresh metadata.

**Atomicity tradeoff:** in-place overwrite is not atomic. A crash or OOM after step 6 starts but
before it finishes can corrupt the original. The temp file strategy (build CBZ fully in cache
*before* overwriting) minimizes the corruption window. The alternative (write sibling + rename) is
atomic but changes the document URI, orphaning all user data keyed to the original URI. The
in-place approach was chosen. This is documented in the plan and in the worker's KDoc.

**Extension stays wrong:** after conversion, a `.cbr`-named file holds ZIP bytes. Detection is
magic-first so reading still works. The `convertibleComicIds` flow in `SeriesDetailViewModel` re-
checks magic bytes each time (not the stored `format` string) so an already-converted file does not
re-offer the convert action.

**Enqueue pattern:** `WorkManager.enqueueUniqueWork("convert_$comicUri", KEEP, request)` —
deduplicates concurrent taps on the same comic.

---

### `ui/library/`

#### `SeriesDetailViewModel`

New `convertibleComicIds: Flow<Set<Long>>` flow:
1. Observes all comics in the series from `LibraryRepository`.
2. Filters to candidates whose stored `format` is in `{CBR, CB7, CBT}` (cheap pre-filter to avoid
   opening every file).
3. For each candidate, reads 8 magic bytes via `ContentResolver` on `ioDispatcher` and calls
   `archiveFormatFromMagic` to confirm it is still non-ZIP (an in-place-converted file reads as
   ZIP here and drops off the set).
4. Combines into a `Set<Long>` of comic IDs.

`combine(seriesFlow, comicsFlow, convertibleFlow)` merges into `SeriesDetailUiState.Loaded`
which carries the `convertibleComicIds` set down to the screen.

`startConvert(cwp)` calls `ConvertComicWorker.enqueueUnique`.

#### `SeriesDetailUiState`

`Loaded` gained `convertibleComicIds: Set<Long> = emptySet()`.

#### `SeriesDetailScreenContent`

Per-comic overflow menu (`DropdownMenu` triggered by `Icons.Default.MoreVert`) shows a
"Convert to CBZ" `DropdownMenuItem` when the comic's ID is in `convertibleComicIds`. Tapping calls
`onConvertComic(cwp)` which routes to `viewModel.startConvert`.

---

## Dependencies added

| Library | Coordinate | Version | Reason |
|---|---|---|---|
| junrar | `com.github.junrar:junrar` | 7.5.5 | RAR4 read-only; pure Java |
| XZ Java | `org.tukaani:xz` | 1.9 | LZMA2 for `SevenZFile`; optional in commons-compress POM, must be explicit |

Commons Compress 1.28.0 was already present — `SevenZFile` and `TarFile` required no new dep
beyond XZ.

---

## Tests

Test fixtures in `app/src/test/java/com/jpishimwe/yatta/reader/`:

### `Fixtures.kt` additions

- `sevenZ(target, entries)` — `SevenZOutputFile` with default LZMA2 compression.
- `tar(target, entries)` — `TarArchiveOutputStream`; sets `entry.size` before write.
- `rar4(target, entries)` — hand-built RAR4 binary with STORE compression. RAR4 cannot be
  generated by any available pure-Java library (compression is proprietary), so `Fixtures.rar4`
  constructs the binary format directly:
  - 7-byte signature `52 61 72 21 1A 07 00`
  - Archive header (HEAD_TYPE `0x73`, HEAD_SIZE 13)
  - Per-file headers (HEAD_TYPE `0x74`, METHOD `0x30` = STORE, file data follows each header)
  - End-of-archive block: junrar's `EndArcHeader.isValid()` hardcodes the canonical end block
    — `C4 3D 7B 00 40 07 00` — so the fixture writes these 7 bytes verbatim rather than
    computing them.

### `ArchiveSignatureTest.kt`

Covers `archiveFormatFromMagic`: ZIP, RAR4/RAR5 discrimination at byte 6, short RAR header
(< 7 bytes defaults to `Rar`), 7z, PDF, null/short headers return null, TAR never returned.

### `RarComicSourceTest.kt`

- `channelOpener = { SeekableInMemoryByteChannel(rarBytes) }` (Commons Compress in-memory channel,
  not `Files.newByteChannel`) to avoid Windows file-lock blocking JUnit `@TempDir` cleanup. The
  channel stays open for the archive's lifetime; a real `FileChannel` would keep the file handle open
  and prevent temp-dir deletion.
- Covers: natural sort + non-image exclusion, `openPage` returns correct bytes, out-of-range
  returns `MissingEntry`, `pageDimensions`, `metadata()` reads `ComicInfo.xml` title + series.

### `SevenZipComicSourceTest.kt` / `TarComicSourceTest.kt`

Same test cases as `RarComicSourceTest`. Use `SeekableChannelOpener { Files.newByteChannel(...) }`
(real file, no Android dependency in unit tests).

---

## Deviations from the plan

| Plan said | What happened |
|---|---|
| Commit a pre-built binary `.cbr` to `test/resources/` | Built a RAR4 binary generator in `Fixtures.rar4()` instead. The end-block structure was reverse-engineered from junrar's `EndArcHeader.class` via `javap`. Eliminates the need for a checked-in binary. |
| junrar "buffers internally" — use `Archive(PFD.AutoCloseInputStream)` | **Reversed (post-ship fix).** `Archive(InputStream)` buffers the *entire* archive into RAM and OOMs on large CBRs. Now junrar reads via a seekable channel: `Archive(ChannelVolumeManager(opener), null, null)` over `SeekableChannelReadOnlyAdapter` (`JunrarChannelVolume.kt`). Production wraps the SAF PFD's `FileChannel`; tests use `SeekableInMemoryByteChannel`. `ConvertComicWorker.convertRar` uses the same path. |
| XZ is a new dependency | XZ 1.9 is in `libs.versions.toml` as `implementation` (production needs it for LZMA2 decompression at runtime, not just tests). |
| `SeriesDetailViewModel.convertibleComicIds` re-checks magic | Implemented as described: filters by stored `format` first (cheap), then opens the file to read 8 bytes and confirm. |
