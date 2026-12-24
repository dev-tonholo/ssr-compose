package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.testing.FixtureCatalogs
import dev.tonholo.ssrcompose.gradle.testing.FixtureProject
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import dev.tonholo.ssrcompose.gradle.testing.saveCatalog
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the server's catalog tasks are wired to each other and to the compile tasks. */
class ProducerTaskWiringTest {
    @TempDir
    lateinit var root: File

    private fun server(ssrComposeBlock: String = FixtureSources.producerBlock()): FixtureProject =
        FixtureProject(directory = root)
            .configure(ssrComposeBlock = ssrComposeBlock)
            .addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = FixtureSources.MARKED_SOURCE)

    private fun FixtureProject.saveVersion(): FixtureProject =
        saveCatalog(catalog = FixtureCatalogs.withoutComponents(marker = MARKER))

    @Test
    fun `given a location from a variable that is not set, when compiled with a saved catalog, then it passes`() {
        // Arrange
        val block = FixtureSources.producerBlock().lines().joinToString(separator = "\n") { line ->
            if ("location" in line) "location = providers.environmentVariable(\"$UNSET_VARIABLE\")" else line
        }
        val server = server(ssrComposeBlock = block).saveVersion()

        // Act
        val result = server.compile()

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(COMPILE)?.outcome)
    }

    private companion object {
        const val COMPILE_TASK = "compileKotlin"
        const val COMPILE = ":$COMPILE_TASK"
        const val UNSET_VARIABLE = "SSR_COMPOSE_FIXTURE_UNSET_LOCATION"
        const val MARKER = "CatalogContent"
    }
}
