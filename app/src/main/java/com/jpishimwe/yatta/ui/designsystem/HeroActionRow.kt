package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The disc is exactly [YattaButtonHeight] — the same 44 dp the primary pill beside it is. It used to
 * be 40 dp, and 4 dp short of its neighbour is the kind of mismatch that reads as "wrong size"
 * without being obviously wrong. 48 dp stays as the touch target underneath.
 */
private val InfoTouchTarget = 48.dp
private val InfoGlyph = 22.dp

/**
 * The marquee's base line: the one thing to press, then the one way to see everything else.
 *
 * The primary is a *seeded fill* (design-language §2) so it belongs to the cover it sits on, and the
 * info glyph beside it stays quiet glass — the same "seeded primary then quiet glyph" grammar the
 * object sheets use, so the pair reads in the same order here as it does there.
 *
 * The glyph carries the [Modifier.modalAnchor] the sheet flies out of, which is why the anchor key is
 * a parameter rather than something this row invents: the caller has to look the anchor back up.
 */
@Composable
fun HeroActionRow(
    subject: HeroSubject,
    seedColor: Color,
    anchorKey: String,
    onPrimaryClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
) {
    // The fill is an arbitrary cover seed, so the label is derived from it rather than pinned to
    // white — `onSeedColor` guarantees >= 4.58:1, where a hardcoded white label landed near 1.4:1
    // on pastel seeds (design-language §2 / polish-10 V5).
    val fill = remember(seedColor) { clampSeedFill(seedColor) }
    val onFill = remember(fill) { onSeedColor(fill) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (primaryEnabled) {
            YattaPrimaryButton(
                text = heroPrimaryLabel(subject),
                onClick = onPrimaryClick,
                containerColor = fill,
                contentColor = onFill,
            )
        }

        IconButton(
            onClick = onInfoClick,
            modifier = Modifier.size(InfoTouchTarget).modalAnchor(anchorKey),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(YattaButtonHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                // Not YattaIcons.Info: that glyph is itself a ring, so inside a round pressable disc
                // it read as a circle drawn inside a circle. The disc has to stay round — "if you can
                // press it, it's round" is the rule for every interactive glyph over art
                // (YattaShapes.action) — so the glyph is what changes. An overflow mark is also the
                // more honest label: the sheet this opens carries the title's actions as well as its
                // facts, and it's the affordance the app already uses to mean exactly that.
                Icon(
                    imageVector = YattaIcons.MoreVert,
                    contentDescription = stringResource(R.string.hero_info_desc),
                    tint = Color.White,
                    modifier = Modifier.size(InfoGlyph),
                )
            }
        }
    }
}

/**
 * Resume / Start / Open — which of the three depends on whether there is a volume to open and
 * whether it has been started, never on which kind of subject this is. A series whose next volume is
 * half-read says "Resume" exactly like a tome does.
 *
 * Resume carries the page it would resume *to*, which is where the hero's progress readout lives. It
 * used to live in a separate seam under the fact line, and on device that seam read as an underline
 * on the fact rather than as a gauge of its own — same x, near-identical width, 8 dp apart. The
 * button is the honest home for it: it is the thing the number is about.
 */
@Composable
private fun heroPrimaryLabel(subject: HeroSubject): String {
    val target = subject.target ?: return stringResource(R.string.hero_cta_open)
    val page = target.progress?.page ?: 0
    val started = page > 0 && target.progress?.completed != true
    return if (started) {
        // Isolated whole: the trailing page number is a neutral, and an RTL container otherwise
        // renders this as "٥ .Resume · p" (#46).
        bidiIsolate(stringResource(R.string.hero_cta_resume_page, page + 1))
    } else {
        stringResource(R.string.series_featured_start)
    }
}

/**
 * The info glyph carries a [Modifier.modalAnchor], which reaches [requireGlassModalController]
 * unconditionally — so, unlike a plain `hazeState = null` escape hatch, this needs a real
 * [GlassModalHost] to render at all (same reasoning as [YattaHeroPreviews]).
 */
@Preview(widthDp = 400)
@Composable
private fun HeroActionRowPreview() {
    val comic =
        Comic(
            id = 1L,
            seriesId = 1L,
            fileUri = "",
            comicHash = "hash",
            format = "CBZ",
            pageCount = 184,
            coverThumbPath = null,
            title = null,
            seriesName = "20th Century Boys",
            issueNumber = 11f,
            numberKind = NumberKind.Volume,
            addedAt = 0L,
        )
    val progress =
        ReadProgress(
            comicHash = "hash",
            page = 71,
            readingMode = ReadingMode.Single,
            direction = ReadingDirection.Ltr,
            fitMode = FitMode.Screen,
            completed = false,
            lastReadAt = 0L,
        )
    YattaTheme {
        GlassModalHost {
            Box(modifier = Modifier.background(Color(0xFF15171C)).padding(Spacing.lg)) {
                HeroActionRow(
                    subject = HeroSubject.Tome(ComicWithProgress(comic, progress)),
                    seedColor = Color(0xFF4A6FA5),
                    anchorKey = "preview-hero-info",
                    onPrimaryClick = {},
                    onInfoClick = {},
                )
            }
        }
    }
}
