package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.testing.CatalogServerFixture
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

    private val fixture by lazy { CatalogServerFixture(root = root) }

    @Test
    fun `given a held catalog, when synced, then its files are saved and its manifest is pinned`() {
        // Arrange
        val published = fixture.publish()
        val server = fixture.server()

        // Act
        val result = server.run(task = SYNC, CONFIGURATION_CACHE)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":$SYNC")?.outcome)
        assertContentEquals(expected = published.manifest, actual = fixture.savedFile(MANIFEST).readBytes())
        val [partName, partBytes] = published.parts.entries.single()
        assertContentEquals(expected = partBytes, actual = fixture.savedFile(partName).readBytes())
        val lock = root.resolve(LOCK_FILE).readText()
        assertContains(charSequence = lock, other = CatalogServerFixture.LOCATION)
    }

    @Test
    fun `given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing`() {
        // Arrange
        val partName = fixture.publish(markers = manyMarkers).parts.keys.single()
        val server = fixture.server(extensionLine = "catalogFileSizeLimit = ${SMALL_LIMIT}L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = partName)
        assertFalse(actual = root.resolve(CatalogServerFixture.SAVED_FOLDER).exists())
    }

    @Test
    fun `given a limit above the largest size, when synced, then it fails naming the setting`() {
        // Arrange
        fixture.publish()
        val tooLarge = Int.MAX_VALUE + 1L
        val server = fixture.server(extensionLine = "catalogFileSizeLimit = ${tooLarge}L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = "$LIMIT_MESSAGE, was $tooLarge")
    }

    @Test
    fun `given a negative limit, when synced, then it fails naming the setting`() {
        // Arrange
        fixture.publish()
        val server = fixture.server(extensionLine = "catalogFileSizeLimit = -1L")

        // Act
        val result = server.runAndFail(task = SYNC)

        // Assert
        assertContains(charSequence = result.output, other = "$LIMIT_MESSAGE, was -1")
    }

    @Test
    fun `given a changed published catalog, when synced with update, then the saved copy changes`() {
        // Arrange
        val first = fixture.publish()
        val server = fixture.server()
        server.run(task = SYNC)
        val changed = fixture.publish(markers = listOf("changed"))

        // Act
        val kept = server.run(task = SYNC)
        val keptManifest = fixture.savedFile(MANIFEST).readBytes()
        server.run(task = SYNC, UPDATE)

        // Assert
        assertContains(charSequence = kept.output, other = UPDATE)
        assertContentEquals(expected = first.manifest, actual = keptManifest)
        assertContentEquals(expected = changed.manifest, actual = fixture.savedFile(MANIFEST).readBytes())
    }

    @Test
    fun `given a changed saved file, when verified, then it fails naming the file`() {
        // Arrange
        val partName = fixture.publish().parts.keys.single()
        val server = fixture.server()
        server.run(task = SYNC)
        val untouched = server.run(task = VERIFY, CONFIGURATION_CACHE)
        fixture.savedFile(partName).appendText(" ")

        // Act
        val result = server.runAndFail(task = VERIFY)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = untouched.task(":$VERIFY")?.outcome)
        assertContains(charSequence = result.output, other = partName)
    }

    @Test
    fun `given a saved part over catalogFileSizeLimit, when verified, then it fails`() {
        // Arrange
        val partName = fixture.publish(markers = manyMarkers).parts.keys.single()
        fixture.server().run(task = SYNC)
        val server = fixture.server(extensionLine = "catalogFileSizeLimit = ${SMALL_LIMIT}L")

        // Act
        val result = server.runAndFail(task = VERIFY)

        // Assert
        assertContains(charSequence = result.output, other = partName)
    }

    @Test
    fun `given a server module, when check is planned, then it runs ssrCatalogVerify and no sync`() {
        // Arrange
        val server = fixture.server()

        // Act
        val plan = server.run(task = "check", DRY_RUN).output

        // Assert
        assertContains(charSequence = plan, other = ":$VERIFY ")
        assertFalse(actual = SYNC in plan)
    }

    @Test
    fun `given no catalog block, when sync and verify run, then each is skipped`() {
        // Arrange
        val server = FixtureProject(directory = root).configure(ssrComposeBlock = "producer { }")

        // Act
        val result = server.run(task = SYNC, VERIFY)

        // Assert
        val outcomes = listOf(SYNC, VERIFY).map { result.task(":$it")?.outcome }
        assertEquals(expected = listOf(TaskOutcome.SKIPPED, TaskOutcome.SKIPPED), actual = outcomes)
    }

    private companion object {
        const val SYNC = "ssrCatalogSync"
        const val VERIFY = "ssrCatalogVerify"
        const val DRY_RUN = "--dry-run"
        const val CONFIGURATION_CACHE = "--configuration-cache"
        const val UPDATE = "--update"
        const val LOCK_FILE = "ssr/catalogs.lock"
        const val MANIFEST = "manifest.json"
        const val SMALL_LIMIT = 2048
        const val LIMIT_MESSAGE = "catalogFileSizeLimit must be from 0 to 2147483647 bytes"
        val manyMarkers = List(size = SMALL_LIMIT) { index -> "${CatalogServerFixture.MARKER}$index" }
    }
}
