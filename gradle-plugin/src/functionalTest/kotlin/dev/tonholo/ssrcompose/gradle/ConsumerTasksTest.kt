package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.gradle.testing.FixtureProject
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConsumerTasksTest {
    @TempDir
    lateinit var projectDir: File

    @TempDir
    lateinit var otherDir: File

    @TempDir
    lateinit var cacheDir: File

    @Test
    fun `given a marked composable, when ssrCatalogPart runs, then the module's part holds it`() {
        // Arrange
        val fixture = consumer()
        fixture.run(PART_TASK, CONFIGURATION_CACHE)

        // Act
        val result = fixture.run(PART_TASK, CONFIGURATION_CACHE)

        // Assert
        assertEquals(expected = listOf("Marked"), actual = componentNames())
        assertContains(charSequence = result.output, other = "Configuration cache entry reused")
    }

    @Test
    fun `given no marked composable, when ssrCatalogPart runs, then it passes and writes no part`() {
        // Arrange
        val fixture = consumer(source = "fun plain() = Unit")

        // Act
        val result = fixture.run(PART_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":$PART_MAIN_TASK")?.outcome)
        assertFalse(actual = File(projectDir, PART_PATH).exists(), message = result.output)
    }

    @Test
    fun `given a marked file outside its package folder, when the part runs, then it is in the part`() {
        // Arrange
        val source = "package app.screens\n\n" + FixtureSources.MARKED_COMPOSABLE_SOURCE
        val fixture = consumer(source = source)

        // Act
        fixture.run(PART_TASK)

        // Assert
        assertEquals(expected = listOf("Marked"), actual = componentNames())
    }

    @Test
    fun `given a deleted marked file, when the part runs again, then its composable is gone`() {
        // Arrange
        val other = FixtureSources.MARKED_COMPOSABLE_SOURCE.replace(oldValue = "Marked()", newValue = "Other()")
        val fixture = consumer().addFile(relativePath = OTHER_SOURCE_PATH, text = other)
        fixture.run(PART_TASK)
        File(projectDir, OTHER_SOURCE_PATH).delete()

        // Act
        fixture.run(PART_TASK)

        // Assert
        assertEquals(expected = listOf("Marked"), actual = componentNames())
    }

    @Test
    fun `given a deleted fragments folder, when the part runs again, then it holds the composable`() {
        // Arrange
        val fixture = consumer()
        fixture.run(PART_TASK)
        File(projectDir, FRAGMENTS_FOLDER).deleteRecursively()
        File(projectDir, PART_PATH).delete()

        // Act
        fixture.run(PART_TASK)

        // Assert
        assertEquals(expected = listOf("Marked"), actual = componentNames())
    }

    @Test
    fun `given an invalid partName, when the part runs, then the build fails and names partName`() {
        // Arrange
        val fixture = consumer(block = """consumer { partName = "Pay_ment" }""")

        // Act
        val result = fixture.runAndFail(task = PART_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "The part name \"Pay_ment\" of the module : is not valid")
        assertContains(charSequence = result.output, other = "Set another partName in that module")
    }

    @Test
    fun `given the same module in two folders, when the second runs, then the part is from the cache`() {
        // Arrange
        consumer(buildCacheDirectory = cacheDir).run(PART_TASK)
        val second = consumer(directory = otherDir, buildCacheDirectory = cacheDir)

        // Act
        val result = second.run(PART_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.FROM_CACHE, actual = result.task(":$PART_MAIN_TASK")?.outcome)
    }

    @Test
    fun `given a server module, when ssrCatalogPartMain runs, then it is skipped`() {
        // Arrange
        val fixture = consumer(block = FixtureSources.PRODUCER_BLOCK)

        // Act
        val result = fixture.run(PART_MAIN_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.SKIPPED, actual = result.task(":$PART_MAIN_TASK")?.outcome)
    }

    private fun consumer(
        directory: File = projectDir,
        buildCacheDirectory: File? = null,
        block: String = FixtureSources.CONSUMER_BLOCK,
        source: String = FixtureSources.MARKED_COMPOSABLE_SOURCE,
    ): FixtureProject =
        FixtureProject(directory = directory, buildCacheDirectory = buildCacheDirectory)
            .configure(ssrComposeBlock = block)
            .addFile(
                relativePath = FixtureSources.COMPOSABLE_STAND_IN_PATH,
                text = FixtureSources.COMPOSABLE_STAND_IN,
            )
            .addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = source)

    private fun componentNames(): List<String> {
        val part = File(projectDir, PART_PATH)
        assertTrue(actual = part.isFile, message = "no part at $PART_PATH")
        val read = CatalogBundleReader.readPartFile(bytes = part.readBytes(), subject = PART_PATH)
        return read.components.map { it.name }
    }

    private companion object {
        const val PART_TASK = "ssrCatalogPart"
        const val PART_MAIN_TASK = "ssrCatalogPartMain"
        const val PART_PATH = "build/ssr/part/main/root.part.json"
        const val FRAGMENTS_FOLDER = "build/ssr/fragments/main"
        const val OTHER_SOURCE_PATH = "src/main/kotlin/Other.kt"
        const val CONFIGURATION_CACHE = "--configuration-cache"
    }
}
