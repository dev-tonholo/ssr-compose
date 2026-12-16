package dev.tonholo.ssrcompose.producer.internal.runtime

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val PRODUCER_SOURCES = "src/main"
private const val START_FUNCTION = "startLayoutlibTextEngine"
private const val RUNTIME_SOURCE =
    "kotlin/dev/tonholo/ssrcompose/producer/internal/runtime/TextEngineRuntime.kt"
private val androidImport = Regex(pattern = """(?m)^\s*import\s+(?:com\.)?android\.""")

class TextEngineBoundaryTest {
    @Test
    fun `given producer sources, when checked for Android imports, then none are found`() {
        // Arrange
        val sources = File(PRODUCER_SOURCES).walkTopDown().filter { it.isFile }.toList()

        // Act
        val imports = sources.filter { androidImport.containsMatchIn(input = it.readText()) }

        // Assert
        assertTrue(actual = sources.isNotEmpty())
        assertEquals(expected = emptyList(), actual = imports)
    }

    @Test
    fun `given producer sources, when checked for layoutlib startup, then only its runtime names it`() {
        // Arrange
        val root = File(PRODUCER_SOURCES)
        val sources = root.walkTopDown().filter { it.isFile }

        // Act
        val callers = sources.filter { START_FUNCTION in it.readText() }
            .map { it.relativeTo(base = root).invariantSeparatorsPath }.toList()

        // Assert
        assertEquals(expected = listOf(RUNTIME_SOURCE), actual = callers)
    }
}
