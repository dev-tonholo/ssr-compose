package dev.tonholo.ssrcompose.gradle.testing

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import java.io.File

/** A server in [root] that holds one catalog, published in its `published` folder. */
internal class CatalogServerFixture(private val root: File) {
    fun publish(marker: String = MARKER, fillers: List<String> = emptyList()): CatalogBundleFiles =
        FixtureCatalogs.write(
            folder = root.resolve(PUBLISHED_FOLDER),
            catalog = FixtureCatalogs.withoutComponents(marker = marker, fillers = fillers),
        )

    fun server(extensionLine: String = ""): FixtureProject = FixtureProject(directory = root)
        .configure(
            ssrComposeBlock = FixtureSources.producerBlock(location = LOCATION) + "\n" + extensionLine,
        )

    fun savedFile(fileName: String): File = root.resolve("$SAVED_FOLDER/$fileName")

    companion object {
        const val LOCATION = "published/manifest.json"
        const val SAVED_FOLDER = "ssr/catalogs/${FixtureSources.DEFAULT_VERSION}"
        const val MARKER = "CatalogContent"
        private const val PUBLISHED_FOLDER = "published"
    }
}
