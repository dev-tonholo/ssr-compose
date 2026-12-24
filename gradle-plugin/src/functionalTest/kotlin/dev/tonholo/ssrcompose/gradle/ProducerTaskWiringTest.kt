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

    @Test
    fun `given a new version without a copy, when check and sync run in one build, then verify reads the copy`() {
        // Arrange
        FixtureCatalogs.write(
            folder = root.resolve("published"),
            catalog = FixtureCatalogs.withoutComponents(marker = MARKER),
        )
        val server = server(ssrComposeBlock = FixtureSources.producerBlock(location = "published/manifest.json"))

        // Act
        val result = server.run(task = "check", SYNC_TASK, CONFIGURATION_CACHE)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":ssrCatalogVerify")?.outcome)
    }

    @Test
    fun `given a server with kapt, when only the stubs are generated, then the index is there`() {
        // Arrange
        val server = server()
            .configure(
                ssrComposeBlock = FixtureSources.producerBlock(),
                extraPlugins = listOf("""kotlin("kapt") version libs.versions.kotlin.get()"""),
                extraBuildScript = """dependencies { "kapt"(files()) }""",
            )
            .saveVersion()

        // Act
        val result = server.run(task = "kaptGenerateStubsKotlin")

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(INDEX_2)?.outcome)
    }

    @Test
    fun `given a consumer and a producer block, when compiled, then the failure says to keep one`() {
        // Arrange
        val block = FixtureSources.producerBlock() + "\n" + FixtureSources.CONSUMER_BLOCK

        // Act
        val result = server(ssrComposeBlock = block).runAndFail(task = COMPILE_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "Keep exactly one of consumer { } or producer { }.")
    }

    private companion object {
        const val COMPILE_TASK = "compileKotlin"
        const val COMPILE = ":$COMPILE_TASK"
        const val SYNC_TASK = "ssrCatalogSync"
        const val INDEX_2 = ":ssrCatalogIndex2"
        const val CONFIGURATION_CACHE = "--configuration-cache"
        const val MARKER = "CatalogContent"
        const val UNSET_VARIABLE = "SSR_COMPOSE_FIXTURE_UNSET_LOCATION"
    }
}
