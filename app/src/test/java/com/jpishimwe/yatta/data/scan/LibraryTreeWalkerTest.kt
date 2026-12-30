package com.jpishimwe.yatta.data.scan

import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryTreeWalkerTest {
    private val rootUri = mockk<Uri>(name = "rootUri")

    private class FakeSafDocumentSource(
        private val tree: Map<String, List<SafChild>>,
        private val failOnDir: String? = null,
    ) : SafDocumentSource {
        val childUris = mutableMapOf<String, Uri>()
        val folderUris = mutableMapOf<String, Uri>()

        override fun rootDocumentId(treeUri: Uri): String = "root"

        override fun listChildren(
            treeUri: Uri,
            dirDocId: String,
        ): List<SafChild> {
            if (dirDocId == failOnDir) {
                throw SecurityException("Permission revoked for $dirDocId")
            }
            return tree[dirDocId].orEmpty()
        }

        override fun childDocumentUri(
            treeUri: Uri,
            docId: String,
        ): Uri =
            childUris.getOrPut(docId) {
                mockk<Uri>(name = "doc:$docId") {
                    every { this@mockk.toString() } returns "content://fake/doc/$docId"
                }
            }

        override fun folderDocumentUri(
            treeUri: Uri,
            dirDocId: String,
        ): Uri =
            folderUris.getOrPut(dirDocId) {
                mockk<Uri>(name = "folder:$dirDocId") {
                    every { this@mockk.toString() } returns "content://fake/folder/$dirDocId"
                }
            }
    }

    private fun walker(source: SafDocumentSource): LibraryTreeWalker =
        LibraryTreeWalker(
            context = mockk(relaxed = true),
            documentSource = source,
            libraryRepository = mockk(relaxed = true),
            comicSourceFactory = mockk(relaxed = true),
            filenameParser = mockk(relaxed = true),
            comicNameParser = mockk(relaxed = true),
            pageExtractionCache = mockk(relaxed = true),
            pageThumbnailStore = mockk(relaxed = true),
        )

    private fun dir(
        docId: String,
        name: String,
    ) = SafChild(docId = docId, displayName = name, isDirectory = true, size = 0L)

    private fun file(
        docId: String,
        name: String,
        size: Long = 1024L,
    ) = SafChild(docId = docId, displayName = name, isDirectory = false, size = size)

    @Test
    fun `flat archive directory discovers all supported extensions and ignores non-archives`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to
                            listOf(
                                file("1", "a.cbz", 100L),
                                file("2", "b.CBR", 200L),
                                file("3", "c.cb7", 300L),
                                file("4", "d.cbt", 400L),
                                file("5", "e.zip", 500L),
                                file("6", "f.pdf", 600L),
                                file("7", "readme.txt", 50L),
                                file("8", "ComicInfo.xml", 80L),
                            ),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", null, candidates)

            assertEquals(
                listOf("a.cbz", "b.CBR", "c.cb7", "d.cbt", "e.zip", "f.pdf"),
                candidates.map { it.displayName },
            )
            assertEquals(
                listOf(100L, 200L, 300L, 400L, 500L, 600L),
                candidates.map { it.contentSignature },
            )
            assertTrue(candidates.none { it.isFolder })
            assertEquals(source.childUris["1"], candidates.first().uri)
        }

    @Test
    fun `nested container directories are walked recursively`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to listOf(dir("pub", "Publisher")),
                        "pub" to listOf(dir("s1", "Claymore"), dir("s2", "Blame")),
                        "s1" to
                            listOf(
                                file("c1", "Claymore v01.cbz", 10L),
                                file("c2", "Claymore v02.cbz", 20L),
                            ),
                        "s2" to listOf(file("b1", "Blame v01.cbz", 30L)),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", null, candidates)

            assertEquals(
                listOf("Claymore v01.cbz", "Claymore v02.cbz", "Blame v01.cbz"),
                candidates.map { it.displayName },
            )
        }

    @Test
    fun `image-only directory emits a single folder candidate with image count signature`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to listOf(dir("ch1", "Chapter 01")),
                        "ch1" to
                            listOf(
                                file("p1", "001.jpg", 100L),
                                file("p2", "002.PNG", 200L),
                                file("p3", "003.webp", 300L),
                                file("meta", "ComicInfo.xml", 50L),
                            ),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", null, candidates)

            assertEquals(1, candidates.size)
            val candidate = candidates.single()
            assertTrue(candidate.isFolder)
            assertEquals("Chapter 01", candidate.displayName)
            assertEquals(3L, candidate.contentSignature)
            assertEquals(source.folderUris["ch1"], candidate.uri)
        }

    @Test
    fun `root image directory falls back to trailing docId segment when dirDisplayName is null`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "primary:Comics/OneShot" to
                            listOf(
                                file("p1", "01.jpg"),
                                file("p2", "02.jpg"),
                            ),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "primary:Comics/OneShot", null, candidates)

            assertEquals(1, candidates.size)
            assertEquals("OneShot", candidates.single().displayName)
            assertEquals(2L, candidates.single().contentSignature)
            assertTrue(candidates.single().isFolder)
        }

    @Test
    fun `mixed directory with archives and images prefers archives over folder candidate`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to
                            listOf(
                                file("a1", "Vol 01.cbz", 512L),
                                file("thumb", "folder.jpg", 64L),
                            ),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", "Series", candidates)

            assertEquals(1, candidates.size)
            assertFalse(candidates.single().isFolder)
            assertEquals("Vol 01.cbz", candidates.single().displayName)
            assertEquals(512L, candidates.single().contentSignature)
        }

    @Test
    fun `archive directory still recurses into subdirectories containing image-folder comics`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to
                            listOf(
                                file("a1", "Vol 01.cbz", 512L),
                                dir("extras", "Bonus Art"),
                            ),
                        "extras" to
                            listOf(
                                file("e1", "01.png"),
                                file("e2", "02.png"),
                            ),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", null, candidates)

            assertEquals(2, candidates.size)
            assertEquals("Vol 01.cbz", candidates[0].displayName)
            assertFalse(candidates[0].isFolder)
            assertEquals("Bonus Art", candidates[1].displayName)
            assertTrue(candidates[1].isFolder)
            assertEquals(2L, candidates[1].contentSignature)
        }

    @Test
    fun `image-folder comic does not descend into nested subdirectories`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to
                            listOf(
                                file("p1", "01.jpg"),
                                dir("nested", "Nested"),
                            ),
                        "nested" to listOf(file("a1", "Hidden.cbz")),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", "Chapter", candidates)

            assertEquals(1, candidates.size)
            assertTrue(candidates.single().isFolder)
            assertEquals("Chapter", candidates.single().displayName)
        }

    @Test
    fun `empty and non-comic directories yield zero candidates`() =
        runTest {
            val source =
                FakeSafDocumentSource(
                    mapOf(
                        "root" to listOf(dir("empty", "Empty"), file("n1", "notes.md")),
                        "empty" to emptyList(),
                    ),
                )
            val candidates = mutableListOf<ComicCandidate>()

            walker(source).walkTree(rootUri, "root", null, candidates)

            assertTrue(candidates.isEmpty())
        }

    @Test
    fun `errors from SafDocumentSource propagate out of walkTree`() {
        val source =
            FakeSafDocumentSource(
                tree = mapOf("root" to listOf(dir("broken", "Broken"))),
                failOnDir = "broken",
            )
        val candidates = mutableListOf<ComicCandidate>()

        assertThrows(SecurityException::class.java) {
            runTest {
                walker(source).walkTree(rootUri, "root", null, candidates)
            }
        }
    }
}
