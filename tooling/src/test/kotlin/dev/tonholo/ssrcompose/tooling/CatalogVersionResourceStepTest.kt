package dev.tonholo.ssrcompose.tooling

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** `ssrCatalogVersion<Variant>`: the generated resource that carries the app's catalog version to the consumer. */
class CatalogVersionResourceStepTest {
    @TempDir
    lateinit var folder: File

    @Test
    fun `given a catalog version, when the resource is written, then it holds it and nothing else is left`() {
        // Arrange
        folder.resolve("stale.txt").writeText("stale")

        // Act
        CatalogVersionResourceStep.run(version = VERSION, resourceFolder = folder)

        // Assert
        assertEquals(expected = VERSION, actual = folder.resolve(RESOURCE_PATH).readText())
        assertEquals(expected = listOf(RESOURCE_PATH), actual = filesOf(folder = folder))
    }

    @Test
    fun `given a bad catalog version, when the resource is written, then the step fails`() {
        // Arrange
        val version = "../1"

        // Act
        val failure = runCatching { CatalogVersionResourceStep.run(version = version, resourceFolder = folder) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure.exceptionOrNull()?.let { it::class })
    }

    private fun filesOf(folder: File): List<String> =
        folder.walkTopDown().filter { it.isFile }.map { it.relativeTo(folder).invariantSeparatorsPath }.toList()

    private companion object {
        const val VERSION = "brand-2"
        const val RESOURCE_PATH = "ssrcompose/catalog-version"
    }
}
