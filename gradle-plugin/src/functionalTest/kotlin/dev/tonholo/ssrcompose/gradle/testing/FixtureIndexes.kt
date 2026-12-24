package dev.tonholo.ssrcompose.gradle.testing

import dev.tonholo.ssrcompose.catalog.index.CatalogIndexWriter

/** Index files for the fixture builds, written by the real index writer. */
internal object FixtureIndexes {
    fun withoutComponents(marker: String, version: String = FixtureSources.DEFAULT_VERSION): ByteArray =
        CatalogIndexWriter.write(catalog = FixtureCatalogs.withoutComponents(marker = marker, version = version))

    fun withComponents(names: List<String>): ByteArray =
        CatalogIndexWriter.write(catalog = FixtureCatalogs.withComponents(names = names))
}
