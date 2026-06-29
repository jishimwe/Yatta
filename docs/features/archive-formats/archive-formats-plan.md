---
type: plan
feature: archive-formats
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/archive-formats
---

# Archive Formats — CBR / CB7 / CBT: Plan

Format breadth for the reader. This was **sub-milestone 5a** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent, independently-shippable
feature. It adds `RarComicSource` (RAR4), `SevenZipComicSource` (CB7/7z), and `TarComicSource`
(CBT/TAR) behind the existing `ComicSource` interface, plus a convert-on-import worker that repacks
RAR4/CB7/CBT into CBZ.

**Surface area note:** the read path is the heart of this feature, but it is *not* the only thing
that changes. This feature also adds: a WorkManager worker (`ConvertComicWorker`) + its Hilt wiring,
a **SAF raw-byte write-back path that does not yet exist anywhere in the repo** (see Context), a
library-grid "Convert to CBZ" context-menu action, and a RAR5 "unsupported" message on the reader
error screen. Budget for the worker + DI + UI work, not just the factory arm.

Sibling Phase-5 features: [[page-filters-plan]], [[library-power-plan]], [[reader-power-plan]],
[[spen-annotation-plan]].

---

## Context

### What's already in place (leverage points)

- `ArchiveFormat.kt` already has `Rar` and `SevenZip` variants and recognises both from their leading
  bytes (`archiveFormatFromMagic`), but it currently inspects only the **first 4 bytes** and returns a
  single `ArchiveFormat.Rar` for *both* RAR4 and RAR5 — there is **no** RAR4/RAR5 discrimination yet.
  `ComicSourceFactory.readMagic` does read 8 bytes (`MAGIC_BYTE_COUNT = 8`), so the discriminating
  bytes are *available* to `archiveFormatFromMagic`; the discrimination logic is what this feature
  adds. `ComicSourceFactory.openArchive` currently throws `UnsupportedComicFormatException` with
  explicit "Phase 5" messages for `Rar` and `SevenZip`.
- **TAR is not in `ArchiveFormat` at all** — it needs adding.
- **Apache Commons Compress 1.28.0** is already in the catalog. Its `SevenZFile` (7z) and
  `TarFile` / `TarArchiveInputStream` (TAR) readers are available with **zero new dependencies**.
  Commons Compress does **not** read RAR4/RAR5 (proprietary) — junrar handles RAR4; RAR5 is handled
  by detect-and-offer-convert-externally (see Open questions Q1).
- `PageExtractionCache` and `BitmapDownscaler` (from the page-thumbnails work, [[page-thumbnails-plan]])
  are the decode plumbing the **read** path builds on — the new sources wire into the exact same cache +
  `SubSamplingSourceFactory` path as `ZipComicSource`. (Note: the cache is for *reading*, not converting —
  see ConvertComicWorker below for why the converter must bypass it.)
- **There is no SAF write-back code in the repo yet.** `CbzMetadataWriter` is referenced by
  [[reader-power-plan]] and [[metadata-fetch-plan]] but **does not exist** — a grep for
  `contentResolver.openOutputStream` / `DocumentsContract.renameDocument` hits only docs. So this
  feature must **build the SAF raw-byte write-back from scratch** (Task 8 owns it). It is *not* reuse
  of an existing helper. If [[reader-power-plan]] lands first and introduces `CbzMetadataWriter`, share
  it; otherwise the converter ships its own writer and reader-power adopts it later. Either way, treat
  the writer as new code this feature is responsible for.

---

## Scope

**Included:**
- `RarComicSource`: junrar for RAR4 reading; natural-sort image entries; same `PageExtractionCache` +
  `SubSamplingSourceFactory` + `ioDispatcher` injection pattern as `ZipComicSource`. Throws
  `UnsupportedComicFormatException("RAR5 not supported — convert to CBZ first")` when handed a RAR5
  archive (it cannot read it).
- `SevenZipComicSource`: Commons Compress `SevenZFile` for CB7/7z; natural-sort image entries; same
  wiring as `ZipComicSource`.
- `TarComicSource`: Commons Compress `TarFile` for CBT/TAR; same pattern.
- `ArchiveFormat.Tar` added to the enum + detection. TAR has no reliable leading magic, so detection
  falls through to the `.cbt` / `.tar` extension after ZIP/RAR/7z/PDF magic fails (see Architecture).
- `ArchiveFormat.Rar5` added; `archiveFormatFromMagic` extended to discriminate RAR4 from RAR5 at the
  byte level (the 8 magic bytes are already read).
- **Convert-on-import worker** (`ConvertComicWorker`, `@HiltWorker`): takes SAF URIs of **RAR4 / CB7 /
  CBT** comics, opens the **raw archive library directly** (junrar `Archive` / Commons Compress
  `SevenZFile` / `TarFile` — **not** through `ComicSource`/`PageExtractionCache`; see Architecture for
  why), copies **every entry byte-for-byte — images *and* `ComicInfo.xml`, preserving entry names** —
  into a `ZipArchiveOutputStream` in app cache (no re-encode), then SAF-writes it back over the
  original document and triggers a partial re-scan. Runs in WorkManager; surfaces progress via the
  scan-banner pattern. **Offered, not mandatory.**

**Excluded:**
- **RAR5 reading** *and* **RAR5 convert-on-import**: RAR5 is proprietary and junrar's RAR5 support is
  incomplete — and crucially, converting RAR5→CBZ would require *reading* RAR5, which we cannot do. So
  RAR5 is detected and the user is told to **convert externally, then re-scan**. RAR5 is **not** a
  valid `ConvertComicWorker` input and the in-app "Convert to CBZ" action is **not** offered for it
  (only an "unsupported — convert externally" message). See Open questions Q1.
- **CBR/CB7/CBT `ComicInfo.xml` write-back**: those formats aren't write-back targets (the metadata
  editor in [[reader-power-plan]] covers CBZ only). Convert-on-import to CBZ solves this upstream.
- **EPUB comics**, **LZH**, **MOBI/AZW3**: out of scope.

---

## Architecture

### ComicSource factory dispatch

```
reader/source/
├── ZipComicSource.kt      (existing, unchanged)
├── FolderComicSource.kt   (existing, unchanged)
├── PdfComicSource.kt      (existing, unchanged)
├── RarComicSource.kt      (new — junrar; throws on RAR5)
├── SevenZipComicSource.kt (new — Commons Compress SevenZFile)
└── TarComicSource.kt      (new — Commons Compress TarFile)

reader/ArchiveFormat.kt          → add Tar + Rar5 variants
data/scan/ConvertComicWorker.kt  (new — WorkManager RAR4/CB7/CBT → CBZ)
```

`ComicSourceFactory.openArchive`'s `when (detectArchiveFormat(...))` gains arms for `Rar` (→ junrar
`RarComicSource`), `SevenZip` (→ `SevenZipComicSource`), `Tar` (→ `TarComicSource`), and `Rar5`
(→ throw with a "convert externally" message). CBR/CB7/CBT open the same page-image path as ZIP; only
the extraction library differs.

**Concurrency — this is the part that is *not* "same wiring as ZipComicSource":** the reader engine
issues `openPage`, `prefetch`, and `pageDimensions` concurrently over a multi-threaded `ioDispatcher`.
`ZipComicSource` gets away with this because Commons Compress `ZipFile.getInputStream` tolerates
interleaved reads. The new readers do **not**:
- `SevenZFile` and `TarFile` are **single-cursor, stateful** objects — concurrent random access
  corrupts reads. Each source must serialize *all* archive access (entry listing + every
  `getInputStream`) behind a `kotlinx.coroutines.sync.Mutex`. junrar's `Archive` is likewise not
  thread-safe; serialize it too.
- **Solid 7z** shares one compression stream across entries, so each random `getInputStream(entry)`
  decompresses from the block start — page jumps are O(block), not O(1). Acceptable for reading, but
  do not promise ZIP-like seek performance.

### junrar wiring (RarComicSource)

junrar's API is **not** shaped like Commons Compress `ZipFile`, and you cannot hand it a `File` for a
SAF content URI. Concretely:
- Construct from a stream: `Archive(ParcelFileDescriptor.AutoCloseInputStream(pfd))` (junrar buffers
  internally). This is sequential; combined with the access Mutex above it is correct, if not the
  fastest.
- Enumerate via `archive.fileHeaders` (`List<FileHeader>`), filter to images by
  `FileHeader.fileName` through `isImageName`, natural-sort by name.
- Extract one entry with `archive.getInputStream(fileHeader)` into the page cache (same
  `cache.getOrPut { dest -> ... }` shape as `ZipComicSource.extractEntry`).
- junrar throws on encrypted/RAR5 archives; map those failures to `PageError`/the open-level error as
  `ZipComicSource` does. (Detection already routes RAR5 to a factory throw, so `RarComicSource` should
  normally only see RAR4 — but keep the defensive throw.)

### RAR4 vs RAR5 discrimination

Both archives open with `Rar!` (`52 61 72 21`), so 4 bytes can't tell them apart. Extend
`archiveFormatFromMagic` to inspect byte index 6 (within the 8 already read):
- `52 61 72 21 1A 07 00`      → `ArchiveFormat.Rar`  (RAR 1.5–4.x, readable by junrar)
- `52 61 72 21 1A 07 01 00`   → `ArchiveFormat.Rar5` (unreadable — offer convert externally)

Note `archiveFormatFromMagic` currently early-returns on `header.size < 4`; the RAR arm must guard for
`size >= 7` before reading the discriminator and treat a too-short RAR header as `Rar` (junrar will
surface a real error).

### TAR detection

TAR has no reliable leading magic (the `ustar` signature sits at offset 257, past the 8-byte sniff).
Strategy in `detectArchiveFormat`:
1. Try magic first (ZIP / RAR / RAR5 / 7z / PDF covers the common cases).
2. If unrecognised, fall through to extension: `.cbt` / `.tar` → `ArchiveFormat.Tar`.
3. If the extension is also unrecognised, treat as ZIP (current fallback), letting `ZipComicSource`
   throw an appropriate error.

### ConvertComicWorker

**Do not route conversion through `ComicSource`/`PageExtractionCache`.** That path is lossy for
conversion, by design:
- The page cache keys files as `{comicId}_{index}` with **no extension** (`PageExtractionCache.keyOf`).
  On re-scan, `ZipComicSource` filters entries through `isImageName`, which checks the **extension** —
  so a CBZ packed from cache filenames has zero readable pages.
- `ComicSource` never exposes original entry names, and `metadata()` returns a parsed `ComicMetadata`,
  not the raw `ComicInfo.xml` bytes — so converting through it silently **drops `ComicInfo.xml`** and
  the page filenames.

Instead, open the **raw archive library directly** (junrar `Archive` / `SevenZFile` / `TarFile`) and
do a faithful entry-by-entry copy into a `ZipArchiveOutputStream`:
1. Iterate **all** entries (not just images — also `ComicInfo.xml` and any sidecar the user shipped).
2. For each, create a `ZipArchiveEntry` with the **original entry name** and stream the bytes through
   verbatim (`STORED` or default deflate — **no image re-encode**).
3. Write to a temp file in app cache first; only once it is fully written and closed, copy it over the
   original document.

**SAF write-back — atomicity vs. stable hash (resolve the conflict honestly).** `comicHash` is
`SHA-256(uri.toString())` (`comicIdFor`), so **all** user data (progress, bookmarks) is keyed to the
document URI. Two mutually exclusive options:
- **Overwrite in place** via `contentResolver.openOutputStream(uri, "wt")`. URI (and thus hash) is
  preserved → user data survives. **But this is not atomic**: once the overwrite begins, a crash/cancel
  truncates the original. Mitigate by building the full CBZ in app cache first and overwriting in one
  pass, accepting a small corruption window. **This is the chosen approach.**
- ~~Write a sibling document + `DocumentsContract.renameDocument` + delete original~~ — atomic, but
  changes the document URI on most providers → **breaks the hash and orphans user data.** Rejected.

So the worker writes in place: cancellation *before* the overwrite starts leaves the original intact;
cancellation *during* the overwrite can corrupt it (re-running the convert fixes it). State this
plainly; do not claim both atomicity and a stable hash.

**Extension stays `.cbr`/`.cb7`/`.cbt`.** Overwriting in place keeps the original filename, so a
converted file now holds ZIP bytes under a RAR/7z/TAR extension. Reading still works (detection is
magic-first), but `LibraryScanWorker.formatOf` is extension-derived, so the DB `format` stays wrong
and the "Convert to CBZ" action would re-offer on an already-converted file. **Accepted wart for v1**;
dedupe the action by content (re-detect magic) rather than by stored `format`, and note that a true
rename is deferred because it would change the URI/hash. After write-back, trigger a re-scan of the
affected root.

---

## Tasks

Follows the [[process]] incremental-layer pattern (`assembleDebug` after each task; `ktlintCheck` +
`test` clean at the feature boundary).

**1 — RAR4 source (junrar)**
1. Add `junrar` to `gradle/libs.versions.toml` (verify latest stable ≥ 7.5.5 against AGP 9 / min SDK 34).
2. Extend `ArchiveFormat` with `Rar5` and `Tar`; update `archiveFormatFromMagic` to discriminate
   RAR4 vs RAR5 (byte 6 — `00` = RAR4, `01` = RAR5; guard `size >= 7`) and to leave TAR to extension
   detection.
3. Implement `RarComicSource` per the junrar-wiring recipe in Architecture (`Archive` over an
   `AutoCloseInputStream`, natural-sort image `FileHeader` entries, **all archive access behind a
   `Mutex`**, same cache + sourceFactory + ioDispatcher pattern as `ZipComicSource`). Throws
   `UnsupportedComicFormatException("RAR5 not supported — convert to CBZ first")` for `Rar5`.
4. Wire into `ComicSourceFactory.openArchive`. **Test fixture: junrar cannot create RAR (read-only;
   RAR compression is proprietary) — commit a small pre-built binary `.cbr` to
   `app/src/test/resources/` (create the dir; load via classloader) rather than generating one.** Tests:
   image entries, natural sort, `ComicInfo.xml` parsing, out-of-range, corrupt entry. `assembleDebug`.

**2 — CB7 and CBT sources**
5. Implement `SevenZipComicSource` (Commons Compress `SevenZFile`; list entries via `entries`/
   `getNextEntry`, extract a chosen entry via `getInputStream(entry)`; natural sort; **all `SevenZFile`
   access serialized behind a `Mutex` — it is single-cursor and not concurrency-safe like `ZipFile`**).
   No new dependency. Note solid-archive seek cost (see Architecture).
6. Implement `TarComicSource` (Commons Compress `TarFile` for random access; natural sort; **same
   `Mutex` serialization**). Add `.cbt` / `.tar` extension detection to `detectArchiveFormat` (fall
   through to it after magic fails; else ZIP). Unlike RAR, 7z/TAR fixtures **can** be generated in-test
   via `SevenZOutputFile` / `TarArchiveOutputStream`.
7. Wire both into the factory; unit tests. `assembleDebug`.

**3 — Convert-on-import worker**
8. Build the **SAF raw-byte writer** (new — does not exist in the repo) and `ConvertComicWorker`
   (`@HiltWorker`, `CoroutineWorker`): accepts `comicUri` as WorkData; opens the **raw archive library
   directly** (not `ComicSource`); copies **every entry byte-for-byte, preserving names, including
   `ComicInfo.xml`** into a `ZipArchiveOutputStream` in app cache; overwrites the original in place via
   `openOutputStream(uri, "wt")` (URI/hash preserved; non-atomic — see Architecture); triggers a
   partial re-scan. Progress via `setProgress`. Add `"cbt" -> "CBT"` to `LibraryScanWorker.formatOf`
   (CBT currently falls through to `UNKNOWN`).
9. Add a **"Convert to CBZ"** action for **RAR4 / CB7 / CBT only**, as a context-menu action on those
   covers in the library grid; **gate it on detected magic, not the stored `format` string**, so an
   already-converted (still-`.cbr`-named) file does not re-offer it. The reader error screen for RAR5
   shows an **"unsupported — convert externally"** message and does **not** offer the in-app convert
   action. Uses `WorkManager.enqueueUniqueWork` with a unique work name per URI; progress via a
   `ScanRepository`-style `WorkInfo` flow.
10. `ktlintCheck` + `test` clean.

---

## Dependencies

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| junrar | `com.github.junrar:junrar` | Latest stable (≥ 7.5.5) | RAR4 reading; pure Java, min SDK 34 compatible; verify on Maven Central at implementation time |

**Already present — no change:** Commons Compress 1.28.0 (`SevenZFile` + `TarFile` for CB7/CBT). No
Room or DataStore changes in this feature.

---

## Open questions

1. **RAR5 reading**: the v1 plan detects RAR5 and tells the user to convert externally (we cannot read
   RAR5, so we cannot convert it in-app either). Acceptable, or should we investigate bundling a
   prebuilt `libunrar.so` (open-source unrar, free for non-commercial personal use)? A native `.so`
   needs NDK build setup but would make RAR5 transparent (read **and** convert).

---

## Verification

`ktlintCheck` + `test` clean at the feature boundary.

- **Unit**: `RarComicSource` against a **committed binary RAR4 fixture** (natural sort, `ComicInfo.xml`,
  out-of-range, corrupt entry — RAR4 cannot be generated in-test, see Tasks); `SevenZipComicSource` +
  `TarComicSource` the same but with **in-test-generated** 7z/TAR fixtures; `archiveFormatFromMagic`
  discriminates RAR4 / RAR5 / 7z / TAR-by-extension / ZIP. `ConvertComicWorker`: every output entry
  (images **and** `ComicInfo.xml`) byte-identical to the originals with names preserved (no re-encode);
  output is a valid ZIP that re-opens with the same `pageCount`; original file intact if the worker is
  cancelled **before** the in-place overwrite begins (it is not atomic once writing starts — see
  Architecture).
- **Manual**: open a real CBR (RAR4) → pages render; open a RAR5 file → clear "unsupported — convert
  externally" message, **no** in-app convert action; open a CB7 and a CBT → pages render; convert a
  CB7 → it reopens as CBZ, original replaced, library entry updated after re-scan.
- **Regression**: CBZ / PDF / folder reading unaffected by the new dispatch arms.
