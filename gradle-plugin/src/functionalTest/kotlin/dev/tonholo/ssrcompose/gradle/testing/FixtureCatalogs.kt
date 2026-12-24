package dev.tonholo.ssrcompose.gradle.testing

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.ValueKind
import java.io.File

/** Saved or published catalogs for the fixture builds, written by the real bundle writer. */
internal object FixtureCatalogs {
    private const val PART_NAME = "fixture"
    private const val SAVED_ROOT = "ssr/catalogs"
    private val TITLE = Parameter.Value(name = "title", kind = ValueKind.Text, required = true)
    private val EXTRA = Parameter.Value(name = "extra", kind = ValueKind.Text, required = false, nullable = true)

    /**
     * A catalog with no component, so a compile needs no producer library. [marker] makes its bytes differ and
     * [fillers] make its part larger.
     */
    fun withoutComponents(
        marker: String,
        version: String = FixtureSources.DEFAULT_VERSION,
        fillers: List<String> = emptyList(),
    ): Catalog = catalogOf(
        part = CatalogPart(
            name = PartName(value = PART_NAME),
            choices = listOf(ChoiceList(name = marker, entries = listOf(marker) + fillers)),
            components = emptyList(),
        ),
        version = version,
    )

    /** A catalog of [names], each with a required title. [changedComponent] has one more optional parameter. */
    fun withComponents(names: List<String>, changedComponent: String? = null): Catalog = catalogOf(
        part = CatalogPart(
            name = PartName(value = PART_NAME),
            choices = emptyList(),
            components = names.map { name ->
                val extras = if (name == changedComponent) listOf(EXTRA) else emptyList()
                ComponentDescriptor(name = name, parameters = listOf(TITLE) + extras)
            },
        ),
        version = FixtureSources.DEFAULT_VERSION,
    )

    /** Writes the manifest and the parts of [catalog] into [folder]. */
    fun write(folder: File, catalog: Catalog): CatalogBundleFiles {
        val files = CatalogBundleWriter.write(catalog = catalog)
        folder.mkdirs()
        folder.resolve(CatalogManifest.FILE_NAME).writeBytes(array = files.manifest)
        files.parts.forEach { (fileName, bytes) -> folder.resolve(fileName).writeBytes(array = bytes) }
        return files
    }

    /** Writes [catalog] where `ssrCatalogSync` saves it in the module at [moduleFolder]. */
    fun save(moduleFolder: File, catalog: Catalog): CatalogBundleFiles =
        write(folder = moduleFolder.resolve("$SAVED_ROOT/${catalog.version.value}"), catalog = catalog)

    private fun catalogOf(part: CatalogPart, version: String): Catalog =
        Catalog(version = CatalogVersion(value = version), parts = listOf(part))
}

/** Writes [catalog] where `ssrCatalogSync` saves it in the module at [modulePath] of this project. */
internal fun FixtureProject.saveCatalog(catalog: Catalog, modulePath: String = ""): FixtureProject {
    FixtureCatalogs.save(moduleFolder = File(directory, modulePath), catalog = catalog)
    return this
}
