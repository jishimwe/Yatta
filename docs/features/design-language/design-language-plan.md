---
type: plan
feature: design-language
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/design-language
---

# Yatta Design Language — Plan

> **Status:** shipped as Phase 3.5 — the browsing half via the library redesign ([[library-redesign-design]], [[hero-fullbleed-design]]) and the reader half via reader immersion ([[reader-immersion-design]]). This doc remains the binding visual-language reference.

The binding visual system for Yatta's browsing surfaces (library, home, series detail) and the
reader. This is the source of truth that stops the UI drifting back to stock Material defaults — the
reason it currently reads as "plain." Concrete values only; adjectives don't ship.

It doubles as a paste-ready **Claude Design** brief — see the last section.

> **Scope note:** authored for **dark** (the default and primary identity). The reader is already
> true-black. A light variant is a later port that reuses the same tokens and rules; the existing
> `LightColorScheme` stays available but is not the design target. See [[design-motion-design]] for
> the Phase-3 system this refines, and [[library-design]] for the surfaces it restyles.

---

## 1. Identity & principles

> A **dark, cover-forward** comic library governed by **editorial typography** and **generous space**.
> Dark so the art is the only color; loud, confident type so it reads as *designed*, not as a file
> manager.

1. **The art is the interface.** Covers are flat, large, edge-to-edge. Color comes from the artwork,
   not from chrome. No grey cards competing with the page.
2. **Type carries the design.** Bricolage Grotesque at display sizes; a clear hierarchy; generous
   measure. Big type is the cheapest way to look intentional.
3. **Restraint and air.** A near-black canvas, deep negative space, minimal chrome, and **one focal
   point per screen** (the hero).

---

## 2. Color (dark-default)

Canvas is deeper than today's `NearBlack #111318` for a gallery mood; elevated surfaces lift subtly.

| Token | Hex | Use |
|---|---|---|
| `canvas` (background) | `#0B0C0F` | App background for all browsing surfaces |
| `reader` | `#000000` | Reader page background only — never changes |
| `surface` | `#15171C` | Sheets, dialogs, the hero card body |
| `surfaceVariant` | `#1E2127` | Cover placeholders, inert fills |
| `outline` (hairline) | `#2A2E36` | Hairlines only — used sparingly, never as a cover border |
| `onCanvas` (primary text) | `#F2F3F5` | Titles, mastheads (near-white, not pure white) |
| `onCanvasSecondary` | `#A8ADB7` | Captions, metadata, subtitles |
| `onCanvasTertiary` | `#6B7079` | Disabled, faint labels |
| **`accent` (brand, fixed)** | **`#FF6B35`** | FAB, masthead actions, focus, resume button (chrome) |
| `onAccent` | `#1A0A00` | Content on an accent fill |
| `accentContainer` | `#42210F` | Quiet accent chips on dark |
| `onAccentContainer` | `#FFD9C7` | Text on accent container |
| `error` | `#FFB4AB` | Scan failures, destructive |

### Cover-seeded color — the two-tier rule

Accent is **fixed brand orange on multi-cover / chrome-only surfaces**, and **cover-seeded on
single-cover surfaces**. This is how Plex / Spotify / Kavita Colorscape avoid identity loss and
color-flicker.

| Surface | Accent source |
|---|---|
| Library masthead, FAB, search, empty states, scan bar, settings | **Fixed `accent`** |
| Hero spotlight, series detail, reader chrome + progress, a single comic's card | **Cover-seeded** |

**Guardrail (mandatory):** never use raw extracted color. Seed from `CoverPaletteCache`
(vibrant → dominant → muted fallback), then pick the helper that matches the seed's **role** — the
three roles have genuinely different rules, and conflating them is what caused the hero's 1.4:1 CTA
(polish-10 V5):

| Role | Seed is… | Helper | Guarantee |
|---|---|---|---|
| **Ink** — eyebrow, dots, progress bar, reader chrome | the *foreground*, on a dark background | `clampSeed(color, onColor)` | ≥4.5:1 vs `onColor`, else accent, else near-white |
| **Fill** — the hero CTA | the *background*, bearing a label | `clampSeedFill(color)` + `onSeedColor(fill)` | **≥4.58:1, always** |
| **Ambient** — hero glow | a wash behind everything | blend **75–85% toward `canvas`** | n/a (a dark overlay carries readability) |

All three clamp saturation/lightness into a tasteful band (no neon, no mud).

> ⚠️ **Corrected 2026-07-17.** This section previously gave one rule for both ink and fill —
> *"enforce ≥4.5:1 against its on-color; if it fails, fall back to `accent` or `onCanvas`"* — and a
> single `clampSeed(color, onColor)` helper. **That rule is unsatisfiable for a fill bearing a white
> label:** the accent `#FF6B35` is only **2.84:1** against white, so the chain falls through to
> `onCanvas` `#F2F3F5` — a near-white button under white text, i.e. invisible. A fill has no fixed
> on-color to test against, so the on-color must be *derived from the fill* instead. `onSeedColor`
> returns black or white, whichever contrasts more; because the two contrast curves cross at 4.58:1,
> that can never fall below WCAG AA for any opaque fill. Pinning a label and bending the fill can,
> and did.

**Seeded everywhere, sourced differently (decided 2026-08-13, #26).** The table above says *where
the seed color comes from* per surface; it does not license skipping the seed pipeline on the fixed
side of that split. Every fill-role control — `GlassSegmentedControl`'s selected lozenge included —
runs its seed through `clampSeedFill` + `onSeedColor`, never a bare `colorScheme.primary`/`onPrimary`
read straight off the theme. Settings has no cover, so its segmented controls seed from the fixed
brand accent rather than a per-cover palette color, but they go through the same clamp-and-pair
pipeline as `ReaderDisplayPanelContent`'s cover-seeded ones — that is what let the settings sheet
match a fixed accent chip when this issue was filed. The reading-direction and title-language
controls in `SettingsSheetContent` were the one caller reading `primary`/`onPrimary` directly, which
put a raw, unclamped fill under a hand-tuned label color instead of the guaranteed-contrast pair
every other seeded control gets; fixed in the same pass that recorded this rule.

---

## 3. Typography

Display/headline/title → **Bricolage Grotesque**; body/label → system neutral (comfortable for
reading). Sizes are louder than Material defaults (Readwise's confident scale).

| Role | Family | Size / Line | Weight | Tracking | Use |
|---|---|---|---|---|---|
| displayLarge | Bricolage | 57 / 64 | 700 | -0.25 | Reserved (rare hero landing) |
| displayMedium | Bricolage | 45 / 52 | 700 | -0.25 | Optional home greeting |
| displaySmall | Bricolage | 36 / 44 | 600 | 0 | **Screen masthead** ("Library") |
| headlineLarge | Bricolage | 32 / 40 | 600 | 0 | **Hero title** (featured comic) |
| headlineMedium | Bricolage | 28 / 36 | 600 | 0 | Series-detail title |
| headlineSmall | Bricolage | 24 / 32 | 500 | 0 | Secondary headings |
| titleLarge | Bricolage | 22 / 28 | 500 | 0 | **Section headers** ("Continue reading") |
| titleMedium | Bricolage | 18 / 24 | 500 | 0 | Card / list titles |
| titleSmall | Bricolage | 15 / 20 | 500 | +0.1 | Dense labels |
| bodyLarge | System | 16 / 24 | 400 | 0 | Summaries / blurbs |
| bodyMedium | System | 14 / 20 | 400 | 0 | Secondary copy |
| bodySmall | System | 12 / 16 | 400 | 0 | Metadata |
| labelLarge | System | 14 / 20 | 500 | 0 | Buttons |
| labelMedium | System | 12 / 16 | 500 | 0 | Rail captions |
| labelSmall | System | 11 / 16 | 500 | +0.8 | **Uppercase eyebrows** ("CONTINUE READING") |

- **Measure:** blurbs cap at ~64 characters.
- **Eyebrows** are the only uppercase element; everything else is sentence case.

---

## 4. Spacing & layout

Tokens (`Spacing.kt`) are fine; the fix is **usage** — today spacing is faked with per-item
`xs`/`sm` padding. Apply real arrangement and margins.

- **Page horizontal margin:** 24 dp (`xl`) on expanded width, 16 dp (`lg`) on medium/compact.
- **Grid gutter:** 16 dp (`lg`) via `verticalArrangement`/`horizontalArrangement`, **not** per-item
  padding.
- **Section rhythm:** 32 dp (`xxl`) between sections; section header 24 dp top / 8 dp bottom.
- **Rail:** cover width **132 dp** (up from 100), 16 dp gaps, 24 dp content padding.
- **Grid columns:** 3 (compact) / 4 (medium) / 6 (expanded — tuned for 2560×1600, not hardcoded).

---

## 5. Shape & elevation

- **Cover radius:** 8 dp (`YattaShapes.cover`, and `YattaShapes.coverTop` for caption mode),
  clipped on the image itself. Reconciled 2026-12-23 (#103): this line previously said 12 dp, but
  8 dp shipped everywhere and stays concentric with `24–28 dp` glass sheets at `16–20 dp` padding
  while keeping `72 dp` sheet thumbnails print-like and distinct from `YattaShapes.card` (12 dp).
- **No-card rule:** covers are **never** wrapped in a Material `Card` and carry **no elevation
  surface**. A single optional soft ambient shadow may be drawn on the image (y+4, blur 16, ~25%
  black) for a "lifted print" feel — never the grey Material card.
- **Hero:** full-bleed edge-to-edge (`HeroCarousel` / `HeroBackdrop`); no rounded hero card token
  (the unused `YattaShapes.hero` was deleted in #103). Its inset cover uses `YattaShapes.cover`.
- **Sheets/dialogs:** `YattaShapes.sheet` (28 dp, all four corners — floating `GlassSheet`) /
  `YattaShapes.dialog` (24 dp — `GlassDialog` and `AnchoredGlassSheet`), on `#15171C`. Reconciled
  2026-07-17 by [[unified-controls-plan]] and updated 2026-12-23 (#103) when sheets moved from
  edge-flush top-only corners to floating glass. 28/24 matches `YattaShapes.panel` (the reader dock)
  and M3's sheet scale.
- **Buttons:** `YattaShapes.button` — a full pill, 44 dp tall, matching the floating-glass chrome.

> ⚠️ **Token trap.** The `#15171C` above is **`colorScheme.surfaceContainer`**, *not*
> `colorScheme.surface`. In `ui/theme/Color.kt` the dark scheme maps `surface = Canvas = #0B0C0F`;
> `#15171C` lives at `surfaceContainer`. Reaching for `colorScheme.surface` here paints a sheet
> canvas-black and loses it against the background. Same trap for `ListItem`, whose Material default
> container is `colorScheme.surface` — it must be set transparent inside a sheet.

---

## 6. Components (anatomy + do/don't)

### CoverCard (grid + rail)
- **Anatomy:** flat 2:3 image, 8 dp clip, optional soft shadow, a thin bottom **progress bar**
  tinted by cover-seed (or `accent`). **No surface card. No 2-line title under grid covers.** Rails
  may show a single-line `labelMedium` caption beneath.
- **Do:** let art bleed; `ContentScale.Crop`; keep 2:3.
- **Do:** an overlay title carries a scrim that clears ≥4.5:1 against *white* artwork, with the
  ramp above the text rather than through it (polish-20).
- **Don't:** wrap in `Card`, add elevation, stamp a title under every grid cover, use a spinner ring.

### HeroSpotlight (new)
- **Anatomy:** large featured cover; cover-seeded ambient gradient behind (blended per §2);
  uppercase eyebrow ("CONTINUE READING"); `headlineLarge` title; `bodyMedium` subtitle
  (series · p.X); **Resume** button; thin progress. One per home, at the top.

### Masthead
- `displaySmall` title over the canvas (transparent — **no filled `TopAppBar`**); quiet trailing
  icon buttons (search, add).

### SectionHeader
- `titleLarge`, optional "See all" `TextButton` in `accent`; 24 / 8 spacing.

### CoverProgress (replaces ProgressRing)
- Thin (3 dp) rounded bar along the cover bottom, **or** a small `p.142 · 64%` pill. Track 20%
  white; fill cover-seed/`accent`. The `CircularProgressIndicator` ring is retired — it reads as
  "loading."

### EmptyState / Scan
- Centered icon + `headlineSmall` title + `bodyMedium`. Scan = a slim `accent` bar under the masthead.

### Modal grammar — two families, never mixed

Every sheet/panel in the app is one of exactly two families (modal-grammar plan). The unification
is *not* "make every modal look alike" — the two families deliberately don't. Each has its own
shared header component in `ui/designsystem/`; a new modal picks whichever family its content is.

**Object sheets** — `ComicSheet`, `SeriesSheet`, `PageActionsSheet`. Opened by long-pressing a
*thing*; answer *what is this · how far am I · what can I do to it*. Shared header:
`ObjectSheetHeader` (72 dp art — one size across the family — seed wash, eyebrow / name / facts,
an optional `CoverProgress` line, a trailing glyph row: hand-offs → edit → close). Contract below
the header: prose/chips → **one** seeded primary (`YattaPrimaryButton`, cover-tinted per §2's Fill
role) → one `SheetTray` of labelled in-app verbs → optional quiet glyph cluster for OS hand-offs
(Share/Save/Copy) → always a ✕.

**Task panels** — `ManageLibrariesSheet`, `MetadataMatchSheetContent`, `MatchDiffSheet`. Opened
from a control; answer *do this job*. Shared header: `TaskPanelHeader` (sentence-case title, no
seed wash, an optional 40 dp subject strip when the task is about one object). Contract below the
header: the work surface (list / field / results / diff) → the panel's own controls carry the
emphasis (a `YattaTonalButton`, never an imported seeded primary) → **no** `SheetTray` → skeletons
for loading state, **never a spinner** (`CircularProgressIndicator` is retired here exactly as
§6's `CoverProgress` entry retires it for cover progress) → always a ✕.

Both headers give every modal a close (✕) — `YattaActionSheet`'s shared `TaskPanelHeader` and each
object sheet's `ObjectSheetHeader` route it through `modalDismiss` so it plays the sheet's exit
animation rather than cutting straight to removal. This matters most on the anchored/tablet
panel, which draws neither a drag handle nor a scrim — without it, that presentation had no visible
way to close at all.

### Controls that state their own value

A modal reads as a settings form when it is built from **captioned rows** — a group label over a
control, stacked. The label is the tell: it means the control cannot say what it is, so a line of
prose has to say it instead.

Prefer controls that **wear their value on their face**, and delete the caption. That is what the
rest of the reader already does — the direction pill reads `LTR`, the page dock reads `217/223` and
`6 left` — and it is the difference between a panel that belongs to this app and one that could be
any Android app's settings screen. `GlassSegmentedControl` is the general form: the selected segment
carries the word, the alternatives carry only their glyph, and no caption is needed above it.

The reader's Display panel is the case this rule was written from
([[reader-display-panel-design]]). It went through four builds; the three that failed all kept the
captions, and the two that also tried to fix it by shrinking or restyling the container were fixing
the wrong half.

**This does not license leaving the container behind.** One of those four attempts unfolded the
controls as loose chrome instead — no panel at all — and while it did read as part of the reader, it
traded a single floating shape for five, on a screen that already carries a back circle, a title
pill, a direction pill and the page dock. Restraint and air (§1.3) is a budget: a container is what
collapses N controls into one shape, and it is also what keeps a surface opening the way every other
surface opens. Keep the container; fix the captions.

---

## 7. Motion

Reuse `designsystem/Motion.kt` (`spatial` / `effects` / `fast` springs, plus their typed
variants — `spatialRect`/`spatialIntOffset`/`effectsIntSize`/`effectsColor`/`fastDp`). Keep
shared-element cover→reader and grid→detail. `LocalReducedMotion` degrades slides to short fades.

**The six-rule grammar** (motion-grounding, see `motion-grounding-design.md`), enforced across
`ui/`:

1. **Spatial motion is a spring; only `Motion` springs.** Anything that moves or resizes (shared
   elements, slides, the reader recede) uses `Motion.spatial` (or a typed variant). Fades and
   color use `Motion.effects`. Micro-feedback (press, scrub card) uses `Motion.fast`.
2. **No `LinearEasing` on finite animations.** Linear is reserved for infinite ambient loops (the
   hero backdrop's drift), where there is no arrival to ease into.
3. **Screens don't cross-fade slowly; elements carry the story.** Route-level fades are fast
   (`Motion.effects`, ~150–250 ms) and quiet; the shared element is the only spatial actor. A
   route change with no shared element is a fast fade-through, never a slow double-exposure.
4. **Every flight is clipped.** A cover in flight keeps its resting corner radius via
   `clipInOverlayDuringTransition` — shape is part of the element's identity. Use
   `Modifier.coverSharedElement(key, shape)` (`designsystem/CoverSharedElement.kt`) rather than a
   hand-rolled `sharedElement` block; it bundles the flight clip with the matching resting clip.
5. **Nothing arrives naked.** Async content (cover bitmaps, palette colors, DB-driven sections)
   lands on a placeholder that is already the right size and roughly the right color, and
   fades/settles in — never pops into empty space.
6. **Reduced motion collapses to fast fades.** Every rule above degrades to a short fade when
   `LocalReducedMotion` is set; shared-element modifiers are skipped entirely
   (`coverSharedElement` and `YattaTransitions.chromeIn/chromeOut` do this internally).

**Shared-element key families** — two, never mixed:
- `series-cover-$seriesId` — library grid ↔ series header.
- `comic-cover-$comicHash` — volume card / continue-reading hero tome ↔ reader cover overlay.

A key is only assigned where at most one live source can hold it at a time. Content that can be
visible in two places at once (the recently-added rail vs. the grid below it; the hero's
series-of-the-day vs. the grid below it) stays keyless by design — a fast fade-through, not a
missing feature.

`YattaTransitions` (`designsystem/YattaTransitions.kt`) holds the canned combinations —
`routeEnter/routeExit/routePopEnter/routePopExit`, `overlayEnter/overlayExit`,
`chromeIn/chromeOut` — so a route, the reader overlay, or a chrome panel never needs to hand-roll
a spec.

---

## 8. Voice

- **Sentence case** for all labels and headers ("Continue reading", "Recently added", "Add folder").
- **Uppercase, tracked eyebrows** are the single exception, used only above the hero / sections that
  warrant an overline.

---

## 9. Code mapping

| Section | Files |
|---|---|
| Color, dark default | `ui/theme/Color.kt`, `ui/theme/Theme.kt` |
| Cover-seed + clamp | `ui/designsystem/CoverPaletteCache.kt`, `CoverSeedColor.kt` (+ `clampSeed`) |
| Type | `ui/theme/Type.kt` |
| Spacing usage | `ui/designsystem/Spacing.kt`, screen files |
| Shape | `ui/designsystem/YattaShapes.kt` |
| CoverCard | `ui/designsystem/CoverCard.kt` |
| Progress | `ui/designsystem/ProgressRing.kt` → new `CoverProgress.kt` |
| Hero | new `ui/designsystem/HeroSpotlight.kt` |
| Modal grammar | `ui/designsystem/ObjectSheetHeader.kt`, `TaskPanelHeader.kt` — see [[modal-grammar-design]] |
| Masthead / sections | `ui/library/LibraryScreenContent.kt`, `ui/designsystem/SectionHeader.kt` |
| Motion | `ui/designsystem/Motion.kt` (reference only) |

**Build order:** library/home screen first as a vertical slice (proves every primitive), then carry
the system into series detail and the reader. Build + verify after each layer per CLAUDE.md.

---

## 10. Claude Design brief (paste-ready)

> Note: Claude Design renders **web** prototypes (HTML/canvas), not Jetpack Compose. Use it to
> explore the *look/feel*; the design language below transfers, the code does not — final
> implementation is native Compose by Claude Code.

```
Goal: Design the home/library screen for "Yatta," a local comic reader for Android tablets.
Audience: A reader with a large personal CBZ/PDF comic & manga collection, browsing on an 11"
tablet (2560×1600), portrait and landscape.

Platform / frame: Android tablet, Material 3, dark theme. Show landscape + portrait.

Aesthetic: Dark, cover-forward gallery (think Panels + Letterboxd) with editorial typography and
generous whitespace (think Readwise's confident type scale). Art is the only color.

Layout (home/library, top to bottom):
- Transparent masthead "Library" in a large display grotesk (~36sp, semibold), with quiet search
  and "+" icon buttons trailing.
- A HERO spotlight: one large featured in-progress cover, with an ambient background glow color
  pulled from that cover, an uppercase tracked eyebrow "CONTINUE READING", a big headline title,
  a "series · p.142" subtitle, a Resume button, and a thin progress bar.
- A "Recently added" horizontal rail of flat covers (132dp wide, no card chrome).
- A "Series" grid: flat 2:3 covers, 8dp rounded corners, NO Material cards, NO elevation, NO
  2-line titles under each cover — just the art with a thin bottom progress bar.

Color: canvas #0B0C0F; text #F2F3F5 / secondary #A8ADB7; fixed brand accent #FF6B35 (FAB, resume,
actions); per-cover ambient color on the hero only.

Type: display grotesk for titles/headers; clean neutral sans for body/metadata.

Do NOT: use grey elevated cards behind covers, drop shadows that look like Material cards, tiny
titles under every cover, circular spinner-style progress rings, or a filled top app bar.

References: Panels (iOS comic reader), Letterboxd poster grid, Plex "Modern Layout" cover-tinted
backgrounds, Kavita "Colorscape", Readwise Reader typography.
```

---

## Open decisions (locked)

- **Fixed accent:** `#FF6B35` (kept). ✔
- **Dark-only browsing** for now; light variant deferred. ✔
- **Cover-seeded accent** scoped to single-cover surfaces with a clamp guardrail. ✔
- **Seeded everywhere; settings' fixed seed is the stated exception to *where the seed comes from*,
  not to *whether there is one*** — settings' segmented controls now run the fixed brand accent
  through `clampSeedFill`/`onSeedColor` like every other seeded control (#26). ✔
