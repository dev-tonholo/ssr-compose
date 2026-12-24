package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.testing.FixtureCatalogs
import dev.tonholo.ssrcompose.gradle.testing.FixtureProject
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import dev.tonholo.ssrcompose.gradle.testing.saveCatalog
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** `ssrCatalogIndex<version>`, which makes the index the compile reads from the saved catalog. */
class ProducerIndexTasksTest {
    @TempDir
    lateinit var root: File

    @TempDir
    lateinit var otherRoot: File

    @TempDir
    lateinit var cacheFolder: File

    private fun server(
        ssrComposeBlock: String = FixtureSources.producerBlock(),
        folder: File = root,
        buildCache: File? = null,
    ): FixtureProject = FixtureProject(directory = folder, buildCacheDirectory = buildCache)
        .configure(ssrComposeBlock = ssrComposeBlock)
        .addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = FixtureSources.MARKED_SOURCE)

    private fun FixtureProject.saveVersion(version: String, marker: String = MARKER): FixtureProject =
        saveCatalog(catalog = FixtureCatalogs.withoutComponents(marker = marker, version = version))

    @Test
    fun `given two held catalogs, when compiled, then each has its own index task run once`() {
        // Arrange
        val server = server(ssrComposeBlock = FixtureSources.PRODUCER_BLOCK)
            .saveVersion(version = "2")
            .saveVersion(version = "3")

        // Act
        val result = server.compile()

        // Assert
        val outcomes = listOf(INDEX_2, INDEX_3).map { result.task(it)?.outcome }
        assertEquals(expected = listOf(TaskOutcome.SUCCESS, TaskOutcome.SUCCESS), actual = outcomes)
    }

    @Test
    fun `given a changed saved catalog, when compiled again, then only its index and the compile run`() {
        // Arrange
        val server = server(ssrComposeBlock = FixtureSources.PRODUCER_BLOCK)
            .saveVersion(version = "2")
            .saveVersion(version = "3")
        server.compile()
        server.saveVersion(version = "3", marker = "changed")

        // Act
        val result = server.compile()

        // Assert
        val outcomes = listOf(INDEX_2, INDEX_3, COMPILE).map { result.task(it)?.outcome }
        val expected = listOf(TaskOutcome.UP_TO_DATE, TaskOutcome.SUCCESS, TaskOutcome.SUCCESS)
        assertEquals(expected = expected, actual = outcomes)
    }

    @Test
    fun `given no saved catalog, when compiled, then it fails and names ssrCatalogSync`() {
        // Arrange
        val server = server()

        // Act
        val result = server.runAndFail(task = COMPILE_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "No saved catalog of version 2")
        assertContains(charSequence = result.output, other = "Run ssrCatalogSync.")
    }

    @Test
    fun `given a saved part edited by hand, when compiled again, then the failure names the part`() {
        // Arrange
        val server = server()
        val catalog = FixtureCatalogs.withoutComponents(marker = MARKER)
        val partFile = FixtureCatalogs.save(moduleFolder = root, catalog = catalog).parts.keys.single()
        server.compile()
        root.resolve("$SAVED_FOLDER/$partFile").appendText(" ")

        // Act
        val result = server.runAndFail(task = COMPILE_TASK)

        // Assert
        assertContains(charSequence = result.output, other = PART)
        assertContains(charSequence = result.output, other = "Run ssrCatalogSync --update")
    }

    @Test
    fun `given a part over catalogFileSizeLimit, when indexed, then it fails`() {
        // Arrange
        val block = FixtureSources.producerBlock() + "\ncatalogFileSizeLimit = ${SMALL_LIMIT}L"
        val fillers = List(size = SMALL_LIMIT) { index -> "$MARKER$index" }
        val catalog = FixtureCatalogs.withoutComponents(marker = MARKER, fillers = fillers)
        FixtureCatalogs.save(moduleFolder = root, catalog = catalog)

        // Act
        val result = server(ssrComposeBlock = block).runAndFail(task = INDEX_2)

        // Assert
        assertContains(charSequence = result.output, other = PART)
        assertContains(charSequence = result.output, other = "Raise ssrCompose.catalogFileSizeLimit.")
        assertFalse(actual = "ssrCatalogSync --update" in result.output)
    }

    @Test
    fun `given the same server in two folders, when indexed, then the index is from the cache`() {
        // Arrange
        val first = server(buildCache = cacheFolder).saveVersion(version = "2")
        val second = server(folder = otherRoot, buildCache = cacheFolder).saveVersion(version = "2")
        first.run(task = INDEX_2)

        // Act
        val result = second.run(task = INDEX_2)

        // Assert
        assertEquals(expected = TaskOutcome.FROM_CACHE, actual = result.task(INDEX_2)?.outcome)
        val firstIndex = root.resolve(FixtureSources.indexPath()).readBytes()
        assertContentEquals(expected = firstIndex, actual = otherRoot.resolve(FixtureSources.indexPath()).readBytes())
    }

    @Test
    fun `given a version declared twice, when configured, then it fails naming the version`() {
        // Arrange
        val twice = FixtureSources.producerBlock() + "\n" +
            FixtureSources.producerBlock(bridgePackage = "app.bridge.other")

        // Act
        val result = server(ssrComposeBlock = twice).runAndFail(task = HELP_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "Catalog version 2 is declared twice")
    }

    @Test
    fun `given a version that is not allowed, when configured, then it fails naming the version`() {
        // Arrange
        val block = FixtureSources.producerBlock(version = "Two")

        // Act
        val result = server(ssrComposeBlock = block).runAndFail(task = HELP_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "\"Two\" is not a catalog version")
    }

    @Test
    fun `given no saved catalog, when compile and sync are asked for, then the sync runs first`() {
        // Arrange
        FixtureCatalogs.write(
            folder = root.resolve("published"),
            catalog = FixtureCatalogs.withoutComponents(marker = MARKER),
        )
        val server = server(ssrComposeBlock = FixtureSources.producerBlock(location = "published/manifest.json"))

        // Act
        val result = server.run(task = COMPILE_TASK, SYNC_TASK, CONFIGURATION_CACHE)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(COMPILE)?.outcome)
    }

    private companion object {
        const val COMPILE_TASK = "compileKotlin"
        const val COMPILE = ":$COMPILE_TASK"
        const val SYNC_TASK = "ssrCatalogSync"
        const val HELP_TASK = "help"
        const val INDEX_2 = ":ssrCatalogIndex2"
        const val INDEX_3 = ":ssrCatalogIndex3"
        const val CONFIGURATION_CACHE = "--configuration-cache"
        const val SAVED_FOLDER = "ssr/catalogs/2"
        const val MARKER = "CatalogContent"
        const val PART = "The part fixture"
        const val SMALL_LIMIT = 2048
    }
}
