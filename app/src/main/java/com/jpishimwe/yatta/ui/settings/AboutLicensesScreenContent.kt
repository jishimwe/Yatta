package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

// The bundled .txt files are pre-wrapped plain text (up to ~98 chars/line), so an unconstrained
// Text sizes itself to its widest existing line rather than the container — on a tablet that
// leaves most of the screen visibly empty. Capping + centering reads as a deliberate document
// column instead, without affecting phones (available width there never reaches the cap).
private val LicenseColumnMaxWidth = 640.dp

@Composable
fun AboutLicensesScreenContent(
    uiState: AboutLicensesUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            AboutLicensesUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is AboutLicensesUiState.Loaded -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
                    contentPadding =
                        PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top =
                                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                                    44.dp + Spacing.lg * 2,
                            bottom =
                                WindowInsets.navigationBars
                                    .asPaddingValues()
                                    .calculateBottomPadding() + Spacing.xxl,
                        ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Flat scroll (no expand/collapse — three short/medium texts don't earn that
                    // state): a header item naming the license, followed by its full monospace
                    // body, per entry.
                    for (license in uiState.licenses) {
                        item(key = "${license.title}-header") {
                            LicenseHeader(
                                title = license.title,
                                spdxId = license.spdxId,
                                modifier =
                                    Modifier
                                        .widthIn(
                                            max = LicenseColumnMaxWidth,
                                        ).fillMaxWidth(),
                            )
                        }
                        item(key = "${license.title}-body") {
                            Text(
                                text = license.body,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = GlassContentColor,
                                modifier =
                                    Modifier
                                        .widthIn(
                                            max = LicenseColumnMaxWidth,
                                        ).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingGlassCircle(onClick = onBack, hazeState = hazeState) {
                Icon(
                    imageVector = YattaIcons.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            FloatingGlassPill(hazeState = hazeState) {
                Text(
                    text = stringResource(R.string.settings_about_licenses_label),
                    style =
                        MaterialTheme.typography.labelLarge.copy(
                            fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.SemiBold,
                        ),
                )
            }
        }
    }
}

@Composable
private fun LicenseHeader(
    title: String,
    spdxId: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = GlassContentColor,
        )
        Text(
            text = spdxId,
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
    }
}

@Preview
@Composable
private fun AboutLicensesScreenContentPreview() {
    // Fixture license text, not a real asset read (previews stay pure of I/O) — this also happens
    // to dodge the golden-stability question entirely, since fixture text doesn't change per-commit.
    YattaTheme {
        AboutLicensesScreenContent(
            uiState =
                AboutLicensesUiState.Loaded(
                    licenses =
                        listOf(
                            LicenseText(
                                title = "Bricolage Grotesque",
                                spdxId = "OFL-1.1",
                                body =
                                    "Copyright 2023 The Bricolage Grotesque Project Authors\n\n" +
                                        "This Font Software is licensed under the SIL Open Font " +
                                        "License, Version 1.1.",
                            ),
                            LicenseText(
                                title = "Hanken Grotesk",
                                spdxId = "OFL-1.1",
                                body =
                                    "Copyright 2022 The Hanken Grotesk Project Authors\n\n" +
                                        "This Font Software is licensed under the SIL Open Font " +
                                        "License, Version 1.1.",
                            ),
                            LicenseText(
                                title = "Phosphor Icons",
                                spdxId = "MIT",
                                body = "MIT License\n\nCopyright (c) 2023 Phosphor Icons",
                            ),
                        ),
                ),
            onBack = {},
        )
    }
}
