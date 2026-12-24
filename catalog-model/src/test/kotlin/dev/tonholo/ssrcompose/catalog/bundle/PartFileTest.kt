package dev.tonholo.ssrcompose.catalog.bundle

import kotlin.test.Test
import kotlin.test.assertEquals

class PartFileTest {
    @Test
    fun `given a part, when it is written as one file and read back, then it is the same part`() {
        // Arrange
        val part = partWithComponent(name = "app", component = "Card")

        // Act
        val read = CatalogBundleReader.readPartFile(bytes = CatalogBundleWriter.writePartFile(part = part))

        // Assert
        assertEquals(expected = part, actual = read)
    }
}
