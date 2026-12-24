package dev.tonholo.ssrcompose.tooling

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogDumpTest {
    private val root: File = createTempDirectory(prefix = "catalog-dump").toFile()
    private val savedRoot: File = root.resolve("saved")

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun `given a saved part that the manifest no longer lists, when it is dumped, then that file is gone`() {
        // Arrange
        dump(built = writeBundle(folder = root.resolve("first"), catalog = syntheticCatalog(parts = 3)))
        val built = writeBundle(folder = root.resolve("second"), catalog = syntheticCatalog(parts = 2))

        // Act
        dump(built = built)

        // Assert
        assertFalse(actual = savedRoot.resolve(VERSION).resolve("feature-002.part.json").exists())
        assertEquals(expected = contentsOf(folder = built), actual = contentsOf(folder = savedRoot.resolve(VERSION)))
    }

    @Test
    fun `given the same bundle, when it is dumped twice, then the bytes are the same`() {
        // Arrange
        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
        dump(built = built)
        val first = contentsOf(folder = savedRoot)

        // Act
        dump(built = built)

        // Assert
        assertEquals(expected = first, actual = contentsOf(folder = savedRoot))
    }

    @Test
    fun `given a folder with no manifest, when it is dumped, then it fails and the saved copy stays`() {
        // Arrange
        dump(built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog()))
        val before = contentsOf(folder = savedRoot)
        val empty = root.resolve("empty").apply { mkdirs() }

        // Act
        val failure = assertFailsWith<StepException> { dump(built = empty) }

        // Assert
        assertTrue(actual = "ssrCatalogBundle" in failure.message.orEmpty(), message = failure.message)
        assertEquals(expected = before, actual = contentsOf(folder = savedRoot))
    }

    @Test
    fun `given saved bundles of two versions, when one is dumped, then the other stays`() {
        // Arrange
        val old = writeBundle(folder = root.resolve("old"), catalog = syntheticCatalog(parts = 3))
        dump(built = old, version = OTHER_VERSION)
        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())

        // Act
        dump(built = built)

        // Assert
        val actual = contentsOf(folder = savedRoot.resolve(OTHER_VERSION))
        assertEquals(expected = contentsOf(folder = old), actual = actual)
    }

    @Test
    fun `given a version that is not a folder name, when it is dumped, then it fails and the saved root stays`() {
        // Arrange
        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
        dump(built = built)
        val before = contentsOf(folder = savedRoot)

        // Act
        val failures = listOf("", "../built").map { version ->
            runCatching { dump(built = built, version = version) }.exceptionOrNull()?.message.orEmpty()
        }

        // Assert
        failures.forEach { assertTrue(actual = "not valid" in it, message = it) }
        assertEquals(expected = before, actual = contentsOf(folder = savedRoot))
    }

    private fun dump(built: File, version: String = VERSION) {
        CatalogDump.run(bundleFolder = built, savedRoot = savedRoot, version = version)
    }

    private fun contentsOf(folder: File): Map<String, List<Byte>> = folder.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(folder).invariantSeparatorsPath to it.readBytes().toList() }

    private companion object {
        const val VERSION = "2"
        const val OTHER_VERSION = "1"
    }
}
