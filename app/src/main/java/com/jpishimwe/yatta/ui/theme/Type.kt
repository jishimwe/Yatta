package com.jpishimwe.yatta.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.jpishimwe.yatta.R

/** Bricolage Grotesque variable font — display/title styles. OFL license in licenses/bricolage-grotesque-OFL.txt. */
val BricolageGrotesque =
    FontFamily(
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.Light),
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.Normal),
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.Medium),
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.SemiBold),
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.Bold),
        Font(R.font.bricolage_grotesque_variable, weight = FontWeight.ExtraBold),
    )

private val base = Typography()

/**
 * Yatta type scale: Bricolage Grotesque for display/headline/title (characterful expressive-grotesk),
 * system neutral (default) for body/label/UI so reading text stays comfortable.
 */
val YattaTypography =
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = BricolageGrotesque),
        displayMedium = base.displayMedium.copy(fontFamily = BricolageGrotesque),
        displaySmall = base.displaySmall.copy(fontFamily = BricolageGrotesque),
        headlineLarge = base.headlineLarge.copy(fontFamily = BricolageGrotesque),
        headlineMedium = base.headlineMedium.copy(fontFamily = BricolageGrotesque),
        headlineSmall = base.headlineSmall.copy(fontFamily = BricolageGrotesque),
        titleLarge = base.titleLarge.copy(fontFamily = BricolageGrotesque),
        titleMedium = base.titleMedium.copy(fontFamily = BricolageGrotesque),
        titleSmall = base.titleSmall.copy(fontFamily = BricolageGrotesque),
        // bodyLarge / bodyMedium / bodySmall / labelLarge / labelMedium / labelSmall → system default
    )
