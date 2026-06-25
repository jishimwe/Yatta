package com.jpishimwe.yatta.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

/** Hanken Grotesk variable font — body/label styles. OFL license in licenses/hanken-grotesque-OFL.txt. */
val HankenGrotesk =
    FontFamily(
        Font(R.font.hanken_grotesk_variable, weight = FontWeight.Normal),
        Font(R.font.hanken_grotesk_variable, weight = FontWeight.Medium),
        Font(R.font.hanken_grotesk_variable, weight = FontWeight.SemiBold),
        Font(R.font.hanken_grotesk_variable, weight = FontWeight.Bold),
    )

private val base = Typography()

/**
 * Yatta editorial type scale: Bricolage Grotesque for display/headline/title; Hanken Grotesk for
 * body/label — grounded reading text paired with the editorial display face.
 */
val YattaTypography =
    Typography(
        displayLarge =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Bold,
                fontSize = 57.sp,
                lineHeight = 64.sp,
                letterSpacing = (-0.25).sp,
            ),
        displayMedium =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Bold,
                fontSize = 45.sp,
                lineHeight = 52.sp,
                letterSpacing = (-0.25).sp,
            ),
        displaySmall =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.SemiBold,
                fontSize = 36.sp,
                lineHeight = 44.sp,
            ),
        headlineLarge =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Medium,
                fontSize = 24.sp,
                lineHeight = 32.sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                lineHeight = 24.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.5.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.25.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.4.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.5.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.8.sp,
            ),
    )
