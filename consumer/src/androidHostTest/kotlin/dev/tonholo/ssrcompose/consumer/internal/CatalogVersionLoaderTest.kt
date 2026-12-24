package dev.tonholo.ssrcompose.consumer.internal

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import java.io.File
import java.net.URLClassLoader
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Reads the catalog version from the resource that the build adds to an Android app. */
class CatalogVersionLoaderTest {
    private val folder: File = createTempDirectory().toFile()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    private fun load(): CatalogVersion? = URLClassLoader(arrayOf(folder.toURI().toURL()), null).use { classLoader ->
        CatalogVersionLoader.load(classLoader = classLoader)
    }

    @Test
    fun `given the resource, when loaded, then it gives the catalog version`() {
        // Arrange
        folder.resolve(RESOURCE).apply { parentFile?.mkdirs() }.writeText(VERSION)

        // Act
        val actual = load()

        // Assert
        assertEquals(expected = CatalogVersion(value = VERSION), actual = actual)
    }

    @Test
    fun `given no resource, when loaded, then it gives nothing`() {
        // Arrange
        val expected: CatalogVersion? = null

        // Act
        val actual = load()

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    private companion object {
        const val VERSION = "3"
        const val RESOURCE = "ssrcompose/catalog-version"
    }
}
