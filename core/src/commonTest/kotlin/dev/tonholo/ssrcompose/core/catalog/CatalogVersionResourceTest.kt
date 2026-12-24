package dev.tonholo.ssrcompose.core.catalog

import kotlin.test.Test
import kotlin.test.assertEquals

/** The resource that carries the app's catalog version from the build to the consumer. */
class CatalogVersionResourceTest {
    @Test
    fun `given a version, when written and read, then it is the same`() {
        // Arrange
        val version = CatalogVersion(value = "brand-2.0_a")

        // Act
        val actual = CatalogVersionResource.read(bytes = CatalogVersionResource.write(version = version))

        // Assert
        assertEquals(expected = version, actual = actual)
    }

    @Test
    fun `given bytes that are no version, when read, then it fails`() {
        // Arrange
        val contents = listOf("", "A", "../1", "1\n").map { it.encodeToByteArray() }

        // Act
        val actual = contents.map { bytes ->
            val failure = runCatching { CatalogVersionResource.read(bytes = bytes) }.exceptionOrNull()
            failure?.let { it::class }
        }

        // Assert
        assertEquals(expected = contents.map { IllegalArgumentException::class }, actual = actual)
    }
}
