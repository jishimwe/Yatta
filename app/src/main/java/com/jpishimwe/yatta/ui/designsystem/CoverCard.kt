package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Cover card used in the library grid and rails. Optionally participates in shared-element
 * transitions when [sharedElementKey] is non-null and both [LocalSharedTransitionScope] and
 * [LocalAnimatedVisibilityScope] are available in the composition.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CoverCard(
    coverPath: String?,
    title: String,
    progressFraction: Float = 0f,
    sharedElementKey: Any? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    Card(
        modifier =
            modifier
                .clickable(onClick = onClick)
                .semantics { contentDescription = title },
        elevation = CardDefaults.cardElevation(defaultElevation = Elevation.cover),
        shape = YattaShapes.cover,
    ) {
        Column {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover),
            ) {
                var imageModifier: Modifier = Modifier.fillMaxSize()

                // Apply shared-element when key and scopes are present
                if (sharedElementKey != null &&
                    sharedTransitionScope != null &&
                    animatedVisibilityScope != null
                ) {
                    with(sharedTransitionScope) {
                        imageModifier =
                            imageModifier.sharedElement(
                                sharedContentState =
                                    rememberSharedContentState(
                                        key = sharedElementKey,
                                    ),
                                animatedVisibilityScope = animatedVisibilityScope,
                            )
                    }
                }

                if (coverPath != null) {
                    AsyncImage(
                        model = coverPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier,
                    )
                } else {
                    Box(
                        modifier =
                            imageModifier.background(
                                MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Book,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Soft gradient scrim at the bottom for readability
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors =
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.4f),
                                        ),
                                ),
                            ).padding(vertical = Spacing.sm),
                )

                // Progress ring bottom-end
                if (progressFraction > 0f) {
                    ProgressRing(
                        fraction = progressFraction,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Spacing.sm),
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        }
    }
}

@Preview
@Composable
private fun CoverCardPreview() {
    YattaTheme {
        CoverCard(
            coverPath = null,
            title = "Batman: The Dark Knight Returns",
            progressFraction = 0.4f,
            onClick = {},
            modifier = Modifier.size(140.dp),
        )
    }
}
