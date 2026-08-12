---
type: plan
feature: comic-identity
status: planned
tags:
  - type/plan
  - status/planned
  - feature/comic-identity
---

# Comic identity — Plan

> Scoped out of [[saf-grant-recovery-plan]] §Open questions **Q1, decided 2026-08-07: option (b)**,
> a content-derived key alongside the URI hash, as its own slice.
>
> This slice **blocks** [[phase5-remainder-plan]] §5c-D — that restore cannot honestly claim to
> preserve read progress until this lands. It does **not** block [[saf-grant-recovery-plan]], which
> works today for the same-path case and should ship first.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [ ] `content_key` derived from a page-entry manifest, not container bytes
- [ ] `MIGRATION_7_8` adding `content_key` beside the existing `comicHash`
- [ ] Backfill pass computing keys for existing rows
- [ ] `ReadProgress` re-keyed onto `content_key`; `comicHash` retained for lookup during transition
- [ ] Verify a `CbzMetadataWriter` write-back and a `ConvertComicWorker` repack both preserve progress
- [ ] Unblocks 5c-D restore ([[phase5-remainder-plan]])

## Context

`comicHash` is SHA-256 of the document URI string, not of content:

```kotlin
// ComicInput.kt:44 — the only place it is derived; LibraryScanWorker.kt:282 is the only caller
fun comicIdFor(uri: Uri): String =
    MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())...
```

So a comic's identity is its *location*. Move the folder, swap the SD card, restore to another
device, and every hash changes. The blast radius is wider than read progress:

| Consumer | Keyed by | Effect of a path change |
|---|---|---|
| `read_progress` | PK `comic_hash` | Every progress row orphans |
| `comics.comic_hash` | UNIQUE index; JOIN key in 5 `ComicDao` + 3 `SeriesDao` queries | Rescan inserts a parallel row set |
| `filter_settings` DataStore | per-comic scope string | Per-comic filters silently revert to global |
| `comic_settings` DataStore | legacy fallback scope | Legacy path can no longer find its row |

The `filter_settings` case is newly relevant: the Auto Backup allowlist (landed `ffbe8ac`) *does*
carry `filesDir/datastore`, so those URI-keyed scopes now travel to a new device and land next to a
library whose URIs have changed. Harmless — `resolveFilterSpec` falls through per-comic → global →
`None` — but it is dead weight that this slice can clear.

### The constraint that shapes the whole design

The obvious key — file size, or a hash of the first N bytes — is **wrong here**, and
`MetadataWriteWorker`'s own doc comment says why:

> Finally enqueues a re-scan: the rewritten files' `contentSignature` (byte size) **changed**, so the
> incremental-scan guard re-parses them and picks up the new `ComicInfo.xml`.

`CbzMetadataWriter` rewrites the archive in place on every metadata write-back, and
`ConvertComicWorker` repacks CBR/CB7/CBT to CBZ. A byte-derived key would therefore change **every
time the user edits metadata or converts a file** — orphaning progress during totally ordinary use.
That is worse than the bug being fixed.

The key must be stable under "the container was rewritten but the pages did not change".

The existing `contentSignature` column is exactly the byte-size value that moves, so it cannot be
reused as-is. It stays where it is, doing its current job (the incremental-scan guard, which *wants*
to notice a rewrite).

## Scope

**Included:**

- A `content_key` column on `comics`, derived from page content rather than container bytes.
- A DDL-only migration plus a resumable backfill Worker.
- `read_progress` re-keyed onto it, with a merge rule for the rows that collide.
- A dual-key read path so nothing breaks while the backfill is incomplete or impossible.
- Migration of the `filter_settings` per-comic scopes.

**Excluded:**

- Grant recovery / re-link — [[saf-grant-recovery-plan]], ships first.
- The `.yattabak` backup format — 5c-D, consumes this.
- Cross-*library* deduplication (showing one card for two copies of a file). This slice makes
  duplicates *share progress*; collapsing them in the UI is a separate question.

## Decisions

### D1 — The key is a manifest of page entries, not of container bytes

Derive from the **sorted list of image entry names + their uncompressed sizes**, excluding
`ComicInfo.xml` and any non-image entry. Rationale:

- **Stable under metadata write-back.** `CbzMetadataWriter` uses `ZipFile.copyRawEntries`, so image
  entries survive byte-identical; only `ComicInfo.xml` and the container framing change. Excluding
  non-image entries makes the key blind to exactly the thing that moves.
- **Cheap.** For ZIP this is a central-directory read — no decompression, no page decode. The scan
  already opens every archive to count pages, so the key can be computed in the pass that is
  already happening.
- **Stable across path and device**, which is the entire point.

Per-format rules:

| Format | Manifest source |
|---|---|
| CBZ / CB7 / CBT / CBR | Image entry names + uncompressed sizes, sorted |
| Folder | Child image file names + sizes, sorted |
| PDF | Page count + file size — PDFs have no entry list, and nothing in the app rewrites a PDF, so byte-derived is safe here |

**This wants a spike before it is built** (see §Open questions), because the cost is measured over
SAF on a real library, not guessed.

### D2 — `content_key` is NOT unique, and duplicates deliberately share progress

`comics.comic_hash` is UNIQUE today because a URI is unique by construction. A content key is not:
the same file legitimately exists twice, in two roots or as a backup copy. **No unique index.**

The consequence is a real behaviour change: two copies of the same comic share one progress row, so
reading one marks the other read. This is the right answer — the user read *that comic* — but it is a
decision, not a side effect, and it should be stated in the design doc.

### D3 — The migration is DDL only; the backfill is a Worker

A Room migration receives a `SupportSQLiteDatabase` and nothing else — no `Context`, no
`ContentResolver`. Even with one, computing keys inside a migration would mean unbounded SAF IO on the
app-start path, and would **fail outright when the grant is missing**, which is precisely the scenario
this whole line of work exists for.

So:

- `MIGRATION_n_n+1` adds a nullable `content_key` column + a non-unique index. Instant, no IO.
- `ComicIdentityBackfillWorker` walks comics with a null `content_key`, computes it, writes it back.
  Resumable (null is the work queue), root-scoped, and it **skips roots with no grant** rather than
  failing — it will run again after a re-link.

### D4 — Dual-key reads, permanently

Backfill is not guaranteed to complete: a root may be unreachable indefinitely. So the URI hash is not
removed — it stays as the fallback rung.

Resolution order for a comic's progress: **`content_key` if present → `comic_hash`**. This also keeps
the reader's ad-hoc picker opens working, which `ReadProgressEntity`'s doc comment calls out as the
reason progress is not a `Comic.id` foreign key in the first place.

### D5 — Take `MIGRATION_7_8`; leave `6_7` to 5c-A Search

Schema is at v6 (`YattaDatabase.kt:13`, `Migrations.kt` holds `1_2`…`5_6`). CLAUDE.md already assigns
`MIGRATION_6_7` to 5c-A Search (`comics.writer`/`penciller`/`genre` + `comics_fts`). Neither is
written yet, but renumbering a slice that is already named in two docs invites exactly the drift this
project has cleaned up before. **This slice is 7→8.**

If it ships before Search, renumber then — one edit here, versus edits across `phase5-remainder-plan`
and CLAUDE.md.

### D6 — Re-keying `read_progress` is a table rebuild with a merge rule

Changing a PK in SQLite means create-new → copy → drop → rename. The copy is not 1:1: rows whose
comics now share a `content_key` must **merge, keeping the most recently read** (`MAX(last_read_at)`),
with `completed` OR-ed so a finished read is never downgraded by a stale partial one.

This happens in the **backfill**, not the migration — the keys do not exist until the backfill has run.
Until then `read_progress` keeps its `comic_hash` PK and D4's fallback carries it.

### D7 — Migrate `filter_settings` scopes; drop the `comic_settings` legacy scope

Per-comic filter scopes are rewritten from URI hash to content key as each comic is backfilled.
`ComicSettingsStore`'s legacy DataStore fallback is a one-way read path into Room that has already
served its migration; it is not worth re-keying — leave it, and let it miss.

## Implementation

**Layer 1 — schema.** `content_key` column + index, `MIGRATION_7_8`, bump to v8, export schema
`8.json`. `MigrationTest` case 7→8.

**Layer 2 — derivation.** `ComicContentKey` in `reader/` beside `ComicInput.kt`, computed from a
`ComicSource`'s entry list so every format is covered through the one interface. Pure given a
manifest, so the hashing is JVM-testable without files.

**Layer 3 — backfill.** `ComicIdentityBackfillWorker`, enqueued after migration and after any
successful re-link; grant-aware, resumable, batched.

**Layer 4 — read path.** `LibraryRepository` progress lookups take the D4 fallback chain; the
`ComicDao`/`SeriesDao` JOINs move to `content_key` with a `COALESCE` onto `comic_hash`.

**Layer 5 — scan.** `LibraryScanWorker` computes the key in the existing open-and-count pass so new
comics are never backfill work.

## Tests

- **Unit** — key derivation: identical manifests → identical keys; a changed `ComicInfo.xml` →
  **unchanged** key (the D1 guarantee, and the single most important test in the slice); a changed page
  → changed key; per-format manifest rules; the D6 merge rule.
- **Instrumented** — `MigrationTest` 7→8; backfill resumability (kill mid-run, rerun, converges);
  backfill skips a grantless root without failing; progress survives a simulated path change.
- **Roborazzi** — none; no UI surface.

## Verification

- `ktlintCheck`, `assembleDebug`, `test`, `verifyRoborazzi`, `MigrationTest` on a GMD.
- **Manual, on the Tab S11** — the acceptance case is: read a few volumes, run a metadata write-back
  over the series, confirm **progress is untouched**; then move the library folder, re-link, confirm
  progress still resolves. Both halves are required — the first is the regression this design exists
  to avoid, the second is the feature.

## Open questions

**Q1 — Spike the manifest read cost before committing to D1.** Measure, over SAF on the real ~27-volume
library and on a large CBZ: time to read the central directory for each format, and the folder-comic
case where each child is a separate `DocumentsContract` query (likely the slow one). If a full manifest
is too slow, the fallback is a truncated manifest — first N entries plus total entry count — which
weakens collision resistance but keeps the write-back stability that matters. Mirrors how the auto-crop
L4 spike was handled in [[page-filters-plan]].

**Q2 — Does `ConvertComicWorker` preserve image bytes exactly?** D1's stability guarantee assumes a
CBR→CBZ repack copies image entries verbatim. If it re-compresses, entry *sizes* change and converted
comics lose progress. Needs a read of the convert path; if it does re-compress, the manifest should use
entry **names + count** only, dropping sizes.

## Risks

- **Collision.** Names+sizes is weaker than a content hash. Two genuinely different comics with
  identical page-name schemes and sizes would merge progress. Unlikely with real files; the mitigation
  if it bites is to fold in a hash of the first page's bytes, at real cost.
- **Backfill never completing** on a permanently unreachable root leaves those comics on the URI hash
  forever. D4 makes that correct rather than broken, but it means the slice cannot be declared "done"
  by the absence of null `content_key` rows.
- **Scope creep into deduplication.** D2 makes duplicates share progress, which will immediately raise
  "why are there two cards for the same comic". That is out of scope here — resist it.
