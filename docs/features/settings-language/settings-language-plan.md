---
type: plan
feature: settings-language
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/settings-language
---

# Settings — Language Pass: Plan

**Pass 2 of three** from the 2026-08-08 settings-surface audit. Closes **B1 · B2 · C1 · C2 · C3 ·
C4 · A4** — the accessibility and design-language findings on `ui/settings/`. No new behaviour: every
control here already reaches something (or will, once [[settings-truth-plan]] lands A1). This pass
changes how they announce themselves, what they are built from, and what they say.

Read against `02428f7`. The audit was read at `2c067f0`; of the files in this scope only
`YattaBottomSheet.kt` has changed since (`02428f7`, the live-anchor work), so every line citation
below was re-verified against the working tree rather than trusted from the audit.

## Scope

| # | Task | Audit ref |
|---|------|-----------|
| 1 | `YattaSlidingPillToggle` announces itself as a choice | B1 |
| 2 | Reading direction becomes a `GlassSegmentedControl` | C1, B1 |
| 3 | Title language: four strings and the same control family | C2, C1 |
| 4 | One shared toggle row, announced as a Switch | B2, C3 |
| 5 | Clear becomes a tonal button | C4 |
| 6 | Snap the first real value instead of animating to it | A4 |
| 7 | Semantics tests updated; three goldens re-recorded in CI | — |

**Explicitly out of scope**, and why:

- **A1 · A2 · A3 · D1 · E1 · N9** — owned by [[settings-truth-plan]]. This pass **lands after it**;
  see §Ordering.
- **N1+N5+N6, N2+N3, N4+N8+N10** — already shipped as `ab0fdbd`, `df34b23`, `02428f7`.
- **D2–D5, N7**, the reading-mode app default, the Library/Metadata/About groups — Pass 3.
- **Settings becoming a hub or a route** — rejected; see §Not doing.

---

## The shape of the problem

Settings is the last surface in the app built the way the reader's display panel was built four
times before it was rebuilt correctly: a grey group label stacked over each control, two sliding
pills, one `ListItem`+`Switch` row, and a text button doing a destructive job.

Three of the findings are one defect seen from three angles:

- **B1** — `YattaSlidingPillToggle.kt:88–94` gives each option a bare `Modifier.clickable`. No
  `Role.RadioButton`, no `selectable`, no `selectableGroup()`, no group name. TalkBack reads
  "LTR, double-tap to activate" and never says which is selected or what it sets.
- **C1** — the captions are load-bearing *because* the pill can't speak: it shows `LTR` and leaves
  "which of my many directions is this?" to the label above it. Design-language §6 ("Controls that
  state their own value", `docs/features/design-language/design-language-plan.md:221–243`) names this
  exact pattern as the tell.
- **C2** — `SettingsSheetContent.kt:69` writes `"Title Language"` inline (hardcoded, title-cased
  against §8's sentence case) and `:76` renders its options with `labelProvider = { it.name }`, so
  the UI shows Kotlin enum constants: `English`, `Romaji`, `Native`.

`GlassSegmentedControl` is the answer the codebase already wrote — the selected segment carries the
word, the alternatives carry a glyph, and `groupName` supplies the caption to TalkBack instead of to
the eye (`GlassSegmentedControl.kt:66–114`). Migrating the pills closes B1 and C1 structurally rather
than by patching a component that the reader's own surfaces have already stopped using.

Two findings are narrower and stand alone: **B2** (`SettingsSheetContent.kt:130–158` — a `ListItem`
with its own `clickable` wrapping a `Switch` with its own `onCheckedChange`, two actionable nodes,
announced as a Button with its state living only in a line of supporting prose) and **C4** (`Clear`
is a `YattaTextButton`, documented at `YattaButton.kt:101–104` as the low-emphasis action — "See
all", Cancel — currently the affordance for deleting every cached page).

**A4** is a cold-start defect, once per process: `SettingsViewModel.kt:67–71` seeds
`stateIn(initialValue = SettingsUiState())`, so the sheet paints LTR / reduce-motion-off / English
before DataStore's first emission and then animates to the truth. The audit's revision is correct —
`WhileSubscribed(5_000)` leaves `replayExpirationMillis` at `Long.MAX_VALUE`, and the ViewModel
outlives the sheet, so every open after the first starts from the settled value.

---

## The open question: what fills the selected segment?

`GlassSegmentedControl` requires `selectedColor` and `onSelectedColor` with **no defaults**
(`GlassSegmentedControl.kt:76–77`), and its KDoc mandates a `clampSeedFill` seed paired with
`onSeedColor` (`:59–61`). Settings has no seed. This must be answered before task 2 is written.

### What a "seed passthrough" would actually cost

The audit says `YattaActionSheet` "has no `seedColor` parameter at all and forwards none". True
(`YattaBottomSheet.kt:129–149`) — but the layer beneath it does: `YattaBottomSheet` takes
`seedColor: Color? = null` (`:61`) and forwards it to `GlassSheet` (`:92`), which spends it on
`SheetSeedGradient` — a 120 dp, 0.32-alpha wash behind the sheet header
(`GlassSheet.kt:135`, `:333`, `:358–377`).

So the existing seed channel is **not** a value pipe, it is the object-sheet header wash. Settings is
a **task panel** (`YattaActionSheet` → `TaskPanelHeader`, `YattaBottomSheet.kt:190`), and
design-language §6 assigns the seed wash to object sheets and explicitly denies it to task panels
("`TaskPanelHeader` … no seed wash", `design-language-plan.md:207–213`). Threading a seed through
`YattaActionSheet` would therefore either break the modal grammar, or require a *second*,
wash-free parameter on the component every action sheet in the app goes through.

And there is nothing to fill it with. The only cover seed in reach of the gear is the library hero's,
and the hero **auto-advances** — a preference control whose fill changes on a timer is worse than one
that is orange.

### Decision: the app's first deliberately accent-filled segmented control

Pass the theme accent at the content call site, exactly the way the reader passes its seed
(`ReaderDisplayPanelContent.kt:86` takes `seedColor` as a content-level parameter, not a sheet one):

```kotlin
// SettingsSheetContent
selectedColor = MaterialTheme.colorScheme.primary,     // #FF6B35, the fixed brand accent
onSelectedColor = MaterialTheme.colorScheme.onPrimary, // #2A1206, the theme's tuned pair
```

Reasoning:

1. **This is not a new visual.** `YattaSlidingPillToggle`'s `indicatorColor` already defaults to
   `MaterialTheme.colorScheme.primary` (`YattaSlidingPillToggle.kt:42`) and settings passes no
   override — so settings' selected pill is brand orange **today**. The migration changes the shape,
   not the fill. Nothing about the app's colour policy is being decided for the first time here; it
   is only being written down for the first time.
2. **§2's two-tier rule points here.** The cover seed is for surfaces that are about one cover; the
   fixed brand accent is the default for everything else (`Color.kt:46–47`: "Accent orange is the
   fixed brand color → mapped to `primary` … Cover-seeded color is applied per-surface"). Settings is
   about the app.
3. **Do not use `clampSeedFill`/`onSeedColor` here.** Those exist because a seed has no fixed
   on-colour (`CoverSeedColor.kt:89–122`). `onPrimary` *is* the tuned pair for `#FF6B35`, as
   `YattaSlidingPillToggle.kt:43–46` already documents. `clampSeedFill` would desaturate the brand
   orange (S 1.0 → 0.85) for nothing.
4. **Keep `selectedColor` defaultless.** The absence of a default is what forced this decision to be
   made explicitly; adding `= primary` would let the reader silently fall back to brand orange, which
   `ReaderDisplayPanelContent.kt:48–51` says cannot happen there.

**One KDoc edit, loudly.** `GlassSegmentedControl.kt:59–61` currently reads as an unconditional
mandate. Amend it to: `selectedColor` must be a fill-role seed (`clampSeedFill` + `onSeedColor`)
**on a seeded surface**; on an unseeded surface pass `primary`/`onPrimary`, and name settings as the
one such caller.

**Correcting the audit here.** The audit says accent fill is "the exact state
`ReaderDisplayPanelContent` declares cannot happen in production". That declaration is scoped to the
*reader* — "this panel never renders on the theme accent in production (§2 seeds reader chrome), so a
preview on `primary` would be a golden of a state that can't happen" (`:48–51`). It is a statement
about reader chrome, not about the component. Settings is not reader chrome.

---

## 1. `YattaSlidingPillToggle` announces itself as a choice (B1)

### Verified call sites

Three, exactly as the audit says:

| Call site | Options | After this pass |
|---|---|---|
| `ui/settings/SettingsSheetContent.kt:52` | `Ltr` / `Rtl` | migrated away (task 2) |
| `ui/settings/SettingsSheetContent.kt:72` | `English` / `Romaji` / `Native` | migrated away (task 3) |
| `ui/comic/ComicSheetFieldSections.kt:163` | `Unset` / `Ltr` / `Rtl` | **the only survivor** |

The component is fixed first and on its own, because the third call site is outside settings and its
semantics defect is real whether or not tasks 2–3 land.

### Changes

`ui/designsystem/YattaSlidingPillToggle.kt`:

1. New **required** `groupName: String` parameter (placed before `modifier`, so no call site
   silently keeps the old behaviour).
2. `Modifier.selectableGroup()` on the options `Row` (`:85`).
3. Replace `.clickable { onOptionSelected(option) }` (`:94`) with
   `.selectable(selected = isSelected, role = Role.RadioButton, onClick = { onOptionSelected(option) })`
   — verified signature `selectable(selected, enabled = true, role = null, onClick)` in
   foundation 1.10.2.
4. Fold the group name into each option's announcement with
   `.semantics(mergeDescendants = true) { contentDescription = "$groupName, ${labelProvider(option)}" }`.

**Deliberate divergence from `GlassSegmentedControl`**, which uses `clearAndSetSemantics`
(`GlassSegmentedControl.kt:145`): that component has an icon child it needs to silence, and its
unselected segments have no text at all. The pill's only child *is* its label, so merging keeps one
announcement while leaving the text node in the merged tree — which is what keeps text-based test
finders working on the comic sheet.

> **Note on `GlassSegmentedControl` as a model.** The audit cites it as the component "built for
> exactly this case". It gets `groupName` and the selected state right, but it is **not** a complete
> radio-group implementation: `:140` calls `.selectable(selected = selected, onClick = onClick)` with
> **no `role`**, and its `Row` carries **no `selectableGroup()`**. B1's fix therefore cannot simply be
> copied from it — and the same two omissions are worth fixing there in task 2's edit.

`ui/comic/ComicSheetFieldSections.kt:163` — pass
`groupName = stringResource(R.string.metadata_edit_section_reading)` ("Reading",
`strings.xml:271`). No new string; the section header the pill already sits under is the right name.

### Tests

- No visual change ⇒ no golden churn. `ComicSheetGoldenTest.edit_*` must stay byte-identical; if it
  moves, something else changed and the task is wrong.
- New instrumented case in the comic sheet's suite (or a new
  `androidTest/.../designsystem/YattaSlidingPillToggleTest.kt` if none fits): the selected option
  reports `isSelected`, each option is announced as `"Reading, LTR"`, and the row is a
  `selectableGroup`.
- No test currently finds this component by label except `SettingsSheetContentTest.kt:62`, which
  task 2 rewrites anyway. Verified by grep across both test source sets.

---

## 2. Reading direction becomes a `GlassSegmentedControl` (C1 + B1)

### Changes

New drawables, per `YattaIcons.kt:21–24`'s own import recipe (pull
`assets/regular/<name>.svg` from `phosphor-icons/core` at the pinned commit
`2b75f3ad12b420c9504ef05df8d2564a28f8500e`, copy the `d` verbatim into `res/drawable/ph_<name>.xml`):

| Drawable | Phosphor name | `YattaIcons` getter |
|---|---|---|
| `ph_arrow_line_right.xml` | `arrow-line-right` | `DirectionLtr` |
| `ph_arrow_line_left.xml` | `arrow-line-left` | `DirectionRtl` |

Both confirmed present at the pinned commit. **Neither gets `android:autoMirrored`** —
`ph_arrow_left.xml` is the only mirrored drawable in the app (it is the back arrow) and mirroring
would be wrong here: the glyph denotes the *comic's* reading direction, not the layout's. Under an RTL
system locale the arrow must keep pointing right for LTR.

New strings, beside the existing pair at `strings.xml:37–38`:

```xml
<string name="settings_reading_direction">Reading direction</string>   <!-- groupName -->
<string name="reader_direction_ltr_name">Left to right</string>        <!-- nameProvider -->
<string name="reader_direction_rtl_name">Right to left</string>
```

`labelProvider` keeps the **existing short labels** `reader_direction_ltr`/`_rtl` ("LTR"/"RTL"), per
the audit's sequencing note and P1's second pass: `Segment`'s label is
`overflow = TextOverflow.Clip, softWrap = false` (`GlassSegmentedControl.kt:168–176`), so the short
face belongs in the short slot even though settings is roomy enough for the full name. TalkBack hears
the full name via `nameProvider`, prefixed by `groupName` (`:101`).

New `ui/settings/SettingsDisplayNames.kt` — the `@Composable internal fun` label/name providers,
modelled file-for-file on `ui/reader/ReaderDisplayNames.kt`. This also keeps
`SettingsSheetContent.kt` under the 300-line cap once [[settings-truth-plan]]'s two storage rows land
in the same file.

`SettingsSheetContent.kt:52–66` — replace the pill with:

```kotlin
GlassSegmentedControl(
    options = ReadingDirection.entries,
    selectedOption = uiState.defaultReadingDirection,
    onOptionSelected = { onEvent(SettingsEvent.SetDefaultReadingDirection(it)) },
    groupName = stringResource(R.string.settings_reading_direction),
    iconProvider = { directionIcon(it) },
    labelProvider = { directionShortName(it) },
    nameProvider = { directionName(it) },
    selectedColor = MaterialTheme.colorScheme.primary,
    onSelectedColor = MaterialTheme.colorScheme.onPrimary,
    modifier = Modifier.padding(horizontal = Spacing.lg),
)
```

`ReadingDirection.entries` (two values, `ReadingDirection.kt:7–10`) mirrors the reader's own
`ReadingMode.entries` call at `ReaderDisplayPanelContent.kt:104–116` — a copied call site.

**The "Reading" `SheetGroupLabel` stays.** It is one of the three real section labels the audit tells
us to keep, and after this change it is no longer load-bearing: the control states its own value, so
the label is a section header that would survive the section growing (D3's global-filters row, Pass 3).

### Tests

- `SettingsSheetContentTest.kt:59–71` **must change**: `onNodeWithText(reader_direction_rtl)` cannot
  work any more, because an unselected `Segment` renders no text at all
  (`AnimatedVisibility(visible = selected)`, `GlassSegmentedControl.kt:163–177`) and each segment
  `clearAndSetSemantics` to a single `contentDescription` (`:145`). Rewrite as
  `onNodeWithContentDescription("Reading direction, Right to left").performClick()`, asserting the
  same `SetDefaultReadingDirection(Rtl)` event.
- Add: the selected segment reports `isSelected`; the unselected one does not.
- Golden re-record — see task 7.

---

## 3. Title language: four strings and the same control family (C2 + C1)

**The control stays.** [[settings-truth-plan]] wires `titleLanguage` through `MetadataWriteWorker`
into `MetadataApplier` (today `MetadataApplier.kt:18` defaults it to English and its only production
caller passes nothing), so the audit's "delete the control until A1 lands" no longer applies. C2 here
is the string/label fix; C1 makes it the same control as its neighbour.

### Changes

Four strings, sentence case:

```xml
<string name="settings_title_language">Title language</string>
<string name="settings_title_language_english">English</string>
<string name="settings_title_language_romaji">Rōmaji</string>
<string name="settings_title_language_original">Original</string>
```

"Original" replaces the enum constant `Native` — developer vocabulary for what a reader calls the
original language. `TitleLanguage` (`TitleLanguage.kt:6–10`) is **not** renamed; the mapping lives in
`SettingsDisplayNames.kt`. These four serve as both `labelProvider` and `nameProvider` (TalkBack
hears "Title language, English"), which is what keeps C2 at exactly four strings.

Three new drawables, same recipe, all three confirmed present at the pinned commit:

| Drawable | Phosphor name | Getter | Option |
|---|---|---|---|
| `ph_text_aa.xml` | `text-aa` | `LanguageLatin` | English |
| `ph_translate.xml` | `translate` | `LanguageRomanized` | Rōmaji |
| `ph_globe_hemisphere_east.xml` | `globe-hemisphere-east` | `LanguageOriginal` | Original |

Update `YattaIcons.kt`'s KDoc count (it says 36; the tree already holds 38 `ph_*` drawables, and this
pass makes 43).

**The "Title language" group label stays**, restated in sentence case from a string resource. This is
the one place this pass keeps a caption, deliberately: no glyph vocabulary distinguishes English from
Rōmaji from the original script, and with the label deleted a row reading `[Aa] [文] [globe]` under
"Reading" reads as an **app-language** switch — a different and much more alarming setting. §6's
objection is to a control that cannot state its *value*; the selected segment states the value
("English"), and what the label states is the *subject*. The glyphs therefore only have to be
mutually distinguishable at 19 dp, which they are.

### Fallback, if a design review rejects the glyph triple

Keep `YattaSlidingPillToggle` for this one control (task 1 already fixed its semantics) and re-token
its recess to `RecessFill`/`RecessBorder` so it matches the segmented control above it — see
§Not doing item 7 for why that re-tokenisation is otherwise out of scope. Two goldens move
(`ComicSheetGoldenTest.edit_*`) instead of none.

---

## 4. One shared toggle row, announced as a Switch (B2 + C3)

C3's revised finding turns on `ListItem` **not** being retired: it is the substrate the design
system's own `SheetAction` is built from (`SheetAction.kt:77`). The problem is *bypassing the
wrappers*, not touching Material.

### Changes

New `ui/designsystem/SheetToggleRow.kt` — named for the `SheetAction`/`SheetGroupLabel`/
`SheetIconButton`/`SheetCover`/`SheetTray` family rather than the audit's `SettingsToggleRow`, since
it lives in `designsystem/` and nothing about it is settings-specific:

```kotlin
@Composable
fun SheetToggleRow(
    label: String,
    supporting: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
)
```

- Same `ListItem` recipe as `SheetAction.kt:77–95`: transparent container, `GlassContentColor`
  headline, `GlassMutedColor` supporting.
- `Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)` on the
  row, `Switch(checked = checked, onCheckedChange = null)` in `trailingContent` — the standard
  Compose idiom, documented in `Switch`'s own KDoc, which merges the two nodes into one announced
  control.
- **Colours.** Delete `SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)`
  (`SettingsSheetContent.kt:151–154`) — it is a **no-op**: material3 1.4.0 (compose-bom
  2026.01.01) defines `SwitchTokens.SelectedTrackColor = ColorSchemeKeyTokens.Primary`, so the
  override sets one token to its own default. The colours that were never checked against glass are
  the *unchecked* ones: `uncheckedTrackColor = surfaceContainerHighest` (#24272F) with
  `uncheckedThumbColor = outline` (#3A3F49) — two opaque theme surfaces painted onto live glass at
  roughly 1.5:1 against each other. Replace with a complete, glass-derived set: unchecked track
  `RecessFill`, unchecked border `RecessBorder`, unchecked thumb `GlassMutedColor`, checked track
  `primary`, checked thumb `onPrimary`. This is the same "darker, never lighter" rule
  `SheetTray.kt:23–24` states for recesses.

`SettingsSheetContent.kt:124–159` — delete the private `ReduceMotionRow`, call `SheetToggleRow`.
Keep the supporting copy (`settings_reduce_motion_on` / `_off`): with `Role.Switch` the *state* is
now announced properly, so the sentence stops being the only carrier of it and becomes what it should
have been — an explanation ("Following system").

**No `@ExperimentalMaterial3Api`.** `Switch`, `SwitchDefaults.colors` and `ListItem` are all stable
in material3 1.4.0 (verified against the sources jar) and are already used in this file without an
opt-in. If any part of this task appears to need the annotation, stop — that is a signal the approach
is wrong, not a box to tick.

### Tests

- `SettingsSheetContentTest.kt:73–90` should keep passing (both texts remain in the merged node, and
  clicking the label still toggles). If the merge swallows the supporting line, switch that assertion
  to `useUnmergedTree = true` rather than deleting it.
- Add: the row is a single node with `Role.Switch`; `assertIsOff()` → `performClick()` →
  `SetReduceMotion(true)`; and it is **one** actionable node, not two (the B2 regression guard).

---

## 5. Clear becomes a tonal button (C4)

`YattaTextButton` → `YattaTonalButton` (`YattaButton.kt:78–99`) on the **page-cache** row.
`YattaTonalButton` is the control modal grammar assigns to a task panel's own actions
("the panel's own controls carry the emphasis (a `YattaTonalButton`, never an imported seeded
primary)", `design-language-plan.md:211`). It keeps `enabled`, so the existing
`storageBytes != null && storageBytes > 0L` gate is unchanged.

**No confirmation gate in front of it.** N1 (shipped, `ab0fdbd`) reframes C4: nothing evicted a
comic's caches, so `Clear` was the only in-app remedy for stale pages — it is a **recovery tool** and
wants more weight, not a gate. The inline confirm strip belongs to the **cover-thumbnail** row, which
is expensive to undo and which [[settings-truth-plan]] creates. **C4 therefore splits across the two
plans**: the button weight is here, the confirm strip is there.

If [[settings-truth-plan]] has already landed `YattaTonalButton` while splitting the storage row,
this task is a no-op — check the file before writing it.

---

## 6. Snap the first real value instead of animating to it (A4)

The audit's revision and its rejection both stand. `AppSettingsViewModel.kt:26–31` has the identical
`WhileSubscribed(5_000)` + `initialValue = AppSettings()` shape and is only reliably warm because
`YattaApp` subscribes at the root — seeding from it is **not** the fix.

**Where the animation actually lives after tasks 2–3.** The audit located A4 in
`YattaSlidingPillToggle.kt:63`'s `animateFloatAsState`. Once both settings controls are segmented,
that code is no longer on this surface — the animation becomes `Segment`'s label
`fadeIn + expandHorizontally` / `fadeOut + shrinkHorizontally`
(`GlassSegmentedControl.kt:163–167`), plus the `Switch` thumb. The defect survives the migration; the
fix has to move with it.

### Changes

1. `SettingsViewModel.kt` — `SettingsUiState` gains `settingsLoaded: Boolean = false`. The
   `combine` block (`:60–66`) sets it `true`; `initialValue = SettingsUiState()` (`:70`) therefore
   *is* the synthetic default and says so in the type. `combine` cannot emit before
   `appSettingsStore.settings` has a value (`storageBytes` is a `MutableStateFlow` with an immediate
   one), so the first real emission always carries real settings.
2. `SettingsSheetContent.kt` — wrap the animated children in `key(uiState.settingsLoaded) { … }`.
   When the key flips, the subtree is recomposed fresh: `AnimatedVisibility` composes at its target
   without playing an enter transition, and the `Switch` initialises at its value. That is "track
   whether the previous value was the synthetic default and skip the animation on the first real
   one", expressed in two lines and no component change.
   **Wrap the children, not the scrolling column** — [[settings-truth-plan]]'s D7 puts
   `verticalScroll(rememberScrollState())` on that column, and a `key()` outside it would reset the
   scroll position on the flip.
3. Fixtures: `SettingsSheetGoldenTest.kt:48–54` and `SettingsSheetContentTest.kt` pass
   `settingsLoaded = true` (no visual difference — `key()` is the only consumer — but the goldens
   should pin the settled state, not the unloaded one).

### Tests

- Unit, in `SettingsViewModelTest` — the file [[settings-truth-plan]]'s **E1** creates: the first
  `uiState` value has `settingsLoaded = false`; after the store emits, `true`; it never returns to
  `false`. Turbine, in the style of the existing store tests. If E1 has slipped, create the file
  here with just this case.
- The composable side is not assertable (there is no "did it animate" query). It is covered by the
  fixture change and the goldens, and honestly: this is a *worth doing* finding whose whole
  observable surface is one frame at cold start.

---

## 7. Tests and goldens

### Semantics suite

`androidTest/.../ui/settings/SettingsSheetContentTest.kt` — five tests today. After this pass:

| Existing test | Fate |
|---|---|
| `showsAllThreeSectionGroups` | unchanged (the three section labels survive) |
| `clearStorageEmitsClearCaches` | unchanged (`YattaTonalButton` keeps the text node) |
| `pickingRtlEmitsTheDirectionChange` | **rewritten** to `onNodeWithContentDescription` (task 2) |
| `reduceMotionRowReflectsItsCurrentState` | unchanged, or `useUnmergedTree = true` |
| `togglingReduceMotionEmitsTheNewValue` | unchanged |

New: group-prefixed announcements on both segmented controls; `isSelected` on the selected segment;
the reduce-motion row as one `Role.Switch` node with `assertIsOn`/`assertIsOff`.

### Goldens

This pass changes `SettingsSheetContent`'s visuals, so **three** goldens move:

- `SettingsSheetGoldenTest.phone.png`
- `SettingsSheetGoldenTest.tabletLandscape.png`
- `SettingsSheetContentKt.SettingsSheetContentPreview.png` (the generated preview sweep — the
  `@Preview` at `SettingsSheetContent.kt:161–178` is captured by `YattaComposePreviewTester`)

The two-config hand-written golden itself does **not** need restructuring — its fixture is still one
`SettingsUiState`, plus `settingsLoaded = true`. Do not add golden fixtures for the new states here;
E1's extra fixtures (Calculating…, reduce-motion off) belong to [[settings-truth-plan]].

**Record in CI only**: `gh workflow run record-goldens.yml`. A local `verifyRoborazzi` failure is not
evidence — Robolectric renders through per-OS native binaries and roughly 58 of ~685 JVM tests
already fail on a clean Windows tree. Never run `recordRoborazzi` locally and never commit
`compareRoborazzi` output.

### Gate, per task

```
.\gradlew.bat ktlintFormat
.\gradlew.bat ktlintCheck
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat tabletsGroupDebugAndroidTest   # tasks 1, 4, 7 (semantics)
```

`JAVA_HOME` must point at Android Studio's bundled JBR 21 for `test`. Never pipe gradle through
`tail`/`head` — it masks a failure as exit 0. Do not run `verifyRoborazzi` locally and do not read its
failures as real; the three settings goldens stay red until CI re-records them.

---

## Ordering — this pass lands after [[settings-truth-plan]]

Not a preference; four hard couplings:

1. **A1 → task 3.** Title language is a dead control until the worker reads it. Restyling a dead
   control first means shipping a lie in better clothes.
2. **A2 → task 5.** A2 splits the one storage row into two (page cache · cover thumbnails). C4 edits
   whichever `Clear` buttons exist afterwards, and the cover row's confirm strip is A2's, not this
   pass's.
3. **D7 → task 6.** D7 puts `verticalScroll` + `weight(1f, fill = false)` on the content column;
   task 6's `key()` has to nest inside it.
4. **E1 → task 6.** `SettingsViewModelTest` is E1's file; the `settingsLoaded` case lands in it.

Both plans restructure the same 178-line `SettingsSheetContent.kt`. Land Pass 1 on master in full
before starting Pass 2 — a merge in that file is not worth the parallelism. Watch the 300-line cap on
the way: task 2's `SettingsDisplayNames.kt` extraction exists partly to buy headroom, and if the file
still crowds the cap, move the storage rows to `SettingsStorageSection.kt` (precedent:
`ReaderDisplayNames.kt`, `ComicSheetViewSections.kt`).

## Commits

Trunk-based, one per task, `settings`/`designsystem`/`ui` scopes:

```
fix(designsystem): announce the sliding pill as a choice
refactor(settings): reading direction states its own value
fix(settings): give title language real strings and the same control
refactor(designsystem): one sheet toggle row, announced as a Switch
refactor(settings): clear the page cache from a tonal button
fix(settings): snap the first real settings value instead of animating to it
test(settings): update the semantics suite for the segmented controls
```

Then dispatch `record-goldens.yml` and let it commit the three PNGs.

## Not doing / rejected — do not re-propose

1. **P1's value rows** (`Title language ··· English ›`). Rejected by P1's own second pass: a value
   row is the caption rotated ninety degrees — a label plus a read-only echo you still tap through —
   and the picker it opens is a **third modal family**, neither object sheet nor task panel.
2. **The hub (P3 / D2).** Settings stays a modal `GlassSheet`. It triples the tap cost of the app's
   most-used setting, five of six live previews cannot be built today, and "never tall enough to
   scroll" is false (~500 dp against `AnchoredGlassSheet`'s 0.7 cap, ~252 dp on a phone in
   landscape). Only **Backup & restore** and **Diagnostics** ever graduate to real routes, later.
3. **Seeding A4 from `AppSettingsViewModel`.** Identical `WhileSubscribed(5_000)` + synthetic
   `initialValue` shape (`AppSettingsViewModel.kt:26–31`). Snap instead.
4. **Deleting the title-language control** (audit C2's original advice). Overridden: A1 is wired, not
   hidden — see [[settings-truth-plan]].
5. **Deleting the "Title language" group label.** With it gone the control reads as an app-language
   switch, which is a worse lie than the one A1 fixes.
6. **A confirmation gate in front of the page cache's Clear.** N1: it is the recovery tool. The
   confirm strip belongs to the cover-thumbnail row only.
7. **Re-tokenising `YattaSlidingPillToggle`'s recess.** It fills with
   `Color.White.copy(alpha = 0.04f)` and borders with `GlassBorderColor` (white 0.16) — a *lighter*
   recess, on the wrong side of `SheetTray.kt:23–24`'s "darker, never lighter, a white-alpha recess
   washes out over a bright cover behind the glass". Real, and **not the audit's finding**; after
   task 3 the component has one caller (the comic sheet) and changing it re-records
   `ComicSheetGoldenTest.edit_*`. Recorded here so it isn't lost, deliberately not fixed in a pass
   that is about settings.
8. **A default for `GlassSegmentedControl.selectedColor`.** Its absence is the guardrail that made
   this pass answer the seed question at all.
9. **Anything requiring `@ExperimentalMaterial3Api`.** This codebase opts in nowhere. Nothing in this
   pass needs it; if a fix appears to, the fix is wrong.
10. **Pass 3 content** — N7's "use for all comics" on the reader direction pill, D3's global-filter
    row, the reading-mode app default, the Library/Metadata/About groups, D4/D5/N10.

## Not verifiable here

Nothing in this pass was run on a device. TalkBack is the one thing a semantics test approximates
rather than proves: `assertIsSelected` and a `contentDescription` match are not the same as hearing
"Reading direction, Left to right, selected". Whoever gets a device next should sweep the sheet with
TalkBack on, in both LTR and an RTL system locale, and confirm the direction arrows do **not** mirror.
