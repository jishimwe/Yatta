package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * [YattaHero]'s previews. Kept out of `YattaHero.kt` so the composable stays inside the 300-line
 * budget, and split by the cases that actually change the composition: the marquee's width branch,
 * a numeral it can't qualify, and a series with nothing fetched.
 */
private val PreviewSeed = Color(0xFF4A6FA5)

private fun previewComic(
    issueNumber: Float? = 11f,
    numberKind: NumberKind? = NumberKind.Volume,
    pageCount: Int = 184,
) = Comic(
    id = 1L,
    seriesId = 1L,
    fileUri = "",
    comicHash = "hash",
    format = "CBZ",
    pageCount = pageCount,
    coverThumbPath = null,
    title = null,
    seriesName = "20th Century Boys",
    issueNumber = issueNumber,
    numberKind = numberKind,
    addedAt = 0L,
)

private fun previewProgress(page: Int) =
    ReadProgress(
        comicHash = "hash",
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = false,
        lastReadAt = 0L,
    )

private fun previewSeries(name: String = "Pluto") =
    Series(
        id = 1L,
        libraryId = 1L,
        name = name,
        coverThumbPath = null,
        readingDirection = ReadingDirection.Rtl,
        comicCount = 8,
        readingStatus = ReadingStatus.InProgress,
        completedCount = 3,
    )

private fun previewMetadata() =
    SeriesMetadata(
        id = "mdx",
        title = "Pluto",
        coverUrl = null,
        year = 2003,
        author = "Naoki Urasawa",
        artist = "Naoki Urasawa",
        status = "completed",
        demographic = "seinen",
        summary = null,
        genres = listOf("Mystery", "Sci-Fi", "Drama"),
    )

@Composable
private fun HeroPreviewFrame(
    subject: HeroSubject,
    heroHeight: Int,
) {
    YattaTheme {
        GlassModalHost {
            Box(Modifier.fillMaxSize()) {
                HeroGround(
                    coverPath = null,
                    seedColor = PreviewSeed,
                    heroHeight = heroHeight.dp,
                )
                YattaHero(
                    subject = subject,
                    seedColor = PreviewSeed,
                    onPrimaryClick = {},
                    onInfoClick = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** A long name at poster scale beside its ghosted volume — the case the type ladder exists for. */
@Preview(widthDp = 900, heightDp = 420)
@Composable
private fun YattaHeroTomePreview() {
    HeroPreviewFrame(
        subject = HeroSubject.Tome(ComicWithProgress(previewComic(), previewProgress(72))),
        heroHeight = 420,
    )
}

/** A matched series: the fact line has all four rungs to rotate through. */
@Preview(widthDp = 900, heightDp = 420)
@Composable
private fun YattaHeroCollectionPreview() {
    HeroPreviewFrame(
        subject =
            HeroSubject.Collection(
                series = previewSeries(),
                next = ComicWithProgress(previewComic(issueNumber = 4f), null),
                metadata = previewMetadata(),
            ),
        heroHeight = 420,
    )
}

/** Phone width: the cover stays (D2), the name still sets at display scale. */
@Preview(widthDp = 400, heightDp = 380)
@Composable
private fun YattaHeroCompactPreview() {
    HeroPreviewFrame(
        subject = HeroSubject.Tome(ComicWithProgress(previewComic(), previewProgress(72))),
        heroHeight = 380,
    )
}

/** No numeral to qualify and nothing fetched: the marquee has to still look composed. */
@Preview(widthDp = 900, heightDp = 420)
@Composable
private fun YattaHeroUnknownNumeralPreview() {
    HeroPreviewFrame(
        subject =
            HeroSubject.Collection(
                series = previewSeries("Sunny"),
                next =
                    ComicWithProgress(
                        previewComic(issueNumber = 3f, numberKind = NumberKind.Unknown),
                        null,
                    ),
            ),
        heroHeight = 420,
    )
}
