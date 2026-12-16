package dev.tonholo.ssrcompose.catalog.bundle

import kotlin.test.Test
import kotlin.test.assertEquals

class ContractExampleTest {
    @Test
    fun `given the example catalog of the contract, when it is written, then the files are the example`() {
        // Arrange
        val catalog = contractExampleCatalog()

        // Act
        val written = CatalogBundleWriter.write(catalog = catalog)

        // Assert
        val expected = goldenFiles().mapValues { [_, bytes] -> bytes.decodeToString() }
        val actual = mapOf(MANIFEST_FILE_NAME to written.manifest.decodeToString()) +
            written.parts.mapValues { [_, bytes] -> bytes.decodeToString() }
        assertEquals(
            expected = expected,
            actual = actual,
        )
    }

    @Test
    fun `given the files of the contract example, when the bundle is read, then it is the example catalog`() {
        // Arrange
        val files = goldenFiles()

        // Act
        val actual = CatalogBundleReader.read(
            manifest = files.getValue(key = MANIFEST_FILE_NAME),
            readPart = { fileName -> files.getValue(key = fileName) },
        )

        // Assert
        assertEquals(expected = contractExampleCatalog(), actual = actual)
    }

    private fun goldenFiles(): Map<String, ByteArray> = listOf(
        MANIFEST_FILE_NAME,
        APP_PART_FILE_NAME,
        FEATURE_PAYMENT_PART_FILE_NAME,
    ).associateWith { name ->
        TestResources.bytes(name = "$GOLDEN_EXAMPLE_PREFIX/$name")
    }

    private companion object {
        const val GOLDEN_EXAMPLE_PREFIX = "golden/example"
        const val MANIFEST_FILE_NAME = "manifest.json"
        const val APP_PART_FILE_NAME = "app.part.json"
        const val FEATURE_PAYMENT_PART_FILE_NAME = "feature-payment.part.json"
    }
}
