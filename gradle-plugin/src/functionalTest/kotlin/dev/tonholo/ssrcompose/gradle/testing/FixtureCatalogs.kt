package dev.tonholo.ssrcompose.gradle.testing

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import java.io.File

/** Saved or published catalogs for the fixture builds, written by the real bundle writer. */
internal object FixtureCatalogs {
    private const val PART_NAME = "fixture"

    /** Writes a catalog with no component into [folder]. [markers] make the bytes of its part differ. */
    fun write(
        folder: File,
        markers: List<String>,
        version: String = FixtureSources.DEFAULT_VERSION,
    ): CatalogBundleFiles {
        val part = CatalogPart(
            name = PartName(value = PART_NAME),
            choices = listOf(ChoiceList(name = "marker", entries = markers)),
            components = emptyList(),
        )
        val catalog = Catalog(version = CatalogVersion(value = version), parts = listOf(part))
        val files = CatalogBundleWriter.write(catalog = catalog)
        folder.mkdirs()
        folder.resolve(CatalogManifest.FILE_NAME).writeBytes(array = files.manifest)
        files.parts.forEach { (fileName, bytes) -> folder.resolve(fileName).writeBytes(array = bytes) }
        return files
    }
}
