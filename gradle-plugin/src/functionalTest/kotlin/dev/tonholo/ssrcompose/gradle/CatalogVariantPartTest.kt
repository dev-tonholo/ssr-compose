package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.gradle.testing.KmpAndroidFixtureProject
import dev.tonholo.ssrcompose.gradle.testing.KmpAndroidSources
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogVariantPartTest {
    @TempDir
    lateinit var projectDir: File

    @Test
    fun `given two flavors, when each variant's part is built, then each holds only its own composables`() {
        // Arrange
        val project = KmpAndroidFixtureProject(directory = projectDir)
        KmpAndroidSources.ALL.forEach { [path, text] -> project.addFile(relativePath = path, text = text) }

        // Act
        project.compile(task = "ssrCatalogPartAndroidFreeDebug")
        project.compile(task = "ssrCatalogPartAndroidPaidDebug")

        // Assert
        val free = componentNames(project = project, variant = "freeDebug")
        val paid = componentNames(project = project, variant = "paidDebug")
        assertEquals(expected = setOf("Home", "Shared", "Panel", "FreeBanner"), actual = free)
        assertEquals(expected = setOf("Home", "Shared", "Panel", "PaidBanner"), actual = paid)
    }

    private fun componentNames(project: KmpAndroidFixtureProject, variant: String): Set<String> {
        val folder = project.file(relativePath = "build/ssr/part/android/$variant")
        val part = folder.listFiles().orEmpty().single()
        return CatalogBundleReader.readPartFile(bytes = part.readBytes(), subject = part.name).components
            .map { it.name }
            .toSet()
    }
}
