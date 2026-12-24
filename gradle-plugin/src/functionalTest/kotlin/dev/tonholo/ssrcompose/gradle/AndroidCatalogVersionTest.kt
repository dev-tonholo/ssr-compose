package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.testing.AndroidModuleFixture
import dev.tonholo.ssrcompose.gradle.testing.AndroidModuleKind
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The catalog version resource: written for each Android variant of the module that sets `catalogVersion`. */
class AndroidCatalogVersionTest {
    @TempDir
    lateinit var root: File

    private fun moduleOf(kind: AndroidModuleKind, consumerBlock: String = CONSUMER_BLOCK) =
        AndroidModuleFixture(directory = root, kind = kind, fontsBlock = "", consumerBlock = consumerBlock)

    @Test
    fun `given an application with catalogVersion, when built, then its APK holds the version`() {
        // Arrange
        val app = moduleOf(kind = AndroidModuleKind.Application)

        // Act
        val actual = app.builtEntry(entry = RESOURCE)

        // Assert
        assertEquals(expected = VERSION, actual = actual)
    }

    @Test
    fun `given a library with catalogVersion, when built, then its AAR holds the version`() {
        // Arrange
        val library = moduleOf(kind = AndroidModuleKind.Library)

        // Act
        val actual = library.builtEntry(entry = RESOURCE)

        // Assert
        assertEquals(expected = VERSION, actual = actual)
    }

    @Test
    fun `given a multiplatform Android library, when built, then its AAR holds the version`() {
        // Arrange
        val library = moduleOf(kind = AndroidModuleKind.KotlinMultiplatformLibrary)

        // Act
        val actual = library.builtEntry(entry = RESOURCE)

        // Assert
        assertEquals(expected = VERSION, actual = actual)
    }

    @Test
    fun `given a module with no catalogVersion, when built, then it holds no version`() {
        // Arrange
        val app = moduleOf(kind = AndroidModuleKind.Application, consumerBlock = "consumer { }")

        // Act
        val actual = app.builtEntry(entry = RESOURCE)

        // Assert
        assertEquals(expected = null, actual = actual)
    }

    private companion object {
        const val VERSION = "3"
        const val CONSUMER_BLOCK = """consumer { catalogVersion = "$VERSION" }"""
        const val RESOURCE = "ssrcompose/catalog-version"
    }
}
