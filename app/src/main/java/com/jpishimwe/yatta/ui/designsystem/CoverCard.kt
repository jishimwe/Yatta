package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Card width floor shared by every [CoverCard] grid and rail (polish-10 I1) — one sizing token
 * instead of three divergent strategies, keeping card width in a narrow, consistent band across
 * window classes.
 */
val CoverCardMinWidth = Sizing.coverRail

/** Thick enough to read as deliberate against busy cover art, thin enough not to crop it. */
private val CoverOutlineWidth = 2.dp

/**
 * Where [CoverCard] renders its title: [Caption] below the art (grids — sharp 960px covers carry
 * their own visual weight without a scrim) or [Overlay] on the art with a text-only scrim (132 dp
 * rails, where there's no room below the art).
 */
enum class CoverTitleStyle { Caption, Overlay }

/**
 * The single primary action a [CoverCard] can offer. Sealed so read (series cards) and grid
 * (volume cards) can never legally co-occur on one card (polish-10 C4) — a card type gets one or
 * the other, enforced by the type rather than by caller convention.
 */
sealed interface CoverPrimaryAction {
    data class Read(
        val onClick: () -> Unit,
    ) : CoverPrimaryAction

    data class Grid(
        val onClick: () -> Unit,
    ) : CoverPrimaryAction

    /** Match mode's per-volume diff (match-review-diff plan Stage 3) — the only other caller of this
     * slot; series/grid cards never combine with match mode. */
    data class Info(
        val onClick: () -> Unit,
    ) : CoverPrimaryAction
}

/**
 * Flat, cover-forward card for the library grid, series detail, and rails. **No Material card
 * chrome, no elevation** — the art is the surface (design-language §6). Participates in
 * shared-element transitions when [sharedElementKey] and both transition scopes are present.
 *
 * ### Overlay-slot contract (polish-10)
 * Each region of the card has exactly one job so overlays can't collide — see
 * `polish-10-cover-layout-revisit-design.md` for the audit that motivated this:
 * - **TopStart** — [badgeLabel]. Informational only, never interactive.
 * - **TopEnd** — [selection], and only in a batch mode. polish-11's long-press sheet emptied this
 *   corner of the ⋮ menu; polish-17's match mode is what finally claims it, for a state rather than
 *   an action — the whole tile is the touch target, so nothing here is separately tappable.
 * - **BottomEnd** — [primaryAction], the single primary action, 48 dp touch target.
 * - **Bottom strip** — title + the read-check (relocated off TopEnd; fixes the
 *   check/⋮ collision) + progress as one composed unit. The title reserves [primaryAction]'s inset
 *   so long titles never run under the button.
 * - **Cover center** — reserved for polish-11's long-press sheet ([onLongClick]). No new permanent
 *   overlays.
 *
 * [outlineColor] draws a hairline around the art for a card that needs attention (match mode's
 * unmatched volumes). It is a border on the existing art shape, not an extra ring outside it, so it
 * costs no layout: a grid of outlined and un-outlined cards stays on one baseline.
 */
@Composable
fun CoverCard(
    coverPath: String?,
    title: String,
    modifier: Modifier = Modifier,
    titleStyle: CoverTitleStyle = CoverTitleStyle.Caption,
    progressFraction: Float = 0f,
    progressColor: Color? = null,
    completed: Boolean = false,
    badgeLabel: String? = null,
    badgeIcon: ImageVector? = null,
    primaryAction: CoverPrimaryAction? = null,
    selection: CoverSelection? = null,
    selectionDescription: String? = null,
    outlineColor: Color? = null,
    sharedElementKey: Any? = null,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier =
            modifier
                .clip(YattaShapes.cover)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                // Macrobenchmark UI-tree anchor for the :baselineprofile generator journey.
                .testTag("cover_card")
                .semantics { contentDescription = title },
    ) {
        // Square on the bottom in Caption mode so the art fuses with the caption plate directly
        // below it, with no rounded notch at the seam.
        val artShape =
            if (titleStyle == CoverTitleStyle.Caption) YattaShapes.coverTop else YattaShapes.cover
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val imageModifier: Modifier =
                Modifier.fillMaxSize().coverSharedElement(sharedElementKey, artShape)

            if (coverPath != null) {
                AsyncImage(
                    model = coverPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier,
                )
            } else {
                Box(imageModifier, contentAlignment = Alignment.Center) {
                    Icon(
                        YattaIcons.Book,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (titleStyle == CoverTitleStyle.Overlay) {
                CoverBottomStrip(
                    title = title,
                    completed = completed,
                    progressFraction = progressFraction,
                    progressColor = progressColor,
                    reserveActionInset = primaryAction != null,
                    isOverlay = true,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (badgeLabel != null) {
                CoverBadge(
                    label = badgeLabel,
                    icon = badgeIcon,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.sm),
                )
            }

            if (selection != null) {
                CoverSelectionBadge(
                    selection = selection,
                    contentDescription = selectionDescription.orEmpty(),
                    modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.sm),
                )
            }

            when (primaryAction) {
                is CoverPrimaryAction.Read ->
                    CoverActionButton(
                        icon = YattaIcons.Play,
                        contentDescription = stringResource(R.string.library_series_read_desc),
                        containerColor = MaterialTheme.colorScheme.primary,
                        iconColor = MaterialTheme.colorScheme.onPrimary,
                        onClick = primaryAction.onClick,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.sm),
                    )

                is CoverPrimaryAction.Grid ->
                    CoverActionButton(
                        icon = YattaIcons.Grid,
                        contentDescription = stringResource(R.string.reader_page_grid_open),
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        iconColor = Color.White,
                        onClick = primaryAction.onClick,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.sm),
                    )

                is CoverPrimaryAction.Info ->
                    CoverActionButton(
                        icon = YattaIcons.Info,
                        contentDescription = stringResource(R.string.metadata_match_diff_open_desc),
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        iconColor = Color.White,
                        onClick = primaryAction.onClick,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.sm),
                    )

                null -> Unit
            }

            // Last child, not a modifier on the art Box: modifier draws land *under* content, so a
            // bordered Box would have the cover image painted straight over its hairline.
            if (outlineColor != null) {
                Box(
                    Modifier
                        .matchParentSize()
                        .border(CoverOutlineWidth, outlineColor, artShape),
                )
            }
        }

        if (titleStyle == CoverTitleStyle.Caption) {
            // The seam closes the gap between art and plate whether or not there's progress to
            // show, and the plate itself sits flush against the art's now-square bottom edge —
            // fused into one shape rather than floating text near it.
            CoverProgressSeam(
                fraction = progressFraction,
                color = progressColor,
                modifier = Modifier.fillMaxWidth(),
            )
            CoverBottomStrip(
                title = title,
                completed = completed,
                progressFraction = 0f,
                progressColor = null,
                reserveActionInset = false,
                isOverlay = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Match mode's three tile states side by side: matched + included, unmatched + included (the
 * hairline), and left out.
 */
@Preview
@Composable
private fun CoverCardSelectionPreview() {
    YattaTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CoverCard(
                coverPath = null,
                title = "Claymore — Vol. 01",
                badgeLabel = "Vol. 1",
                selection = CoverSelection.Included,
                selectionDescription = "Included",
                modifier = Modifier.width(140.dp),
            )
            CoverCard(
                coverPath = null,
                title = "Claymore — Vol. 02",
                badgeLabel = "No match",
                selection = CoverSelection.Included,
                selectionDescription = "Included",
                outlineColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.width(140.dp),
            )
            CoverCard(
                coverPath = null,
                title = "Claymore — Vol. 03",
                badgeLabel = "Vol. 3",
                selection = CoverSelection.Excluded,
                selectionDescription = "Left out",
                modifier = Modifier.width(140.dp),
            )
        }
    }
}

@Preview
@Composable
private fun CoverCardCaptionPreview() {
    YattaTheme {
        CoverCard(
            coverPath = null,
            title = "Batman: The Dark Knight Returns",
            badgeLabel = "3 vols",
            primaryAction = CoverPrimaryAction.Read(onClick = {}),
            modifier = Modifier.width(Sizing.coverRail),
        )
    }
}

@Preview
@Composable
private fun CoverCardCaptionInProgressPreview() {
    YattaTheme {
        CoverCard(
            coverPath = null,
            title = "Batman: The Dark Knight Returns #3",
            progressFraction = 0.4f,
            badgeLabel = "212 pages",
            completed = false,
            primaryAction = CoverPrimaryAction.Grid(onClick = {}),
            modifier = Modifier.width(Sizing.coverRail),
        )
    }
}

@Preview
@Composable
private fun CoverCardCaptionCompletedPreview() {
    YattaTheme {
        CoverCard(
            coverPath = null,
            title = "Batman: The Dark Knight Returns #2",
            progressFraction = 1f,
            badgeLabel = "212 pages",
            completed = true,
            primaryAction = CoverPrimaryAction.Grid(onClick = {}),
            modifier = Modifier.width(Sizing.coverRail),
        )
    }
}

@Preview
@Composable
private fun CoverCardOverlayRailPreview() {
    YattaTheme {
        CoverCard(
            coverPath = null,
            title = "One-Punch Man",
            titleStyle = CoverTitleStyle.Overlay,
            badgeLabel = "6 vols",
            modifier = Modifier.width(Sizing.coverRail),
        )
    }
}
