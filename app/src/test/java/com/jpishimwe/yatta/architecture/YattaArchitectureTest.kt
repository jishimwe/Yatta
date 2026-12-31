package com.jpishimwe.yatta.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withPackage
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Executable architectural fitness functions for Yatta (mirrors `CLAUDE.md` / `docs/architecture.md`).
 * Runs as plain JVM JUnit 5 tests with zero runtime cost.
 */
class YattaArchitectureTest {
    private val productionFiles = Konsist.scopeFromProduction().files

    @Test
    fun `production scope is non-empty`() {
        // Guards against misresolved source paths making every other rule pass vacuously.
        assertTrue(
            productionFiles.size >= 50,
            "Expected >= 50 production Kotlin files, found ${productionFiles.size}",
        )
    }

    @Test
    fun `ui layer never imports Room local data`() {
        productionFiles
            .withPackage("com.jpishimwe.yatta.ui..")
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("com.jpishimwe.yatta.data.local.")
                }
            }
    }

    @Test
    fun `ui layer never imports format-specific ComicSource implementations`() {
        // Reader UI reads solely through ComicSource; concrete sources live in reader.source.
        productionFiles
            .withPackage("com.jpishimwe.yatta.ui..")
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("com.jpishimwe.yatta.reader.source.")
                }
            }
    }

    @Test
    fun `lower layers never import ui package`() {
        listOf(
            "com.jpishimwe.yatta.reader..",
            "com.jpishimwe.yatta.data..",
            "com.jpishimwe.yatta.domain..",
            "com.jpishimwe.yatta.model..",
        ).forEach { pkg ->
            productionFiles
                .withPackage(pkg)
                .assertFalse { file ->
                    file.imports.any { imp ->
                        imp.name.startsWith("com.jpishimwe.yatta.ui.")
                    }
                }
        }
    }

    @Test
    fun `production code never uses GlobalScope`() {
        productionFiles.assertFalse { file ->
            file.imports.any { it.name == "kotlinx.coroutines.GlobalScope" } ||
                file.text.contains("GlobalScope")
        }
    }

    @Test
    fun `production code never uses LiveData`() {
        productionFiles.assertFalse { file ->
            file.imports.any { imp ->
                imp.name == "androidx.lifecycle.LiveData" ||
                    imp.name == "androidx.lifecycle.MutableLiveData"
            }
        }
    }

    @Test
    fun `production code never uses fallbackToDestructiveMigration`() {
        productionFiles.assertFalse { file ->
            file.text.contains("fallbackToDestructiveMigration")
        }
    }

    @Test
    fun `production code never uses deprecated TabRow`() {
        productionFiles.assertFalse { file ->
            file.imports.any { imp -> imp.name == "androidx.compose.material3.TabRow" }
        }
    }

    @Test
    fun `ViewModels live under ui, end with ViewModel, and carry HiltViewModel`() {
        val viewModels =
            Konsist
                .scopeFromProduction()
                .classes()
                .filter { cls -> cls.hasParentWithName("ViewModel") }

        assertTrue(viewModels.isNotEmpty(), "Expected at least one ViewModel class")
        viewModels.assertTrue { cls ->
            cls.resideInPackage("com.jpishimwe.yatta.ui..") &&
                cls.name.endsWith("ViewModel") &&
                cls.hasAnnotationWithName("HiltViewModel")
        }
    }
}
