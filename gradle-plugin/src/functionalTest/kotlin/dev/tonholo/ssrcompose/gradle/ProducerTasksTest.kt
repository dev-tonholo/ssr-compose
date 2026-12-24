package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.testing.FixtureCatalogs
import dev.tonholo.ssrcompose.gradle.testing.FixtureProject
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The server's catalog steps of contracts/build-tooling.md, in a plain JVM server module. */
class ProducerTasksTest {
    @TempDir
    lateinit var root: File

    private fun publish(markers: List<String> = listOf(MARKER)) =
        FixtureCatalogs.write(folder = root.resolve(PUBLISHED_FOLDER), markers = markers)

    private fun server(extensionLine: String = ""): FixtureProject = FixtureProject(directory = root)
        .configure(
            ssrComposeBlock = FixtureSources.producerBlock(location = "$PUBLISHED_FOLDER/manifest.json") +
                "\n" + extensionLine,
        )

    private fun savedFile(fileName: String): File = root.resolve("$SAVED_FOLDER/$fileName")

    @Test
    fun `given a held catalog, when synced, then its files are saved and its manifest is pinned`() {
        // Arrange
        val published = publish()
        val server = server()

        // Act
        val result = server.run(task = SYNC, CONFIGURATION_CACHE)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":$SYNC")?.outcome)
        assertContentEquals(expected = published.manifest, actual = savedFile(MANIFEST).readBytes())
        val [partName, partBytes] = published.parts.entries.single()
        assertContentEquals(expected = partBytes, actual = savedFile(partName).readBytes())
        val lock = root.resolve(LOCK_FILE).readText()
        assertContains(charSequence = lock, other = "$PUBLISHED_FOLDER/manifest.json")
    }

    @Test
    fun `given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing`() {
        // Arrange
        val partName = publish(markers = manyMarkers).parts.keys.single()
        val server = server(extensionLine = "catalogFileSizeLimit = ${SMALL_LIMIT}L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = partName)
        assertFalse(actual = root.resolve(SAVED_FOLDER).exists())
    }

    @Test
    fun `given a limit above the largest size, when synced, then it fails naming the setting`() {
        // Arrange
        publish()
        val tooLarge = Int.MAX_VALUE + 1L
        val server = server(extensionLine = "catalogFileSizeLimit = ${tooLarge}L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = "$LIMIT_MESSAGE, was $tooLarge")
    }

    @Test
    fun `given a negative limit, when synced, then it fails naming the setting`() {
        // Arrange
        publish()
        val server = server(extensionLine = "catalogFileSizeLimit = -1L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = "$LIMIT_MESSAGE, was -1")
    }

    @Test
    fun `given a changed published catalog, when synced with update, then the saved copy changes`() {
        // Arrange
        val first = publish()
        val server = server()
        server.run(task = SYNC)
        val changed = publish(markers = listOf("changed"))

        // Act
        val kept = server.run(task = SYNC)
        val keptManifest = savedFile(MANIFEST).readBytes()
        server.run(task = SYNC, UPDATE)

        // Assert
        assertContains(charSequence = kept.output, other = UPDATE)
        assertContentEquals(expected = first.manifest, actual = keptManifest)
        assertContentEquals(expected = changed.manifest, actual = savedFile(MANIFEST).readBytes())
    }

    @Test
    fun `given no catalog block, when synced, then the sync is skipped`() {
        // Arrange
        val server = FixtureProject(directory = root).configure(ssrComposeBlock = "producer { }")

        // Act
        val result = server.run(task = SYNC)

        // Assert
        assertEquals(expected = TaskOutcome.SKIPPED, actual = result.task(":$SYNC")?.outcome)
    }

    private companion object {
        const val SYNC = "ssrCatalogSync"
        const val CONFIGURATION_CACHE = "--configuration-cache"
        const val UPDATE = "--update"
        const val PUBLISHED_FOLDER = "published"
        const val SAVED_FOLDER = "ssr/catalogs/2"
        const val LOCK_FILE = "ssr/catalogs.lock"
        const val MANIFEST = "manifest.json"
        const val MARKER = "CatalogContent"
        const val SMALL_LIMIT = 2048
        const val LIMIT_MESSAGE = "catalogFileSizeLimit must be from 0 to 2147483647 bytes"
        val manyMarkers = List(size = SMALL_LIMIT) { index -> "$MARKER$index" }
    }
}
