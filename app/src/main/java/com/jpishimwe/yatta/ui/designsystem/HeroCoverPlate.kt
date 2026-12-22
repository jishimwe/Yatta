package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** Every cover in the app is 2:3; the hero's is no exception. */
const val HERO_COVER_ASPECT = 2f / 3f

/**
 * The marquee's cover art.
 *
 * [sharedElementKey] is a parameter rather than something derived from the subject, because whether
 * this cover may join a shared-element family depends on the *screen*, not on the art: a key with two
 * live sources is undefined behaviour (motion-grounding §1). The library hero shows a series that is
 * simultaneously visible in the grid below it, so it passes null for series pages and only claims
 * `comic-cover-$hash` for a tome; series detail is the only place that series' cover is on screen, so
 * it claims `series-cover-$id` and receives the morph from the grid card that opened it.
 *
 * The background/placeholder clip lives on the outer Box; the shared-element image carries its own
 * resting clip via [coverSharedElement], so flight and rest are the same shape by construction
 * (motion-grounding §0.4).
 */
@Composable
fun HeroCoverPlate(
    coverPath: String?,
    contentDescription: String?,
    sharedElementKey: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.aspectRatio(HERO_COVER_ASPECT),
    ) {
        // Place the placeholder surface inside the shared-element modifier so lifting the cover
        // into the transition overlay (including predictive-back scrubbing) doesn't leave a solid
        // gray box behind on the exiting screen.
        val imageModifier =
            Modifier
                .fillMaxSize()
                .coverSharedElement(sharedElementKey, YattaShapes.cover)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        if (coverPath != null) {
            AsyncImage(
                model = coverPath,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
        } else {
            Box(imageModifier, contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = YattaIcons.Book,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview
@Composable
private fun HeroCoverPlatePreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF15171C)).padding(Spacing.lg)) {
            HeroCoverPlate(
                coverPath = null,
                contentDescription = null,
                sharedElementKey = null,
                modifier = Modifier.width(Sizing.coverRail),
            )
        }
    }
}
