package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.gradle.testing.consumerFixture
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogBundleTasksTest {
    @TempDir
    lateinit var projectDir: File

    @TempDir
    lateinit var otherDir: File

    @TempDir
    lateinit var cacheDir: File

    @Test
    fun `given no marked composable, when bundled, then the manifest lists no part`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir, source = "fun plain() = Unit")

        // Act
        fixture.run(BUNDLE_TASK)

        // Assert
        val manifest = File(projectDir, MANIFEST_PATH)
        assertTrue(actual = manifest.isFile, message = "no manifest at $MANIFEST_PATH")
        assertEquals(expected = emptyList(), actual = CatalogBundleReader.readManifest(manifest.readBytes()).parts)
    }

    @Test
    fun `given the same app in two folders, when the second bundles, then it is from the cache`() {
        // Arrange
        consumerFixture(directory = projectDir, buildCacheDirectory = cacheDir).run(BUNDLE_TASK)
        val second = consumerFixture(directory = otherDir, buildCacheDirectory = cacheDir)

        // Act
        val result = second.run(BUNDLE_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.FROM_CACHE, actual = result.task(":$BUNDLE_MAIN_TASK")?.outcome)
    }

    private companion object {
        const val BUNDLE_TASK = "ssrCatalogBundle"
        const val BUNDLE_MAIN_TASK = "ssrCatalogBundleMain"
        const val MANIFEST_PATH = "build/ssr/bundle/main/manifest.json"
    }
}
