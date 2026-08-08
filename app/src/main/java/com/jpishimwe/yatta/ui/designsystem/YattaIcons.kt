package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.jpishimwe.yatta.R

/**
 * The single place the app names an icon. Backed by 43 [Phosphor](https://phosphoricons.com)
 * icons vendored as VectorDrawables (`res/drawable/ph_*.xml`), pinned from
 * [phosphor-icons/core](https://github.com/phosphor-icons/core) at commit
 * `2b75f3ad12b420c9504ef05df8d2564a28f8500e`, MIT-licensed (`licenses/phosphor-icons-MIT.txt`).
 * See `docs/features/polish-16-phosphor-icons/` for the full import record.
 *
 * **Weight strategy:** Regular is the default voice for every chrome/sheet/nav icon. A glyph
 * moves to another weight only when its role justifies it: [Play] and [MarkRead] are Fill
 * (solid reads as "primary" / "state is on"), [Check] is Bold (it renders at 14dp inside a 20dp
 * badge, where Regular's stroke goes mushy), and [Book] is Duotone (large decorative placeholder
 * / empty-state art, not a small functional glyph).
 *
 * **To add a 22nd icon:** pull the SVG from `phosphor-icons/core`'s `assets/<weight>/<name>.svg`
 * (not `raw/` — that folder holds the hand-drawn multi-shape sources, not the single-path
 * `fill="currentColor"` glyphs this facade expects), copy its `d` verbatim into a new
 * `res/drawable/ph_<name>.xml` `android:pathData`, and add a getter here.
 */
object YattaIcons {
    /** Every back button in the app. Auto-mirrors under RTL via `android:autoMirrored="true"`. */
    val ArrowBack: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrow_left)

    val Search: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_magnifying_glass)

    val Close: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_x)

    val Add: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_plus)

    val Share: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_share_network)

    val Info: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_info)

    val Image: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_image)

    val Grid: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_squares_four)

    val Delete: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_trash)

    val Refresh: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrow_clockwise)

    /** The CBZ repack action — renamed from Material's `Autorenew`, which named the glyph not the role. */
    val Convert: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrows_clockwise)

    val FolderOpen: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_folder_open)

    val Edit: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_pencil_simple)

    val MoreVert: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_dots_three_vertical)

    val Bookmark: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_bookmark_simple)

    /** Renamed from Material's `RadioButtonUnchecked` — it was never a radio button. */
    val MarkUnread: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_circle)

    /** Duotone — large decorative placeholder/empty-state art, not a small functional glyph. */
    val Book: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_book_open_duotone)

    /** Fill — the primary Read CTA. */
    val Play: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_play_fill)

    /** Fill — "state is on" for the read badge. */
    val MarkRead: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_check_circle_fill)

    /** Bold — renders at 14dp inside a 20dp badge; Regular's stroke goes mushy at that size. */
    val Check: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_check_bold)

    /** The combined comic sheet's per-field lock toggle (D3, unified-modals) — "shielded from the
     * next auto-fetch". */
    val Lock: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_lock_simple)

    val LockOpen: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_lock_simple_open)

    /** The series-detail "Find metadata" action — distinct from [Search], which means
     * "search my library", not "fetch from MangaDex". */
    val FindMetadata: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_magic_wand)

    /** Regular weight, unlike [Book] (Duotone, decorative-only per this file's own weight
     * strategy) — the comic sheet's "Comic info" row needs a small functional glyph distinct
     * from the reader's page-info [Info] icon (polish-18 task 14's icon-collision fix). */
    val BookOpen: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_book_open)

    /** Save-to-gallery (page actions). */
    val Download: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_download_simple)

    /** Copy-image (page actions) — distinct from [Share], which hands the file to another app. */
    val Copy: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_copy)

    /** "Open series" / disclosure — a plain forward chevron, not [ArrowBack] reversed. */
    val CaretRight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_caret_right)

    /** The library top-bar settings entry point (polish-19). */
    val Gear: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_gear)

    // --- Reader display cluster (reader-display-panel, look study direction B) ---
    //
    // Two deliberately separate glyph families, so the mode control and the fit control never read
    // as one eight-button row: **mode is drawn in page shapes**, **fit is drawn in arrows**. Within
    // mode, `Rows`/`Columns` are the page *stack*, not the scroll direction — a webtoon is a
    // vertical pile of wide strips (rows), a continuous-horizontal read is a side-by-side line of
    // tall pages (columns).

    /** Reading mode · single page. */
    val ModeSingle: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_file)

    /** Reading mode · two-page spread. Shares [BookOpen]'s drawable — an open book *is* the spread,
     * and vendoring a second near-identical glyph to avoid the reuse would be the worse trade. */
    val ModeSpread: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_book_open)

    /** Reading mode · webtoon (vertical continuous) — stacked wide strips. */
    val ModeWebtoon: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_rows)

    /** Reading mode · continuous horizontal — a line of tall pages. */
    val ModeContinuous: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_columns)

    /** Fit · width. */
    val FitWidth: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrows_out_line_horizontal)

    /** Fit · height. */
    val FitHeight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrows_out_line_vertical)

    /** Fit · whole screen. */
    val FitScreen: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_frame_corners)

    /** Fit · smart (per-page choice). */
    val FitSmart: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_sparkle)

    /** Auto-crop scanner margins — a framing action, which is why it sits beside Fit rather than
     * in the colour filters one level down. */
    val Crop: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_crop)

    /** The page-filter panel — colour/denoise/sharpen. Not [Image], which already means "set as
     * cover" in both the page and comic sheets. */
    val Sliders: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_sliders_horizontal)

    /** "More actions on this thing", horizontal. Distinct from [MoreVert] on purpose: ⋮ is the
     * reader's *display* button, and the page-actions entry point sits three rows under it once
     * that button is pressed — two identical glyphs meaning different things. */
    val MoreHoriz: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_dots_three)

    // --- Settings display cluster (settings-language pass) ---

    /** Settings' reading-direction segmented control · left-to-right. Never
     * `android:autoMirrored` — the glyph denotes the *comic's* reading direction, not the layout's,
     * so under an RTL system locale the arrow must keep pointing right for LTR. */
    val DirectionLtr: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrow_line_right)

    /** Settings' reading-direction segmented control · right-to-left. */
    val DirectionRtl: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrow_line_left)

    /** Settings' title-language segmented control · English (Latin script). */
    val LanguageLatin: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_text_aa)

    /** Settings' title-language segmented control · Rōmaji (romanized). */
    val LanguageRomanized: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_translate)

    /** Settings' title-language segmented control · Original (native script). */
    val LanguageOriginal: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_globe_hemisphere_east)
}
