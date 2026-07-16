---
type: plan
feature: unified-controls
status: planned
tags:
  - type/plan
  - status/planned
  - feature/unified-controls
---

# Unified Controls & Surfaces — Plan

## Context

Yatta's *floating chrome* already speaks one confident language: `FloatingGlassCircle` /
`FloatingGlassPill` / `FloatingGlassSearchField` (`ui/designsystem/FloatingGlass.kt`) — dark glass,
a white-16% hairline, a soft shadow, `#F2F3F5` content. Every back-button screen uses it (see
[[project-floating-glass-chrome]]). The reader's `PageTracker` scrub card and `BoundaryOverpull`
peek panel are hand-rolled variants of the same recipe.

But that language **stops at the chrome**. Every actual push-button and every popup is still stock
Material, and each one is styled ad-hoc:

| Where | Control | Current styling |
|---|---|---|
| `HeroCarousel` CTA | `Button` | `containerColor = seedColor`, `RoundedCornerShape(50)`, HankenGrotesk SemiBold, white text |
| `SeriesDetailScreenContent` CTA | `Button` | `containerColor = primary`, `RoundedCornerShape(50)`, HankenGrotesk SemiBold |
| `MetadataEditSheetContent` Save | `Button` | fully default (Material shape/color/type) |
| `MetadataEditSheetContent` Cancel | `TextButton` | default |
| `SectionHeader` "See all" | `TextButton` | default primary tint, `labelLarge` |
| `ReaderPage` retry | `FilledTonalButton` | default |
| `MetadataMatchReviewContent` | `Button` + `OutlinedButton` | default |
| `ManageLibrariesSheet` remove-confirm | `AlertDialog` + 2× `TextButton` | fully stock Material |
| `LibraryTopBar` add | `FloatingActionButton` | accent, `YattaShapes.fab`, 44dp (already on-brand) |

Four bottom sheets (`CoverActionsSheet`, `PageActionsSheet`, `ManageLibrariesSheet`,
`MetadataEditSheetContent`) each call bare `ModalBottomSheet` and rebuild their own title row.
`SheetAction` (the row) is shared; the *container and header* are not.

The result: the chrome looks designed, but Resume/Read/Save/See-all and every popup read as "plain
Material" — the same drift the [[design-language-plan]] was written to stop, now visible one layer
down in the controls.

## Scope

**Included:**
- A small shared **button set** in `ui/designsystem/` — one primary (filled), one secondary (tonal),
  one text — replacing all seven ad-hoc button call sites so shape, type, fill, and sizing are
  defined once.
- A shared **dialog** wrapper (`YattaDialog`) matching the identity — replaces the one stock
  `AlertDialog`.
- A shared **bottom-sheet scaffold** (`YattaBottomSheet`) that standardizes the sheet *container*
  (surface color, top-corner shape, drag handle) and the *title header*, adopted by all four sheets.
  The existing `SheetAction` rows are kept unchanged.
- New shape tokens in `YattaShapes` for the pill button and the sheet/dialog corners.
- Migrating every call site above to the new components.

**Excluded:**
- The `FloatingGlass*` chrome itself — it is the established language buttons/dialogs align *with*,
  not something to replace. No change to `FloatingGlass.kt`.
- The reader's `PageTracker` scrub card and `BoundaryOverpull` peek panel — bespoke glass chrome
  over live art; out of scope here (noted as an optional follow-up).
- The `LibraryTopBar` FAB — already the deliberate single accent primary action per
  [[design-language-plan]] §6; left as-is (only a radius-token check).
- Any behavior/logic change. This is a **purely visual + structural** pass: same click handlers,
  same events, same state. No new dependencies. No light-theme work.

## Approach

**One rule, two materials.** Keep a clean, legible split so the app never looks like two design
systems fighting:

- **Glass** = floating chrome *over live art* (reader chrome, library top cluster, back buttons).
  Unchanged.
- **Surface** = anything *modal over a dimmed scrim* (dialogs, bottom sheets) and any *in-content
  push-button*. These adopt `surface #15171C` (already the [[design-language-plan]] §5 spec for
  "sheets, dialogs"), editorial type, and the pill/rounded shapes below.

This is deliberately **not** "glass everything": glass buttons stacked on glass sheets over content
turn muddy, and filled CTAs (Resume/Read) need a solid accent/seed fill to stay the focal action.
Glass earns its cost only when there's real art behind it to blur.

**Button spec (codified once):**

| Component | Shape | Fill | Content | Replaces |
|---|---|---|---|---|
| `YattaPrimaryButton` | `YattaShapes.button` (full pill) | `containerColor` param, default `primary`; pass **cover-seed** on single-cover surfaces (§2 two-tier rule) | HankenGrotesk SemiBold, `onPrimary`/white | Hero CTA, Series CTA, Save |
| `YattaTonalButton` | `YattaShapes.button` | `secondaryContainer` (quiet) | HankenGrotesk Medium | retry, MatchReview secondary |
| `YattaTextButton` | — | none | accent tint, `labelLarge` | "See all", Cancel, dialog actions |

Height and horizontal padding are fixed in the components (matching today's ~40dp Material button
metrics) so callers never re-specify them.

**Dialog spec:** `YattaDialog` wraps M3 `BasicAlertDialog`/`AlertDialog` with `surface #15171C`,
`YattaShapes.dialog` corners, a Bricolage title (`titleMedium`), body `bodyMedium`, and
`YattaTextButton` confirm/dismiss actions. Destructive confirms tint the confirm label with
`error`.

**Sheet scaffold:** `YattaBottomSheet(title, onDismiss, content)` wraps `ModalBottomSheet` with
`containerColor = surface`, `shape = YattaShapes.sheet`, the standard `navigationBarsPadding()` +
bottom inset, and a shared title row (Bricolage `titleMedium` + `HorizontalDivider`). The four
sheets pass their `SheetAction`/field content into the `content` slot; their bespoke title rows are
deleted.

**Why a shared component set over per-call-site tweaks:** the current drift exists precisely because
each button was styled inline. Centralizing means the next screen inherits the language for free and
there's a single place to evolve it — the same reasoning that made `FloatingGlass.kt` and
`SheetAction` work.

## Tasks

1. **Tokens** — add to `YattaShapes.kt`: `button = RoundedCornerShape(percent = 50)`,
   `sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`, `dialog = RoundedCornerShape(24.dp)`.
   (Reconcile the §5 "16 dp" note in [[design-language-plan]] — see Open questions.) Build.
2. **`YattaButton.kt`** — implement `YattaPrimaryButton`, `YattaTonalButton`, `YattaTextButton`
   with previews. Build.
3. **`YattaDialog.kt`** — confirmation dialog wrapper with a preview. Build.
4. **`YattaBottomSheet.kt`** — sheet scaffold (container + title header slot) with a preview. Build.
5. **Migrate buttons** — repoint Hero CTA, Series CTA, `MetadataEditSheetContent`
   (Save/Cancel), `SectionHeader`, `ReaderPage` retry, and `MetadataMatchReviewContent` to the new
   button set. Delete the now-dead `ButtonDefaults`/`RoundedCornerShape(50)` inline styling. Build
   after each file.
6. **Migrate the dialog** — `ManageLibrariesSheet`'s remove-confirm `AlertDialog` → `YattaDialog`.
   Build.
7. **Migrate the sheets** — `CoverActionsSheet`, `PageActionsSheet`, `ManageLibrariesSheet`,
   `MetadataEditSheetContent` adopt `YattaBottomSheet`; remove their inline title rows. Build after
   each.
8. **Sweep** — `ktlintFormat` / `ktlintCheck`; grep for any remaining raw `Button(`/`TextButton(`/
   `AlertDialog(`/`ModalBottomSheet(` in feature packages to confirm nothing was missed.

## Open questions

1. **Dialog/sheet corner radius.** [[design-language-plan]] §5 says "Sheets/dialogs: 16 dp (`card`)"
   but the `card` token is actually 12 dp and M3's expressive sheet default is 28 dp. Plan proposes
   sheet 28 / dialog 24 for a rounder, more current feel and to update §5 to match — **or** hold to
   a literal 16 dp. *Recommendation: 28/24, update the doc.* Non-blocking; easy to flip.
2. **Secondary buttons in `MetadataMatchReviewContent`.** It currently mixes `Button` +
   `OutlinedButton` + a dropdown. Fold the outlined one into `YattaTonalButton`, or add a fourth
   `YattaOutlinedButton`? *Recommendation: `YattaTonalButton` — avoid a fourth variant unless the
   outline is load-bearing.*
3. **Reader chrome follow-up.** Should `PageTracker`/`BoundaryOverpull` be pulled onto the same
   shared glass primitive in a later pass, or left bespoke? Out of scope here either way.

## Verification

- `assembleDebug` succeeds after each task.
- `ktlintCheck` clean; no raw `Button`/`TextButton`/`AlertDialog`/`ModalBottomSheet` left in feature
  UI packages (grep).
- `test` passes (no logic touched; existing UI/VM tests should be unaffected).
- Manual on a tablet: Hero **Resume** (seed-tinted) and Series **Read** (accent) are pill-shaped and
  identical in metrics; **Save** in the metadata sheet matches them; all four bottom sheets share one
  container + title look; the remove-library confirm popup is dark surface (not stock grey) with
  editorial type; **See all** / **Cancel** are consistent accent text buttons.
