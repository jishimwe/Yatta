---
type: reference
tags:
  - type/reference
  - feature/settings
---

# Settings surface audit — 2026-08-08

> **Mirrored into the repo 2026-08-14, closing #39.** Until now this audit existed only as a
> published artifact URL that nothing in git referenced. The text below is that artifact, carried
> over near-verbatim (mockup SVGs described in prose instead of redrawn). **This document is the
> historical record of what the audit found and why — it is not where current state lives.** For
> whether any given finding is fixed, open, or superseded, see `gh issue list` and
> [[bug-tracking-plan]]'s seed-backlog table (issues #23, #32–#38 are this audit's unresolved
> items — D3, D4/D5 and the Pass 3 propositions among them). A1–A4, D1 and E1 shipped as the
> [[settings-truth-design]] pass; B1–B2 and C1–C4 as the [[settings-language-design]] pass; N1–N10
> shipped as three further cross-cutting commits outside either plan, listed in
> [[bug-tracking-plan]]'s "Verified during the 2026-08-09 session" section. D2's hub proposal was
> argued down rather than built — see its note below. Nothing here should be hand-edited to reflect
> later state; re-run the audit and publish a new dated file instead.

**Scope** `ui/settings/` · `AppSettingsStore` · the gear entry point
**At commit** `2c067f0` (master)
**Method** static read — nothing run on a device
**Passes** two — findings marked *revised on review* were corrected by the second

**Tally** — 6 must fix · 10 should fix · 10 worth doing · 13 propositions

## What each control actually reaches

Settings is a task panel opened from the library's gear: three group labels, two sliding pills, one
switch row, one storage row. The question worth asking of a settings screen is never how it looks —
it is whether every control has a reader on the other end.

| Control | Persisted as | Read by | Effect |
|---|---|---|---|
| Reading direction | `default_reading_direction` | `ReaderViewModel:280` | Rung 4 of the direction chain |
| Reduce motion | `reduce_motion` | `YattaApp` → `YattaTheme` | ORs with the system setting |
| Title language | `title_language` | nothing | none — see A1 |
| Clear cache | — | `SettingsViewModel:98` | Clears two of three stores — see A2 |

## Findings · A — Wiring

Where the control and the thing it claims to control have come apart.

### A1 · Must fix — Title language is a dead control

The pill writes to DataStore and DataStore keeps the value. Nothing in the app ever reads it back.
Picking Romaji changes a preference file and nothing else — the write-back worker still resolves
every series title in English.

**Evidence.** `MetadataApplier.kt:18` takes `titleLanguage` with a default of `English` — and
`MetadataWriteWorker.kt:130`, its only production caller, never passes one.
`MangaDexProvider.kt:80` hardcodes `TitleLanguage.English`. `MetadataMatchViewModel.kt:44` injects
`AppSettingsStore` and never touches it — the intended wiring, abandoned half-built.

**Fix.** Read `appSettingsStore.settings.first().titleLanguage` in the worker and pass it into
`buildComicMetadata`; use it for the candidate titles the match sheet displays, or delete the unused
injection. Add a `MetadataApplierTest` case pinning Romaji and Native output, so the wire can't come
loose again. If it isn't going to be wired this pass, hide the control — a preference that lies is
worse than a missing one.

**Adjacent.** `buildComicMetadata`'s `canonicalTitle` parameter is dropped by the same call site, so
the written `<Title>` is only ever whatever the file already had. Same one-line class of bug; worth
fixing in the same edit.

### A2 · Must fix — The storage row says "cover" and means "page"

The row is labelled *Page & cover cache*. The number under it is the page extraction cache plus the
page-thumbnail cache. Cover thumbnails — 960 px a piece, and for a large library the biggest of the
three stores — live in a different directory entirely, are not counted, and survive Clear untouched.
A user who clears to reclaim space watches the number drop and the disk not move much.

**Evidence.** `SettingsViewModel.kt:93` sums `PageExtractionCache` (`cacheDir/pages`) and
`PageThumbnailStore` (`cacheDir/page-thumbs`). Covers are `filesDir/thumbs2`
(`DatabaseModule.kt:76`, `@ThumbnailsDir`) and appear in neither `sizeBytes()` nor `clear()`. String
at `strings.xml:302`.

Three on-disk stores, one meter: `cacheDir/pages` (extracted page files) and `cacheDir/page-thumbs`
(page grid thumbnails) are both counted and cleared by the settings row; `filesDir/thumbs2` (every
cover, at 960 px) is neither — and the label promises it is.

**Fix.** Split it into two rows rather than widening one number. **Page cache** is free to clear —
it regenerates on the next read. **Cover thumbnails** costs a re-extract across the whole library, so
it deserves its own row, its own size, and wording that says so. (Coil's own disk cache holds only
fetched MangaDex art and is small enough to leave out.)

### A3 · Should fix — The size is read once and then never again

Open settings, read twenty volumes, open settings again: the same number. The disk walk runs in
`init`, and the ViewModel outlives the sheet — `hiltViewModel()` inside `SettingsSheet` resolves
against the library's back-stack entry, which is the start destination and therefore permanent.

**Evidence.** `SettingsViewModel.kt:73` (`init { refreshStorageBytes() }`) against
`SettingsSheet.kt:26`. The polish-19 design doc's claim that "the cache-size read only happens while
the sheet is actually open" holds for the first open only.

**Fix.** Refresh per open — either a `SettingsEvent.Refresh` fired from a `LaunchedEffect(Unit)` in
the sheet, or move the read into a `flow {}` that `WhileSubscribed` restarts. The second is less code
and makes the staleness structurally impossible.

### A4 · Worth doing *(revised on review)* — On the first open of each session, the sheet shows defaults and then animates to the truth

`stateIn(initialValue = SettingsUiState())` paints LTR, reduce-motion-off and English before
DataStore's first emission, and the pill animates its indicator on the change — so an RTL reader
watches the selection slide across the control. That is motion rule 5 inverted: it doesn't arrive
naked, it arrives dressed as someone else.

**Evidence.** `SettingsViewModel.kt:70` against `YattaSlidingPillToggle.kt:63`
(`animateFloatAsState` on `selectedIndex`, which initialises *at* its target and animates only when
the target changes).

**Revised on review.** This was published as happening **every time settings opens**. That was
wrong, and it contradicted A3 on the same page. `WhileSubscribed(5_000)` leaves
`replayExpirationMillis` at its `Long.MAX_VALUE` default, so the replay cache is never dropped when
the last subscriber leaves — and A3 establishes that the ViewModel outlives the sheet. Every open
after the first therefore starts from the settled value. It is a **cold-start** defect, once per
process. Severity dropped from *should fix* to *worth doing*.

**Fix.** Not the seed-from-`AppSettingsViewModel` idea originally proposed — that VM has the
identical `WhileSubscribed(5_000)` + `initialValue = AppSettings()` shape and is only reliably warm
because `YattaApp` subscribes at the root. Snap instead: track whether the previous value was the
synthetic default and skip the animation on the first real one.

## Findings · B — Accessibility

Both are semantics defects, not styling ones — and the codebase already knows the right answer, it
just wrote it somewhere else.

### B1 · Must fix — The pills are not announced as a choice

Each option is a bare `clickable` box: no `Role.RadioButton`, no `selectable`, no
`selectableGroup`, no group name. TalkBack reads "LTR, double-tap to activate" and never says which
is selected or what it sets. With a screen reader on, both of these controls are unusable.

**Evidence.** `YattaSlidingPillToggle.kt:88–94`. Compare `GlassSegmentedControl.kt:101`, built for
exactly this case — it prefixes each segment's announcement with its `groupName` "so an icon-only
segment is never a silent control." The pill has three call sites: settings ×2 and
`ComicSheetFieldSections.kt:163`.

**Fix.** Add `selectable(selected, role = Role.RadioButton)` per option,
`Modifier.selectableGroup()` on the row, and a required `groupName` param folded into each option's
description. One component, three call sites fixed.

### B2 · Should fix — Reduce motion is two targets that disagree

A `ListItem` with its own `clickable` wrapping a `Switch` with its own `onCheckedChange` produces two
separately actionable nodes. The row announces as a Button, not a Switch, and its on/off state exists
only as a line of supporting *text* — so a screen reader hears the label and a sentence, never a
state.

**Evidence.** `SettingsSheetContent.kt:130–157`.

**Fix.** `Modifier.toggleable(value, role = Role.Switch, onValueChange)` on the row and
`Switch(checked, onCheckedChange = null)` — the standard Compose idiom, which merges into one
announced control. The existing instrumented test still passes.

## Findings · C — Design language

Settings is now the app's last surface built the way the reader's display panel was built four times
before it was rebuilt correctly.

### C1 · Should fix — Captioned rows, the pattern §6 was written to retire

A grey group label stacked over each control is the thing design-language §6 identifies as the tell:
"it means the control cannot say what it is, so a line of prose has to say it instead." Settings is
the one surface where a settings-form idiom is genuinely defensible — but here the captions are
load-bearing, because the pill really doesn't state what it sets. It shows *LTR / RTL* and leaves
"which of my many directions is this?" to the label.

**Fix.** Keep the three real section labels (Storage · Reading · Appearance — those are sections, not
captions) and swap both pills for `GlassSegmentedControl`. The selected segment carries the word, the
alternatives carry a glyph, and `groupName` supplies the caption to TalkBack instead of to the eye.
That is B1 fixed, C2 fixed and one caption deleted, in one change.

### C2 · Should fix — A hardcoded string, title-cased, with enum names for labels

`"Title Language"` is written inline — against the project checklist's "no hardcoded strings" — and
title-cased, against §8's sentence case. Its options render via `labelProvider = { it.name }`, so the
UI shows Kotlin enum constants: not localizable, and "Native" is developer vocabulary for what a
reader would call the original language.

**Evidence.** `SettingsSheetContent.kt:69` and `:76`. Every other label on this surface is a
`stringResource`.

**Fix.** Four string resources: "Title language", "English", "Rōmaji", "Original".

### C3 · Worth doing *(revised on review)* — Settings reaches past the shared wrappers to the Material primitives

The sheet builds its rows from `ListItem` and `Switch` directly, rather than through `SheetAction`
and `GlassToggleChip` — the wrappers every other sheet goes through.
`SwitchDefaults.colors(checkedTrackColor = primary)` overrides exactly one token and leaves thumb,
border and unchecked colors theme-derived, none of them ever checked against glass.

**Evidence.** `SettingsSheetContent.kt:151–154`. The precedent is the filter panel: three
`ListItem`+`Switch` rows became one 36 dp chip row, replacing 168 dp of height.

**Revised on review.** Published under the headline "raw Material controls in a codebase that
retired them." The premise is false — `ListItem` is not retired, it is the substrate the design
system's own `SheetAction` is built from (`SheetAction.kt:77`). `Switch` is *rare* (two files), not
forbidden. The narrower finding survives and is what's stated above: the problem is bypassing the
wrappers, not touching Material.

**Fix.** One `SettingsToggleRow` in `designsystem/` built on the same substrate, so the next toggle
added here doesn't re-derive the recipe a fourth time.

### C4 · Worth doing — Clear is the app's quietest button doing its loudest job

`YattaTextButton` is documented as the low-emphasis action — "See all", Cancel. It is currently the
affordance for deleting every cached page. §6 says a task panel's own controls carry the emphasis,
and `ManageLibrariesSheet` already grew the right precedent in polish-18: an inline confirm strip
that retired the app's last dialog.

**Fix.** `YattaTonalButton`, and once A2's cover-thumbnail row exists — which *is* expensive to undo
— the inline confirm strip for that one.

## Findings · D — Structure

The sheet was correctly scoped for three groups. Three separate plans already point new groups at
it.

### D1 · Must fix *(revised on review)* — The sheet cannot scroll — and on a tablet it is capped at 70% of the window

`SettingsSheetContent` is a plain `Column`, and every sheet body it can land in is another plain
`Column`. Nothing in the chain scrolls, in either presentation. Today's four groups fit at default
type size; at large font scale they will not, and no gesture reaches the clipped content.

**Evidence.** The gear reports an anchor (`LibraryTopBar.kt:176` → `LibraryScreenContent.kt:254`),
and `GlassSheet.kt:142` dispatches on `anchor != null && !COMPACT` — true on every tablet and every
phone in landscape. So the primary presentation is `AnchoredGlassSheet`, capped at
`ANCHORED_SHEET_MAX_HEIGHT_FRACTION = 0.7f`, whose own KDoc states the outcome: "content that
doesn't scroll is simply clipped to the cap, same as any other over-tall composable."
`YattaActionSheet`'s `maxHeightFraction` doesn't change it — that is one more `heightIn`, never a
scroll.

**Revised on review.** Published citing `GlassSheet.kt:334` — the `EdgeGlassSheet` column. That is
the **phone-portrait fallback**, not the path this tablet-first app actually takes. The finding is
unchanged in substance and gets stronger when argued from the right file: the tablet ceiling is 70%
of the window, not the full screen, and the clipping is documented as intended behaviour of the
container.

**Fix.** `verticalScroll(rememberScrollState())` on the content column, inside a
`weight(1f, fill = false)`. Height is bounded in both presentations — the edge sheet measures inside
a `fillMaxSize` box, the anchored one at `maxHeight = maxHeightRounded` — so `weight` resolves in
both. Do it before adding a fifth group, not after.

### D3 · Should fix — The global page-filter default has nowhere to live

The reader's filter panel can write a global default — `filterSettingsStore.save(null, spec)` —
that becomes the starting filter for every comic you haven't tuned individually. Nothing displays it
and nothing clears it. A user who once tapped "save as default" with sepia on has no route back to
plain pages except finding that button again and guessing.

**Evidence.** `ReaderViewModel.kt:566` writes the global scope; `FilterSettingsStore.load` falls
through per-comic → global → None. Settings references neither.

**Fix.** A Reading-group row: *Default page filters — On · Clear*, reading the global scope. A
setting that can only be written from a different screen isn't a setting yet.

### D2 · Worth doing — The sheet's own premise expires with the next unit of work

polish-19 chose a sheet because "the three groups here are far short of what would justify a full
editorial `SettingsScreen`." That was true and is about to stop being true: **Diagnostics**
(crash-visibility plan, task 9), **Backup & restore** (phase5-remainder §5e) and per-series defaults
(§5c) all name this file as their entry point.

**Recommendation.** Don't jump to a route yet. Make the sheet a **hub of task panels** —
Storage…, Reading…, Diagnostics… — each opening its own panel. That fits the existing modal grammar
exactly, and `GlassModalController`'s `isTopmost` already handles stacked sheets. Graduate to a real
`SettingsScreen` route when the hub itself passes roughly six rows.

> This recommendation is the one the second pass argued down — see the P3 mockup below. The verdict
> that shipped is stay-a-`GlassSheet`, graduate only Backup & restore and Diagnostics to routes.

### D4 · Worth doing — "Calculating" and "failed" are the same value

`storageBytes: Long?` uses null for "still scanning", which leaves nothing to say when the walk
throws — and `clearCaches()` has no error path at all. If a delete fails, the number simply doesn't
move and the user re-taps.

**Fix.** A small sealed `StorageState` — `Calculating` · `Ready(bytes)` · `Failed` — and a visible
failure string. Cheap, and it is the kind of state this codebase models properly everywhere else.

### D5 · Worth doing — A migration flag is riding in the user-preferences model

`AppSettings.seriesRenormalized` is a one-shot internal marker for `SeriesRenormalizer`, but it sits
in the same data class the settings UI binds to. Harmless today; it means the model named "app-wide
user preferences" contains something no user will ever set.

**Fix.** Drop it from `AppSettings` and keep only the existing `isSeriesRenormalized()` accessor,
which is already the one thing that reads it.

### E1 · Worth doing — The only settings class with logic is the only one untested

Coverage is otherwise good: `SettingsFormatTest`, `AppSettingsStoreTest` plus its instrumented
sibling, `SettingsSheetContentTest` (five semantics tests) and a two-config Roborazzi golden.
`SettingsViewModel` — the combine, the storage refresh, the clear — has no test at all, which is why
A3 shipped unnoticed: "clear, then re-read, and report the new size" is a four-line test.

**Fix.** A `SettingsViewModelTest` with fake caches, plus two more golden fixtures — the
`Calculating…` state and reduce-motion off. The current golden pins exactly one combination of
values.

## Propositions — what a comic reader's settings should hold

Grouped as they'd appear. Most of these already exist as behaviour in the codebase and are simply
not reachable — the note under each names what's already built.

**Library — move library management in.** Manage libraries, Rescan all, per-root comic/series
counts. *Both already exist as top-bar circles. Moving them cuts the resting cluster from five
floating shapes to three — §1.3's restraint budget, spent better. `getLibraryStats` is already
written.*

**Reading — the defaults that have no rung.** Default reading mode, default fit mode, default page
filters (D3), default direction *(exists)*. *Direction resolves through a four-rung chain ending at
an app default. Mode and fit resolve per-comic and per-window with no user rung at all — the
asymmetry is invisible until you want every manga to open in spread.*

**Appearance — give the look a dial.** Cover-seeded colour on/off, grid density, light theme, reduce
motion *(exists)*. *Seeding now drives the reader, sheets and heroes; it is the app's most opinionated
visual behaviour and the one with no escape hatch. Density is a single constant today
(`CoverCardMinWidth`).*

**Storage — say what is actually on disk.** Page cache (size, clear), cover thumbnails (size,
clear), the cache budget in use. *Fixes A2. `MemoryBudget.maxDiskCacheBytes` is computed from device
memory at startup and never shown — "148 MB of 512 MB" is more useful than a bare number.*

**Metadata — make the fetch legible.** Title language *(once A1 lands)*, write `ComicInfo.xml` on
match. *The write-back is currently unconditional and irreversible on someone else's files. A toggle
is the honest thing for an app whose pitch is that it respects your files.*

**Diagnostics — already planned.** Crash & ANR log list, export a log. *crash-visibility-plan task 9
specifies the row and the event. Land it inside D2's hub rather than as a fourth flat group.*

**About — the group a shipped app needs.** Version and build, open-source licenses. *v1.0.4 ships
publicly through GitHub Releases and bundles junrar, PDFium, Commons Compress, telephoto, Haze and a
set of vendored Phosphor glyphs. Attribution is an obligation, not a nicety — and a visible version
number is the first thing a bug report needs.*

## Proposed, in the app's own material — what three of these would look like

Drawn to the components that already exist — `GlassSegmentedControl`'s recess and seeded lozenge,
`SheetTray`'s fill, `CoverProgress`'s 3 dp bar, `TaskPanelHeader`'s title and ✕. The seed is the
lilac the reader's own previews use. Dark only, because the app is dark only.

### P1 — The Reading group stops explaining itself

Two captions and two pills become one section label, one control that names its own selection, and
two value rows for the settings you touch once a year: today's *Reading* caption + LTR/RTL pill +
*Title Language* caption + English/Romaji/Native pill becomes a segmented control for reading
direction (glyph + "Left to right" / glyph-only RTL), a second segmented control for reading mode
(Single/Spread/Webtoon/Continuous, glyph-only past the first), and two value rows — *Title language ·
English ›* and *Default page filters · Sepia ›* — whose right edge states the current value.

**What it costs.** The mode control is `GlassSegmentedControl` called with `ReadingMode.entries` —
the reader's display panel already calls it that way, so it is a copied call site, not a new
component. The two value rows are the new shape: a row whose right-hand side *is* the current value,
so the rare settings still state themselves without spending 44 dp of control on a choice you make
once. Closes **B1**, **C1**, **C2**, **D3**, and gives default reading mode a home.

**Held against it — second pass.** The segmented controls survive; the value rows don't. Four
segments do fit at compact width — 360 dp portrait leaves 288 dp of track after the sheet margin, the
content padding and the control's own 4 dp inset, and a selected segment costs about 46 dp plus its
word. The worry was unfounded; the component's tight case is the reader's 300 dp panel, and settings
is the roomier surface. But a value row is the caption rotated ninety degrees: `Title language ···
English ›` is a label plus a read-only echo — you still tap through to change it — which is strictly
more chrome than the pill it replaces. §6's objection is to the label, and the label survives the
rotation. Worse, the picker it opens is a **third modal family**: not an object sheet (no 72 dp of
art to head it), not a task panel (a ✕ and a 56 dp header around three radio rows is more chrome than
content). And settings has no seed to fill the selected segment with: `GlassSegmentedControl`
requires `selectedColor` with no default; `YattaActionSheet` has no `seedColor` parameter at all and
forwards none. So P1 as drawn lands on `MaterialTheme.colorScheme.primary` — brand orange — which is
the exact state `ReaderDisplayPanelContent` declares cannot happen in production. P1 must either ship
the app's first accent-filled segmented control or add a seed passthrough, and it should say which.
Separately, "Left to right" is a *full* name in the slot reserved for the short face, which clips
rather than ellipsises — the app already has `reader_direction_ltr`/`_rtl` for this. The better
version removes rows instead of adding them: both segmented controls with the existing short labels;
*delete* the title-language control until A1 is actually wired; and make default page filters a
read-only row with nothing but *Reset to none* (see the second-pass propositions). Same four findings
closed, no new modal family, two fewer rows.

> This is exactly the settings-language plan's B1/C1/C2 outcome: `GlassSegmentedControl` with the
> theme accent passed directly at the content call site, no seed passthrough and no `clampSeedFill`
> — the "which fix" question the revision leaves open above.

### P2 — Storage says what is on the disk

One number that measures two of three stores becomes two rows that each measure themselves: a *Page
cache* row (148 MB · rebuilds as you read, a meter against the budget, "148 MB of a 512 MB budget",
Clear) and a *Cover thumbnails* row (96 MB · only a rescan rebuilds these, Clear) — Clear on the
cover row opens an inline confirm strip ("Clear 96 MB of covers? Your library will show blanks until
the next scan.").

**What it costs.** A `sizeBytes()` and a `clear()` on the cover store (`@ThumbnailsDir` already has
the `File`), and `MemoryBudget.maxDiskCacheBytes` — computed at startup and currently invisible —
routed into the meter. The confirm strip is `ManageLibrariesSheet`'s, moved. Closes **A2** and
**C4**, and gives **D4**'s `Failed` state somewhere to render.

**Held against it — second pass.** The meter is drawn against a budget that governs half its own
numerator. `MemoryBudget.maxDiskCacheBytes` is passed to exactly one consumer, `PageExtractionCache`
(`ReaderModule.kt:66`); `PageThumbnailStore` gets a separate fixed 32 MB (`:24, :77`). The "148 MB"
the meter sits under is the sum of both, so the fraction can legitimately exceed 100%. Even
corrected, the denominator means nothing to a reader. It is derived as
`maxPageDimensionPx² × 4 ÷ 2 × 16` with a 64 MB floor, which on a Tab S11-class display lands near
537 MB — so the bar reads about a quarter full forever, varies per device in a way nobody can
predict, and never becomes actionable. And a meter asserts that full is a problem; both of these are
LRU caches that evict themselves, so full is their designed steady state. It also makes D4 worse
rather than better. A meter with no value renders as an empty track — pixel-identical to "0 bytes
cached", which is D4's exact complaint reproduced in a new widget. Keep the two rows and the confirm
strip; drop the meter. Each row states its size and its cost in one line, which is what "controls
that state their own value" actually asks for. If a bar is wanted, put it on the *thumbnail* row
alone, where the budget is a real, fixed, explicable 32 MB, and label it numerically (`24 / 32 MB`).
Render failure as a word — "Couldn't read" — never as an empty track.

### P3 — The sheet becomes a hub before it has to

Six rows instead of six stacked groups, each one previewing its own state and opening its own task
panel: Library (2 folders · 418 comics), Reading (Left to right · Single), Appearance (Cover colour
on), Storage (244 MB cached), Diagnostics (No crashes logged), About (v1.0.4) — each with a chevron
into its own panel.

**What it costs.** Nothing structural — `GlassModalController` already stacks sheets and already
knows which one is topmost, and each row's panel is the `YattaActionSheet` the groups are made of
today. The work is the value strings, and those are the point: a hub row that reads *Left to right ·
Single* answers the question most people opened settings to ask, without opening anything. Closes
**D2**, absorbs **D1**'s scroll problem by never being tall enough to have one, and gives the Library
and About groups a place to arrive.

**Held against it — second pass.** It triples the tap cost of the app's most-used setting. Today the
gear and a pill is two taps. The hub makes it three — and five to change two settings in different
groups, because a panel opened from a panel goes on the modal stack and Back resolves only to the
topmost entry. The current sheet's whole value is that all three groups are visible at once. Five of
the six live previews cannot be built today. Only the library counts exist. "Single" is a default
reading *mode* that is not a setting; "Cover colour on" is not a setting; "No crashes logged" is
unbuilt; and "244 MB cached" is a directory walk. On day one five rows read "—", which is A4's flash
multiplied by six on a surface whose entire justification is that the previews inform. "Never tall
enough to scroll" is false. Six two-line rows plus header and divider is roughly 500 dp against
`AnchoredGlassSheet`'s 70% cap — on a phone in landscape that cap is about 252 dp, and the hub clips
at row four. It doesn't absorb D1; it relocates the overflow into six child panels that also don't
scroll. It also contradicts the rationale written into `SettingsSheet.kt:14` in as many words. Don't
hub, and don't route — not yet. Add the scroll, keep one sheet, let it reach seven groups. The honest
trigger for a real route is **Backup & restore** and **Diagnostics** specifically, because a file
picker and a stack trace both want a full screen; the crash-visibility plan reaches that conclusion
independently. Promote those two, leave Reading / Appearance / Storage / Library in the sheet. That
is the modal grammar working as designed — a task panel handing off to a screen for a job that needs
one — rather than a hub handing off to six panels for jobs that don't.

> This is the verdict that shipped: stay a `GlassSheet`, graduate only Backup & restore and
> Diagnostics to routes.

## Second pass · adversarial — what a cold reader found

Everything above was re-read by a second reviewer whose brief was to falsify it. Fourteen of the
sixteen findings survived unchanged; three needed correcting and are marked in place above (A4, C3,
D1). Ten further findings came back — including the two below that outrank most of the original
list, and neither of which is in the settings package at all.

### N1 · Must fix — Nothing ever evicts a comic's cache, which changes what Clear *is*

Both cache stores expose `evictComic`. Neither has a single production caller — and
`PageThumbnailStore`'s own KDoc mandates one: "Call `evictComic` alongside
`PageExtractionCache.evictComic` whenever a comic's underlying file changes so stale thumbnails are
never served."

**Failure scenario.** Comic identity is `comicIdFor(uri)` — SHA-256 of the URI string, i.e.
location, not content. Replace `Vol 03.cbz` with a better scan at the same path and rescan: the key
is unchanged, so every extracted page and every thumbnail for that comic is stale and will be served
until LRU happens to reach it. The settings sheet's Clear is the **only** in-app remedy.

**Fix.** Call `evictComic` on both stores from `LibraryScanWorker` when a comic's size or mtime
changes, and from `ConvertComicWorker`. This reframes two findings above: it strengthens **A2**
(Clear must reach the right directories) and it argues against **C4** in the opposite direction — a
recovery tool wants *more* weight than a text button, not a confirmation gate in front of it.

### N2 · Must fix — Auto Backup restores read progress through the door the rules file thinks it closed

`data_extraction_rules.xml` excludes the database and says why, at length: restoring
`comicHash`-keyed read progress onto a different path is "strictly harmful". It then backs up
`filesDir/datastore` as a whole *directory* — which contains `comic_settings`, the legacy per-comic
store holding `${comicId}_page`, `_mode`, `_dir`, `_fit` and the two pin flags.

**Failure scenario.** A user who has ever run a pre-Room build uninstalls, reinstalls, restores from
Drive or device-to-device, and re-picks the same folder tree — the documented same-URI case. Room is
empty, so `RoomComicSettingsStore.load()` falls through to the legacy store on every comic and
**migrates the result into Room**. Every comic silently resumes at its pre-uninstall page: exactly
the data the rules file excludes the database to avoid.

**Fix.** `<exclude domain="file" path="datastore/comic_settings.preferences_pb" />` in both
`<cloud-backup>` and `<device-transfer>`, or replace the directory include with per-file includes.

### N3 · Should fix — The allowlist's safety property doesn't hold inside the one directory it includes

The rules file's stated design is that a new store is "excluded by default rather than silently
shipped to Drive". True at the domain level, false inside `filesDir/datastore` — every future
Preferences DataStore lands there and is opted in automatically. It already happened: `filter_settings`
arrived in Phase 5b, after these rules were written, and is backed up with no decision having been
taken. Its per-comic keys orphan permanently on a restore to a different path and are never
collected, so the backup payload grows monotonically. The file's own comment is stale on two counts
besides — it lists a `series_settings` store that has no provider anywhere, and describes
`comic_settings` as current when the binding has moved to the Room implementation.

**Fix.** Enumerate the files explicitly and decide each one. Add the rule to the file's own comment:
a new DataStore is added here deliberately or not at all.

### N4 · Should fix — Rotating with the sheet open re-places it against coordinates that no longer exist

`settingsAnchor` is a plain `remember` snapshot of a `Rect`, taken at press time. The manifest
handles `orientation|screenSize|screenLayout`, so rotation doesn't recreate the Activity —
composition survives and the Rect is never refreshed. `AnchoredGlassSheet` recomputes its placement
whenever the window size changes, from that stale Rect, and since the entry has already played it
takes the snap branch: the panel **jumps**, with no motion, to a position derived from where the gear
used to be. If the stale Rect no longer intersects the new window it falls through to centred and
the panel teleports to the middle of the screen. This affects every anchored sheet in the app.

**Fix.** Thread the anchor *key* rather than the resolved Rect and let the sheet read
`controller.anchorFor(key)` — `modalAnchor` already keeps that map live, so the correct value is
already sitting there.

### N5 · Should fix — `PageThumbnailStore.clear()` can corrupt the counter that *is* its size

It deletes the files, then sets the byte counter to zero. That counter is the sole source for
`sizeBytes()` and for the eviction gate. Any concurrent `evictComic` or `getOrCreate` whose
`addAndGet` lands after the `set(0L)` leaves it permanently wrong — and `evictComic`'s negative delta
drives it below zero.

**Failure scenario.** A negative counter renders through `formatBytes`'s first branch as something
like `-40960 B`, and `enabled = storageBytes != null && storageBytes > 0L` then disables Clear —
locking the user out of the only remedy N1 leaves them. Drift the other way and the 32 MB budget
stops being enforced. **Not reachable today** precisely because `evictComic` has no callers; fixing
N1 makes it reachable, and rescan and settings share a screen.

**Fix.** Take the eviction lock in `clear()`, and `coerceAtLeast(0L)` in `sizeBytes()`. Ship it with
N1, not after.

### N6 · Should fix — Both `clear()` implementations delete in-flight temp files

Both use a raw `root.listFiles()?.forEach { it.delete() }`, while every other traversal in those same
classes goes through `entries()`, which filters `.tmp`. Delete between `extract(tmp)` and
`renameTo(file)` and the rename returns false, so the `copyTo` fallback throws
`NoSuchFileException` out of `getOrPut`; land one statement earlier and the
`check(tmp.isValidEntry())` throws instead.

**Verification.** The mechanism is certain from the source. The **path is not** — settings is only
reachable from the library and the reader is a full-screen overlay, so it takes a prefetch still
draining after a reader exit to collide. Reported as an unproven reachability with a one-line safe
fix, not as a live crash.

**Fix.** Iterate `entries()` instead of `listFiles()` — one line in each class, correct regardless of
whether the race is reachable.

### N7 · Should fix — Settings is unreachable from the reader, which is where its reading settings matter

The sheet has exactly one call site, on the library screen, and the reader is an overlay above the
nav host — so while reading there is no route to Settings at all. Half of that is deliberate and
well-argued: the display panel deliberately doesn't mirror direction, because the reader's own
top-bar pill sets it. **But that pill pins the per-comic direction**, not the app default. A
right-to-left reader must leave the reader, return to the library and open Settings — or re-pin every
new manga by hand, forever.

**Fix.** The app already ships this idiom one level down: the filter panel's "use for all comics"
writes the global default straight from the reader. Give the direction pill the same promotion — a
long-press, or a small affordance beside it, calling `setDefaultReadingDirection`. One new event, no
new surface, and the display panel's don't-mirror decision stays intact.

### N8 · Worth doing — Open-state and anchor-state have different lifetimes

`settingsOpen` is `rememberSaveable`; `settingsAnchor` is a plain `remember`. After process death —
or a locale change, which the manifest does *not* list in `configChanges` and which therefore
recreates the Activity — the sheet restores open but anchorless, so it takes the edge branch: on a
tablet it returns as a full-height right-edge side sheet where it had been a panel floating over the
gear. Same split affects manage-libraries.

**Fix.** Make the anchor *key* saveable and resolve the Rect live — the same change N4 wants — or
don't restore the open flag at all.

### N9 · Worth doing — Four more hardcoded strings, in the file the audit's own C2 walked past

`SettingsFormat.kt` hardcodes `B`, `KB`, `MB`, `GB` and applies `Locale.US` to the GB branch only —
the other three use `roundToInt()`, so no locale ever gets digit grouping or a localized decimal
separator, and the readout changes formatting convention as it crosses 1 GB.

**Fix.** `Formatter.formatFileSize(context, bytes)`, which is localized and grouped for free — or
move the units into `strings.xml` and use `Locale.getDefault()` throughout.

### N10 · Worth doing — An LTR-only assertion that is no longer self-evidently safe

`AnchoredPlacement` asserts in its KDoc that no caller anchors in an RTL-mirrored layout, "the app's
RTL support is the reading direction, not modal placement". Under an RTL **system locale** — a
different thing from reading direction, and also absent from `configChanges` — the library's resting
cluster mirrors and the gear moves to the window's visual left, while `solve` still aligns the
panel's top-*left* to the anchor rather than mirroring trailing-to-trailing.

**Verification.** Not shown to produce a wrong result — the on-screen clamp keeps the panel visible.
What changed is that the invariant the KDoc rests on is no longer true, so it is now an unverified
assumption presented as a fact.

**Fix.** Mirror the align step on `LocalLayoutDirection`, or narrow the KDoc to what is actually
guaranteed.

### One clean result, worth stating

The second pass checked whether the sheet breaks under an RTL system locale and it does not.
`SettingsSheetContent` uses direction-agnostic horizontal padding and `ListItem`, both of which
mirror correctly, and `YattaSlidingPillToggle` positions its indicator with the
layout-direction-aware `offset` rather than `absoluteOffset` — so index 0 stays at the start in both
directions and the indicator tracks the label it belongs to. Nothing to fix. It is worth recording
precisely because it is the kind of thing a reviewer assumes is broken.

## Six propositions the first pass didn't reach

Grounded in what this app specifically is — a local, offline, tablet-first reader whose pitch is that
it respects your files.

**Metadata (the most on-brand missing setting) — make "write into my files" an explicit choice.** One
toggle: *Write metadata into your files* — on, edits update `ComicInfo.xml` inside each archive; off,
edits stay in Yatta's library. *The product's first sentence is that it respects your files and your
metadata. Today the write-back worker rewrites the user's archives in place with no global consent
surface — the only gates are per-field locks buried in the comic sheet. An app that mutates files on
disk should say so once, out loud, with an off switch. The worker is already the single choke
point.*

**Library — library health belongs in Settings, not behind a folder glyph.** Each root by
human-readable path, its comic and series counts, **Reconnect** when its SAF grant has died. *For a
file-respecting local app, "which of my folders can Yatta still open?" is the most important state in
the product — and the failure is invisible, because a root with no grant still shows its covers from
`filesDir/thumbs2`. It looks healthy and opens nothing. `LibraryHealthChecker`, `RestoreDetector`,
the re-link action and per-root stats all already exist and are already wired into
`ManageLibrariesSheet` — this is a move, not a build, and it shrinks the five-shape top-bar cluster on
the way.*

**Reading — give reading mode an app default.** Single · Spread · Webtoon · Continuous. *Phase 4
made spread⇄single a window-width decision unless the user pins it, so there is no app-level rung at
all: a reader whose library is mostly manhwa re-picks Webtoon for every single volume. Direction has
a four-rung chain; mode has none. One `AppSettingsStore` key, one rung in the resolver, and the four
short labels already exist.*

**Reading — show the global filter default read-only, don't build a picker.** *Default page filters ·
Sepia, +20 brightness*, one action: **Reset to none**. *This closes D3 without P1's picker. Choosing
a sepia strength inside a settings sheet with no page behind it is the one context where you cannot
judge the result — that choice belongs where it already lives, over a real page, via the filter
panel's "use for all comics". What settings owes the user is visibility that a global default exists
and a way out of it. `filterValueLabel` is already pure and unit-tested.*

**Storage (the setting only an offline reader has) — keep offline.** Pin a comic from its sheet, its
pages are exempt from eviction, *Kept offline · 3 volumes · 412 MB*. *The page cache is a pure LRU
ordered by last-modified, with no notion of intent — so the volume you deliberately cached before a
flight is evicted by whatever you idly browsed after it. Which comics are guaranteed readable offline
is a far more interesting number than how many megabytes are cached. Entries are already keyed
`(comicId, pageIndex)` with deterministic filenames, so a pin is a prefix the eviction sort skips.*

**Storage — rebuild covers, not just clear them.** **Rebuild** beside **Clear** on the cover row.
*The two caches have asymmetric costs and A2 says so without acting on it: clearing covers costs a
full re-extract, and the only route back today is a rescan or removing and re-adding a root. Not
hypothetical — `COVER_THUMB_TARGET_PX` has already been raised once, which is why the directory is
`thumbs2` and why startup deletes the old one. A user who moves to a bigger tablet has low-resolution
covers and no way to ask for better.*

## Sequencing — three passes, each shippable alone

**Pass 1 — Truth.** *No new UI. Small, except N1.* A1 wire title language through the worker and
match VM, or hide the control · A2 split the storage row, stop promising covers (P2, without the
meter) · N1 + N5 evict a comic's caches when its file changes and lock the counter in `clear()`, ship
together since the first makes the second reachable · N2 + N3 exclude `comic_settings` from Auto
Backup, enumerate the datastore includes · D1 make the sheet scroll · A3 refresh the storage read per
open · N6 + N9 two one-line fixes: iterate `entries()`, localize the units · E1 the
`SettingsViewModelTest` that would have caught A3.

**Pass 2 — Language.** *One golden re-record. Medium.* B1 + C1 both pills → `GlassSegmentedControl`
with the existing short labels, and answer the seed question first: either pass a seed through
`YattaActionSheet` or accept the app's first accent-filled segmented control · C2 delete the
title-language control rather than restyling it, until A1 lands · B2 + C3 one shared toggle row,
announced as a Switch · C4 Clear becomes a tonal button, and per N1, resist putting a confirm in
front of the page cache — it is a recovery tool · A4 snap the first real value instead of animating
to it.

**Pass 3 — Reach.** *Content. Larger, and divisible.* N7 "use for all comics" on the reader's
direction pill — the cheapest fix on this page for the most-repeated annoyance · D3 global filters as
a read-only row with Reset, not a picker · library group moves in, carrying health and Reconnect, the
top-bar cluster drops to three shapes · metadata consent toggle, default reading mode, About · N4 + N8
anchor plumbing — thread the key, not the Rect · D4 + D5 + N10 the small cleanups, folded into
whichever panel touches them · D2 *not* the hub — let the sheet grow to seven groups on Pass 1's
scroll, and promote only Backup & restore and Diagnostics to real routes when they land, both want a
full screen anyway.

**If only one thing gets done on this surface:** A1 and A2 — a preference that does nothing, and a
number that measures the wrong directory while its label names the right one. Everything else here is
a surface that could be better; those two are a surface telling the user something untrue.

But the two findings with the worst consequences are N1 and N2, and neither is in the settings
package. Stale pages served forever because nothing calls `evictComic`, and read progress
resurrected across a reinstall through the one directory the backup allowlist waves through. That is
worth noticing on its own: the settings sheet is where both of them surface, and neither is a
settings bug.

---

Read statically against `2c067f0` on master, then re-read adversarially by a second reviewer briefed
to falsify it; the three findings it overturned (A4, C3, D1) are corrected in place rather than
quietly edited, since which claims failed is itself worth knowing. The working tree's uncommitted
reader changes were not in scope and nothing was run on a device, so every claim here is a claim
about the source — including N6 and N10, which are explicitly marked unverified.
