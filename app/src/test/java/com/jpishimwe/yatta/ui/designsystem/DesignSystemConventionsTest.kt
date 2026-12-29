package com.jpishimwe.yatta.ui.designsystem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Static design-system guardrails (#106 / #98): prevents token drift from recurring without adding
 * a separate custom Lint JAR module. Runs automatically on every `testDebugUnitTest` (local and CI).
 *
 * Rules enforced across `app/src/main/java/com/jpishimwe/yatta/ui/`:
 * 1. No new `fontFamily =` overrides outside `ui/theme/` (except `FontFamily.Monospace` for code /
 *    stack traces / licenses). Pre-existing #98 sites are pinned to a ratcheted baseline so no new
 *    offender can be introduced and the baseline shrinks as #98 lands.
 * 2. No new raw `Color(0x...)` literals in production (non-`@Preview`) UI code outside `ui/theme/`
 *    and `ui/designsystem/FloatingGlass.kt`.
 * 3. No un-tokenized `Spacing` literals (`4, 8, 12, 16, 24, 32, 48.dp`) inside `padding(...)`,
 *    `PaddingValues(...)`, or `spacedBy(...)`, and no raw `Sizing` literals (`44.dp`, `.width(160.dp)`,
 *    `.border(1.dp, ...)`) outside `Spacing.kt` and `DesignSystemGallery.kt`.
 * 4. No raw `RoundedCornerShape(...)` calls outside `designsystem/YattaShapes.kt` (except the
 *    dynamic animated `lerp(...)` radius in `reader/ReaderPagerSurface.kt`).
 * 5. Every visual component file under `ui/designsystem/` declares a `@Preview` or has a sibling
 *    `<BaseName>Previews.kt` file declaring one (non-visual plumbing/token files are explicitly
 *    listed in the test).
 */
class DesignSystemConventionsTest {
    private val uiRoot: File by lazy {
        listOf(
            File("src/main/java/com/jpishimwe/yatta/ui"),
            File("app/src/main/java/com/jpishimwe/yatta/ui"),
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate ui/ source root from ${File(".").absolutePath}")
    }

    private fun uiKotlinFiles(): List<File> =
        uiRoot
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.relativeTo(uiRoot).invariantSeparatorsPath }
            .toList()

    /**
     * Strips single-line comments, block comments, and any `@Preview` function bodies so rules
     * inspect live production code rather than preview fixtures or KDoc examples.
     */
    private fun productionCodeLines(file: File): List<Pair<Int, String>> {
        val raw = file.readLines()
        val result = mutableListOf<Pair<Int, String>>()
        var inBlockComment = false
        var inPreview = false
        var previewBraceDepth = 0
        var previewSeenBrace = false

        for ((idx, line) in raw.withIndex()) {
            val trimmed = line.trim()
            if (inBlockComment) {
                if ("*/" in trimmed) inBlockComment = false
                continue
            }
            if (trimmed.startsWith("/*")) {
                if ("*/" !in trimmed) inBlockComment = true
                continue
            }
            if (trimmed.startsWith("//") || trimmed.startsWith("*")) continue

            if (!inPreview && trimmed.startsWith("@Preview")) {
                inPreview = true
                previewBraceDepth = 0
                previewSeenBrace = false
                continue
            }
            if (inPreview) {
                val opens = line.count { it == '{' }
                val closes = line.count { it == '}' }
                if (opens > 0) previewSeenBrace = true
                previewBraceDepth += opens - closes
                if (previewSeenBrace && previewBraceDepth <= 0) {
                    inPreview = false
                }
                continue
            }

            result += (idx + 1) to line
        }
        return result
    }

    @Test
    fun `no new fontFamily overrides outside ui theme`() {
        val fontFamilyRegex = Regex("""\bfontFamily\s*=""")
        // Ratcheted baseline for #98: each file -> exact count of non-Monospace fontFamily sites.
        // Never raise these numbers; lower or remove an entry as #98 migrates it onto YattaTypography.
        val expectedBaseline =
            mapOf(
                "designsystem/CoverBadges.kt" to 2,
                "designsystem/GlassBackBar.kt" to 1,
                "designsystem/HeroFactLine.kt" to 1,
                "designsystem/HeroNumeral.kt" to 2,
                "designsystem/HeroPosterTitle.kt" to 1,
                "reader/PageFilterSlider.kt" to 1,
                "reader/PageThumbnailGrid.kt" to 1,
                "reader/PageTracker.kt" to 3,
                "reader/PageTrackerTrack.kt" to 2,
            )

        val actual = mutableMapOf<String, Int>()
        for (file in uiKotlinFiles()) {
            val rel = file.relativeTo(uiRoot).invariantSeparatorsPath
            if (rel.startsWith("theme/")) continue
            val count =
                productionCodeLines(file).count { (_, line) ->
                    fontFamilyRegex.containsMatchIn(line) && "FontFamily.Monospace" !in line
                }
            if (count > 0) actual[rel] = count
        }

        assertEquals(
            expectedBaseline,
            actual,
            "Unexpected fontFamily = override(s) outside ui/theme/. Route typography through " +
                "MaterialTheme.typography instead (or shrink expectedBaseline if #98 cleaned up a site).",
        )
    }

    @Test
    fun `no new raw hex Color literals outside theme and FloatingGlass`() {
        val rawColorRegex = Regex("""\bColor\s*\(\s*0x[0-9A-Fa-f_]+\s*\)""")
        val allowedFiles =
            setOf(
                "designsystem/FloatingGlass.kt",
                "designsystem/DesignSystemGallery.kt",
                "designsystem/DesignSystemGalleryComponents.kt",
            )
        // Named non-preview exemptions: confidence badge semantic tints & scrubber tooltip surface.
        val expectedBaseline =
            mapOf(
                "metadata/MetadataSearchResultCard.kt" to 3,
                "reader/PageTrackerTrack.kt" to 2,
            )

        val actual = mutableMapOf<String, Int>()
        for (file in uiKotlinFiles()) {
            val rel = file.relativeTo(uiRoot).invariantSeparatorsPath
            if (rel.startsWith("theme/") || rel in allowedFiles || rel.contains("Preview")) continue
            val count =
                productionCodeLines(file).count { (_, line) ->
                    rawColorRegex.containsMatchIn(line) &&
                        !line.trimStart().startsWith("private val Preview")
                }
            if (count > 0) actual[rel] = count
        }

        assertEquals(
            expectedBaseline,
            actual,
            "Unexpected raw Color(0x...) literal(s) in production UI code. " +
                "Use MaterialTheme.colorScheme, ui/theme/Color.kt, or FloatingGlass.kt.",
        )
    }

    @Test
    fun `no un-tokenized Spacing or Sizing dp literals in ui`() {
        val spacingPattern =
            """\b(?:padding|PaddingValues|spacedBy)\s*\([^)]*""" +
                """(?<![\w.])(?:4|8|12|16|24|32|48)\.dp\b"""
        val spacingCallRegex = Regex(spacingPattern)
        val sizingChromeRegex = Regex("""(?<![\w.])44\.dp\b""")
        val sizingCoverRailRegex = Regex("""\.width\(\s*160\.dp\s*\)""")
        val sizingHairlineRegex = Regex("""\.border\(\s*1\.dp\b""")

        val ignoredFiles =
            setOf(
                "designsystem/Spacing.kt",
                "designsystem/DesignSystemGallery.kt",
            )

        val violations = mutableListOf<String>()
        for (file in uiKotlinFiles()) {
            val rel = file.relativeTo(uiRoot).invariantSeparatorsPath
            if (rel in ignoredFiles) continue
            for ((lineNum, line) in productionCodeLines(file)) {
                if (spacingCallRegex.containsMatchIn(line)) {
                    violations += "$rel:$lineNum uses raw Spacing literal: ${line.trim()}"
                }
                if (sizingChromeRegex.containsMatchIn(line)) {
                    violations +=
                        "$rel:$lineNum uses raw 44.dp instead of Sizing.chrome: ${line.trim()}"
                }
                if (sizingCoverRailRegex.containsMatchIn(line)) {
                    violations +=
                        "$rel:$lineNum uses raw 160.dp instead of Sizing.coverRail: ${line.trim()}"
                }
                if (sizingHairlineRegex.containsMatchIn(line)) {
                    violations +=
                        "$rel:$lineNum uses raw 1.dp border instead of Sizing.hairline: " +
                        line.trim()
                }
            }
        }

        assertTrue(
            violations.isEmpty(),
            "Found un-tokenized Spacing/Sizing .dp literals:\n" + violations.joinToString("\n"),
        )
    }

    @Test
    fun `no raw RoundedCornerShape literals outside YattaShapes`() {
        val rawShapeRegex = Regex("""\bRoundedCornerShape\s*\(""")
        val violations = mutableListOf<String>()

        for (file in uiKotlinFiles()) {
            val rel = file.relativeTo(uiRoot).invariantSeparatorsPath
            if (rel == "designsystem/YattaShapes.kt") continue
            for ((lineNum, line) in productionCodeLines(file)) {
                if (rawShapeRegex.containsMatchIn(line)) {
                    if (rel == "reader/ReaderPagerSurface.kt" && "lerp(" in line) continue
                    violations += "$rel:$lineNum uses raw RoundedCornerShape: ${line.trim()}"
                }
            }
        }

        assertTrue(
            violations.isEmpty(),
            "Found raw RoundedCornerShape(...) call(s) outside YattaShapes.kt. " +
                "Use a YattaShapes token or CircleShape instead:\n" +
                violations.joinToString("\n"),
        )
    }

    @Test
    fun `every visual designsystem component has a Preview`() {
        val designSystemDir = File(uiRoot, "designsystem")
        val previewAnnotationRegex = Regex("""@Preview\b""")

        // Explicitly allowlisted non-visual / plumbing / token files under ui/designsystem/.
        // Keep this exact: new visual components must add a @Preview (or <BaseName>Previews.kt),
        // and removing a non-visual file should shrink this set.
        val expectedNonVisualFiles =
            setOf(
                "AnchoredPlacement.kt",
                "BidiIsolate.kt",
                "CoverPaletteCache.kt",
                "CoverSeedColor.kt",
                "CoverSharedElement.kt",
                "GlassModalHost.kt",
                "LocalHazeState.kt",
                "LocalReducedMotion.kt",
                "Motion.kt",
                "ObjectFacts.kt",
                "ScopedViewModelStoreOwner.kt",
                "SharedTransitionLocals.kt",
                "Spacing.kt",
                "YattaIcons.kt",
                "YattaShapes.kt",
                "YattaTransitions.kt",
            )

        val ktFiles =
            designSystemDir
                .listFiles { file -> file.isFile && file.extension == "kt" }
                ?.sortedBy { it.name }
                ?: error("Could not list ${designSystemDir.absolutePath}")

        val uncovered =
            ktFiles
                .filter { file ->
                    !file.name.endsWith("Previews.kt") &&
                        !file.name.startsWith("DesignSystemGallery")
                }.filterNot { file ->
                    val hasOwnPreview = previewAnnotationRegex.containsMatchIn(file.readText())
                    val siblingPreviews =
                        File(designSystemDir, "${file.nameWithoutExtension}Previews.kt")
                    val hasSiblingPreview =
                        siblingPreviews.isFile &&
                            previewAnnotationRegex.containsMatchIn(siblingPreviews.readText())
                    hasOwnPreview || hasSiblingPreview
                }.map { it.name }
                .toSet()

        assertEquals(
            expectedNonVisualFiles,
            uncovered,
            "Every visual component in ui/designsystem/ must declare a @Preview or have a " +
                "sibling <BaseName>Previews.kt with @Preview.",
        )
    }
}
