---
type: plan
feature: archive-formats
status: planned
tags:
  - type/plan
  - status/planned
  - feature/archive-formats
---

# Archive Formats — CBR / CB7 / CBT: Plan

Format breadth for the reader. This was **sub-milestone 5a** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent, independently-shippable
feature. It adds `RarComicSource` (RAR4), `SevenZipComicSource` (CB7/7z), and `TarComicSource`
(CBT/TAR) behind the existing `ComicSource` interface, plus a convert-on-import worker that repacks
RAR4/CB7/CBT into CBZ. The reader UI never changes — only the factory's extraction arm does.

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
  are the decode plumbing this feature builds on — the new sources wire into the exact same cache +
  `SubSamplingSourceFactory` path as `ZipComicSource`.
- `CbzMetadataWriter`'s raw-byte SAF write-back path is the template the `ConvertComicWorker` reuses.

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
  CBT** comics, extracts every image entry via the appropriate source, repacks as a CBZ in app cache
  (raw-byte copy, no re-encode), then SAF-writes it back over the original (same
  `contentResolver.openOutputStream` path as `CbzMetadataWriter`), and triggers a partial re-scan.
  Runs in WorkManager; surfaces progress via the scan-banner pattern. **Offered, not mandatory.**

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

Opens the source via the relevant `ComicSource`, iterates pages, pulls the **raw compressed image
bytes** from `PageExtractionCache.fileFor(comicId, index)` (bypassing bitmap decode), and repacks them
into a new `ZipArchiveOutputStream` in app cache — exactly the raw-copy path `CbzMetadataWriter` uses.
**No re-encoding; original image bytes preserved.** It then SAF-writes the CBZ over the original URI
(temp-then-replace so a cancelled run leaves the original intact) and triggers a re-scan of the
affected root. `comicHash` is URI-derived and unchanged, so user data keyed by hash survives.

---

## Tasks

Follows the [[process]] incremental-layer pattern (`assembleDebug` after each task; `ktlintCheck` +
`test` clean at the feature boundary).

**1 — RAR4 source (junrar)**
1. Add `junrar` to `gradle/libs.versions.toml` (verify latest stable ≥ 7.5.5 against AGP 9 / min SDK 34).
2. Extend `ArchiveFormat` with `Rar5` and `Tar`; update `archiveFormatFromMagic` to discriminate
   RAR4 vs RAR5 (byte 6) and to leave TAR to extension detection.
3. Implement `RarComicSource` (junrar `Archive` + natural-sort `FileHeader` entries; same cache +
   sourceFactory + ioDispatcher pattern as `ZipComicSource`). Throws
   `UnsupportedComicFormatException("RAR5 not supported — convert to CBZ first")` for `Rar5`.
4. Wire into `ComicSourceFactory.openArchive`; unit tests against a junrar-built RAR4 fixture (image
   entries, natural sort, `ComicInfo.xml` parsing, out-of-range, corrupt entry). `assembleDebug`.

**2 — CB7 and CBT sources**
5. Implement `SevenZipComicSource` (Commons Compress `SevenZFile`; walk entries via `getNextEntry`;
   natural sort; same cache + sourceFactory pattern). No new dependency.
6. Implement `TarComicSource` (Commons Compress `TarFile` for random access; natural sort; same
   pattern). Add `.cbt` / `.tar` extension detection to `detectArchiveFormat`.
7. Wire both into the factory; unit tests. `assembleDebug`.

**3 — Convert-on-import worker**
8. Implement `ConvertComicWorker` (`@HiltWorker`, `CoroutineWorker`): accepts `comicUri` +
   `sourceFormat` as WorkData; opens the source, extracts raw page bytes, packs a CBZ in app cache,
   temp-then-replace SAF write-back, partial re-scan. Progress via `setProgress`.
9. Add a **"Convert to CBZ"** action for **RAR4 / CB7 / CBT only**: as a context-menu action on those
   covers in the library grid. The reader error screen for RAR5 shows an **"unsupported — convert
   externally"** message and does **not** offer the in-app convert action. Uses `WorkManager.enqueue`
   with a unique work name per URI; progress via a `ScanRepository`-style `WorkInfo` flow.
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

- **Unit**: `RarComicSource` against a generated RAR4 fixture (natural sort, `ComicInfo.xml`,
  out-of-range, corrupt entry); `SevenZipComicSource` + `TarComicSource` the same; `archiveFormatFromMagic`
  discriminates RAR4 / RAR5 / 7z / TAR-by-extension / ZIP. `ConvertComicWorker`: output page bytes
  byte-identical to the originals (no re-encode); output is a valid ZIP; original file intact if the
  worker is cancelled mid-run (temp-then-replace).
- **Manual**: open a real CBR (RAR4) → pages render; open a RAR5 file → clear "unsupported — convert
  externally" message, **no** in-app convert action; open a CB7 and a CBT → pages render; convert a
  CB7 → it reopens as CBZ, original replaced, library entry updated after re-scan.
- **Regression**: CBZ / PDF / folder reading unaffected by the new dispatch arms.
