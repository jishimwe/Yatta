---
type: plan
feature: unified-controls
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/unified-controls
---

# Unified Controls & Surfaces — Plan

> **Status:** implemented 2026-07-17 — see [[unified-controls-design]] for what actually shipped
> (notably: two sheet composables rather than one, and the `SheetAction` transparency fix that this
> plan did not anticipate).

## Context

Yatta's *floating chrome* already speaks one confident language: `FloatingGlassCircle` /
`FloatingGlassPill` / `FloatingGlassSearchField` (`ui/designsystem/FloatingGlass.kt`) — dark glass,
a white-16% hairline, a soft shadow, `#F2F3F5` content. Every back-button screen uses it (see
[[floating-glass-chrome-plan]]).

That language **stops at the chrome**. One layer down, every push-button is stock Material styled
ad-hoc at its call site:

| Where | Control | Current styling |
|---|---|---|
| `HeroCarousel:349` CTA | `Button` | `containerColor = seedColor`, `RoundedCornerShape(50)`, HankenGrotesk SemiBold, **white** label |
| `SeriesDetailScreenContent:461` CTA | `Button` | `containerColor = primary`, `RoundedCornerShape(50)`, HankenGrotesk SemiBold, **`onPrimary`** label |
| `MetadataEditSheetContent:145` Save | `Button` | fully default — different shape, fill, *and* font from both CTAs above |
| `MetadataMatchReviewContent:78` write-back | `Button` | default, full-width |
| `MetadataEditSheetContent:141` Cancel | `TextButton` | default |
| `SectionHeader:42` "See all" | `TextButton` | default |
| `ReaderPage:319` retry | `FilledTonalButton` | default → `secondaryContainer` `#5A2A14` (muddy brown) |
| `ManageLibrariesSheet:121,129` dialog actions | `TextButton` ×2 | default |

Two buttons that should be twins (Hero "Resume", Series "Read") are near-duplicates that disagree on
fill *and* label color; "Save" agrees with neither. Nothing is shared. This is the same drift the
[[design-language-plan]] was written to stop, now visible in the controls.

**What is *not* broken (corrected during review):** the popups are in far better shape than a first
pass suggests. `DarkColorScheme` maps every `surfaceContainer*` token to on-brand darks and
`YattaTypography` is applied globally, so the four `ModalBottomSheet`s and the one `AlertDialog`
already render dark with Bricolage titles — they are *not* "stock grey." Their real drift is narrow:

1. Sheets and the dialog inherit **different** M3 container defaults (`BottomSheetDefaults` vs
   `AlertDialogDefaults`), so they don't match each other, and neither is pinned to the
   [[design-language-plan]] §5 value `#15171C`.
2. All four sheets **duplicate** the same title + `HorizontalDivider` + `navigationBarsPadding`
   block. `SheetAction` (the row) is shared; the container and header are not.

So this pass is **mostly a button pass**, plus a small container/DRY fix on the popups.

> **Token trap (verified in `ui/theme/Color.kt`):** the design doc's "`surface` `#15171C`" is **not**
> `colorScheme.surface`. In code `surface = Canvas = #0B0C0F`; the doc's `#15171C` is
> **`colorScheme.surfaceContainer`** (`Color.kt:73`). Sheets/dialogs must use `surfaceContainer` —
> using `surface` would paint them canvas-black and lose them against the background.

## Scope

**Included:**
- A shared **button set** in `ui/designsystem/YattaButton.kt` — primary (filled pill), tonal
  (quiet), text — replacing all eight ad-hoc button call sites above.
- A shared **dialog** wrapper (`YattaDialog`) — pins container/shape and uses the shared text
  buttons; replaces the one stock `AlertDialog`.
- A shared **bottom-sheet scaffold** (`YattaBottomSheet`) — pins container/shape and owns the title
  header; adopted by all four sheets, deleting their duplicated header blocks.
- New `YattaShapes` tokens: `button`, `sheet`, `dialog`.

**Excluded:**
- `FloatingGlass.kt` — the established chrome language; buttons align *with* it, not replace it.
- `PageTracker` / `BoundaryOverpull` bespoke glass over live art.
- `LibraryTopBar`'s FAB — already the deliberate single accent action per [[design-language-plan]] §6.
- `MetadataMatchReviewContent`'s `OutlinedButton` — **it is a `DropdownMenu` anchor, not a CTA**
  (`:163`). Converting it to a tonal button would destroy the picker affordance. Left alone.
- `Checkbox` / `DropdownMenu` / `CircularProgressIndicator` styling; the `LibraryScreenContent:301`
  rail `Surface`; light theme.
- Any behavior change. Purely visual/structural: same handlers, same events, same state. No new deps.

## Approach

**One rule, two materials.** Keep the split legible so the app never looks like two systems fighting:

- **Glass** = floating chrome *over live art*. Unchanged.
- **Container** = modal *over a dimmed scrim* (dialogs, sheets) and in-content push-buttons. These
  pin to `surfaceContainer` `#15171C` and the shapes below.

Deliberately **not** "glass everything": glass buttons on glass sheets over content turn muddy, and
filled CTAs need a solid fill to stay the focal action. Glass earns its cost only when there is real
art behind it to blur.

**Button spec (codified once):**

| Component | Shape | Fill | Label | Replaces |
|---|---|---|---|---|
| `YattaPrimaryButton` | `YattaShapes.button` (pill) | `containerColor` param, default `primary`; pass **cover-seed** on single-cover surfaces (§2 two-tier rule) | HankenGrotesk SemiBold, `contentColor` param | Hero CTA, Series CTA, Save, write-back |
| `YattaTonalButton` | `YattaShapes.button` | `tertiaryContainer` `#2A2E36` (neutral) | HankenGrotesk Medium, `onTertiaryContainer` | retry |
| `YattaTextButton` | — | none | `labelLarge`, `contentColor` param (default `primary`; `error` for destructive) | "See all", Cancel, dialog actions |

Height/padding are fixed inside the components so callers never re-specify them.

**Two deliberate content-color calls:**
- `YattaPrimaryButton.contentColor` defaults to `onPrimary` but is a **param**, because Hero passes
  `Color.White` over an arbitrary cover-seed fill while Series wants `onPrimary` over accent. This
  preserves both looks today rather than silently restyling the Hero. (The doc's `clampSeed` ≥4.5:1
  guardrail is still unimplemented — out of scope, noted below.)
- `YattaTonalButton` moves retry off M3's default `secondaryContainer` (`#5A2A14`, a muddy brown) to
  the neutral `tertiaryContainer`. The reader is true-black; accent is reserved for primary actions.

**Why a shared set over per-call-site tweaks:** the drift exists *because* each button was styled
inline. Centralizing means the next screen inherits the language free, with one place to evolve it —
the same reasoning that made `FloatingGlass.kt` and `SheetAction` work.

## Tasks

1. **Tokens** — `YattaShapes`: `button = RoundedCornerShape(percent = 50)`,
   `sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`, `dialog = RoundedCornerShape(24.dp)`.
2. **`YattaButton.kt`** — `YattaPrimaryButton`, `YattaTonalButton`, `YattaTextButton` + preview. Build.
3. **`YattaDialog.kt`** — confirm-dialog wrapper (`surfaceContainer`, `YattaShapes.dialog`) + preview. Build.
4. **`YattaBottomSheet.kt`** — scaffold (`surfaceContainer`, `YattaShapes.sheet`, title header) + preview. Build.
5. **Migrate buttons** — Hero CTA, Series CTA, `MetadataEditSheetContent` (Save/Cancel),
   `MetadataMatchReviewContent` write-back, `SectionHeader`, `ReaderPage` retry. Drop the dead
   `ButtonDefaults` / `RoundedCornerShape(50)` / font imports. Build.
6. **Migrate the dialog** — `ManageLibrariesSheet`'s remove-confirm → `YattaDialog`, confirm label
   tinted `error`. Build.
7. **Migrate the sheets** — all four adopt `YattaBottomSheet`; delete their inline header blocks. Build.
8. **Sweep** — `ktlintFormat` / `ktlintCheck`; grep feature packages for leftover raw
   `Button(`/`TextButton(`/`AlertDialog(`/`ModalBottomSheet(`.

## Open questions

1. **Dialog/sheet radius.** [[design-language-plan]] §5 says "16 dp (`card`)" but the `card` token is
   actually **12 dp** and M3's sheet default is 28 dp — the doc and code already disagree. Plan takes
   sheet 28 / dialog 24 and updates §5 to match. *Non-blocking; one-line flip.*
2. ~~**`clampSeed` guardrail.** §2 mandates ≥4.5:1 for seed-backed fills; it was never implemented…~~
   **Wrong — corrected 2026-07-17.** `clampSeed` did exist (`78702ac`); it was simply applied by only
   1 of 4 seed consumers. `YattaPrimaryButton` did centralize the fix point, and the guardrail landed
   in a follow-on pass: see [[unified-controls-seed-guardrail-design]].

## Verification

- `assembleDebug` succeeds after each task; `ktlintCheck` clean.
- `test` passes — no logic touched, and no existing test references these composables (verified).
- Grep: no raw `Button`/`TextButton`/`AlertDialog`/`ModalBottomSheet` left in feature UI packages
  (excluding the documented `OutlinedButton` picker).
- Manual on a tablet: Hero **Resume** (seed) and Series **Read** (accent) are pill-shaped with
  identical metrics; **Save** matches them; all four sheets share one container + header; the
  remove-library confirm sits on the same `#15171C` as the sheets with an `error`-tinted confirm.
