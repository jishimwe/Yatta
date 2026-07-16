package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object YattaShapes {
    val cover = RoundedCornerShape(8.dp)
    val chip = RoundedCornerShape(4.dp)
    val card = RoundedCornerShape(12.dp)
    val hero = RoundedCornerShape(16.dp)
    val fab = RoundedCornerShape(20.dp)

    /** Every push-button — a full pill, matching the 44dp glass chrome's rounded silhouette. */
    val button = RoundedCornerShape(percent = 50)

    /** Modal bottom sheets — top corners only; the sheet is anchored to the bottom edge. */
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** Confirmation dialogs. */
    val dialog = RoundedCornerShape(24.dp)

    /** "If you can press it, it's round" (D4) — every interactive glyph over art/backdrop. */
    val action = CircleShape

    /**
     * Floating chrome panel — the reader's page dock. Not the pill's 999.dp: a panel has to stay
     * coherent when it grows tall (the thumbnail grid expands into the dock), and a pill's radius
     * would read as a lozenge at that height.
     */
    val panel = RoundedCornerShape(28.dp)

    /**
     * Cover art in [com.jpishimwe.yatta.ui.designsystem.CoverTitleStyle.Caption] mode — top
     * corners only, square on the bottom so it fuses seamlessly with the caption plate directly
     * beneath it instead of leaving a rounded notch at the seam.
     */
    val coverTop =
        RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
}
