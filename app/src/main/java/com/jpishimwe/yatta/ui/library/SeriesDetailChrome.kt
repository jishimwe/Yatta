package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.metadata.MatchMode

private const val FIND_METADATA_ANCHOR_KEY = "find-metadata-button"

/**
 * Selects the next read target for a series:
 * 1. Most-recently-read in-progress tome.
 * 2. First unread tome, in [comics]' own order.
 * 3. First tome (fallback when all are read).
 *
 * Contract: [comics] is assumed to already be in series order — the order
 * `ComicDao.getComicsWithProgressForSeries`/`getComicsForSeries` return it in
 * (`issue_number ASC NULLS LAST, title ASC`). This function does **not** re-sort — a prior
 * version did (`compareBy { it.comic.issueNumber }`), but Kotlin's nullable `compareBy` puts
 * nulls *first*, the opposite of the DAO's `NULLS LAST`, so an unnumbered volume could jump
 * ahead of a numbered one. Every caller must pass a repository/DAO-ordered list; see the
 * `selectReadTarget` call sites (`LibraryViewModel.onSeriesRead`, `SeriesDetailViewModel`'s hero
 * subject) for the two that currently exist, both already DAO-ordered.
 */
fun selectReadTarget(comics: List<ComicWithProgress>): ComicWithProgress? {
    if (comics.isEmpty()) return null

    // 1. Most-recently-read in-progress tome
    val inProgress =
        comics
            .filter { it.progress != null && !it.progress.completed && it.progress.page > 0 }
            .maxByOrNull { it.progress!!.lastReadAt }
    if (inProgress != null) return inProgress

    // 2. First unread tome, in the incoming (series) order
    val firstUnread =
        comics.firstOrNull {
            val p = it.progress
            p == null || (p.page == 0 && !p.completed)
        }
    if (firstUnread != null) return firstUnread

    // 3. First tome
    return comics.firstOrNull()
}

@Composable
internal fun BoxScope.SeriesDetailTopChrome(
    match: MatchMode?,
    showUnmatchedDot: Boolean,
    onBack: () -> Unit,
    onFindMetadata: ((ModalAnchor?) -> Unit)?,
) {
    val review = match?.review
    val closeButtonDescriptionRes =
        if (review != null) R.string.metadata_match_close else R.string.reader_back

    // In match mode, back leaves the mode rather than the series — the covers underneath are
    // the thing being matched, so leaving the screen would throw the match away by surprise.
    FloatingGlassCircle(
        onClick = if (review != null) match.onExit else onBack,
        modifier =
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(Spacing.lg),
    ) {
        Icon(
            if (review != null) YattaIcons.Close else YattaIcons.ArrowBack,
            contentDescription = stringResource(closeButtonDescriptionRes),
        )
    }

    if (onFindMetadata != null && match == null) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(Spacing.lg),
        ) {
            FloatingGlassCircle(
                onClick = { onFindMetadata(ModalAnchor.Live(FIND_METADATA_ANCHOR_KEY)) },
                modifier = Modifier.modalAnchor(FIND_METADATA_ANCHOR_KEY),
            ) {
                Icon(
                    YattaIcons.FindMetadata,
                    contentDescription = stringResource(R.string.metadata_find_action),
                )
            }
            // The match signal moved off the hero's text column onto the action that would
            // fix it (item 1, series-page review): a plain, non-interactive dot — not a
            // second button — so it costs no extra tap target and no layout shift.
            if (showUnmatchedDot) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
    }
}

/**
 * Loading's structural stand-in for the hero + grid it's about to become — a dim hero-height block
 * plus one row of cover placeholders, so the page's architecture is stable from frame one and the
 * [SeriesDetailUiState.Loaded] crossfade lands into already-reserved space instead of a hard cut.
 * Mirrors the library's own `LibrarySkeleton` (motion-grounding §4.1).
 */
@Composable
internal fun SeriesDetailSkeleton() {
    val heroHeight = rememberHeroHeight()
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(heroHeight).background(placeholderColor))
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(placeholderColor),
                )
            }
        }
    }
}
