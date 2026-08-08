package com.jpishimwe.yatta.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

// The names and glyphs behind the settings sheet's GlassSegmentedControls — modelled file-for-file
// on ui/reader/ReaderDisplayNames.kt. Each option has two faces: a **short** one the selected
// segment shows, and a **full** one TalkBack hears — an icon-only segment must never be a silent
// control.

@Composable
internal fun directionIcon(direction: ReadingDirection): ImageVector =
    when (direction) {
        ReadingDirection.Ltr -> YattaIcons.DirectionLtr
        ReadingDirection.Rtl -> YattaIcons.DirectionRtl
    }

@Composable
internal fun directionShortName(direction: ReadingDirection): String =
    stringResource(
        when (direction) {
            ReadingDirection.Ltr -> R.string.reader_direction_ltr
            ReadingDirection.Rtl -> R.string.reader_direction_rtl
        },
    )

@Composable
internal fun directionName(direction: ReadingDirection): String =
    stringResource(
        when (direction) {
            ReadingDirection.Ltr -> R.string.reader_direction_ltr_name
            ReadingDirection.Rtl -> R.string.reader_direction_rtl_name
        },
    )

@Composable
internal fun titleLanguageIcon(language: TitleLanguage): ImageVector =
    when (language) {
        TitleLanguage.English -> YattaIcons.LanguageLatin
        TitleLanguage.Romaji -> YattaIcons.LanguageRomanized
        TitleLanguage.Native -> YattaIcons.LanguageOriginal
    }

// Title language has no short/full split (C2): the four strings below serve as both labelProvider
// and nameProvider, so the segment's own visible word ("English") is exactly what TalkBack hears
// after the group name.
@Composable
internal fun titleLanguageLabel(language: TitleLanguage): String =
    stringResource(
        when (language) {
            TitleLanguage.English -> R.string.settings_title_language_english
            TitleLanguage.Romaji -> R.string.settings_title_language_romaji
            TitleLanguage.Native -> R.string.settings_title_language_original
        },
    )
