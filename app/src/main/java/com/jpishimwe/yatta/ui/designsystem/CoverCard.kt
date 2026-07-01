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
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Flat, cover-forward card for the library grid and rails. **No Material card chrome, no elevation**
 * — the art is the surface (design-language §6). A thin reading-progress bar sits on the bottom edge.
 * When [overlayTitle] is true the title is rendered over the art with a gradient scrim (grid/rail
 * mode); when false the optional [showCaption] renders it as a below-art label. Participates in
 * shared-element transitions when [sharedElementKey] and both transition scopes are present.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CoverCard(
    coverPath: String?,
    title: String,
    modifier: Modifier = Modifier,
    progressFraction: Float = 0f,
    progressColor: Color? = null,
    showCaption: Boolean = false,
    overlayTitle: Boolean = false,
    sharedElementKey: Any? = null,
    badgeLabel: String? = null,
    completed: Boolean = false,
    onReadClick: (() -> Unit)? = null,
    onGridClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    Column(
        modifier =
            modifier
                .clip(YattaShapes.cover)
                .clickable(onClick = onClick)
                // Macrobenchmark UI-tree anchor for the :baselineprofile generator journey.
                .testTag("cover_card")
                .semantics { contentDescription = title },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(YattaShapes.cover)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            var imageModifier: Modifier = Modifier.fillMaxSize()
            if (sharedElementKey != null &&
                sharedTransitionScope != null &&
                animatedVisibilityScope != null
            ) {
                with(sharedTransitionScope) {
                    imageModifier =
                        imageModifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = sharedElementKey),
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
                Box(imageModifier, contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Book,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (overlayTitle) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                ),
                            ).padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                ) {
                    Text(
                        text = title,
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                fontFamily = BricolageGrotesque,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (progressFraction > 0f) {
                CoverProgress(
                    fraction = progressFraction,
                    color = progressColor ?: MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = Spacing.sm)
                            .padding(bottom = Spacing.sm),
                )
            }

            if (badgeLabel != null) {
                CoverBadge(
                    label = badgeLabel,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.sm),
                )
            }

            if (completed) {
                CoverCheckBadge(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(Spacing.sm),
                )
            }

            if (onReadClick != null) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Spacing.sm)
                            .padding(bottom = if (progressFraction > 0f) Spacing.md else 0.dp)
                            .size(36.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(
                                onClickLabel = stringResource(R.string.library_series_read_desc),
                                onClick = onReadClick,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.library_series_read_desc),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (onGridClick != null) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Spacing.sm)
                            .padding(bottom = if (progressFraction > 0f) Spacing.md else 0.dp)
                            .size(36.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable(
                                onClickLabel = stringResource(R.string.reader_page_grid_open),
                                onClick = onGridClick,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.GridView,
                        contentDescription = stringResource(R.string.reader_page_grid_open),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (showCaption) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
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
            showCaption = true,
            badgeLabel = "3 vols",
            completed = true,
            modifier = Modifier.size(140.dp),
        )
    }
}
