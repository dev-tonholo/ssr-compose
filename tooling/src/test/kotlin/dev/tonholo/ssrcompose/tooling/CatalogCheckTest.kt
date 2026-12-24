package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.testing.ParameterPalette
import dev.tonholo.ssrcompose.catalog.testing.SyntheticCatalog
import dev.tonholo.ssrcompose.catalog.testing.SyntheticCatalogShape
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogCheckTest {
    private val root: File = createTempDirectory(prefix = "catalog-check").toFile()

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun `given the saved bundle of a version, when the same bundle is checked, then it passes`() {
        // Arrange
        val catalog = syntheticCatalog()
        val built = writeBundle(folder = root.resolve("built"), catalog = catalog)
        val savedRoot = root.resolve("saved")
        writeBundle(folder = savedRoot.resolve(VERSION), catalog = catalog)
        writeBundle(folder = savedRoot.resolve(OTHER_VERSION), catalog = catalog.withoutComponent(part = 0))

        // Act
        val result = runCatching { CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION) }

        // Assert
        assertEquals(expected = null, actual = result.exceptionOrNull())
    }

    @Test
    fun `given a part that changed, when it is checked, then it fails and names that part and the manifest`() {
        // Arrange
        val catalog = syntheticCatalog()
        val built = writeBundle(folder = root.resolve("built"), catalog = catalog.withoutComponent(part = 1))
        val savedRoot = root.resolve("saved")
        writeBundle(folder = savedRoot.resolve(VERSION), catalog = catalog)

        // Act
        val failure = assertFailsWith<StepException> {
            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION)
        }

        // Assert
        val actual = namedFiles(folder = built, message = failure.message.orEmpty())
        assertEquals(expected = setOf(partFile(part = 1), CatalogManifest.FILE_NAME), actual = actual)
        assertTrue(actual = "new catalog version" in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given a composable that moved to another module, when it is checked, then it fails and names both parts`() {
        // Arrange
        val catalog = syntheticCatalog()
        val moved = catalog.parts[0].components.first()
        val after = catalog.withoutComponent(part = 0).let { without ->
            without.copy(
                parts = without.parts.mapIndexed { index, part ->
                    if (index == 1) part.copy(components = part.components + moved) else part
                },
            )
        }
        val built = writeBundle(folder = root.resolve("built"), catalog = after)
        val savedRoot = root.resolve("saved")
        writeBundle(folder = savedRoot.resolve(VERSION), catalog = catalog)

        // Act
        val failure = assertFailsWith<StepException> {
            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION)
        }

        // Assert
        val actual = namedFiles(folder = built, message = failure.message.orEmpty())
        val expected = setOf(partFile(part = 0), partFile(part = 1), CatalogManifest.FILE_NAME)
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given no saved bundle, when it is checked, then it fails, names the dump step and writes nothing`() {
        // Arrange
        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
        val savedRoot = root.resolve("saved")

        // Act
        val failure = assertFailsWith<StepException> {
            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION)
        }

        // Assert
        assertTrue(actual = "ssrCatalogDump" in failure.message.orEmpty(), message = failure.message)
        assertFalse(actual = savedRoot.exists())
    }

    @Test
    fun `given a built folder with no manifest, when it is checked, then it says to build the bundle`() {
        // Arrange
        val built = root.resolve("never-built")
        val savedRoot = root.resolve("saved")
        writeBundle(folder = savedRoot.resolve(VERSION), catalog = syntheticCatalog())

        // Act
        val failure = assertFailsWith<StepException> {
            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION)
        }

        // Assert
        val expected = "No catalog bundle is built in $built. Run ssrCatalogBundle to build it."
        assertEquals(expected = expected, actual = failure.message)
    }

    @Test
    fun `given a version that leaves the saved folder, when it is checked, then it fails as not valid`() {
        // Arrange
        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
        val savedRoot = root.resolve("saved")

        // Act
        val failure = assertFailsWith<StepException> {
            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = "../built")
        }

        // Assert
        assertTrue(actual = "not valid" in failure.message.orEmpty(), message = failure.message)
    }

    private fun Catalog.withoutComponent(part: Int): Catalog = copy(
        parts = parts.mapIndexed { index, current ->
            if (index == part) current.copy(components = current.components.drop(1)) else current
        },
    )

    private fun partFile(part: Int): String = "feature-00$part.part.json"

    private fun namedFiles(folder: File, message: String): Set<String> =
        folder.list().orEmpty().filter { it in message }.toSet()

    private companion object {
        const val VERSION = "2"
        const val OTHER_VERSION = "1"
    }
}

private const val COMPONENTS = 2_000
private const val PARTS = 8
private const val SEED = 49L

internal fun syntheticCatalog(parts: Int = PARTS): Catalog = SyntheticCatalog.generate(
    shape = SyntheticCatalogShape(
        components = COMPONENTS,
        parts = parts,
        seed = SEED,
        palette = ParameterPalette.Full,
    ),
)

internal fun writeBundle(folder: File, catalog: Catalog): File {
    val files = CatalogBundleWriter.write(catalog = catalog)
    folder.mkdirs()
    folder.resolve(CatalogManifest.FILE_NAME).writeBytes(array = files.manifest)
    files.parts.forEach { (name, bytes) -> folder.resolve(name).writeBytes(array = bytes) }
    return folder
}
